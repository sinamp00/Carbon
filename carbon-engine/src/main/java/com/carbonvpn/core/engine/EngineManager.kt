package com.carbonvpn.core.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class EngineType {
    SINGBOX, XRAY, CUSTOM, AETHER
}

data class TrafficStats(
    val uploadSpeed: Long = 0L,
    val downloadSpeed: Long = 0L,
    val totalUploaded: Long = 0L,
    val totalDownloaded: Long = 0L
)

sealed interface EngineState {
    data object Idle : EngineState
    data object Starting : EngineState
    data class Running(
        val engineType: EngineType,
        val stats: TrafficStats = TrafficStats()
    ) : EngineState
    data class Error(val message: String) : EngineState
}

interface IEngineDriver {
    val type: EngineType
    val isRunning: Boolean

    /**
     * The core's own last FATAL/panic line, or its last line of output. A driver
     * that captures nothing reports an empty string.
     */
    val lastFatalLine: String get() = ""
    /** An asynchronous endpoint can terminate while its containing core stays alive. */
    val endpointFailure: String get() = ""
    /** Endpoints whose authenticated OpenVPN data channel is ready in this process. */
    val readyOpenVpnTags: Set<String> get() = emptySet()
    suspend fun start(configJson: String, tunFd: Int? = null)
    suspend fun stop()
    fun getTrafficStats(): TrafficStats

    /**
     * The user pressed Disconnect: give up a start in progress and kill the core now, without
     * waiting for the lifecycle lock a slow start (a Lantern fetch, a long handshake) holds.
     * Must not block; [stop] still runs afterwards and cleans up.
     */
    fun abortNow() {}
}

/**
 * Engine manager managing lifecycle, state transitions, and process safety
 * for the sing-box extended driver.
 */
class EngineManager(
    val singboxEngine: IEngineDriver,
    val aetherEngine: IEngineDriver? = null
) {
    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private val mutex = Mutex()
    @Volatile private var activeDriver: IEngineDriver? = null

    val activeEngineType: EngineType?
        get() = (state.value as? EngineState.Running)?.engineType

    suspend fun startEngine(
        engineType: EngineType,
        configJson: String,
        tunFd: Int? = null
    ) = mutex.withLock {
        if (configJson.isBlank()) {
            _state.value = EngineState.Error("Engine configuration cannot be empty")
            return@withLock
        }

        _state.value = EngineState.Starting

        var startedDriver: IEngineDriver? = null
        try {
            // Process safety: teardown any currently running engine
            stopActiveEngineInternal()

            val targetDriver = getDriverForType(engineType)
            startedDriver = targetDriver
            activeDriver = targetDriver
            targetDriver.start(configJson, tunFd)

            _state.value = EngineState.Running(
                engineType = engineType,
                stats = targetDriver.getTrafficStats()
            )
        } catch (e: Throwable) {
            // Teardown must survive cancellation, otherwise a Disconnect during startup leaves
            // the spawned core alive and the state pinned at Starting.
            withContext(NonCancellable) {
                runCatching { startedDriver?.stop() }
                runCatching { stopActiveEngineInternal() }
            }
            if (e is CancellationException) {
                _state.value = EngineState.Idle
                throw e
            }
            _state.value = EngineState.Error(e.message ?: "Failed to start engine")
        }
    }

    /** See [IEngineDriver.abortNow]; safe to call from any thread at any time. */
    fun abortNow() {
        runCatching { singboxEngine.abortNow() }
        runCatching { aetherEngine?.abortNow() }
    }

    suspend fun stopEngine() = mutex.withLock {
        try {
            withContext(NonCancellable) {
                stopActiveEngineInternal()
            }
            _state.value = EngineState.Idle
        } catch (e: CancellationException) {
            _state.value = EngineState.Idle
            throw e
        } catch (e: Exception) {
            _state.value = EngineState.Error(e.message ?: "Error stopping engine")
        }
    }

    suspend fun switchEngine(
        newEngineType: EngineType,
        configJson: String,
        tunFd: Int? = null
    ) {
        startEngine(newEngineType, configJson, tunFd)
    }

    fun updateTrafficStats(stats: TrafficStats) {
        // A stats tick races stopEngine on another thread; a read-then-write would put
        // Running back after the core was destroyed.
        _state.update { current ->
            if (current is EngineState.Running) current.copy(stats = stats) else current
        }
    }

    fun refreshTrafficStats() {
        if (_state.value !is EngineState.Running) return
        val stats = activeDriver?.getTrafficStats() ?: return
        _state.update { current ->
            if (current is EngineState.Running) current.copy(stats = stats) else current
        }
    }

    private suspend fun stopActiveEngineInternal() {
        val current = activeDriver
        activeDriver = null
        if (current != null) {
            current.stop()
        } else {
            runCatching { singboxEngine.stop() }
            runCatching { aetherEngine?.stop() }
        }
    }

    fun getDriver(engineType: EngineType): IEngineDriver = getDriverForType(engineType)

    val currentDriver: IEngineDriver
        get() = activeDriver ?: singboxEngine

    private fun getDriverForType(engineType: EngineType): IEngineDriver {
        return when (engineType) {
            EngineType.SINGBOX -> singboxEngine
            EngineType.XRAY -> error("Xray must be started by the hybrid runtime")
            EngineType.CUSTOM, EngineType.AETHER -> aetherEngine ?: singboxEngine
        }
    }
}
