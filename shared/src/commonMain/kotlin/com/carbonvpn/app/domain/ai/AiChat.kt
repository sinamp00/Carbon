package com.carbonvpn.app.domain.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The conversation. It outlives its screen, so leaving the page neither stops nor loses an answer. */
object AiChat {
    class Question(val tool: String, val server: String?) {
        internal val answer = CompletableDeferred<Boolean>()
        fun reply(yes: Boolean) { answer.complete(yes) }
    }

    data class State(
        val turns: List<AiTurn> = emptyList(),
        val busy: Boolean = false,
        /** The answer as far as it has been written. */
        val writing: String = "",
        val tool: String? = null,
        val question: Question? = null,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    fun send(text: String, settings: AiSettings, bridge: AiAppBridge, systemPrompt: String) {
        if (_state.value.busy || text.isBlank()) return
        _state.update { it.copy(turns = it.turns + AiTurn(AiRole.USER, text.trim())) }
        run(settings, bridge, systemPrompt)
    }

    /** Goes on from the last question after a failure or a stop. */
    fun retry(settings: AiSettings, bridge: AiAppBridge, systemPrompt: String) {
        if (_state.value.busy) return
        _state.update { s -> s.copy(turns = s.turns.dropLastWhile { it.error != null || it.role == AiRole.ASSISTANT && it.calls.isEmpty() }) }
        if (_state.value.turns.isNotEmpty()) run(settings, bridge, systemPrompt)
    }

    private fun run(settings: AiSettings, bridge: AiAppBridge, systemPrompt: String) {
        val history = _state.value.turns
        _state.update { it.copy(busy = true, writing = "", tool = null) }
        val mine = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val me = coroutineContext[Job]
            fun change(f: (State) -> State) { if (job === me) _state.update(f) }
            try {
                val agent = AiAgent(settings.client(), bridge, settings.model(), systemPrompt, settings.allowChanges) { call ->
                    val asked = Question(call.name, bridge.serverName(AiTools.idOf(call)))
                    change { it.copy(question = asked) }
                    try { asked.answer.await() } finally { change { it.copy(question = null) } }
                }
                agent.answer(
                    history,
                    onTurn = { t -> change { it.copy(turns = it.turns + t, writing = "") } },
                    onText = { t -> change { it.copy(writing = t) } },
                    onTool = { n -> change { it.copy(tool = n) } },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                change { it.copy(turns = it.turns + AiTurn(AiRole.ASSISTANT, error = e.message ?: e.toString(), problem = AiProblem.Other)) }
            } finally {
                change { it.copy(busy = false, writing = "", tool = null, question = null) }
            }
        }
        job = mine
        mine.start()
    }

    fun stop() {
        val running = job ?: return
        job = null
        running.cancel()
        _state.update { s ->
            val turns = s.turns.toMutableList()
            if (s.writing.isNotBlank()) turns += AiTurn(AiRole.ASSISTANT, s.writing)
            // Every call needs its result, or the next question is refused.
            turns.lastOrNull()?.takeIf { it.calls.isNotEmpty() }?.let { t ->
                turns += AiTurn(AiRole.TOOL, results = t.calls.map { AiToolResult(it.id, it.name, "the user pressed Stop before this finished", failed = true) })
            }
            State(turns = turns)
        }
    }

    fun clear() {
        stop()
        _state.value = State()
    }
}
