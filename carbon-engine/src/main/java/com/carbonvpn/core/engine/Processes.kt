package com.carbonvpn.core.engine

import java.util.concurrent.TimeUnit

/*
 * Process.isAlive, waitFor with a limit and destroyForcibly came with Android 8. Android 7 is still
 * supported, and calling them there ended the app when an engine stopped.
 */

val Process.running: Boolean
    get() = try { exitValue(); false } catch (_: IllegalThreadStateException) { true }

/** Waits at most [limit]; true once the process has ended. */
fun Process.waitAtMost(limit: Long, unit: TimeUnit): Boolean {
    val end = System.nanoTime() + unit.toNanos(limit)
    while (running) {
        if (System.nanoTime() >= end) return false
        Thread.sleep(20)
    }
    return true
}

/** Android's destroy() already sends SIGKILL; the forcible one only exists from Android 8. */
fun Process.kill() {
    if (android.os.Build.VERSION.SDK_INT >= 26) destroyForcibly() else destroy()
}
