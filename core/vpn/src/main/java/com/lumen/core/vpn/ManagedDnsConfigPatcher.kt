package com.lumen.core.vpn

import org.json.JSONObject

/**
 * Refreshes only Lumen's generated physical-network resolver. The persisted
 * config remains untouched, so another reconnect can patch it for the next
 * Wi-Fi/mobile network without accumulating mutations.
 */
internal object ManagedDnsConfigPatcher {
    data class Result(val json: String, val changed: Boolean)

    fun refreshSystemDns(configJson: String, dnsServers: List<String>): Result {
        val replacement = dnsServers.map(String::trim).firstOrNull(::isBootstrapCapableAddress)
            ?: return Result(configJson, false)
        return runCatching {
            val root = JSONObject(configJson)
            val servers = root.optJSONObject("dns")?.optJSONArray("servers")
                ?: return Result(configJson, false)
            var changed = false
            for (index in 0 until servers.length()) {
                val server = servers.optJSONObject(index) ?: continue
                if (server.optString("tag") != SYSTEM_DNS_TAG || !server.has("server")) continue
                if (server.optString("server") != replacement) {
                    server.put("server", replacement)
                    changed = true
                }
            }
            Result(if (changed) root.toString() else configJson, changed)
        }.getOrElse { Result(configJson, false) }
    }

    private const val SYSTEM_DNS_TAG = "dns-system"

    private fun isBootstrapCapableAddress(value: String): Boolean {
        val host = value.trim().removePrefix("[").removeSuffix("]")
        if (host.isEmpty() || host.contains('/')) return false
        val ipv4 = host.split('.').mapNotNull(String::toIntOrNull)
        if (ipv4.size == 4 && ipv4.all { it in 0..255 }) {
            return ipv4[0] != 0 && ipv4[0] != 127 && !(ipv4[0] == 169 && ipv4[1] == 254)
        }
        if (!host.contains(':') || host.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' && it != ':' }) {
            return false
        }
        val lower = host.lowercase()
        return lower != "::" && lower != "::1" &&
            !lower.startsWith("fe8") && !lower.startsWith("fe9") &&
            !lower.startsWith("fea") && !lower.startsWith("feb")
    }
}
