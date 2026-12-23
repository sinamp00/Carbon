package dev.amirzr.flutter_v2ray_client.v2ray.core

import android.content.Context
import android.os.ParcelFileDescriptor
import com.carbonvpn.app.core.AppLog as Log
import hev.htproxy.FlowCheck
import hev.htproxy.TProxyService
import java.io.File

object HevTunCore {
    private const val TAG = "HevTunCore"

    @Volatile
    private var running = false

    @Volatile
    private var stopping: Thread? = null

    fun start(
        context: Context,
        tun: ParcelFileDescriptor,
        socksPort: Int,
        mtu: Int,
        ipv4: String,
        ipv6: String?,
        preferIpv6: Boolean,

        udpOverTcp: Boolean = false,
        socksUser: String? = null,
        socksPass: String? = null,

        pipeline: Boolean = false,

        logLevel: String = DEFAULT_LOG_LEVEL,

        rwTimeout: String = DEFAULT_RW_TIMEOUT,

        flowCheck: FlowCheck? = null,
        /** Answer DNS inside hev with mapped addresses and dial by name (no DNS-capable front core). */
        mapDns: Boolean = false,
    ): Boolean {
        if (running) return false
        stopping?.let { previous ->
            val onMain = android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
            previous.join(if (onMain) STOP_JOIN_MS else STOP_JOIN_WORKER_MS)
            if (previous.isAlive) {
                Log.e(TAG, "the previous hev is still stopping; not starting a second one")
                return false
            }
            stopping = null
        }
        return try {
            val fd = tun.fd
            val (tcpTimeout, udpTimeout) = parseRwTimeout(rwTimeout)
            val yaml = buildYaml(
                socksPort, mtu, ipv4, ipv6, preferIpv6, udpOverTcp, socksUser, socksPass, pipeline,
                logLevel = logLevel,
                tcpTimeoutSeconds = tcpTimeout,
                udpTimeoutSeconds = udpTimeout,
                mapDns = mapDns,
            )
            val file = File(context.filesDir, "hev-tunnel.yaml").apply { writeText(yaml) }
            TProxyService.flowCheck = flowCheck
            lastDown = 0L
            lastUp = 0L
            running = TProxyService.TProxyStartService(file.absolutePath, fd)
            if (!running) Log.e(TAG, "hev refused to start")
            running
        } catch (e: Exception) {
            Log.e(TAG, "start failed", e)
            false
        }
    }

    private val STOP_JOIN_MS = 1_500L

    private val STOP_JOIN_WORKER_MS = 10_000L

    private var lastDown = 0L
    private var lastUp = 0L

    val isRunning: Boolean get() = running

    /** Bytes down and up since the last call, for when no core behind the tunnel counts them. */
    @Synchronized
    fun readTrafficDelta(): Pair<Long, Long> {
        // Packets and bytes sent, then packets and bytes received, all since the start.
        val stats = runCatching { TProxyService.TProxyGetStats() }.getOrNull()?.takeIf { it.size >= 4 } ?: return 0L to 0L
        val delta = (stats[3] - lastDown).coerceAtLeast(0) to (stats[1] - lastUp).coerceAtLeast(0)
        lastDown = stats[3]
        lastUp = stats[1]
        return delta
    }

    fun stop() {
        if (!running) return
        running = false

        val worker = Thread(
            { runCatching { TProxyService.TProxyStopService() }.onFailure { Log.e(TAG, "stop failed", it) } },
            "hev-stop",
        )
        stopping = worker
        worker.start()
        val onMain = android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
        worker.join(if (onMain) STOP_JOIN_MS else STOP_JOIN_WORKER_MS)
        if (worker.isAlive) Log.w(TAG, "hev still stopping after ${if (onMain) STOP_JOIN_MS else STOP_JOIN_WORKER_MS} ms")
    }

    internal fun buildYaml(
        socksPort: Int,
        mtu: Int,
        ipv4: String,
        ipv6: String?,
        preferIpv6: Boolean,
        udpOverTcp: Boolean,
        socksUser: String?,
        socksPass: String?,
        pipeline: Boolean,
        logLevel: String = DEFAULT_LOG_LEVEL,
        tcpTimeoutSeconds: Int = 300,
        udpTimeoutSeconds: Int = 60,
        mapDns: Boolean = false,
    ): String = buildString {
        appendLine("tunnel:")
        appendLine("  mtu: $mtu")
        appendLine("  ipv4: $ipv4")
        if (preferIpv6 && ipv6 != null) appendLine("  ipv6: '$ipv6'")
        appendLine("socks5:")
        appendLine("  port: $socksPort")
        appendLine("  address: 127.0.0.1")
        appendLine("  udp: '${if (udpOverTcp) "tcp" else "udp"}'")
        if (!socksUser.isNullOrEmpty()) {
            appendLine("  username: '$socksUser'")
            appendLine("  password: '${socksPass.orEmpty()}'")
        }
        if (pipeline) appendLine("  pipeline: true")
        if (mapDns) {
            // Queries to MAP_DNS_ADDRESS get an address from MAP_DNS_NETWORK; connections to it go to
            // the SOCKS server by name. For a SOCKS server that carries TCP CONNECT only (Mozilla).
            appendLine("mapdns:")
            appendLine("  address: $MAP_DNS_ADDRESS")
            appendLine("  port: 53")
            appendLine("  network: $MAP_DNS_NETWORK")
            appendLine("  netmask: $MAP_DNS_NETMASK")
            appendLine("  cache-size: 10000")
        }
        appendLine("misc:")
        appendLine("  tcp-buffer-size: 131072")
        appendLine("  udp-recv-buffer-size: 262144")
        appendLine("  tcp-read-write-timeout: ${tcpTimeoutSeconds * 1000}")
        appendLine("  udp-read-write-timeout: ${udpTimeoutSeconds * 1000}")
        appendLine("  log-level: ${logLevel.takeIf { it in LOG_LEVELS } ?: DEFAULT_LOG_LEVEL}")
    }

    const val DEFAULT_LOG_LEVEL = "warn"
    const val MAP_DNS_ADDRESS = "198.18.0.2"
    const val MAP_DNS_NETWORK = "198.19.0.0"
    const val MAP_DNS_NETMASK = "255.255.0.0"
    const val DEFAULT_RW_TIMEOUT = "2100,60"

    private val LOG_LEVELS = setOf("debug", "info", "warn", "error")

    internal fun parseRwTimeout(value: String): Pair<Int, Int> {
        val parts = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val tcp = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 1..86_400 } ?: 2100
        val udp = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..86_400 } ?: 60
        return tcp to udp
    }
}
