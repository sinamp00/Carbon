package com.carbonvpn.app.domain.ai

import com.carbonvpn.app.core.VpnManager
import com.carbonvpn.app.platform.HttpTextResponse
import com.carbonvpn.app.platform.httpStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

internal val aiJson = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = false }

class AiFailure(val failed: AiReply.Failed) : Exception(failed.message)

/**
 * Talks to one AI service. The four protocols share everything but how a request is written and an
 * answer is read, which is what [Wire] is.
 */
class AiClient(private val api: AiApi, base: String, private val key: String, val name: String) {
    private val base = base.trimEnd('/')
    private val wire: Wire = when (api) {
        AiApi.Gemini -> GeminiWire
        AiApi.Claude -> ClaudeWire
        AiApi.Responses -> ResponsesWire
        AiApi.Chat -> ChatWire
    }

    /** The models that can hold a conversation. Throws [AiFailure]. */
    suspend fun models(): List<AiModel> {
        val response = send("GET", base + wire.modelsPath, null) {}
        if (response.code !in 200..299) throw AiFailure(failureOf(response))
        val all = modelsOf(response.body) ?: throw AiFailure(AiReply.Failed("this address has no model list", AiProblem.NoModel, 404))
        return all.filter { m -> NOT_CHAT.none { m.id.contains(it, ignoreCase = true) } }.ifEmpty { all }
    }

    /** Asks once. [onText] gets the whole answer so far each time more of it arrives. */
    suspend fun chat(
        model: String,
        system: String,
        history: List<AiTurn>,
        tools: List<AiTool>,
        onText: (String) -> Unit = {},
    ): AiReply {
        val id = "${api.name}|$base|$model"
        var waited = false
        // Services differ in what they put up with. Each refusal that says what it is about is
        // answered by leaving that thing out, and remembered for the model.
        repeat(6) {
            val quirks = QUIRKS[id] ?: Quirks()
            val request = Request(model, system, prepare(history, id, quirks), if (quirks.noTools) emptyList() else tools, quirks)
            var shown = false
            val reader = wire.reader { text -> if (text.isNotBlank()) { shown = true; onText(text) } }
            val response = try {
                send("POST", base + wire.chatPath(request), wire.body(request).toString()) { line ->
                    if (line.startsWith("data:")) parse(line.substring(5))?.let { reader.event(it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val part = reader.result()
                return if (part != null && part.text.isNotBlank() && part.calls.isEmpty()) AiReply.Ok(part.turn(id))
                else AiReply.Failed(e.message ?: e::class.simpleName.orEmpty(), AiProblem.Offline)
            }
            if (response.code in 200..299) {
                if (response.body.isNotBlank()) parse(response.body)?.let { reader.whole(it) }
                val failed = reader.error?.let { problemOf(it, 0) }
                if (failed != null) {
                    if (failed.problem != AiProblem.Busy || shown || waited) return failed
                    waited = true
                    delay(2_000)
                    return@repeat
                }
                val result = reader.result() ?: return AiReply.Failed("the answer was cut short", AiProblem.Offline)
                if (!result.complete && (result.calls.isNotEmpty() || result.text.isBlank())) {
                    return if (result.text.isBlank() && result.calls.isEmpty()) AiReply.Failed("empty answer", AiProblem.Other)
                    else AiReply.Failed("the answer was cut short", AiProblem.Offline)
                }
                if (result.text.isBlank() && result.calls.isEmpty()) {
                    return AiReply.Failed("stopped: ${result.reason.ifBlank { "empty answer" }}", if (result.refused) AiProblem.Refused else AiProblem.Other)
                }
                return AiReply.Ok(result.turn(id))
            }

            val failed = failureOf(response)
            val next = quirks.after(failed, tools.isNotEmpty())
            if (next != null) {
                QUIRKS = QUIRKS + (id to next)
            } else if (failed.problem == AiProblem.Busy && !waited) {
                waited = true
                val asked = response.headers["retry-after"]?.toDoubleOrNull()
                if (asked != null && asked > 10) return failed
                delay(((asked ?: 2.0) * 1000).toLong().coerceAtLeast(500))
            } else {
                return failed
            }
        }
        return AiReply.Failed("the service refused the request", AiProblem.Other)
    }

    private suspend fun send(method: String, url: String, body: String?, onLine: (String) -> Unit): HttpTextResponse {
        val headers = LinkedHashMap<String, String>()
        headers["Accept"] = if (body == null) "application/json" else "application/json, text/event-stream"
        headers["User-Agent"] = "Carbon"
        if (body != null) headers["Content-Type"] = "application/json"
        if (key.isNotBlank()) headers += wire.auth(key)
        if (api == AiApi.Claude) headers["anthropic-version"] = "2023-06-01"
        return httpStream(method, url, headers, body, socksPort = VpnManager.activeSocksPort.takeIf { !isLocalAddress(url) }, onLine = onLine)
    }

    /** The conversation as this service can take it. */
    private fun prepare(history: List<AiTurn>, id: String, quirks: Quirks): List<AiTurn> {
        val lastQuestion = history.indexOfLast { it.role == AiRole.USER }
        val out = ArrayList<AiTurn>()
        fun user(text: String) {
            val last = out.lastOrNull()
            // After a stop or a failure; some services want an answer between a tool and a question.
            if (last?.role == AiRole.TOOL) out += AiTurn(AiRole.ASSISTANT, "(stopped)")
            if (last?.role == AiRole.USER) out[out.lastIndex] = last.copy(text = last.text + "\n\n" + text) else out += AiTurn(AiRole.USER, text)
        }
        // Tool calls another model made, or that this one cannot make, are retold in words: their ids
        // and signatures mean nothing here.
        var foreign = false
        history.forEachIndexed { i, turn ->
            val current = i > lastQuestion
            when (turn.role) {
                AiRole.USER -> user(turn.text)
                AiRole.ASSISTANT -> {
                    foreign = quirks.noTools || turn.nativeBy != id
                    if (turn.error != null) return@forEachIndexed
                    if (turn.calls.isNotEmpty() && !foreign) out += turn.copy(native = if (!current && api == AiApi.Claude) null else turn.native)
                    else if (turn.text.isNotBlank()) {
                        val last = out.lastOrNull()
                        if (last?.role == AiRole.ASSISTANT && last.calls.isEmpty()) out[out.lastIndex] = AiTurn(AiRole.ASSISTANT, last.text + "\n\n" + turn.text)
                        else out += if (foreign || !current && api == AiApi.Claude) AiTurn(AiRole.ASSISTANT, turn.text) else turn
                    }
                }
                AiRole.TOOL -> {
                    // What was measured for an earlier question is stale; only its beginning is worth sending again.
                    val results = if (current) turn.results else turn.results.map { it.copy(content = it.content.shorten(1_500)) }
                    if (foreign) user(results.joinToString("\n", prefix = "(From the app, not typed by the user)\n") { "${it.name}: ${it.content}" })
                    else out += turn.copy(results = results)
                }
            }
        }
        return out
    }

    companion object {
        private var QUIRKS: Map<String, Quirks> = emptyMap()

        private val NOT_CHAT = listOf(
            "embed", "tts", "whisper", "dall-e", "moderation", "audio", "image", "realtime", "transcri", "rerank", "sora", "veo-",
            "imagen", "guard", "ocr", "flux", "lyria", "speech", "video", "robotics", "computer-use", "-live", "bge-", "babbage", "davinci",
        )

        /**
         * Finds out what is at an address someone typed: with or without `/v1`, and whether it speaks
         * like OpenAI or like Claude. Returns the address to keep, its protocol and its models.
         */
        suspend fun discover(typed: String, key: String): Triple<String, AiApi, List<AiModel>> {
            val address = cleanAddress(typed)
            var first: AiFailure? = null
            val places = if (Regex("/v\\d+[a-z]*$").containsMatchIn(address)) listOf(address) else listOf("$address/v1", address)
            for (place in places) for (api in listOf(AiApi.Chat, AiApi.Claude)) {
                val failure = try {
                    val client = AiClient(api, place, key, "")
                    val response = client.send("GET", place + client.wire.modelsPath, null) {}
                    val models = if (response.code in 200..299) modelsOf(response.body) else null
                    if (models != null) {
                        // Claude's own list names each entry's type; everyone else's looks like OpenAI's.
                        val claude = api == AiApi.Claude || (parse(response.body).at("data").items().firstOrNull().text("type") == "model")
                        return Triple(place, if (claude) AiApi.Claude else AiApi.Chat, models.filter { m -> NOT_CHAT.none { m.id.contains(it, true) } }.ifEmpty { models })
                    }
                    AiFailure(if (response.code in 200..299) AiReply.Failed("no model list at $place", AiProblem.NoModel, 404) else failureOf(response))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Nothing answers there at all, so the other guesses would only wait for the same.
                    throw AiFailure(AiReply.Failed(e.message ?: e::class.simpleName.orEmpty(), AiProblem.Offline))
                }
                if (first == null || first.failed.problem == AiProblem.NoModel) first = failure
            }
            throw first ?: AiFailure(AiReply.Failed("no address", AiProblem.Other))
        }
    }
}

/** What a model turned out not to support. */
internal data class Quirks(
    val noTools: Boolean = false,
    val noSystem: Boolean = false,
    val noStream: Boolean = false,
    val noSealedThoughts: Boolean = false,
    val shortAnswers: Boolean = false,
) {
    fun after(failed: AiReply.Failed, usedTools: Boolean): Quirks? {
        if (failed.status !in setOf(400, 404, 405, 422, 500, 501)) return null
        val m = failed.message.lowercase()
        val refused = listOf("support", "not enabled", "not allowed", "unsupported", "invalid", "must be verified", "unknown", "exceed", "maximum", ">").any { it in m }
        val next = when {
            !refused -> this
            "encrypted" in m -> copy(noSealedThoughts = true)
            "max_tokens" in m -> copy(shortAnswers = true)
            usedTools && Regex("\\btools?\\b|\\bfunction").containsMatchIn(m) -> copy(noTools = true)
            "developer instruction" in m || "system instruction" in m || "system role" in m || "role" in m && "system" in m -> copy(noSystem = true)
            Regex("\\bstream").containsMatchIn(m) -> copy(noStream = true)
            else -> this
        }
        return next.takeIf { it != this }
    }
}

internal class Request(val model: String, val system: String, val history: List<AiTurn>, val tools: List<AiTool>, val quirks: Quirks) {
    /** The history with the instructions put in front, for models that take none separately. */
    val turns: List<AiTurn> = if (!quirks.noSystem || system.isBlank()) history else {
        val first = history.indexOfFirst { it.role == AiRole.USER }
        history.mapIndexed { i, t -> if (i == first) t.copy(text = system + "\n\n---\n\n" + t.text) else t }
    }
    val instructions: String = if (quirks.noSystem) "" else system
}

internal class Answer(
    val text: String,
    val calls: List<AiToolCall>,
    val native: JsonElement?,
    /** The service said it was finished, so the calls are whole. */
    val complete: Boolean,
    val reason: String = "",
    val refused: Boolean = false,
) {
    fun turn(id: String) = AiTurn(AiRole.ASSISTANT, text, calls, native = native, nativeBy = id)
}

internal abstract class Reader(private val onText: (String) -> Unit) {
    var error: JsonElement? = null
    protected val text = StringBuilder()
    protected var complete = false
    protected var reason = ""

    protected fun add(part: String?) {
        if (part.isNullOrEmpty()) return
        text.append(part)
        onText(withoutThoughts(text.toString()))
    }

    abstract fun event(e: JsonElement)
    /** An answer that came in one piece. */
    abstract fun whole(e: JsonElement)
    abstract fun result(): Answer?
}

internal interface Wire {
    val modelsPath: String
    fun auth(key: String): Map<String, String>
    fun chatPath(r: Request): String
    fun body(r: Request): JsonObject
    fun reader(onText: (String) -> Unit): Reader
}

// ---- OpenAI's chat completions, which almost every service copies ----

internal object ChatWire : Wire {
    override val modelsPath = "/models"
    override fun auth(key: String) = mapOf("Authorization" to "Bearer $key")
    override fun chatPath(r: Request) = "/chat/completions"

    override fun body(r: Request) = buildJsonObject {
        put("model", r.model)
        put("messages", buildJsonArray {
            if (r.instructions.isNotBlank()) add(obj { put("role", "system"); put("content", r.instructions) })
            r.turns.forEach { t ->
                when (t.role) {
                    AiRole.USER -> add(obj { put("role", "user"); put("content", t.text) })
                    AiRole.ASSISTANT -> add(obj {
                        put("role", "assistant")
                        put("content", t.text)
                        // Thoughts some services want back, and the calls with whatever they were signed with.
                        (t.native as? JsonObject)?.forEach { (k, v) -> put(k, v) }
                    })
                    AiRole.TOOL -> t.results.forEach { add(obj { put("role", "tool"); put("tool_call_id", it.id); put("content", it.content) }) }
                }
            }
        })
        if (r.tools.isNotEmpty()) put("tools", list(r.tools.map { t ->
            obj {
                put("type", "function")
                put("function", obj { put("name", t.name); put("description", t.description); put("parameters", schemaOf(t)) })
            }
        }))
        if (!r.quirks.noStream) put("stream", true)
    }

    override fun reader(onText: (String) -> Unit) = object : Reader(onText) {
        inner class Call(var id: String = "", var name: String = "", val args: StringBuilder = StringBuilder(), var more: JsonObject = JsonObject(emptyMap()))

        val calls = LinkedHashMap<String, Call>()
        val thoughts = StringBuilder()
        val details = ArrayList<JsonElement>()
        var refusal = ""

        override fun event(e: JsonElement) {
            e.at("error")?.takeIf { it is JsonObject || it is JsonPrimitive && it.isString }?.let { error = e; return }
            val choice = e.at("choices").items().firstOrNull() ?: return
            (choice.at("delta") ?: choice.at("message"))?.let(::take)
            choice.text("finish_reason")?.let { reason = it; complete = true }
        }

        override fun whole(e: JsonElement) = event(e)

        private fun take(m: JsonElement) {
            m.text("reasoning_content")?.let { thoughts.append(it) }
            m.at("reasoning_details").items().let { details += it }
            m.text("refusal")?.let { refusal += it }
            add(contentText(m.at("content")))
            m.at("tool_calls").items().forEachIndexed { i, c ->
                val id = c.text("id").orEmpty()
                // Some send no index, and some repeat it for a new call with a new id.
                var slot = c.text("index") ?: if (id.isNotEmpty() || calls.isEmpty()) "n${calls.size}" else calls.keys.last()
                calls[slot]?.let { if (id.isNotEmpty() && it.id.isNotEmpty() && it.id != id && c.at("function").text("name") != null) slot = "$slot-$i-${calls.size}" }
                val call = calls.getOrPut(slot) { Call() }
                if (id.isNotEmpty()) call.id = id
                c.at("function").text("name")?.let { if (call.name.isEmpty()) call.name = it }
                when (val a = c.at("function").at("arguments")) {
                    is JsonPrimitive -> a.contentOrNull?.let { call.args.append(it) }
                    is JsonObject -> call.args.append(a.toString())
                    else -> Unit
                }
                (c as? JsonObject)?.filterKeys { it !in setOf("id", "index", "type", "function") }?.let { if (it.isNotEmpty()) call.more = JsonObject(call.more + it) }
            }
        }

        override fun result(): Answer {
            val made = calls.values.filter { it.name.isNotBlank() }.mapIndexed { i, c ->
                c to AiToolCall(c.id.ifBlank { "call_$i" + c.name.hashCode().toUInt() }, c.name, c.args.toString().ifBlank { "{}" })
            }
            val native = buildJsonObject {
                if (thoughts.isNotEmpty()) put("reasoning_content", thoughts.toString())
                if (details.isNotEmpty()) put("reasoning_details", JsonArray(joined(details)))
                if (made.isNotEmpty()) put("tool_calls", list(made.map { (raw, c) ->
                    obj {
                        put("id", c.id); put("type", "function")
                        put("function", obj { put("name", c.name); put("arguments", c.argumentsJson) })
                        raw.more.forEach { (k, v) -> put(k, v) }
                    }
                }))
            }
            val cut = reason == "length"
            return Answer(withoutThoughts(text.toString()).trim().ifBlank { refusal }, if (cut) emptyList() else made.map { it.second }, native, complete, reason, refused = reason == "content_filter")
        }

        /** Streamed pieces of one thought have the same index and must go back as one. */
        private fun joined(parts: List<JsonElement>): List<JsonElement> {
            val out = LinkedHashMap<String, JsonObject>()
            parts.filterIsInstance<JsonObject>().forEachIndexed { i, p ->
                val slot = (p.text("index") ?: "n$i") + p.text("type").orEmpty()
                val had = out[slot]
                out[slot] = if (had == null) p else JsonObject(had + p.mapValues { (k, v) ->
                    val old = had[k]
                    if (k in setOf("text", "summary", "data") && old is JsonPrimitive && old.isString && v is JsonPrimitive) JsonPrimitive(old.content + v.contentOrNull.orEmpty()) else v
                })
            }
            return out.values.toList()
        }
    }
}

// ---- OpenAI itself ----

internal object ResponsesWire : Wire {
    override val modelsPath = "/models"
    override fun auth(key: String) = mapOf("Authorization" to "Bearer $key")
    override fun chatPath(r: Request) = "/responses"

    override fun body(r: Request) = buildJsonObject {
        put("model", r.model)
        if (r.instructions.isNotBlank()) put("instructions", r.instructions)
        put("input", buildJsonArray {
            r.turns.forEach { t ->
                when (t.role) {
                    AiRole.USER -> add(obj { put("role", "user"); put("content", t.text) })
                    AiRole.ASSISTANT -> (t.native as? JsonArray)?.forEach { add(it) } ?: add(obj { put("role", "assistant"); put("content", t.text) })
                    AiRole.TOOL -> t.results.forEach { add(obj { put("type", "function_call_output"); put("call_id", it.id); put("output", it.content) }) }
                }
            }
        })
        if (r.tools.isNotEmpty()) put("tools", list(r.tools.map { t ->
            obj { put("type", "function"); put("name", t.name); put("description", t.description); put("parameters", schemaOf(t)); put("strict", false) }
        }))
        // Nothing is kept on their side; the thoughts come back sealed and are sent along again.
        put("store", false)
        if (!r.quirks.noSealedThoughts) put("include", list(listOf(JsonPrimitive("reasoning.encrypted_content"))))
        if (!r.quirks.noStream) put("stream", true)
    }

    override fun reader(onText: (String) -> Unit) = object : Reader(onText) {
        val items = ArrayList<JsonElement>()
        var refusal = ""

        override fun event(e: JsonElement) {
            when (e.text("type")) {
                "response.output_text.delta" -> add(e.text("delta"))
                "response.output_item.done" -> e.at("item")?.let { items += it }
                "response.completed", "response.incomplete" -> finish(e.at("response"))
                "response.failed" -> error = e.at("response") ?: e
                "error" -> error = e
            }
        }

        override fun whole(e: JsonElement) = finish(e)

        private fun finish(response: JsonElement?) {
            if (response.at("error") is JsonObject) { error = response; return }
            val output = response.at("output").items()
            if (output.isNotEmpty()) { items.clear(); items += output }
            reason = response.at("incomplete_details").text("reason") ?: response.text("status").orEmpty()
            complete = true
        }

        override fun result(): Answer {
            val said = items.filter { it.text("type") == "message" }.flatMap { it.at("content").items() }
            refusal = said.mapNotNull { it.text("refusal") }.joinToString("")
            val whole = said.filter { it.text("type") == "output_text" }.mapNotNull { it.text("text") }.joinToString("")
            val calls = items.filter { it.text("type") == "function_call" && it.text("status") != "incomplete" }.map {
                AiToolCall(it.text("call_id").orEmpty(), it.text("name").orEmpty(), it.text("arguments").orEmpty().ifBlank { "{}" })
            }.filter { it.name.isNotBlank() }
            val keep = items.filterIsInstance<JsonObject>()
                .filter { it.text("type") != "reasoning" || it.text("encrypted_content") != null }
                .map { item -> JsonObject(item.filterKeys { k -> k != "status" && (k != "id" || item.text("type") == "reasoning") }) }
            return Answer(whole.ifBlank { text.toString() }.trim().ifBlank { refusal }, calls, JsonArray(keep).takeIf { it.isNotEmpty() }, complete, reason, refused = reason == "content_filter")
        }
    }
}

// ---- Anthropic Claude ----

internal object ClaudeWire : Wire {
    override val modelsPath = "/models?limit=1000"
    override fun auth(key: String) = mapOf("x-api-key" to key)
    override fun chatPath(r: Request) = "/messages"

    override fun body(r: Request) = buildJsonObject {
        put("model", r.model)
        put("max_tokens", if (r.quirks.shortAnswers) 4_096 else 16_000)
        if (r.instructions.isNotBlank()) put("system", list(listOf(obj {
            put("type", "text"); put("text", r.instructions)
            // The instructions and tools are the same every round; cached they cost a tenth.
            put("cache_control", obj { put("type", "ephemeral") })
        })))
        put("messages", buildJsonArray {
            r.turns.forEach { t ->
                when (t.role) {
                    AiRole.USER -> add(obj { put("role", "user"); put("content", t.text) })
                    AiRole.ASSISTANT -> add(obj {
                        put("role", "assistant")
                        put("content", t.native as? JsonArray ?: buildJsonArray {
                            if (t.text.isNotBlank()) add(obj { put("type", "text"); put("text", t.text) })
                            t.calls.forEach { c -> add(obj { put("type", "tool_use"); put("id", c.id); put("name", c.name); put("input", argsOf(c.argumentsJson)) }) }
                        })
                    })
                    AiRole.TOOL -> add(obj {
                        put("role", "user")
                        put("content", list(t.results.map {
                            obj {
                                put("type", "tool_result"); put("tool_use_id", it.id); put("content", it.content)
                                if (it.failed) put("is_error", true)
                            }
                        }))
                    })
                }
            }
        })
        if (r.tools.isNotEmpty()) put("tools", list(r.tools.map { t -> obj { put("name", t.name); put("description", t.description); put("input_schema", schemaOf(t)) } }))
        if (!r.quirks.noStream) put("stream", true)
    }

    override fun reader(onText: (String) -> Unit) = object : Reader(onText) {
        val blocks = LinkedHashMap<Int, JsonObject>()
        val input = HashMap<Int, StringBuilder>()

        override fun event(e: JsonElement) {
            val at = e.text("index")?.toIntOrNull() ?: 0
            when (e.text("type")) {
                "content_block_start" -> (e.at("content_block") as? JsonObject)?.let {
                    blocks[at] = it
                    if (it.text("type") == "text") add(it.text("text"))
                }
                "content_block_delta" -> {
                    val d = e.at("delta")
                    when (d.text("type")) {
                        "text_delta" -> { grow(at, "text", d.text("text")); add(d.text("text")) }
                        "thinking_delta" -> grow(at, "thinking", d.text("thinking"))
                        "signature_delta" -> grow(at, "signature", d.text("signature"))
                        "input_json_delta" -> input.getOrPut(at) { StringBuilder() }.append(d.text("partial_json").orEmpty())
                    }
                }
                "message_delta" -> e.at("delta").text("stop_reason")?.let { reason = it; complete = true }
                "error" -> error = e
            }
        }

        private fun grow(at: Int, field: String, more: String?) {
            val had = blocks[at] ?: return
            blocks[at] = JsonObject(had + (field to JsonPrimitive(had.text(field).orEmpty() + more.orEmpty())))
        }

        override fun whole(e: JsonElement) {
            if (e.text("type") == "error") { error = e; return }
            e.at("content").items().filterIsInstance<JsonObject>().forEachIndexed { i, b -> blocks[i] = b; if (b.text("type") == "text") add(b.text("text")) }
            reason = e.text("stop_reason").orEmpty()
            complete = true
        }

        override fun result(): Answer {
            val full = blocks.entries.sortedBy { it.key }.map { (at, b) ->
                val typed = input[at]?.toString()?.takeIf { it.isNotBlank() }
                if (typed != null) JsonObject(b + ("input" to argsOf(typed))) else b
            }
            val calls = if (reason != "tool_use") emptyList() else full.filter { it.text("type") == "tool_use" }.map {
                AiToolCall(it.text("id").orEmpty(), it.text("name").orEmpty(), (it.at("input") as? JsonObject)?.toString() ?: "{}")
            }
            val keep = full.filterNot { it.text("type") == "text" && it.text("text").isNullOrBlank() || it.text("type") == "tool_use" && calls.isEmpty() }
            return Answer(text.toString().trim(), calls, JsonArray(keep).takeIf { it.isNotEmpty() }, complete, reason, refused = reason == "refusal")
        }
    }
}

// ---- Google Gemini ----

internal object GeminiWire : Wire {
    override val modelsPath = "/models?pageSize=1000"
    override fun auth(key: String) = mapOf("x-goog-api-key" to key)
    override fun chatPath(r: Request) = "/models/${r.model}:" + if (r.quirks.noStream) "generateContent" else "streamGenerateContent?alt=sse"

    override fun body(r: Request) = buildJsonObject {
        if (r.instructions.isNotBlank()) put("systemInstruction", obj { put("parts", list(listOf(part(r.instructions)))) })
        put("contents", buildJsonArray {
            r.turns.forEach { t ->
                add(obj {
                    put("role", if (t.role == AiRole.ASSISTANT) "model" else "user")
                    put("parts", when (t.role) {
                        AiRole.USER -> list(listOf(part(t.text)))
                        AiRole.ASSISTANT -> t.native as? JsonArray ?: list(listOf(part(t.text)))
                        AiRole.TOOL -> list(t.results.map { r ->
                            obj {
                                put("functionResponse", obj {
                                    if (!r.id.startsWith(OWN_ID)) put("id", r.id)
                                    put("name", r.name)
                                    put("response", obj { put(if (r.failed) "error" else "result", r.content) })
                                })
                            }
                        })
                    })
                })
            }
        })
        if (r.tools.isNotEmpty()) put("tools", list(listOf(obj {
            put("functionDeclarations", list(r.tools.map { t ->
                obj {
                    put("name", t.name)
                    put("description", t.description)
                    // Gemini refuses an object without properties, so a tool that takes nothing says nothing.
                    schemaOf(t).takeIf { (it["properties"] as? JsonObject).orEmpty().isNotEmpty() }
                        ?.let { s -> put("parameters", JsonObject(s.filterNot { it.key == "required" && it.value.items().isEmpty() })) }
                }
            }))
        })))
    }

    private const val OWN_ID = "carbon-"
    private fun part(text: String) = obj { put("text", text) }

    override fun reader(onText: (String) -> Unit) = object : Reader(onText) {
        val parts = ArrayList<JsonObject>()

        override fun event(e: JsonElement) {
            if (e.at("error") is JsonObject) { error = e; return }
            e.at("promptFeedback").text("blockReason")?.let { reason = it; complete = true }
            val candidate = e.at("candidates").items().firstOrNull()
            candidate.at("content").at("parts").items().filterIsInstance<JsonObject>().forEach { p ->
                parts += p
                if (p.text("thought") != "true") add(p.text("text"))
            }
            candidate.text("finishReason")?.let { reason = it; complete = true }
        }

        override fun whole(e: JsonElement) = if (e is JsonArray) e.forEach(::event) else event(e)

        override fun result(): Answer {
            val calls = parts.mapNotNull { it.at("functionCall") }.mapIndexed { i, c ->
                AiToolCall(c.text("id") ?: "$OWN_ID$i", c.text("name").orEmpty(), (c.at("args") as? JsonObject)?.toString() ?: "{}")
            }.filter { it.name.isNotBlank() }
            // Plain pieces are joined; one that carries a signature has to stay as it is.
            val keep = ArrayList<JsonObject>()
            parts.filterNot { it.text("thought") == "true" }.forEach { p ->
                val last = keep.lastOrNull()
                if (last != null && last.keys == setOf("text") && p.keys == setOf("text")) keep[keep.lastIndex] = part(last.text("text").orEmpty() + p.text("text").orEmpty())
                else if (p.keys != setOf("text") || !p.text("text").isNullOrEmpty()) keep += p
            }
            return Answer(text.toString().trim(), calls, JsonArray(keep).takeIf { it.isNotEmpty() }, complete, reason, refused = reason !in setOf("STOP", "MAX_TOKENS", "MALFORMED_FUNCTION_CALL", ""))
        }
    }
}

// ---- Reading what comes back ----

/** Model lists: `{data:[]}`, `{models:[]}` or a bare list. Null when this is not one. */
internal fun modelsOf(body: String): List<AiModel>? {
    val root = parse(body) ?: return null
    val list = (root as? JsonArray) ?: (root.at("data") as? JsonArray) ?: (root.at("models") as? JsonArray) ?: return null
    return list.filter { m ->
        val methods = m.at("supportedGenerationMethods") as? JsonArray
        val takes = m.at("supported_parameters") as? JsonArray
        (methods == null || methods.any { (it as? JsonPrimitive)?.contentOrNull == "generateContent" }) &&
            // The assistant works by using tools, so a model known to have none is left out.
            (takes == null || takes.any { (it as? JsonPrimitive)?.contentOrNull == "tools" })
    }.mapNotNull { m ->
        val id = (m.text("id") ?: m.text("name") ?: m.text("model"))?.removePrefix("models/")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val label = m.text("display_name") ?: m.text("displayName") ?: m.text("name")?.takeIf { m.text("id") != null }
        AiModel(id, label?.takeIf { it.isNotBlank() && !it.startsWith("models/") } ?: id)
    }.distinctBy { it.id }
}

internal fun failureOf(response: HttpTextResponse): AiReply.Failed {
    val body = parse(response.body)
    if (body == null || body is JsonPrimitive) {
        val page = response.body.contains("<html", ignoreCase = true) || response.body.contains("<!doctype", ignoreCase = true)
        val text = if (page || response.body.isBlank()) "HTTP ${response.code}" else response.body.trim().shorten(300)
        return AiReply.Failed(text, if (page && response.code == 403) AiProblem.Region else classify(text, response.code), response.code)
    }
    return problemOf((body as? JsonArray)?.firstOrNull() ?: body, response.code)
}

private fun problemOf(body: JsonElement, status: Int): AiReply.Failed {
    val error = body.at("error")
    val message = error.text("message") ?: (error as? JsonPrimitive)?.contentOrNull ?: body.text("message") ?: contentText(body.at("detail"))
        ?: body.at("detail")?.toString() ?: body.toString()
    // OpenRouter wraps the real reason of the service behind it.
    val inner = error.at("metadata").text("raw")?.let { raw -> parse(raw)?.let { problemOf(it, 0).message } ?: raw }
    val text = listOfNotNull(message, inner?.takeIf { it != message }).joinToString(": ").shorten(400)
    val hints = listOfNotNull(text, error.text("code"), error.text("type"), error.text("status")).joinToString(" ")
    val code = if (status != 0) status else error.text("code")?.toIntOrNull() ?: 0
    return AiReply.Failed(text, classify(hints, code), code)
}

internal fun classify(text: String, status: Int): AiProblem {
    val m = text.lowercase()
    fun has(vararg words: String) = words.any { it in m }
    return when {
        has("country", "region", "territory", "location is not supported", "security policy", "request not allowed") -> AiProblem.Region
        has("insufficient_quota", "insufficient balance", "insufficient credit", "credit balance", "billing", "more credits", "payment required") || status == 402 -> AiProblem.NoCredit
        status == 401 || has("api key not valid", "invalid api key", "incorrect api key", "invalid_api_key", "invalid x-api-key", "not authenticated", "authentication") -> AiProblem.BadKey
        status == 429 || status in listOf(500, 502, 503, 504, 529) || has("overloaded", "rate limit", "rate_limit", "resource_exhausted", "unavailable") -> AiProblem.Busy
        has("context length", "context_length", "maximum context", "too long", "too large", "input token count") || status == 413 -> AiProblem.TooLong
        status == 403 -> if (m.trim() == "forbidden" || m.startsWith("http 403")) AiProblem.Region else AiProblem.BadKey
        status == 404 || has("model") && has("not found", "does not exist", "not exist", "unknown model", "invalid model") -> AiProblem.NoModel
        else -> AiProblem.Other
    }
}

private val THOUGHTS = Regex("<think(?:ing)?>.*?(?:</think(?:ing)?>|$)", RegexOption.DOT_MATCHES_ALL)

/** Open models write their thinking into the answer between marks. */
internal fun withoutThoughts(text: String): String = if ("<think" in text) text.replace(THOUGHTS, "").trimStart() else text

internal fun schemaOf(tool: AiTool): JsonObject = parse(tool.parametersJson) as? JsonObject ?: obj { put("type", "object"); put("properties", obj {}) }
private fun argsOf(json: String): JsonObject = parse(json) as? JsonObject ?: JsonObject(emptyMap())
internal fun parse(text: String): JsonElement? = text.trim().takeIf { it.startsWith("{") || it.startsWith("[") }?.let { runCatching { aiJson.parseToJsonElement(it) }.getOrNull() }
private fun obj(build: JsonObjectBuilder.() -> Unit) = buildJsonObject(build)
private fun list(items: List<JsonElement>) = JsonArray(items)
internal fun JsonElement?.at(name: String): JsonElement? = (this as? JsonObject)?.get(name)
private fun JsonElement?.text(name: String): String? = (at(name) as? JsonPrimitive)?.contentOrNull
private fun JsonElement?.items(): List<JsonElement> = (this as? JsonArray).orEmpty()
private fun String.shorten(most: Int) = if (length <= most) this else take(most) + "…"

/** Message content is a string, or a list of parts of which only the text ones are said aloud. */
private fun contentText(content: JsonElement?): String? = when (content) {
    is JsonPrimitive -> content.contentOrNull
    is JsonArray -> content.mapNotNull { p -> p.text("text")?.takeIf { p.text("type").let { t -> t == null || t == "text" || t == "output_text" } } }.joinToString("").ifEmpty { null }
    else -> null
}
