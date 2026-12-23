package com.carbonvpn.app.core

import android.content.Context
import com.carbonvpn.app.R
import com.carbonvpn.app.CarbonApp
import com.carbonvpn.app.data.assets.GeoAssetsRepository
import com.carbonvpn.app.data.assets.GeoCodeReader
import com.carbonvpn.app.domain.config.Ikev2Profile
import com.carbonvpn.app.domain.config.LocalPorts
import com.carbonvpn.app.domain.config.LocalProxy
import com.carbonvpn.app.domain.config.ProfileSource
import com.carbonvpn.app.domain.config.RoutingMigration
import com.carbonvpn.app.domain.config.ServerConfig
import com.carbonvpn.app.domain.config.UnsupportedTransportException
import com.carbonvpn.app.domain.config.VpnProfile
import com.carbonvpn.app.domain.config.XrayJsonBuilder
import com.carbonvpn.app.domain.config.autoSelectTuning
import com.carbonvpn.app.domain.config.effectiveLocalProxyPort
import com.carbonvpn.app.domain.config.engineRemoteDns
import com.carbonvpn.app.domain.config.lanShare
import com.carbonvpn.app.domain.config.singBoxDeviceOptions
import com.carbonvpn.app.domain.config.toBuildOptions
import com.carbonvpn.app.domain.model.AppSettings
import com.carbonvpn.app.domain.model.OutboundDomainResolve
import com.carbonvpn.app.domain.model.RunMode
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class StartPlanner(context: Context) {
    private val appContext = context.applicationContext
    private val container get() = (appContext as CarbonApp).container
    private val configRepository get() = container.configRepository
    private val settingsRepository get() = container.settingsRepository

    sealed interface Plan {
        data class Start(
            val configJson: String,
            val remark: String,
            val kind: String,
            val socksPort: Int,
            val proxyOnly: Boolean,
            val engine: String,
        ) : Plan

        data class Ikev2(val remark: String, val profile: Ikev2Profile) : Plan

        data class Failure(val message: String) : Plan
    }

    fun planActive(allowProxyOnly: Boolean): Plan = plan(configRepository.activeProfile(), allowProxyOnly)

    fun plan(chosen: VpnProfile?, allowProxyOnly: Boolean = true): Plan {
        AutoSelect.clearPrepared()
        if (chosen == null) return Plan.Failure(appContext.getString(R.string.select_config_first))
        val profile = chosen.unsealed()
        profile.ikev2Settings()?.let { return Plan.Ikev2(profile.name, it) }
        val kind = engineKindOf(profile)
        val configJson = try {
            if (kind == VpnManager.KIND_CROSS_CHAIN) buildCrossChainWrapper(profile)
            else engineConfigOf(profile, resolveServers = kind == VpnManager.KIND_XRAY)
        } catch (e: Exception) {
            return Plan.Failure(messageFor(e))
        }
        com.carbonvpn.app.domain.config.ImportedListeners.report(profile)
        val settings = settingsRepository.settings.value

        val proxyOnly = allowProxyOnly && settings.runMode == RunMode.ProxyOnly &&
            (kind == VpnManager.KIND_XRAY || kind in PROXY_ENGINES)
        return Plan.Start(
            configJson = configJson,
            remark = if (profile.isAutoSelect) autoSelectRemark(profile) else profile.name,
            kind = kind,
            socksPort = settings.effectiveLocalProxyPort,
            proxyOnly = proxyOnly,
            engine = profile.engineLabel,
        )
    }

    private fun autoSelectRemark(profile: VpnProfile): String {
        val group = when (profile.autoSelectSettings()?.subscriptionId) {
            null -> appContext.getString(R.string.auto_group_all_short)
            "" -> appContext.getString(R.string.auto_group_manual_short)
            else -> profile.name
        }
        return appContext.getString(R.string.auto_notif_remark, group)
    }

    private fun messageFor(e: Exception): String = when (e) {
        is UnsupportedTransportException -> appContext.getString(R.string.transport_unsupported, e.transport)

        is com.carbonvpn.app.crypto.ZsxLegacyException -> appContext.getString(R.string.zsx_legacy)
        is com.carbonvpn.app.crypto.ZsxExpiredException -> appContext.getString(R.string.zsx_expired)

        is com.carbonvpn.app.data.config.ProxyChainMemberMissingException ->
            appContext.getString(R.string.chain_member_missing, e.missing.joinToString(", "))

        is com.carbonvpn.app.data.config.CrossChainUnsupportedException ->
            if (e.reason == com.carbonvpn.app.data.config.CrossChainUnsupportedException.CARRIER) {
                appContext.getString(R.string.crosschain_bad_carrier, e.engine)
            } else {
                appContext.getString(R.string.crosschain_bad_dialer, e.engine)
            }

        is com.carbonvpn.app.data.config.CrossChainUdpUnsupportedException ->
            appContext.getString(R.string.crosschain_udp_unsupported, e.protocol, e.carrier)
        is com.carbonvpn.app.domain.config.UdpHopUnsupportedException ->
            appContext.getString(R.string.chain_udp_hop_unsupported, e.member, e.previous)
        is com.carbonvpn.app.domain.config.ServerlessHopException -> appContext.getString(
            when (e.reason) {
                com.carbonvpn.app.domain.config.ServerlessHopException.Reason.NotFirst -> R.string.chain_serverless_not_first
                com.carbonvpn.app.domain.config.ServerlessHopException.Reason.NoServer -> R.string.chain_serverless_no_server
                com.carbonvpn.app.domain.config.ServerlessHopException.Reason.NoDirectOutbound -> R.string.chain_serverless_no_direct
            },
        )
        is com.carbonvpn.app.domain.config.AutoSelectNoMembersException ->
            appContext.getString(if (e.excluded > 0) R.string.auto_all_excluded else R.string.auto_no_members)
        else -> appContext.getString(R.string.config_invalid)
    }

    fun engineKindOf(profile: VpnProfile): String = when {
        profile.needsDialCore -> VpnManager.KIND_CARBON
        profile.isCrossChain -> VpnManager.KIND_CROSS_CHAIN
        profile.carbonSettings() != null -> VpnManager.KIND_CARBON
        profile.psiphonSettings() != null -> VpnManager.KIND_PSIPHON
        profile.dnsTunnelSettings() != null -> VpnManager.KIND_DNS_TUNNEL
        profile.masterDnsSettings() != null -> VpnManager.KIND_MASTERDNS
        profile.openConnectSettings() != null -> VpnManager.KIND_OPENCONNECT
        profile.ikev2Settings() != null -> VpnManager.KIND_IKEV2
        profile.isTor -> VpnManager.KIND_TOR
        profile.sshSettings() != null -> VpnManager.KIND_SSH
        profile.sniSpoofSettings() != null -> VpnManager.KIND_SNISPOOF
        profile.isSingBoxConfig -> VpnManager.KIND_SINGBOX
        else -> VpnManager.KIND_XRAY
    }

    /**
     * A server dialled by patterniha's Xray, behind a plain loopback SOCKS inbound the engine
     * bridge carries. A link with a dial mode of its own keeps it. One the user sent through
     * Cloudflare gets the way that suits the network (patterniha, 2026-12): with IPv6 the filter
     * needs no decoy, only an out-of-band byte; without it, 188.114.99.0 and the Decoy222 decoy.
     */
    fun dialCoreConfig(profile: VpnProfile, port: Int = freePort(CARBON_SOCKS)): String {
        val own = profile.linkServer?.transport?.dialMode?.takeUnless { profile.cdnDecoy }
        val v6 = own == null && UnderlyingNetwork.hasIpv6(appContext)
        val dialMode = own ?: if (v6) CDN_V6_DIAL else CDN_DECOY_DIAL
        val address = if (own != null) null else if (v6) CDN_V6_ADDRESS else CDN_DECOY_ADDRESS
        // The decoy is a kernel feature; older phones fail without a word about why.
        if (dialMode.startsWith("Decoy", ignoreCase = true) && !kernelAtLeast(4, 19)) {
            error("the SNI decoy needs Linux 4.19 or newer; this phone has ${System.getProperty("os.version")}")
        }
        val full = org.json.JSONObject(profile.toXrayConfigJson(settingsRepository.settings.value.buildOptions(false)))
        val outs = full.getJSONArray("outbounds")
        val proxy = (0 until outs.length()).map { outs.getJSONObject(it) }.firstOrNull { o ->
            o.optString("protocol") in setOf("vless", "vmess", "trojan", "shadowsocks")
        } ?: error("no proxy outbound to dial")
        proxy.put("tag", "proxy")
        flatten(proxy)
        val stream = proxy.optJSONObject("streamSettings") ?: org.json.JSONObject().also { proxy.put("streamSettings", it) }
        if (address != null) {
            proxy.getJSONObject("settings").put("address", address)
            // Both ways need the hello whole and unencrypted by anything else.
            stream.remove("finalmask")
            stream.optJSONObject("tlsSettings")?.apply { remove("echConfigList"); remove("echForceQuery") }
        }
        val sockopt = stream.optJSONObject("sockopt") ?: org.json.JSONObject().also { stream.put("sockopt", it) }
        sockopt.put("dialMode", dialMode)
        val config = org.json.JSONObject().apply {
            put("log", org.json.JSONObject().put("loglevel", "warning"))
            put("inbounds", org.json.JSONArray().put(org.json.JSONObject().apply {
                put("listen", "127.0.0.1"); put("port", port); put("protocol", "socks")
                put("settings", org.json.JSONObject().put("udp", true))
            }))
            put("outbounds", org.json.JSONArray().put(proxy).put(org.json.JSONObject().put("protocol", "freedom").put("tag", "direct")))
        }
        com.carbonvpn.app.core.LogBus.append("I/carbon ${profile.name}: ${address?.let { "through Cloudflare $it, " }.orEmpty()}$dialMode")
        return org.json.JSONObject().put("protocol", "xray-config").put("localSocksPort", port)
            .put("config", config.toString()).toString()
    }

    /** patterniha's Xray (26.12) takes one server straight in "settings"; "vnext" and "servers" are gone. */
    private fun flatten(outbound: org.json.JSONObject) {
        outbound.remove("mux")
        val settings = outbound.optJSONObject("settings") ?: return
        val server = (settings.optJSONArray("vnext") ?: settings.optJSONArray("servers"))?.optJSONObject(0) ?: return
        val flat = org.json.JSONObject()
        fun take(from: org.json.JSONObject) = from.keys().forEach { k -> if (k != "users" && k != "alterId") flat.put(k, from.get(k)) }
        server.optJSONArray("users")?.optJSONObject(0)?.let(::take)
        take(server)
        outbound.put("settings", flat)
    }

    /** The engine config of a Carbon server, for Automatic once it has picked one. */
    fun carbonConfigFor(profile: VpnProfile): String = engineConfigOf(profile)

    private fun engineConfigOf(
        profile: VpnProfile,
        carrier: Boolean = false,
        resolveServers: Boolean = false,
    ): String {
        profile.sniSpoofSettings()?.let { sniSpoof ->
            val geoReady = GeoAssetsRepository(appContext).allPresent()
            val xray = profile.toXrayConfigJson(
                settingsRepository.settings.value.buildOptions(geoReady, carrier),
            )
            return org.json.JSONObject().apply {
                put("xray", org.json.JSONObject(xray))
                put("sni", org.json.JSONObject().apply {
                    put("fakeSni", sniSpoof.fakeSni)
                    put("cleanIp", sniSpoof.cleanIp)
                })
            }.toString()
        }
        if (profile.isTor) return "tor"
        if (profile.needsDialCore) {
            return dialCoreConfig(profile)
        }
        // Automatic: the service runs a quick ping round when it starts and then asks for the
        // winner's config through carbonConfigFor.
        if (com.carbonvpn.app.domain.config.CarbonBuiltIns.isAuto(profile)) {
            return org.json.JSONObject().put("protocol", com.carbonvpn.app.domain.config.CarbonBuiltIns.AUTO).toString()
        }
        profile.carbonSettings()?.let { carbon ->
            return org.json.JSONObject().apply {
                put("protocol", carbon.protocol)
                put("localSocksPort", freePort(CARBON_SOCKS))
                if (carbon.peer.isNotBlank()) put("peer", carbon.peer)
                if (carbon.secondaryDns.isNotBlank()) put("secondary_dns", carbon.secondaryDns)
            }.toString()
        }
        (profile.source as? com.carbonvpn.app.domain.config.ProfileSource.SingBoxConfig)?.let { src ->

            val s = settingsRepository.settings.value
            return com.carbonvpn.app.domain.config.SingBoxConfigs.prepareForDevice(
                src.json,
                ipv6 = s.enableIpv6,
                device = s.singBoxDeviceOptions(),
                lan = s.lanShare(),
            ).json
        }
        profile.sshSettings()?.let {
            return kotlinx.serialization.json.Json.encodeToString(
                com.carbonvpn.app.domain.config.SshProfile.serializer(), it,
            )
        }
        profile.psiphonSettings()?.let { psiphon ->
            val dataDir = java.io.File(appContext.filesDir, "psiphon").apply { mkdirs() }
            return com.carbonvpn.app.domain.config.PsiphonConfigBuilder.build(
                profile = psiphon,
                dataDirPath = dataDir.absolutePath,
                socksPort = freePort(LocalPorts.PSIPHON_SOCKS),
                httpPort = freePort(LocalPorts.PSIPHON_HTTP),
            )
        }
        profile.masterDnsSettings()?.let {
            return kotlinx.serialization.json.Json.encodeToString(
                com.carbonvpn.app.domain.config.MasterDnsProfile.serializer(), it,
            )
        }
        profile.openConnectSettings()?.let {
            return kotlinx.serialization.json.Json.encodeToString(
                com.carbonvpn.app.domain.config.OpenConnectProfile.serializer(), it,
            )
        }
        profile.ikev2Settings()?.let {
            return kotlinx.serialization.json.Json.encodeToString(
                com.carbonvpn.app.domain.config.Ikev2Profile.serializer(), it,
            )
        }
        profile.dnsTunnelSettings()?.let { dnsTunnel ->
            val s = settingsRepository.settings.value
            var effective = dnsTunnel

            if (s.dnsGlobalResolverEnabled && s.dnsGlobalResolvers.isNotBlank()) {
                effective = effective.copy(resolvers = s.dnsGlobalResolvers)
            }

            val workers = when (s.dnsWorkerMode) {
                "two" -> 2; "three" -> 3; "five" -> 5; else -> 0
            }
            if (workers > 0) {
                effective = effective.copy(
                    resolverMode = com.carbonvpn.app.domain.config.DnsTunnelProfile.MODE_ROUND_ROBIN,
                    rrSpreadCount = workers,
                )
            }
            return kotlinx.serialization.json.Json.encodeToString(
                com.carbonvpn.app.domain.config.DnsTunnelProfile.serializer(), effective,
            )
        }
        val geoReady = GeoAssetsRepository(appContext).allPresent()
        val settings = settingsRepository.settings.value
        if (profile.isAutoSelect) {
            val build = configRepository.buildAutoSelectConfig(
                profile,
                settings.buildOptions(geoReady, carrier),
                settings.autoSelectTuning(),
            )
            AutoSelect.prepare(profile.id, build.memberProfiles)
            return build.json
        }
        val options = settings.buildOptions(geoReady, carrier, if (resolveServers) profile else null)

        return if (profile.proxyChainSettings() != null) {
            configRepository.buildChainConfig(profile, options)
        } else {
            profile.toXrayConfigJson(options)
        }
    }

    private val reserved = mutableSetOf<Int>()

    private fun freePort(preferred: Int): Int = LocalPortPicker.pick(preferred, reserved).also { reserved += it }

    private fun buildCrossChainWrapper(profile: VpnProfile): String {
        val (inner, outer) = configRepository.crossChainMembers(profile)

        if (inner.isTor &&
            !com.carbonvpn.app.core.tor.TorConfigBuilder.supportsUpstreamProxy(
                settingsRepository.settings.value,
            )
        ) {
            throw com.carbonvpn.app.data.config.CrossChainUnsupportedException(
                com.carbonvpn.app.data.config.CrossChainUnsupportedException.DIALER, inner.name,
            )
        }
        return org.json.JSONObject().apply {
            put("innerKind", engineKindOf(inner))
            put("inner", engineConfigOf(inner))
            put("outerKind", engineKindOf(outer))

            put("outer", engineConfigOf(outer, carrier = true))
        }.toString()
    }

    fun engineFront(
        enginePort: Int,
        onion: Boolean = false,
        remoteDns: String? = null,
        udpPorts: String = "",
    ): String {
        val settings = settingsRepository.settings.value
        return XrayJsonBuilder.buildEngineFront(
            XrayJsonBuilder.EngineFront(enginePort, onion, udpPorts),
            LocalProxy.SOCKS_PORT,
            settings.buildOptions(GeoAssetsRepository(appContext).allPresent()),
            remoteDns ?: settings.engineRemoteDns(),
        )
    }

    private fun AppSettings.buildOptions(
        geoReady: Boolean,
        carrier: Boolean = false,
        resolveFor: VpnProfile? = null,
    ): XrayJsonBuilder.BuildOptions {
        val rulesets = RoutingMigration.effectiveRulesets(this)
        val ruleOutbounds = configRepository.resolveRuleOutbounds(rulesets)
        val ruleGroups = if (carrier) emptyMap() else configRepository.resolveRuleGroups(rulesets, autoSelectExcludedCountries.toSet())
        val hosts = if (resolveFor != null && outboundDomainResolve != OutboundDomainResolve.DoNotResolve) {
            resolveServerHosts(physicalServersOf(resolveFor) + ruleOutbounds.values, preferIpv6)
        } else emptyMap()
        return toBuildOptions(
            geoAssetsAvailable = geoReady,
            geoCodes = if (geoReady) GeoCodeReader.readFor(GeoAssetsRepository(appContext).assetDir, rulesets) else null,
            carrier = carrier,
            ruleOutbounds = ruleOutbounds,
            ruleGroups = ruleGroups,
            resolvedServerHosts = hosts,
            networkType = NetworkKind.current(appContext),
        ).let { if (carrier) it.copy(lan = null, appendHttpProxy = false) else it }
    }

    private fun physicalServersOf(profile: VpnProfile): List<ServerConfig> {
        val server = when (profile.source) {
            is ProfileSource.ProxyChain -> profile.proxyChainSettings()?.firstOrNull()
                ?.let { configRepository.profile(it) }
                ?.linkServer
            else -> profile.linkServer
        }
        return listOfNotNull(server)
    }

    private fun resolveServerHosts(servers: Collection<ServerConfig>, preferIpv6: Boolean): Map<String, List<String>> {
        val hosts = servers.map { it.address.trim() }
            .filter { it.isNotEmpty() && !XrayJsonBuilder.isIpLiteral(it) }
            .distinct()
        if (hosts.isEmpty()) return emptyMap()
        val pool = Executors.newFixedThreadPool(hosts.size.coerceAtMost(4))
        return try {
            val pending = hosts.associateWith { host ->
                pool.submit(Callable { guardedLookup(host) })
            }
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(RESOLVE_BUDGET_MS)
            pending.mapNotNull { (host, future) ->
                val left = (deadline - System.nanoTime()).coerceAtLeast(0)
                val addresses = runCatching { future.get(left, TimeUnit.NANOSECONDS) }.getOrNull()
                    ?: return@mapNotNull null
                orderAddresses(addresses, preferIpv6).takeIf { it.isNotEmpty() }?.let { host to it }
            }.toMap()
        } finally {
            pool.shutdownNow()
        }
    }

    private fun guardedLookup(host: String): List<InetAddress> {
        val found = InetAddress.getAllByName(host).toList()
        val clean = found.filterNot { com.carbonvpn.app.domain.config.DnsGuard.isPoisoned(it.hostAddress.orEmpty()) }
        if (clean.isNotEmpty() || found.isEmpty()) return clean
        com.carbonvpn.app.core.LogBus.append(
            "W/DNS: $host resolved to ${found.joinToString { it.hostAddress.orEmpty() }}, a filtering block page; asking DNS over HTTPS instead",
        )
        val real = kotlinx.coroutines.runBlocking { com.carbonvpn.app.domain.config.DnsGuard.lookup(host) }
        if (real == null) {
            com.carbonvpn.app.core.LogBus.append("W/DNS: no clean address for $host; the core resolves it on its own")
            return emptyList()
        }
        com.carbonvpn.app.core.LogBus.append("I/DNS: $host is $real by DNS over HTTPS")
        return listOf(InetAddress.getByName(real))
    }

    private fun orderAddresses(addresses: List<InetAddress>, preferIpv6: Boolean): List<String> {
        val v4 = addresses.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }
        if (!preferIpv6) return v4.distinct()
        val v6 = addresses.filterIsInstance<Inet6Address>().mapNotNull { it.hostAddress?.substringBefore('%') }
        return (v6 + v4).distinct()
    }

    companion object {
        private const val RESOLVE_BUDGET_MS = 2_500L

        /** Cloudflare's address and the decoy dial mode for CDN-hosted servers (patterniha). */
        const val CDN_DECOY_ADDRESS = "188.114.99.0"
        const val CDN_DECOY_DIAL = "Decoy222.auto.chatgpt.com"
        const val CDN_V6_ADDRESS = "2606:4700:4408::ac40:9bd1"
        const val CDN_V6_DIAL = "oob.0,0"

        private fun kernelAtLeast(major: Int, minor: Int): Boolean {
            val v = System.getProperty("os.version").orEmpty().split('.', '-').mapNotNull { it.toIntOrNull() }
            val a = v.getOrNull(0) ?: return true
            return a > major || (a == major && (v.getOrNull(1) ?: 0) >= minor)
        }

        /** Preferred loopback port of a Carbon engine; another free one is taken if it is busy. */
        const val CARBON_SOCKS = 10850

        val PROXY_ENGINES = setOf(
            VpnManager.KIND_PSIPHON,
            VpnManager.KIND_DNS_TUNNEL,
            VpnManager.KIND_MASTERDNS,
            VpnManager.KIND_TOR,
            VpnManager.KIND_SSH,
        )
    }
}
