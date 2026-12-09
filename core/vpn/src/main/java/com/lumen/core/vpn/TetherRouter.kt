package com.lumen.core.vpn

import java.util.concurrent.TimeUnit

/**
 * Routes tethered devices (Wi-Fi hotspot, USB, Bluetooth) through the VPN interface, so they use
 * the tunnel exactly like the phone does, with no proxy setting on the device.
 *
 * Android forwards tethered traffic in the kernel straight to the mobile or Wi-Fi upstream and
 * never through a VpnService, so this needs root. Each tethered interface gets a policy rule into
 * the VPN's routing table, forwarded traffic is masqueraded behind the VPN address, DNS asked of
 * the phone is sent into the tunnel, and anything that would leave another way (including IPv6) is
 * dropped while sharing is on. Everything lives in carbon_* chains and two rule priorities, so
 * [clear] removes exactly what [apply] added.
 */
object TetherRouter {
    private const val RULE_LOCAL_PRIORITY = 11_498
    private const val RULE_VPN_PRIORITY = 11_499
    private const val SU_TIMEOUT_S = 8L

    @Volatile private var rootChecked = false
    @Volatile private var rootAvailable = false
    @Volatile private var applied: String? = null

    /** True when `su` grants this app uid 0. Asked once per process; a denial is not retried. */
    fun hasRoot(): Boolean {
        if (rootChecked) return rootAvailable
        synchronized(this) {
            if (!rootChecked) {
                rootAvailable = runSu("id").second.contains("uid=0")
                rootChecked = true
            }
        }
        return rootAvailable
    }

    /** Lets a later attempt ask for root again (after the user grants it in their root manager). */
    fun forgetRootCheck() {
        rootChecked = false
    }

    /**
     * Sends every interface in [downstreams] through the VPN interface that owns [vpnAddress].
     * [dnsServer] is where DNS asked of the phone goes instead. Returns an error, or null on success.
     */
    @Synchronized
    fun apply(downstreams: Set<String>, vpnAddress: String, dnsServer: String): String? {
        val safe = downstreams.filter { NAME.matches(it) }.sorted()
        if (safe.isEmpty()) {
            clear()
            return null
        }
        if (!hasRoot()) return "no root"
        val key = "${safe.joinToString(",")}|$vpnAddress|$dnsServer"
        if (applied == key) return null
        val script = buildString {
            appendLine(CLEAR_SCRIPT)
            appendLine("T=\$(ip -o -4 addr show | grep ' $vpnAddress/' | awk '{print \$2}' | head -n1)")
            appendLine("[ -z \"\$T\" ] && { echo 'no vpn interface'; exit 3; }")
            appendLine("echo 1 > /proc/sys/net/ipv4/ip_forward")
            appendLine("iptables -w -N carbon_fwd; iptables -w -I FORWARD 1 -j carbon_fwd")
            appendLine("iptables -w -t nat -N carbon_pre; iptables -w -t nat -I PREROUTING 1 -j carbon_pre")
            appendLine("iptables -w -t nat -N carbon_post; iptables -w -t nat -I POSTROUTING 1 -j carbon_post")
            appendLine("iptables -w -t mangle -N carbon_mss; iptables -w -t mangle -I FORWARD 1 -j carbon_mss")
            appendLine("ip6tables -w -N carbon_fwd6; ip6tables -w -I FORWARD 1 -j carbon_fwd6")
            appendLine("iptables -w -t nat -A carbon_post -o \$T ! -s $vpnAddress -j MASQUERADE")
            appendLine("iptables -w -t mangle -A carbon_mss -o \$T -p tcp --tcp-flags SYN,RST SYN -j TCPMSS --clamp-mss-to-pmtu")
            for (d in safe) {
                appendLine("ip rule add iif $d lookup local_network priority $RULE_LOCAL_PRIORITY")
                appendLine("ip rule add iif $d lookup \$T priority $RULE_VPN_PRIORITY")
                appendLine("iptables -w -A carbon_fwd -i $d -o \$T -j ACCEPT")
                appendLine("iptables -w -A carbon_fwd -i \$T -o $d -m conntrack --ctstate RELATED,ESTABLISHED -j ACCEPT")
                appendLine("iptables -w -A carbon_fwd -i $d -j DROP")
                appendLine("ip6tables -w -A carbon_fwd6 -i $d -j DROP")
                appendLine("iptables -w -t nat -A carbon_pre -i $d -p udp --dport 53 -j DNAT --to-destination $dnsServer:53")
                appendLine("iptables -w -t nat -A carbon_pre -i $d -p tcp --dport 53 -j DNAT --to-destination $dnsServer:53")
            }
            appendLine("ip route flush cache 2>/dev/null")
            appendLine("echo carbon-ok \$T")
        }
        val (code, out) = runSu(script)
        return if (code == 0 && out.contains("carbon-ok")) {
            applied = key
            VpnLogBus.info("HOTSPOT", "Tethered ${safe.joinToString()} now go through ${out.substringAfter("carbon-ok").trim()}")
            null
        } else {
            runSu(CLEAR_SCRIPT)
            applied = null
            out.lineSequence().lastOrNull { it.isNotBlank() }?.trim() ?: "exit $code"
        }
    }

    /** Removes rules a previous process left behind (it was killed while sharing). */
    @Synchronized
    fun clearLeftovers() {
        runSu(CLEAR_SCRIPT)
        applied = null
    }

    /** Removes every rule and chain [apply] added. Cheap no-op when nothing was applied. */
    @Synchronized
    fun clear() {
        if (applied == null) return
        runSu(CLEAR_SCRIPT)
        applied = null
        VpnLogBus.info("HOTSPOT", "Tethered devices use the normal connection again")
    }

    private fun runSu(script: String): Pair<Int, String> = runCatching {
        val proc = ProcessBuilder("su").redirectErrorStream(true).start()
        proc.outputStream.bufferedWriter().use { it.write(script); it.write("\nexit\n") }
        val output = StringBuilder()
        val reader = Thread({
            runCatching { proc.inputStream.bufferedReader().forEachLine { output.appendLine(it) } }
        }, "carbon-su").apply { isDaemon = true; start() }
        if (!proc.waitFor(SU_TIMEOUT_S, TimeUnit.SECONDS)) {
            proc.destroyForcibly()
            return@runCatching -1 to "su timed out"
        }
        reader.join(1_000)
        proc.exitValue() to output.toString()
    }.getOrElse { -1 to (it.message ?: "su failed") }

    private val NAME = Regex("^[A-Za-z0-9_.-]{1,15}$")

    private val CLEAR_SCRIPT = """
        while ip rule del priority $RULE_LOCAL_PRIORITY 2>/dev/null; do :; done
        while ip rule del priority $RULE_VPN_PRIORITY 2>/dev/null; do :; done
        while iptables -w -D FORWARD -j carbon_fwd 2>/dev/null; do :; done
        iptables -w -F carbon_fwd 2>/dev/null; iptables -w -X carbon_fwd 2>/dev/null
        while iptables -w -t nat -D PREROUTING -j carbon_pre 2>/dev/null; do :; done
        iptables -w -t nat -F carbon_pre 2>/dev/null; iptables -w -t nat -X carbon_pre 2>/dev/null
        while iptables -w -t nat -D POSTROUTING -j carbon_post 2>/dev/null; do :; done
        iptables -w -t nat -F carbon_post 2>/dev/null; iptables -w -t nat -X carbon_post 2>/dev/null
        while iptables -w -t mangle -D FORWARD -j carbon_mss 2>/dev/null; do :; done
        iptables -w -t mangle -F carbon_mss 2>/dev/null; iptables -w -t mangle -X carbon_mss 2>/dev/null
        while ip6tables -w -D FORWARD -j carbon_fwd6 2>/dev/null; do :; done
        ip6tables -w -F carbon_fwd6 2>/dev/null; ip6tables -w -X carbon_fwd6 2>/dev/null
        true
    """.trimIndent()
}
