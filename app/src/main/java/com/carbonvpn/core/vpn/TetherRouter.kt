package com.carbonvpn.core.vpn

import com.carbonvpn.core.engine.kill
import com.carbonvpn.core.engine.waitAtMost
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

    /**
     * Tells Android to stop forwarding hotspots in the modem's hardware, and returns whether it was
     * doing so. That path picks up a connection's packets before the kernel does: IPv6 went around
     * the VPN and about a third of the IPv4 connections lost a packet to it (OnePlus, 2026-12-22).
     * A hotspot already running keeps it until it starts again. Null without root.
     */
    fun stopHardware(): Boolean? {
        if (!hasRoot()) return null
        return runSu("dumpsys tethering 2>/dev/null | grep -q 'Offload HALs started' && echo carbon-hardware\nsettings put global tether_offload_disabled 1")
            .second.contains("carbon-hardware")
    }

    const val NO_ROOT = "no root"

    /** Whether the phone has a `su` at all; without one nothing is asked and no root row shows. */
    fun present(): Boolean = rootAvailable || SU_PATHS.any { runCatching { java.io.File(it).exists() }.getOrDefault(false) }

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

    /** Runs [command] as root; [ShareHelper] then gives root up by itself. */
    fun launch(command: String) { if (hasRoot()) runSu(command) }

    /** Lets a later attempt ask for root again (after the user grants it in their root manager). */
    fun forgetRootCheck() {
        rootChecked = false
    }

    /**
     * Sends every interface in [downstreams] (name to kernel index) through the VPN interface that owns [vpnAddress].
     * [dnsServer] is where DNS asked of the phone goes instead. Returns an error, or null on success.
     */
    @Synchronized
    fun apply(downstreams: Map<String, Int>, vpnAddress: String, dnsServer: String): String? {
        val safe = downstreams.keys.filter { NAME.matches(it) }.sorted()
        if (safe.isEmpty()) {
            clear()
            return null
        }
        if (!hasRoot()) return NO_ROOT
        // A link that was off and on again has a new index, and Android's own filters back.
        val key = "${safe.joinToString(",") { "$it#${downstreams[it]}" }}|$vpnAddress|$dnsServer"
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
                // Refused rather than dropped, so apps fall back to IPv4 at once.
                appendLine("ip6tables -w -A carbon_fwd6 -i $d -p tcp -j REJECT --reject-with tcp-reset || true")
                appendLine("ip6tables -w -A carbon_fwd6 -i $d -j REJECT || true")
                appendLine("ip6tables -w -A carbon_fwd6 -i $d -j DROP")
                // Android 12+ forwards IPv6 in a kernel program of its own, before ip6tables sees it.
                // Without it the packets take the ordinary way, where they are refused.
                appendLine("tc filter del dev $d ingress prio $V6_PRIO protocol ipv6 2>/dev/null")
            }
            appendLine("ip route flush cache 2>/dev/null")
            appendLine("echo carbon-ok \$T")
        }
        val (code, out) = runSu(script)
        return if (code == 0 && out.contains("carbon-ok")) {
            applied = key
            VpnLogBus.info("SHARE", "Tethered ${safe.joinToString()} now go through the VPN")
            null
        } else {
            runSu(CLEAR_SCRIPT)
            applied = null
            out.lineSequence().lastOrNull { it.isNotBlank() }?.trim() ?: "exit $code"
        }
    }

    /** Gives the hotspot's hardware path back, once sharing is switched off. */
    fun restoreHardware() { if (hasRoot()) runSu("settings delete global tether_offload_disabled") }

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
        VpnLogBus.info("SHARE", "Tethered devices use the normal connection again")
    }

    private fun runSu(script: String): Pair<Int, String> = runCatching {
        val proc = ProcessBuilder("su").redirectErrorStream(true).start()
        proc.outputStream.bufferedWriter().use { it.write(script); it.write("\nexit\n") }
        val output = StringBuilder()
        val reader = Thread({
            runCatching { proc.inputStream.bufferedReader().forEachLine { output.appendLine(it) } }
        }, "carbon-su").apply { isDaemon = true; start() }
        if (!proc.waitAtMost(SU_TIMEOUT_S, TimeUnit.SECONDS)) {
            proc.kill()
            return@runCatching -1 to "su timed out"
        }
        reader.join(1_000)
        proc.exitValue() to output.toString()
    }.getOrElse { -1 to (it.message ?: "su failed") }

    /** Android's own IPv6 forwarding program: taken off a link while it is routed, then put back. */
    private const val V6_PRIO = 2
    private const val V6_PROGRAM = "/sys/fs/bpf/tethering/prog_offload_schedcls_tether_upstream6_ether"
    private val SU_PATHS = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/debug_ramdisk/su", "/data/adb/ksu", "/data/adb/magisk", "/data/adb/ap")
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
        for d in ${'$'}(ls /sys/class/net | grep -E '^(ap|swlan|softap|rndis|usb|ncm|bt-pan|wlan[1-9])'); do
          [ -e $V6_PROGRAM ] && tc qdisc show dev ${'$'}d | grep -q clsact && ! tc filter show dev ${'$'}d ingress | grep -q upstream6 && tc filter show dev ${'$'}d ingress | grep -q upstream4 &&
            tc filter add dev ${'$'}d ingress prio $V6_PRIO protocol ipv6 bpf object-pinned $V6_PROGRAM direct-action 2>/dev/null
        done
        ip6tables -w -F carbon_fwd6 2>/dev/null; ip6tables -w -X carbon_fwd6 2>/dev/null
        true
    """.trimIndent()
}
