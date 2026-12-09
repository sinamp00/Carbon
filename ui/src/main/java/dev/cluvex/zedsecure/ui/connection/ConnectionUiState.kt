// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
package dev.cluvex.zedsecure.ui.connection

import dev.cluvex.zedsecure.domain.model.ConnectionState

/** The slice of ZedSecure's connection state GlassHome reads, filled from Carbon's view model. */
data class ConnectionUiState(
    val state: ConnectionState = ConnectionState.Idle,
    val sessionId: Long = 0L,
    val elapsedSeconds: Int = 0,
    val downloadBps: Long = 0L,
    val uploadBps: Long = 0L,
    /** Carbon: session volume shown on the speed cards. */
    val downloadTotal: Long = 0L,
    val uploadTotal: Long = 0L,
)
