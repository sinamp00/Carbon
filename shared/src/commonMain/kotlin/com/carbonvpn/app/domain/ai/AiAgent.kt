package com.carbonvpn.app.domain.ai

/** Answers one question, using the app's tools as often as the model asks for them. */
class AiAgent(
    private val client: AiClient,
    private val bridge: AiAppBridge,
    private val model: String,
    private val systemPrompt: String,
    private val allowChanges: Boolean,
    private val confirm: suspend (AiToolCall) -> Boolean = { false },
) {
    /** [onTurn] gets each finished turn, [onText] the answer being written, [onTool] the tool at work. */
    suspend fun answer(history: List<AiTurn>, onTurn: (AiTurn) -> Unit, onText: (String) -> Unit, onTool: (String?) -> Unit) {
        val tools = AiTools.forSettings(allowChanges)
        val turns = history.toMutableList()
        fun add(turn: AiTurn) { turns += turn; onTurn(turn) }

        repeat(MAX_ROUNDS) {
            val turn = when (val reply = client.chat(model, systemPrompt, turns, tools, onText)) {
                is AiReply.Failed -> return onTurn(AiTurn(AiRole.ASSISTANT, error = reply.message, problem = reply.problem))
                is AiReply.Ok -> reply.turn
            }
            add(turn)
            if (turn.calls.isEmpty()) return
            val results = turn.calls.map { call ->
                onTool(call.name)
                if (tools.any { it.name == call.name && it.destructive } && !confirm(call)) {
                    AiToolResult(call.id, call.name, "the user said no, so nothing was changed", failed = true)
                } else {
                    AiTools.run(call, bridge).let { r -> if (r.content.length <= MAX_RESULT) r else r.copy(content = r.content.take(MAX_RESULT) + "\n[cut here, it was longer]") }
                }
            }
            onTool(null)
            add(AiTurn(AiRole.TOOL, results = results))
        }
        onTurn(AiTurn(AiRole.ASSISTANT, error = "stopped after $MAX_ROUNDS rounds of tool calls without a final answer", problem = AiProblem.Other))
    }

    private companion object {
        const val MAX_ROUNDS = 12
        const val MAX_RESULT = 40_000
    }
}
