package com.carbonvpn.app.domain.ai

/** How a service is talked to. Nearly every service that is not one of the big three speaks [Chat]. */
enum class AiApi { Gemini, Claude, Responses, Chat }

/**
 * Every AI service the assistant knows by name. The names of the entries are saved in the settings,
 * so an entry may be added but never renamed. Anything missing here works through [CUSTOM].
 */
enum class AiProvider(
    val label: String,
    val keyUrl: String,
    val api: AiApi,
    val base: String,
    /** How this service's keys begin, when that tells it apart from every other one. */
    val keyStarts: List<String> = emptyList(),
    /** The models to start with, best first; the highest version that matches is taken. */
    val prefer: List<String> = emptyList(),
) {
    GEMINI(
        "Google Gemini", "https://aistudio.google.com/apikey", AiApi.Gemini,
        "https://generativelanguage.googleapis.com/v1beta", listOf("AIza", "AQ."),
        listOf("gemini-flash-latest", "gemini-[\\d.]+-flash"),
    ),
    CLAUDE(
        "Anthropic Claude", "https://console.anthropic.com/settings/keys", AiApi.Claude,
        "https://api.anthropic.com/v1", listOf("sk-ant-"), listOf("claude-sonnet-[\\d-]+", "claude-haiku-[\\d-]+"),
    ),
    OPENAI(
        "OpenAI ChatGPT", "https://platform.openai.com/api-keys", AiApi.Responses,
        "https://api.openai.com/v1", listOf("sk-proj-", "sk-svcacct-", "sk-admin-"), listOf("gpt-[\\d.]+-mini", "gpt-[\\d.]+"),
    ),
    OPENROUTER(
        "OpenRouter", "https://openrouter.ai/keys", AiApi.Chat,
        "https://openrouter.ai/api/v1", listOf("sk-or-"), listOf("google/gemini-[\\d.]+-flash", "openrouter/auto"),
    ),
    GROK(
        "xAI Grok", "https://console.x.ai", AiApi.Chat,
        "https://api.x.ai/v1", listOf("xai-"), listOf("grok-[\\d.-]+fast", "grok-[\\d.]+"),
    ),
    DEEPSEEK(
        "DeepSeek", "https://platform.deepseek.com/api_keys", AiApi.Chat,
        "https://api.deepseek.com", prefer = listOf("deepseek-chat", "deepseek-.*flash"),
    ),
    GROQ(
        "Groq", "https://console.groq.com/keys", AiApi.Chat,
        "https://api.groq.com/openai/v1", listOf("gsk_"), listOf("openai/gpt-oss-120b", "llama-.*versatile"),
    ),
    MISTRAL(
        "Mistral", "https://console.mistral.ai/api-keys", AiApi.Chat,
        "https://api.mistral.ai/v1", prefer = listOf("mistral-medium-latest", "mistral-small-latest"),
    ),
    QWEN(
        "Alibaba Qwen", "https://modelstudio.console.alibabacloud.com", AiApi.Chat,
        "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", prefer = listOf("qwen-plus", "qwen[\\d.]+-plus"),
    ),
    ZAI(
        "Z.ai GLM", "https://z.ai/manage-apikey/apikey-list", AiApi.Chat,
        "https://api.z.ai/api/paas/v4", prefer = listOf("glm-[\\d.]+"),
    ),
    KIMI(
        "Moonshot Kimi", "https://platform.moonshot.ai/console/api-keys", AiApi.Chat,
        "https://api.moonshot.ai/v1", prefer = listOf("kimi-k[\\d.]+"),
    ),
    MINIMAX(
        "MiniMax", "https://platform.minimax.io", AiApi.Chat,
        "https://api.minimax.io/v1", prefer = listOf("MiniMax-M[\\d.]+"),
    ),
    COHERE(
        "Cohere", "https://dashboard.cohere.com/api-keys", AiApi.Chat,
        "https://api.cohere.ai/compatibility/v1", prefer = listOf("command-a-[\\d-]+"),
    ),
    CEREBRAS(
        "Cerebras", "https://cloud.cerebras.ai", AiApi.Chat,
        "https://api.cerebras.ai/v1", listOf("csk-"), listOf("gpt-oss-120b"),
    ),
    TOGETHER(
        "Together AI", "https://api.together.ai/settings/api-keys", AiApi.Chat,
        "https://api.together.xyz/v1", listOf("tgp_"), listOf("openai/gpt-oss-120b"),
    ),
    FIREWORKS(
        "Fireworks AI", "https://app.fireworks.ai/settings/users/api-keys", AiApi.Chat,
        "https://api.fireworks.ai/inference/v1", listOf("fw_"), listOf(".*gpt-oss-120b"),
    ),
    NVIDIA(
        "NVIDIA", "https://build.nvidia.com/settings/api-keys", AiApi.Chat,
        "https://integrate.api.nvidia.com/v1", listOf("nvapi-"), listOf("openai/gpt-oss-120b"),
    ),
    HUGGINGFACE(
        "Hugging Face", "https://huggingface.co/settings/tokens", AiApi.Chat,
        "https://router.huggingface.co/v1", listOf("hf_"), listOf("openai/gpt-oss-120b"),
    ),
    AVALAI(
        "AvalAI", "https://avalai.ir", AiApi.Chat,
        "https://api.avalai.ir/v1", listOf("aa-"), listOf("gemini-[\\d.]+-flash", "gpt-[\\d.]+-mini"),
    ),
    GAPGPT(
        "GapGPT", "https://gapgpt.app", AiApi.Chat,
        "https://api.gapgpt.app/v1", prefer = listOf("gemini-[\\d.]+-flash", "gpt-[\\d.]+-mini"),
    ),
    CUSTOM("", "", AiApi.Chat, ""),
    ;

    /** False when the key plainly belongs to another service. It must not be sent there. */
    fun mayOwn(key: String): Boolean {
        val owner = ownerOf(key)
        return this == CUSTOM || owner == this || (owner == null && (keyStarts.isEmpty() || this == OPENAI && key.startsWith("sk-")))
    }

    companion object {
        /** The service a key says it is from, or null when several use the same shape. */
        fun ownerOf(key: String): AiProvider? = entries.firstOrNull { p -> p.keyStarts.any { key.startsWith(it) } }

        /** A key as people paste it: with spaces, quotes, "Bearer", a line break or invisible marks around it. */
        fun cleanKey(raw: String): String {
            val one = raw.trim().lines().firstOrNull { it.isNotBlank() }.orEmpty()
                .replace(Regex("^\\s*(export\\s+)?[A-Za-z_]+\\s*=\\s*"), "")
                .replace(Regex("^\\W*(Authorization:\\s*)?Bearer\\s+", RegexOption.IGNORE_CASE), "")
            return one.filter { it.code in 33..126 && it != '"' && it != '\'' && it != '`' && it != ',' && it != ';' }
        }
    }
}

/** A full address from what was typed: `192.168.1.5:11434`, `my.site/v1`, `https://x/v1/chat/completions`. */
internal fun cleanAddress(raw: String): String {
    var text = raw.trim().filter { it.code in 33..126 }.trimEnd('/')
    if (text.isEmpty()) return ""
    if ("://" !in text) text = (if (isLocalAddress("http://$text")) "http://" else "https://") + text
    for (end in listOf("/chat/completions", "/completions", "/messages", "/responses", "/models")) text = text.removeSuffix(end)
    return text.trimEnd('/')
}

/** On this device or the home network, where the VPN must not be asked to carry it. */
internal fun isLocalAddress(url: String): Boolean {
    val rest = url.substringAfter("://").substringBefore('/').substringAfterLast('@')
    val host = if (rest.startsWith("[")) rest.substringAfter('[').substringBefore(']') else rest.substringBefore(':')
    if (host == "localhost" || host == "::1" || host.endsWith(".local") || host.endsWith(".lan") || '.' !in host && ':' !in host) return true
    val part = host.split('.').mapNotNull { it.toIntOrNull() }
    if (part.size != 4 || host.count { it == '.' } != 3) return host.startsWith("fd", true) && ':' in host || host.startsWith("fe80", true)
    return part[0] == 10 || part[0] == 127 || part[0] == 192 && part[1] == 168 || part[0] == 172 && part[1] in 16..31 || part[0] == 169 && part[1] == 254
}

/** The model a new key starts with, so nobody has to know model names to begin. */
internal fun startModel(provider: AiProvider, models: List<AiModel>): String {
    provider.prefer.forEach { pattern ->
        val fits = Regex(pattern, RegexOption.IGNORE_CASE)
        models.filter { fits.matches(it.id) }.maxWithOrNull { a, b -> compareVersions(a.id, b.id) }?.let { return it.id }
    }
    return models.firstOrNull()?.id.orEmpty()
}

/** Compares the numbers in two model names in order: 5.10 is above 5.9, and 5.6 above 4-20250514. */
internal fun compareVersions(a: String, b: String): Int {
    val number = Regex("\\d+")
    val x = number.findAll(a).map { it.value.toLongOrNull() ?: 0 }.toList()
    val y = number.findAll(b).map { it.value.toLongOrNull() ?: 0 }.toList()
    for (i in 0 until minOf(x.size, y.size)) if (x[i] != y[i]) return x[i].compareTo(y[i])
    return if (x.size != y.size) y.size.compareTo(x.size) else b.length.compareTo(a.length)
}
