package com.carbonvpn.core.vpn

import android.content.Context
import android.os.Build
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** The app's end of [ShareHelper]: finds it, tells it when to carry the hotspot, and hears how it goes. */
class ShareRouter(private val context: Context, private val changed: () -> Unit) {
    /** Android 12 is the first whose tethering can be asked to use another network. */
    val supported: Boolean = Build.VERSION.SDK_INT >= 31

    private val prefs = context.getSharedPreferences("carbon_share", Context.MODE_PRIVATE)
    val token: String = prefs.getString("token", null) ?: random().also { prefs.edit().putString("token", it).apply() }

    /** What the helper signs in to [ShareServer] with; new with each run of the app. */
    val login: Pair<String, String> = "carbon" to random()

    private var socket: Socket? = null
    private val answers = SynchronousQueue<String>()
    @Volatile var clients = 0
        private set
    @Volatile var carrying = false
        private set

    val connected: Boolean get() = socket?.isClosed == false

    /** The shell line that starts the helper, whoever runs it: adb, or root. It outlives both. */
    fun command(): String {
        val info = context.applicationInfo
        return "CLASSPATH=${info.sourceDir} LD_LIBRARY_PATH=${info.nativeLibraryDir} nohup setsid app_process /system/bin " +
            "--nice-name=carbon-share ${ShareHelper::class.java.name} $PORT $token >/dev/null 2>&1 </dev/null &"
    }

    /** Reaches a helper that is already running. False when there is none, or it is another version. */
    @Synchronized
    fun connect(): Boolean {
        if (connected) return true
        if (!supported) return false
        val s = Socket()
        return try {
            s.connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), PORT), 1_000)
            s.tcpNoDelay = true
            s.soTimeout = 4_000
            val input = s.getInputStream().bufferedReader()
            s.getOutputStream().write("$token\n".toByteArray())
            val hello = input.readLine().orEmpty()
            if (!hello.startsWith("HELLO ")) { s.close(); return false }
            if (hello.substringAfter(' ').toIntOrNull() != ShareHelper.VERSION) {
                s.getOutputStream().write("QUIT\n".toByteArray())
                s.close()
                return false
            }
            s.soTimeout = 0
            socket = s
            thread(name = "carbon-share-link", isDaemon = true) {
                runCatching {
                    while (true) {
                        val line = input.readLine() ?: break
                        // Android took the network back: the next look puts it up again.
                        if (line == "LOST") { carrying = false; changed() }
                        else if (line.startsWith("CLIENTS ")) { clients = line.substringAfter(' ').toIntOrNull() ?: 0; changed() }
                        else answers.offer(line, 2, TimeUnit.SECONDS)
                    }
                }
                runCatching { s.close() }
                carrying = false
                clients = 0
                changed()
            }
            true
        } catch (_: Exception) {
            runCatching { s.close() }
            false
        }
    }

    /** Null once tethered devices go through the VPN, else what went wrong. */
    @Synchronized
    fun carry(sharePort: Int): String? {
        if (carrying && connected) return null
        val answer = ask("ON $sharePort ${login.first} ${login.second}") ?: return "no answer"
        carrying = answer == "ON"
        return if (carrying) null else answer.removePrefix("ERROR ")
    }

    @Synchronized
    fun release() {
        if (carrying && connected) ask("OFF")
        carrying = false
    }

    /** Lets go of the helper, which then waits for the next time. */
    @Synchronized
    fun disconnect() {
        runCatching { socket?.close() }
        socket = null
        carrying = false
    }

    private fun ask(line: String): String? {
        val s = socket ?: return null
        return runCatching {
            s.getOutputStream().write("$line\n".toByteArray())
            answers.poll(12, TimeUnit.SECONDS)
        }.getOrNull()
    }

    private fun random(): String = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    companion object { const val PORT = 8898 }
}
