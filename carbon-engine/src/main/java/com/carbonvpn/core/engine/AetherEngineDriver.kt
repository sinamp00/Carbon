package com.carbonvpn.core.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Driver for Carbon native secondary engines:
 * - libaether.so v2.5.0 (MASQUE HTTP/2 Fragment, MASQUE Python-TLS, MASQUE-in-MASQUE, Gool, MASQUE HTTP/3, WireGuard)
 * - liblantern.so Radiance v9.0.29 (Lantern Domain-Fronted VLESS Vision/Reality)
 * - libxray.so (Serverless TLS Fragmentation & DNS)
 */
class AetherEngineDriver(
    private val binary: File,
    private val workDir: File,
    private val onLog: (String) -> Unit = {},
    private val onUnexpectedExit: (Int) -> Unit = {},
    private val trackGlobalProcesses: Boolean = true
) : IEngineDriver {
    override val type: EngineType = EngineType.CUSTOM

    private val lifecycleMutex = Mutex()
    private val processLock = Any()

    @Volatile
    private var process: Process? = null

    @Volatile
    private var isIntentionalStop = false

    @Volatile
    private var fatalLine: String = ""
    private val recentLines = ArrayDeque<String>()

    override val isRunning: Boolean
        get() = process?.running == true

    override val lastFatalLine: String
        get() = fatalLine.ifEmpty { synchronized(recentLines) { recentLines.lastOrNull().orEmpty() } }

    override suspend fun start(configJson: String, tunFd: Int?): Unit = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            stopInternal()
            if (trackGlobalProcesses) reapLeftoverCores()
            isIntentionalStop = false
        fatalLine = ""
        synchronized(recentLines) { recentLines.clear() }

        workDir.mkdirs()

        // Clean up any corrupt/placeholder TOML files so libaether.so v2.5.0 can auto-enroll cleanly
        val aetherToml = File(workDir, "aether.toml")
        if (aetherToml.exists()) {
            val content = runCatching { aetherToml.readText() }.getOrDefault("")
            if (!content.contains("private_key")) {
                runCatching { aetherToml.delete() }
            }
        }
        val masqueToml = File(workDir, "aether-masque.toml")
        if (masqueToml.exists()) {
            val content = runCatching { masqueToml.readText() }.getOrDefault("")
            if (!content.contains("private_key")) {
                runCatching { masqueToml.delete() }
            }
        }

        val json = runCatching { JSONObject(configJson) }.getOrNull()
        val rawProtocol = json?.optString("protocol", "masque-h2")?.lowercase()?.trim() ?: "masque-h2"
        val localSocksPort = json?.optInt("localSocksPort", 10808)?.takeIf { it in 1024..65535 } ?: 10808
        val rawPeer = json?.optString("peer", "")?.trim().orEmpty()
        val secondaryDns = json?.optString("secondary_dns", "")?.trim().orEmpty()
        val forceCustomPeer = json?.optBoolean("force_custom_peer", false) == true
        // A line where only an out-of-band byte hides a site's name, and hellos cut up are dropped.
        val oobLine = json?.optBoolean("oob_line") == true
        val explicitPeer = if (forceCustomPeer && rawPeer.isNotEmpty() && rawPeer !in setOf("auto", "clean", "none")) {
            when {
                rawPeer.startsWith("[") -> if (rawPeer.contains("]:")) rawPeer else "$rawPeer:443"
                rawPeer.count { it == ':' } > 1 -> "[$rawPeer]:443"
                rawPeer.contains(":") -> rawPeer
                else -> "$rawPeer:443"
            }
        } else {
            ""
        }
        val customServerlessHost = rawPeer
            .takeIf { it.isNotEmpty() && it !in setOf("auto", "clean", "none") }
            ?.let { extractHost(it) }
            .orEmpty()

        val nativeLibDir = binary.parentFile ?: workDir
        val lanternBin = File(nativeLibDir, "liblantern.so")
        val xrayBin = File(nativeLibDir, "libxray.so")

        lanternCountryOf(rawProtocol)?.let { country ->
            if (lanternBin.isFile) {
                onLog("Carbon/Lantern: exit pinned to $country")
                // The country fetch blocks for up to 4 x 25 s inside this non-cancellable
                // IO block, and stop() waits on the same mutex, so a Disconnect tapped
                // meanwhile used to hang until every attempt ran out. Poll the job instead.
                val startJob = coroutineContext[kotlinx.coroutines.Job]
                startLanternEngine(lanternBin, localSocksPort, country) { startJob?.isActive == false }
                return@withContext
            }
            onLog("Carbon/Lantern: native core not bundled for this ABI; falling back to Aether core")
        }

        when (rawProtocol) {
            "lantern" -> {
                if (lanternBin.isFile) {
                    startLanternEngine(lanternBin, localSocksPort)
                    return@withContext
                }
                onLog("Carbon/Lantern: native core not bundled for this ABI; falling back to Aether core")
            }
            "serverless-lead" -> {
                if (xrayBin.isFile) {
                    val overrideHost = customServerlessHost.takeIf { forceCustomPeer || (it.isNotEmpty() && it != "8.8.8.8") }.orEmpty()
                    // fragA from patterniha's subscription, refreshed every 12 h, like fragB and oob.
                    if (overrideHost.isEmpty() && isPatternihaXray(xrayBin)) {
                        startServerlessVariant(xrayBin, localSocksPort, "fragA", oobLine)
                    } else {
                        startServerlessXrayEngine(xrayBin, localSocksPort, isSniSplit = false, customDnsHost = overrideHost)
                    }
                    return@withContext
                }
                onLog("Carbon/Serverless: libxray.so not bundled for this ABI; falling back to Aether core")
            }
            "serverless-fragb", "serverless-oob" -> {
                if (xrayBin.isFile) {
                    startServerlessVariant(xrayBin, localSocksPort, if (rawProtocol.endsWith("oob")) "oob" else "fragB", oobLine)
                    return@withContext
                }
                onLog("Carbon/Serverless: libxray.so not bundled for this ABI; falling back to Aether core")
            }
            "xray-config" -> {
                // A user's CDN-hosted server sent through Cloudflare with the Decoy222 dial mode.
                val config = json?.optString("config").orEmpty()
                if (xrayBin.isFile && config.isNotBlank()) {
                    val version = xrayVersionOf(xrayBin)
                    if (version == null || compareVersions(version, Triple(26, 12, 14)) < 0) {
                        throw IllegalStateException("The Cloudflare decoy needs patterniha's Xray 26.12.14 or newer")
                    }
                    val assetDir = prepareXrayGeoAssets(xrayBin.parentFile)
                    startXrayConfig(xrayBin, "carbon_cdn_decoy.json", config, "Carbon/CDN Decoy",
                        extraEnv = assetDir?.let { mapOf("XRAY_LOCATION_ASSET" to it.absolutePath) } ?: emptyMap())
                    return@withContext
                }
                throw MissingCoreBinaryException("Xray binary is missing for the Cloudflare decoy: ${xrayBin.absolutePath}")
            }
            "sni-decoy", "sni-decoy-google", "sni-decoy-speedtest", "sni-decoy-manual" -> {
                if (xrayBin.isFile) {
                    val sni = customServerlessHost.takeIf { it.isNotEmpty() && it.contains('.') } ?: DEFAULT_DECOY_SNI
                    startDecoyEngine(xrayBin, localSocksPort, sni, oobLine)
                    return@withContext
                }
                onLog("Carbon/SNI Decoy: libxray.so not bundled for this ABI; falling back to Aether core")
            }
            "serverless-split" -> {
                if (xrayBin.isFile) {
                    val overrideHost = customServerlessHost.takeIf { forceCustomPeer || (it.isNotEmpty() && it != "94.140.14.14") }.orEmpty()
                    startServerlessXrayEngine(xrayBin, localSocksPort, isSniSplit = true, customDnsHost = overrideHost)
                    return@withContext
                }
                onLog("Carbon/Serverless: libxray.so not bundled for this ABI; falling back to Aether core")
            }
            "dns" -> {
                if (xrayBin.isFile) {
                    startDnsTunnelXrayEngine(xrayBin, localSocksPort, primaryDns = rawPeer, secondaryDns = secondaryDns, oobLine = oobLine)
                    return@withContext
                }
                throw MissingCoreBinaryException("Xray binary is missing for DNS: ${xrayBin.absolutePath}")
            }
            "argo" -> {
                if (lanternBin.isFile) {
                    onLog("Carbon/Argo: engaging Lantern Radiance tunnel core...")
                    startLanternEngine(lanternBin, localSocksPort)
                    return@withContext
                }
                onLog("Carbon/Argo: native core not bundled for this ABI; falling back to Aether core")
            }
        }

        if (!binary.isFile) {
            onLog("Carbon/Aether: core binary not found at ${binary.absolutePath}; aborting")
            throw MissingCoreBinaryException("Aether core binary is missing: ${binary.absolutePath}")
        }

        val cmd = mutableListOf<String>()
        cmd.add(binary.absolutePath)

        val env = HashMap<String, String>()
        env["HOME"] = workDir.absolutePath
        env["TMPDIR"] = workDir.absolutePath
        env["AETHER_WG_STALE_SECS"] = "120"

        val handshakeVia = json?.optString("handshake_via").orEmpty()
        // Iran's mobile operators drop most of Cloudflare's IPv4 gateways, and a dual-stack scan of two
        // thousand of them ran out of time before it reached an IPv6 one. On a network with IPv6 the
        // controller asks for that alone first: "verified" is the short list known to answer.
        val preferV6 = json?.optBoolean("prefer_v6") == true
        // Home lines answer Cloudflare's gateway only when the hello names a site they let through,
        // and only when it comes whole. The name must also be in the first packet, which a new order of
        // the extensions on each handshake leaves to chance (patterniha, December 2026).
        val allowedName = json?.optBoolean("allowed_name") == true
        fun scan(mode: String, onV6: String = if (rawProtocol == "masque-h3") "turbo" else "verified") {
            if (allowedName) {
                cmd.remove("--fragment")
                cmd.addAll(listOf("-4", if (rawProtocol.startsWith("mim")) "--mim-outer" else "--peer", ALLOWED_NAME_PEER, "--masque-sni", ALLOWED_NAME, "--disable-extension-permutation"))
                return
            }
            cmd.add("--scan")
            cmd.add(if (preferV6) onV6 else mode)
            cmd.add(if (preferV6) "-6" else "--dual")
        }
        when (rawProtocol) {
            "masque-h2", "masque", "masque-tcp", "masque_tcp", "sina" -> {
                cmd.add("--masque")
                cmd.add("--h2")
                cmd.add("--fragment")
                scan("turbo")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--peer")
                    cmd.add(explicitPeer)
                }
            }
            "masque-py", "sni-spoof", "spoofing" -> {
                cmd.add("--masque")
                cmd.add("--h2")
                cmd.add("--fragment")
                scan("turbo")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--peer")
                    cmd.add(explicitPeer)
                }
                // TLS fingerprint shaping of the Python server
                env["AETHER_TLS_CIPHERS"] = "ECDHE-ECDSA-AES256-GCM-SHA384:ECDHE-RSA-AES256-GCM-SHA384:ECDHE-ECDSA-AES128-GCM-SHA256:ECDHE-RSA-AES128-GCM-SHA256:ECDHE-ECDSA-CHACHA20-POLY1305:ECDHE-RSA-CHACHA20-POLY1305"
                env["AETHER_TLS13_CIPHERS"] = "TLS_AES_256_GCM_SHA384:TLS_CHACHA20_POLY1305_SHA256:TLS_AES_128_GCM_SHA256"
                env["AETHER_TLS_GROUPS"] = "X25519:P-256:P-384"
                env["AETHER_TLS_SIGALGS"] = "ecdsa_secp256r1_sha256:rsa_pss_rsae_sha256:rsa_pkcs1_sha256:ecdsa_secp384r1_sha384:rsa_pss_rsae_sha384:rsa_pkcs1_sha384:rsa_pss_rsae_sha512:rsa_pkcs1_sha512"
                env["AETHER_DISABLE_GREASE"] = "1"
                env["AETHER_DISABLE_OCSP_STAPLING"] = "1"
                env["AETHER_DISABLE_SCT"] = "1"
                env["AETHER_DISABLE_EXTENSION_PERMUTATION"] = "1"
            }
            "mim-h2", "mim-h3", "mim", "shroudly" -> {
                cmd.add("--mim")
                cmd.add(if (rawProtocol == "mim-h3") "--h3" else "--h2")
                cmd.add("--fragment")
                scan("turbo")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--mim-outer")
                    cmd.add(explicitPeer)
                }
            }
            "gool-h2", "gool-h3", "gool" -> {
                cmd.add("--gool")
                cmd.add(if (rawProtocol == "gool-h3") "--h3" else "--h2")
                cmd.add("--gool-peer")
                cmd.add("162.159.192.1:2408")
                cmd.add("--fragment")
                scan("turbo")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--peer")
                    cmd.add(explicitPeer)
                }
            }
            "masque-h3" -> if (handshakeVia.isNotEmpty()) {
                // The handshake goes through a helper abroad and the connection then moves to this
                // line: Cloudflare keeps the exit where the helper is (directly it is Iran's), and
                // the traffic runs at the line's own speed. The helper, Mozilla, takes UDP 8443, and
                // unlike 443 it is a port some operators leave open.
                val v6 = json?.optBoolean("handshake_v6") == true
                cmd.addAll(listOf("--masque", "--h3", if (v6) "-6" else "-4", "--handshake-via", handshakeVia,
                    "--peer", (if (v6) HANDOFF_PEERS_V6 else HANDOFF_PEERS_V4)[(json?.optInt("handoff_attempt") ?: 0) % 2]))
            } else {
                cmd.add("--masque")
                cmd.add("--h3")
                cmd.add("--fragment")
                scan("turbo")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--peer")
                    cmd.add(explicitPeer)
                }
            }
            "masque-mozilla" -> {
                // Through Mozilla's connect-udp, which takes UDP 443 but none of the scan's other ports.
                val upstream = json?.optString("upstream").orEmpty()
                require(upstream.isNotEmpty()) { "Mozilla MASQUE needs the Mozilla relay's address" }
                cmd.addAll(listOf("--masque", "--h3", "-4", "--upstream", upstream, "--peer", MOZILLA_MASQUE_PEER))
            }
            "wireguard", "wg" -> {
                cmd.add("--wg")
                cmd.add("--fragment")
                cmd.add("--noize")
                cmd.add("gfw")
                scan("thorough", onV6 = "turbo")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--peer")
                    cmd.add(explicitPeer)
                }
            }
            else -> {
                cmd.add("--masque")
                cmd.add("--h2")
                cmd.add("--fragment")
                scan("turbo")
            }
        }

        cmd.add("--bind")
        cmd.add("127.0.0.1:$localSocksPort")
        cmd.add("--config")
        cmd.add(aetherToml.absolutePath)
        cmd.add("--masque-config")
        cmd.add(masqueToml.absolutePath)
        // The saved gateway belongs to direct starts.
        cmd.add(if (rawProtocol == "masque-mozilla" || handshakeVia.isNotEmpty() || allowedName) "--no-quick-reconnect" else "--quick-reconnect")

        spawnTrackedProcess(cmd, workDir, env, "Carbon/Aether")
        }
    }

    private fun startLanternEngine(
        lanternBin: File,
        localSocksPort: Int,
        country: String? = null,
        cancelled: () -> Boolean = { false }
    ) {
        if (!lanternBin.isFile) {
            throw MissingCoreBinaryException("Lantern binary is missing: ${lanternBin.absolutePath}")
        }
        val lists = LanternLists(lanternBin, File(lanternHome ?: workDir, "lantern-lists").apply { mkdirs() }, onLog)
        // A folder for each country: the engine keeps the servers it knows there.
        val lanternDir = File(workDir, if (country != null) "lantern-$country" else "lantern").apply { mkdirs() }
        val pinned = country != null && lists.prepare(country, lanternDir, cancelled)
        // Never spawn the real core for a start that was abandoned during the fetch.
        if (cancelled()) throw kotlinx.coroutines.CancellationException("Lantern start cancelled")
        if (country != null && !pinned) onLog("Carbon/Lantern: Lantern gives no $country server right now; using its own choice")

        val cmd = listOf(
            lanternBin.absolutePath,
            "--data", lanternDir.absolutePath,
            "--device-id", LanternLists.deviceId(lanternDir),
            "--locale", "fa-IR",
            "--timezone", "Asia/Tehran",
            "--log-level", "info",
            "--socks", "127.0.0.1:$localSocksPort", "--wait", "110s",
            // --fallback-auto keeps the connection up when no server there carries traffic here.
        ) + if (pinned) listOf("--country", country!!, "--fallback-auto") else emptyList()
        val env = mapOf("HOME" to lanternDir.absolutePath, "TMPDIR" to lanternDir.absolutePath)
        spawnTrackedProcess(cmd, lanternDir, env, "Carbon/Lantern") { line ->
            if (country != null && line.startsWith("@nd COUNTRY") && "failed=" in line) lists.forget(country)
        }
    }

    private fun startServerlessXrayEngine(
        xrayBin: File,
        localSocksPort: Int,
        isSniSplit: Boolean,
        customDnsHost: String = ""
    ) {
        val fileName = if (isSniSplit) "carbon_serverless_split.json" else "carbon_serverless_lead.json"
        // Serverless TLS follows patterniha's Serverless-for-Iran (v68) when the bundled core is
        // patterniha's Xray fork and its geo files are present; a custom DNS keeps Carbon's own.
        val assetDir = if (!isSniSplit && customDnsHost.isBlank() && isPatternihaXray(xrayBin)) {
            prepareXrayGeoAssets(xrayBin.parentFile)
        } else null
        if (assetDir != null) {
            onLog("Carbon/Serverless: using Serverless-for-Iran v68 profile")
            startXrayConfig(
                xrayBin, fileName, buildPatternihaServerlessConfig(localSocksPort), "Carbon/Serverless",
                extraEnv = mapOf("XRAY_LOCATION_ASSET" to assetDir.absolutePath)
            )
            return
        }
        val xrayJson = buildServerlessXrayConfig(localSocksPort, isSniSplit, customDnsHost)
        startXrayConfig(xrayBin, fileName, xrayJson, "Carbon/Serverless")
    }

    /** One of Serverless-for-Iran's variants, from its latest subscription when Carbon has fetched one. */
    private fun startServerlessVariant(xrayBin: File, localSocksPort: Int, variant: String, oobLine: Boolean) {
        val assetDir = if (isPatternihaXray(xrayBin)) prepareXrayGeoAssets(xrayBin.parentFile) else null
        if (assetDir == null) {
            onLog("Carbon/Serverless: this Xray core is too old for Serverless-for-Iran $variant; using Carbon's own profile")
            startXrayConfig(xrayBin, "carbon_serverless_$variant.json", buildServerlessXrayConfig(localSocksPort, false), "Carbon/Serverless")
            return
        }
        refreshServerlessSubscriptionAsync()
        val config = buildServerlessVariantConfig(serverlessSubscriptionText(), variant, localSocksPort, oobLine)
        onLog("Carbon/Serverless: using Serverless-for-Iran $variant")
        startXrayConfig(xrayBin, "carbon_serverless_$variant.json", config, "Carbon/Serverless",
            extraEnv = mapOf("XRAY_LOCATION_ASSET" to assetDir.absolutePath))
    }

    /** patterniha's rootless SNI decoy (Decoy222 dial mode, Xray fork 26.12.14+), on Serverless's oob profile. */
    private fun startDecoyEngine(xrayBin: File, localSocksPort: Int, decoySni: String, oobLine: Boolean) {
        val version = xrayVersionOf(xrayBin)
        if (version == null || compareVersions(version, Triple(26, 12, 14)) < 0) {
            val v = version?.let { "${it.first}.${it.second}.${it.third}" } ?: "unknown"
            onLog("Carbon/SNI Decoy: needs patterniha's Xray 26.12.14 or newer; this core is $v")
            throw IllegalStateException("SNI Decoy needs a newer Xray core (this one is $v)")
        }
        val assetDir = prepareXrayGeoAssets(xrayBin.parentFile)
        val base = buildServerlessVariantConfig(serverlessSubscriptionText(), "oob", localSocksPort, oobLine)
        val config = buildDecoyConfig(base, decoySni, wholeHello = oobLine)
        onLog("Carbon/SNI Decoy: decoy name $decoySni")
        startXrayConfig(xrayBin, "carbon_sni_decoy.json", config, "Carbon/SNI Decoy",
            extraEnv = assetDir?.let { mapOf("XRAY_LOCATION_ASSET" to it.absolutePath) } ?: emptyMap())
    }

    private fun serverlessSubscriptionText(): String {
        val cached = File(workDir, SERVERLESS_SUB_FILE)
        if (cached.isFile) runCatching { cached.readText() }.getOrNull()
            ?.takeIf { isValidServerlessSubscription(it) }?.let { return it }
        return checkNotNull(
            AetherEngineDriver::class.java.classLoader?.getResourceAsStream(SERVERLESS_SUB_RESOURCE)
        ) { "missing $SERVERLESS_SUB_RESOURCE" }.bufferedReader().use { it.readText() }
    }

    /** Fetches patterniha's subscription at most twice a day, for the next connection. */
    private fun refreshServerlessSubscriptionAsync() {
        val cached = File(workDir, SERVERLESS_SUB_FILE)
        if (cached.isFile && System.currentTimeMillis() - cached.lastModified() < 12 * 3600_000L) return
        Thread({
            for (url in SERVERLESS_SUB_URLS) {
                val text = runCatching {
                    val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 8_000; c.readTimeout = 12_000
                    c.setRequestProperty("User-Agent", "Carbon")
                    try { if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null } finally { c.disconnect() }
                }.getOrNull() ?: continue
                if (!isValidServerlessSubscription(text)) continue
                runCatching {
                    val tmp = File(workDir, "$SERVERLESS_SUB_FILE.tmp")
                    tmp.writeText(text); tmp.renameTo(cached)
                }
                onLog("Carbon/Serverless: subscription updated for the next connection")
                return@Thread
            }
        }, "carbon-serverless-sub").apply { isDaemon = true }.start()
    }

    /**
     * Xray wants geosite.dat and geoip.dat by their own names in one folder. Carbon 4 reads them
     * from the app's geo folder ([geoAssetDir], kept current by Settings > Asset files); older
     * builds shipped a copy as libxraygeosite.so / libxraygeoip.so, still used when present.
     */
    private fun prepareXrayGeoAssets(nativeLibDir: File?): File? = runCatching {
        geoAssetDir?.takeIf { File(it, "geosite.dat").isFile && File(it, "geoip.dat").isFile }?.let { return it }
        val dir = File(workDir, "xray-assets").apply { mkdirs() }
        for ((libName, assetName) in listOf("libxraygeosite.so" to "geosite.dat", "libxraygeoip.so" to "geoip.dat")) {
            val src = File(nativeLibDir ?: return null, libName)
            if (!src.isFile) return null
            val dst = File(dir, assetName)
            if (!dst.isFile || dst.length() != src.length() || dst.lastModified() < src.lastModified()) {
                src.copyTo(dst, overwrite = true)
            }
        }
        dir
    }.getOrNull()

    private fun startDnsTunnelXrayEngine(
        xrayBin: File,
        localSocksPort: Int,
        primaryDns: String,
        secondaryDns: String,
        oobLine: Boolean
    ) {
        val xrayJson = buildDnsTunnelXrayConfig(localSocksPort, primaryDns, secondaryDns, oobLine)
        startXrayConfig(xrayBin, "carbon_dns.json", xrayJson, "Carbon/DNS")
    }

    private fun startXrayConfig(
        xrayBin: File,
        fileName: String,
        xrayJson: String,
        tag: String,
        extraEnv: Map<String, String> = emptyMap()
    ) {
        if (!xrayBin.isFile) {
            throw MissingCoreBinaryException("Xray binary is missing: ${xrayBin.absolutePath}")
        }
        val configFile = File(workDir, fileName)
        configFile.writeText(xrayJson)
        val cmd = listOf(xrayBin.absolutePath, "run", "-c", configFile.absolutePath)
        val env = mapOf(
            "HOME" to workDir.absolutePath,
            "TMPDIR" to workDir.absolutePath
        ) + extraEnv
        spawnTrackedProcess(cmd, workDir, env, tag)
    }

    private fun spawnTrackedProcess(
        cmd: List<String>,
        dir: File,
        extraEnv: Map<String, String>,
        tag: String,
        onLine: (String) -> Unit = {}
    ) {
        val builder = ProcessBuilder(cmd)
        builder.directory(dir)
        builder.redirectErrorStream(true)
        builder.environment().putAll(extraEnv)

        onLog("$tag: spawning ${cmd.joinToString(" ")}")
        val started = builder.start()
        runCatching { started.outputStream.close() }
        synchronized(processLock) { process = started }
        if (trackGlobalProcesses) liveAetherProcesses.add(started)

        Thread({
            runCatching {
                started.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty()) {
                            synchronized(recentLines) {
                                if (recentLines.size >= 50) recentLines.removeFirst()
                                recentLines.add(trimmed)
                            }
                            if (
                                trimmed.contains("fatal", ignoreCase = true) ||
                                trimmed.contains("panic", ignoreCase = true) ||
                                trimmed.contains("@nd ERROR", ignoreCase = true)
                            ) {
                                fatalLine = trimmed
                            }
                            onLog("$tag: $trimmed")
                            onLine(trimmed)
                        }
                    }
                }
            }
            val exitCode = try {
                started.waitFor()
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                if (started.isAlive) return@Thread
                runCatching { started.exitValue() }.getOrDefault(-1)
            }
            if (trackGlobalProcesses && !started.running) liveAetherProcesses.remove(started)
            val unexpected = synchronized(processLock) {
                if (process === started) {
                    process = null
                    !isIntentionalStop
                } else {
                    false
                }
            }
            if (unexpected) {
                onUnexpectedExit(exitCode)
            }
        }, "carbon-aether-watcher").apply { isDaemon = true; start() }
    }

    override fun abortNow() {
        // Seen by the start loop (Lantern fetches, readiness waits) at its next check.
        isIntentionalStop = true
        val current = synchronized(processLock) { process }
        if (current != null && current.running) runCatching { current.kill() }
    }

    override suspend fun stop(): Unit = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            stopInternal()
        }
    }

    private fun stopInternal() {
        isIntentionalStop = true
        val current = synchronized(processLock) {
            process.also { process = null }
        }
        if (current != null) {
            try {
                current.destroy()
                current.waitAtMost(500, TimeUnit.MILLISECONDS)
                if (current.running) {
                    current.kill()
                    runCatching { current.waitAtMost(500, TimeUnit.MILLISECONDS) }
                }
            } catch (_: Exception) {
                if (current.running) runCatching { current.kill() }
            }
            if (trackGlobalProcesses && !current.running) liveAetherProcesses.remove(current)
        }
        if (trackGlobalProcesses) {
            reapLeftoverCores()
        }
    }

    override fun getTrafficStats(): TrafficStats = TrafficStats()

    private fun reapLeftoverCores() {
        val it = liveAetherProcesses.iterator()
        while (it.hasNext()) {
            val p = it.next()
            if (p.running) {
                try {
                    p.destroy()
                    p.waitAtMost(300, TimeUnit.MILLISECONDS)
                    if (p.running) {
                        p.kill()
                        runCatching { p.waitAtMost(300, TimeUnit.MILLISECONDS) }
                    }
                } catch (_: Exception) {}
            }
            it.remove()
        }
    }

    companion object {
        /** Where Lantern's lists are kept for every engine of the app. */
        @Volatile var lanternHome: File? = null

        /** The app's geo folder (geosite.dat, geoip.dat); the app sets it at start. */
        @Volatile @JvmStatic var geoAssetDir: File? = null

        const val DEFAULT_PRIMARY_DNS = "178.22.122.100"
        const val DEFAULT_SECONDARY_DNS = "78.157.42.100"

        private val HANDOFF_PEERS_V6 = listOf("[2606:4700:103::1]:8443", "[2606:4700:103::2]:8443")
        private val HANDOFF_PEERS_V4 = listOf("162.159.198.2:8443", "162.159.199.1:8443")
        private const val ALLOWED_NAME = "chatgpt.com"
        private const val ALLOWED_NAME_PEER = "162.159.198.2:443"
        private const val MOZILLA_MASQUE_PEER = "162.159.198.2:443"

        private val xrayFlavourCache = ConcurrentHashMap<String, Boolean>()
        private const val SERVERLESS_V68_RESOURCE = "com/carbonvpn/core/engine/serverless_v68.json"
        private const val SERVERLESS_SUB_RESOURCE = "com/carbonvpn/core/engine/serverless_sub.json"
        private const val SERVERLESS_SUB_FILE = "serverless_sub.json"
        private val SERVERLESS_SUB_URLS = listOf(
            "https://raw.githubusercontent.com/patterniha/Serverless-for-Iran/main/Subscription/Serverless-for-Iran.json",
            "https://cdn.jsdelivr.net/gh/patterniha/Serverless-for-Iran@main/Subscription/Serverless-for-Iran.json"
        )
        const val DEFAULT_DECOY_SNI = "chatgpt.com"

        /** A subscription with the three variants, each with inbounds and outbounds. Pure. */
        fun isValidServerlessSubscription(text: String): Boolean = runCatching {
            val arr = org.json.JSONArray(text)
            (0 until arr.length()).map { arr.getJSONObject(it) }.let { list ->
                list.isNotEmpty() && list.all { it.has("outbounds") && it.optJSONArray("inbounds")?.length() ?: 0 > 0 } &&
                    listOf("fragA", "fragB", "oob").all { v -> list.any { it.optString("remarks").endsWith("-$v") } }
            }
        }.getOrDefault(false)

        /**
         * [base] with a decoy named [decoySni] in front of every hello. The profile also cuts each
         * hello in two, and the decoy is only sent ahead of a whole one: with the cut the core said
         * "sent unchanged" each time. Irancell's mobile data opens sites by the cut itself, so there
         * it stays; Hamrah-e Aval drops the pieces, and there [wholeHello] takes it out. Pure.
         */
        internal fun buildDecoyConfig(base: String, decoySni: String, wholeHello: Boolean): String {
            val text = base.replace("\"oob.0,0\"", "\"Decoy222.auto.$decoySni\"")
            if (!wholeHello) return text
            val cfg = JSONObject(text)
            val outbounds = cfg.optJSONArray("outbounds") ?: return text
            for (i in 0 until outbounds.length()) {
                val stream = outbounds.optJSONObject(i)?.optJSONObject("streamSettings") ?: continue
                if (stream.optJSONObject("sockopt")?.optString("dialMode")?.startsWith("Decoy") != true) continue
                val masks = stream.optJSONObject("finalmask")?.optJSONArray("tcp") ?: continue
                for (m in masks.length() - 1 downTo 0) if (masks.optJSONObject(m)?.optString("type") == "fragment") masks.remove(m)
            }
            return cfg.toString(2)
        }

        /** The [variant] config of the subscription, its inbound on [localSocksPort]. Pure. */
        fun buildServerlessVariantConfig(subscription: String, variant: String, localSocksPort: Int, oobLine: Boolean = false): String {
            val arr = org.json.JSONArray(subscription)
            val cfg = (0 until arr.length()).map { arr.getJSONObject(it) }
                .first { it.optString("remarks").endsWith("-$variant") }
            cfg.remove("__Credits__")
            val inbound = cfg.getJSONArray("inbounds").getJSONObject(0)
            inbound.put("port", localSocksPort)
            inbound.put("listen", "127.0.0.1")
            if (variant == "oob" && !oobLine) openXWithFragA(cfg, arr)
            fragmentFromTheStart(cfg, variant)
            openUdp(cfg)
            return cfg.toString(2)
        }

        /**
         * The profile gives made-up addresses (its "fakedns") for Google's, Cloudflare's and Iranian
         * names. Behind Carbon's tunnel an app then got its UDP answer from the real address, not
         * the one it had asked, and dropped it: calls failed. The next resolver in the list knows
         * the same names. UDP also prefers IPv4, the family of the app's own socket.
         */
        private fun openUdp(cfg: JSONObject) {
            cfg.optJSONObject("dns")?.optJSONArray("servers")?.let { servers ->
                for (i in servers.length() - 1 downTo 0) {
                    val name = servers.optJSONObject(i)?.optString("address") ?: servers.optString(i)
                    if (name == "fakedns") servers.remove(i)
                }
            }
            val outbounds = cfg.optJSONArray("outbounds") ?: return
            for (i in 0 until outbounds.length()) {
                val out = outbounds.optJSONObject(i)?.takeIf { it.optString("tag").startsWith("udp-") } ?: continue
                out.optJSONObject("streamSettings")?.optJSONObject("sockopt")?.put("domainStrategy", "ForceIPv4v6")
            }
        }

        /**
         * Out-of-band bytes and decoys never opened X (Iranian 4G, 2026-12-22), and fragA did: its
         * names, and its images' (twimg.com), take fragA's outbound inside the oob profile. On
         * Hamrah-e Aval it is the other way round and the profile is left as it is.
         */
        private fun openXWithFragA(cfg: JSONObject, subscription: org.json.JSONArray) {
            val fragA = (0 until subscription.length()).map { subscription.getJSONObject(it) }
                .firstOrNull { it.optString("remarks").endsWith("-fragA") }?.optJSONArray("outbounds") ?: return
            val out = (0 until fragA.length()).mapNotNull { fragA.optJSONObject(it) }
                .firstOrNull { it.optString("tag") == "tcp-fragment-tls" } ?: return
            val rules = cfg.optJSONObject("routing")?.optJSONArray("rules") ?: return
            var used = false
            for (i in 0 until rules.length()) {
                val rule = rules.optJSONObject(i) ?: continue
                val domains = rule.optJSONArray("domain") ?: continue
                val names = (0 until domains.length()).map { domains.optString(it) }
                if (rule.optString("outboundTag").startsWith("tcp-oob") && ("domain:x.com" in names || "domain:twimg.com" in names)) {
                    rule.put("outboundTag", "x-fragment"); used = true
                }
            }
            if (used) cfg.getJSONArray("outbounds").put(JSONObject(out.toString()).put("tag", "x-fragment"))
        }

        /**
         * The subscription's "-try" outbounds send plain TLS first and fragment after two silent
         * seconds, on every connection to a filtered site. Their always-fragment twins opened YouTube
         * in 0.5 s instead of 2.7 s (Iranian 4G, 2026-12-22). X's own rule sends it to one fixed
         * Cloudflare address that was blocked there, while its real addresses worked with fragA and fragB.
         */
        private fun fragmentFromTheStart(cfg: JSONObject, variant: String) {
            val outbounds = cfg.optJSONArray("outbounds") ?: return
            val tags = (0 until outbounds.length()).mapNotNull { outbounds.optJSONObject(it)?.optString("tag") }.toSet()
            val rules = cfg.optJSONObject("routing")?.optJSONArray("rules") ?: return
            for (i in 0 until rules.length()) {
                val rule = rules.optJSONObject(i) ?: continue
                val tag = rule.optString("outboundTag")
                val better = if (tag == "tcp-fragment-tls-x" && variant != "oob") "tcp-fragment-tls" else tag.removeSuffix("-try")
                if (better != tag && better in tags) rule.put("outboundTag", better)
            }
        }

        private fun xrayVersionOf(xrayBin: File): Triple<Int, Int, Int>? = runCatching {
            val proc = ProcessBuilder(xrayBin.absolutePath, "version").redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().use { it.readText() }
            proc.waitAtMost(5, TimeUnit.SECONDS)
            Regex("""Xray (\d+)\.(\d+)\.(\d+)""").find(out)?.destructured?.let { (a, b, c) -> Triple(a.toInt(), b.toInt(), c.toInt()) }
        }.getOrNull()

        fun compareVersions(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>): Int =
            compareValuesBy(a, b, { it.first }, { it.second }, { it.third })

        /**
         * True for patterniha's Xray fork at 26.11.23 or later, which Serverless-for-Iran v68
         * needs (finalmask, happyEyeballs, redirect hosts). Asked once per binary build.
         */
        fun isPatternihaXray(xrayBin: File): Boolean {
            val key = "${xrayBin.absolutePath}|${xrayBin.length()}|${xrayBin.lastModified()}"
            return xrayFlavourCache.getOrPut(key) {
                runCatching {
                    val proc = ProcessBuilder(xrayBin.absolutePath, "version").redirectErrorStream(true).start()
                    val out = proc.inputStream.bufferedReader().use { it.readText() }
                    proc.waitAtMost(5, TimeUnit.SECONDS)
                    isPatternihaVersionLine(out)
                }.getOrDefault(false)
            }
        }

        /** "Xray 26.12.8 (...) 6de03d0" from the fork: version 26.11.23 or newer. */
        fun isPatternihaVersionLine(output: String): Boolean {
            val m = Regex("""Xray (\d+)\.(\d+)\.(\d+)""").find(output) ?: return false
            val (a, b, c) = m.destructured
            val v = Triple(a.toInt(), b.toInt(), c.toInt())
            return compareValuesBy(v, Triple(26, 11, 23), { it.first }, { it.second }, { it.third }) >= 0
        }

        /**
         * patterniha's Serverless-for-Iran v68 "fragA" profile (GPL-3.0, github.com/patterniha/
         * Serverless-for-Iran), with one change measured on 2026-12-09: the "-try" outbounds,
         * which send plain TLS first and fragment only when it gets no answer, are replaced by
         * their always-fragment twins. Networks that reset the connection instead of dropping it
         * never reached the fallback (YouTube failed); always fragmenting worked on both.
         */
        fun buildPatternihaServerlessConfig(localSocksPort: Int): String {
            // Absolute path through the class loader: R8 repackages this class in release builds,
            // so a path relative to the class no longer points at the resource.
            val template = checkNotNull(
                AetherEngineDriver::class.java.classLoader?.getResourceAsStream(SERVERLESS_V68_RESOURCE)
            ) { "missing $SERVERLESS_V68_RESOURCE" }.bufferedReader().use { it.readText() }
            return template.replaceFirst("\"port\": 10808", "\"port\": $localSocksPort")
        }
        /** `lantern-nl` -> "NL"; null for every other protocol. */
        fun lanternCountryOf(protocol: String): String? = protocol.lowercase().trim()
            .takeIf { it.startsWith("lantern-") }
            ?.removePrefix("lantern-")
            ?.takeIf { it.length == 2 && it.all { c -> c in 'a'..'z' } }
            ?.uppercase()

        private val KNOWN_DOH_IPS = setOf(
            "8.8.8.8", "8.8.4.4", "1.1.1.1", "1.0.0.1", "94.140.14.14", "94.140.15.15", "9.9.9.9"
        )
        private val SINKHOLE_CIDRS = listOf("10.10.34.0/24", "2001:4188:2:600::/64")
        private val PRIVATE_CIDRS = listOf(
            "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8", "169.254.0.0/16",
            "172.16.0.0/12", "192.168.0.0/16", "::1/128", "fc00::/7", "fe80::/10"
        )

        private val liveAetherProcesses: MutableSet<Process> =
            Collections.newSetFromMap(ConcurrentHashMap<Process, Boolean>())

        fun extractHost(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            if (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("https+local://", ignoreCase = true) ||
                trimmed.startsWith("quic+local://", ignoreCase = true)
            ) {
                return sanitizeToken(trimmed)
            }
            val bare = when {
                trimmed.startsWith("[") -> trimmed.substringAfter("[").substringBefore("]")
                trimmed.count { it == ':' } == 1 -> trimmed.substringBefore(':')
                else -> trimmed
            }
            return sanitizeToken(bare)
        }

        private fun sanitizeToken(raw: String): String =
            raw.trim().filter { it.isLetterOrDigit() || it in ".:-_/?=&+" }

        private fun jsonStr(value: String): String =
            "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

        private fun jsonStringList(items: List<String>): String =
            items.joinToString(", ") { jsonStr(it) }

        private fun socksInboundJson(localSocksPort: Int): String = """
          "inbounds": [
            {
              "tag": "socks-in",
              "port": $localSocksPort,
              "listen": "127.0.0.1",
              "protocol": "mixed",
              "sniffing": {
                "enabled": true,
                "destOverride": ["http", "tls", "quic"],
                "routeOnly": true
              },
              "settings": {
                "auth": "noauth",
                "udp": true
              }
            }
          ]
        """.trimIndent()

        private fun formatFragmentedDohEntry(hostOrUrl: String): String {
            val clean = extractHost(hostOrUrl)
            if (clean.isEmpty()) return ""
            if (clean.contains("://")) {
                return clean.replaceFirst("https+local://", "https://", ignoreCase = true)
            }
            return if (clean in KNOWN_DOH_IPS || (!clean.all { it.isDigit() || it == '.' || it == ':' } && clean.contains('.'))) {
                if (clean.endsWith("/dns-query")) "https://$clean" else "https://$clean/dns-query"
            } else {
                clean
            }
        }

        fun buildServerlessXrayConfig(
            localSocksPort: Int,
            isSniSplit: Boolean,
            customDnsHost: String = ""
        ): String {
            // 2026 DPI-bypass profile (verified against bundled libxray.so v26.10.31):
            // - Covers oversized Post-Quantum (X25519MLKEM768) TLS 1.3 ClientHello (~1,800B) via 128-256 maxSplit
            // - Uses plural "delays" ([]Int32Range) required by Xray 26 conf.FragmentMask
            // - Routes encrypted DoH queries ("dns-internal") through fragment-out so DoH SNI is also fragmented
            val fragmentSettingsJson = if (isSniSplit) {
                """
                "packets": "1-3",
                "lengths": ["1-4", "4-12"],
                "delays": ["1-4", "2-6"],
                "maxSplit": "128-256"
                """.trimIndent()
            } else {
                """
                "packets": "tlshello",
                "lengths": ["10-25", "15-30"],
                "delays": ["2-5", "3-7"],
                "maxSplit": "128-256"
                """.trimIndent()
            }

            val servers = linkedSetOf<String>()
            val customEntry = formatFragmentedDohEntry(customDnsHost)
            if (customEntry.isNotEmpty()) servers.add(jsonStr(customEntry))
            // Xray asks the first server and only falls back after it times out, so the server
            // most likely to be reachable goes first. Cloudflare's DoH answers on its CDN front
            // addresses (104.16.248.249/104.16.249.249), which stay reachable through the fragment
            // outbound when 1.1.1.1, 8.8.8.8, Quad9 and AdGuard are all filtered (verified on an
            // Iranian ISP, 2026-11). doh.pub (DNSPod) is the last-resort resolver that also passed.
            val defaultServers = if (isSniSplit) {
                listOf(
                    "https://cloudflare-dns.com/dns-query",
                    "https://dns.adguard-dns.com/dns-query",
                    "https://dns.google/dns-query",
                    "https://dns.quad9.net/dns-query",
                    "https://doh.pub/dns-query",
                    "https+local://223.5.5.5/dns-query"
                )
            } else {
                listOf(
                    "https://cloudflare-dns.com/dns-query",
                    "https://dns.google/dns-query",
                    "https://dns.quad9.net/dns-query",
                    "https://dns.adguard-dns.com/dns-query",
                    "https://doh.pub/dns-query",
                    "https+local://223.5.5.5/dns-query"
                )
            }
            defaultServers.forEach { servers.add(jsonStr(it)) }
            servers.add("""{ "address": "178.22.122.100", "domains": ["domain:ir"] }""")

            return """
            {
              "log": { "loglevel": "warning" },
              "dns": {
                "tag": "dns-internal",
                "hosts": {
                  "cloudflare-dns.com": ["104.16.249.249", "104.16.248.249", "1.1.1.1", "1.0.0.1", "162.159.36.1", "162.159.46.1"],
                  "dns.google": ["8.8.8.8", "8.8.4.4"],
                  "dns.adguard-dns.com": ["94.140.14.14", "94.140.15.15"],
                  "dns.quad9.net": ["9.9.9.9", "149.112.112.112"],
                  "doh.pub": ["1.12.12.12", "120.53.53.53"],
                  "dns.alidns.com": ["223.5.5.5", "223.6.6.6"]
                },
                "servers": [
                  ${servers.joinToString(",\n                  ")}
                ],
                "serveStale": true,
                "queryStrategy": "UseIPv4"
              },
              ${socksInboundJson(localSocksPort)},
              "outbounds": [
                {
                  "tag": "fragment-out",
                  "protocol": "freedom",
                  "settings": {},
                  "streamSettings": {
                    "sockopt": {
                      "domainStrategy": "UseIPv4",
                      "tcpKeepAliveIdle": 120,
                      "tcpUserTimeout": 5000,
                      "happyEyeballs": {
                        "tryDelayMs": 200,
                        "prioritizeIPv6": false,
                        "interleave": 2,
                        "maxConcurrentTry": 4
                      }
                    },
                    "finalmask": {
                      "tcp": [
                        {
                          "type": "fragment",
                          "settings": {
                            $fragmentSettingsJson
                          }
                        }
                      ]
                    }
                  }
                },
                {
                  "tag": "direct-out",
                  "protocol": "freedom",
                  "settings": {},
                  "streamSettings": {
                    "sockopt": {
                      "domainStrategy": "UseIP",
                      "tcpKeepAliveIdle": 300
                    }
                  }
                },
                {
                  "tag": "dns-out",
                  "protocol": "dns"
                },
                {
                  "tag": "block-out",
                  "protocol": "blackhole"
                }
              ],
              "routing": {
                "domainStrategy": "IPIfNonMatch",
                "rules": [
                  {
                    "type": "field",
                    "inboundTag": ["dns-internal"],
                    "outboundTag": "fragment-out"
                  },
                  {
                    "type": "field",
                    "inboundTag": ["socks-in"],
                    "port": 53,
                    "outboundTag": "dns-out"
                  },
                  {
                    "type": "field",
                    "ip": [${jsonStringList(SINKHOLE_CIDRS)}],
                    "outboundTag": "block-out"
                  },
                  {
                    "type": "field",
                    "network": "udp",
                    "port": 443,
                    "outboundTag": "block-out"
                  },
                  {
                    "type": "field",
                    "domain": ["domain:ir"],
                    "outboundTag": "direct-out"
                  },
                  {
                    "type": "field",
                    "ip": [${jsonStringList(PRIVATE_CIDRS)}],
                    "outboundTag": "direct-out"
                  },
                  {
                    "type": "field",
                    "network": "tcp,udp",
                    "outboundTag": "fragment-out"
                  }
                ]
              }
            }
            """.trimIndent()
        }

        /** Resolvers reachable by a fixed address, so a DoH name needs no lookup of its own. */
        private val DOH_HOSTS = linkedMapOf(
            // Cloudflare's CDN front answers DoH where 1.1.1.1 is filtered.
            "cloudflare-dns.com" to listOf("104.16.249.249", "104.16.248.249"),
            "security.cloudflare-dns.com" to listOf("104.16.249.249", "104.16.248.249"),
            "family.cloudflare-dns.com" to listOf("1.1.1.3", "1.0.0.3"),
            "doh.opendns.com" to listOf("146.112.41.2"),
            "dns.google" to listOf("8.8.8.8", "8.8.4.4"),
            "dns.adguard-dns.com" to listOf("94.140.14.14", "94.140.15.15"),
            "dns.quad9.net" to listOf("9.9.9.9", "149.112.112.112"),
        )

        /**
         * DNS answers A records only: AAAA answers sent apps to IPv6 first, and on networks
         * without IPv6 (Irancell) every such connection failed while the VPN showed connected.
         * Android's automatic Private DNS upgrades the VPN's DNS server to DNS-over-TLS (853) when
         * it answers there, as Shecan does, which skipped this resolver and its IPv4-only answers;
         * blocking 853 makes Android fall back to plain DNS through the core.
         *
         * An encrypted resolver (https://) is dialled with its TLS hello cut up, or on an [oobLine]
         * behind an out-of-band byte: Iranian networks
         * filter its name, and rewrite plain DNS answers for blocked sites whoever is asked. Names
         * the resolver cannot answer fail, rather than leaking to the network's own DNS.
         * [secondaryDns] "none" leaves the resolver without a stand-in, to test it alone.
         */
        internal fun buildDnsTunnelXrayConfig(
            localSocksPort: Int,
            primaryDns: String,
            secondaryDns: String = "",
            oobLine: Boolean = false
        ): String {
            val primary = extractHost(primaryDns).ifEmpty { DEFAULT_PRIMARY_DNS }
            val secondary = extractHost(secondaryDns).takeUnless { it == "none" || it == primary }.orEmpty()
            val resolvers = listOf(primary, secondary).filter { it.isNotEmpty() }
                .map { it.replaceFirst("https+local://", "https://", ignoreCase = true) }
            // The user's own DoH server: only its name is looked up elsewhere, encrypted first, since
            // the operator rewrites the plain answer for many resolvers' names.
            val unknown = resolvers.filter { it.startsWith("https://", ignoreCase = true) }
                .map { it.substring(8).substringBefore('/').substringBefore(':') }
                .filter { h -> h !in DOH_HOSTS && h.any { it.isLetter() } }.distinct()
            val servers = unknown.flatMap { h ->
                listOf("https://cloudflare-dns.com/dns-query", "8.8.8.8").map { """{ "address": "$it", "domains": ["full:$h"], "skipFallback": true }""" }
            } + resolvers.map { jsonStr(it) }
            val hidden = if (oobLine) """
                    "sockopt": { "domainStrategy": "ForceIPv4", "tcpKeepAliveIdle": 120, "tcpUserTimeout": 5000, "dialMode": "oob.0,0" },
                    "finalmask": { "tcp": [
                      { "type": "merge", "settings": { "times": 100, "delayMs": 30, "maxBytes": 16384 } },
                      { "type": "fragment", "settings": { "packets": "1-1", "lengths": ["43"], "delays": ["30"], "maxSplit": "2" } }
                    ] }
            """ else """
                    "sockopt": { "domainStrategy": "ForceIPv4", "tcpKeepAliveIdle": 120, "tcpUserTimeout": 5000 },
                    "finalmask": { "tcp": [ { "type": "fragment", "settings": {
                      "packets": "1-3", "lengths": ["1-4", "4-12"], "delays": ["1-4", "2-6"], "maxSplit": "128-256"
                    } } ] }
            """

            return """
            {
              "log": { "loglevel": "warning" },
              "dns": {
                "tag": "dns-internal",
                "hosts": {
                  ${DOH_HOSTS.entries.joinToString(", ") { (h, ips) -> jsonStr(h) + ": [" + jsonStringList(ips) + "]" }}
                },
                "servers": [
                  ${servers.joinToString(", ")}
                ],
                "serveStale": true,
                "queryStrategy": "UseIPv4"
              },
              ${socksInboundJson(localSocksPort)},
              "outbounds": [
                {
                  "tag": "direct-out",
                  "protocol": "freedom",
                  "settings": {},
                  "streamSettings": {
                    "sockopt": {
                      "domainStrategy": "ForceIPv4",
                      "tcpKeepAliveIdle": 300,
                      "tcpUserTimeout": 4000
                    }
                  }
                },
                {
                  "tag": "fragment-out",
                  "protocol": "freedom",
                  "settings": {},
                  "streamSettings": {
                    $hidden
                  }
                },
                {
                  "tag": "dns-out",
                  "protocol": "dns"
                },
                {
                  "tag": "block-out",
                  "protocol": "blackhole"
                }
              ],
              "routing": {
                "domainStrategy": "AsIs",
                "rules": [
                  {
                    "type": "field",
                    "inboundTag": ["dns-internal"],
                    "port": 53,
                    "outboundTag": "direct-out"
                  },
                  {
                    "type": "field",
                    "inboundTag": ["dns-internal"],
                    "outboundTag": "fragment-out"
                  },
                  {
                    "type": "field",
                    "inboundTag": ["socks-in"],
                    "port": 53,
                    "outboundTag": "dns-out"
                  },
                  {
                    "type": "field",
                    "inboundTag": ["socks-in"],
                    "network": "tcp",
                    "port": 853,
                    "outboundTag": "block-out"
                  },
                  {
                    "type": "field",
                    "ip": [${jsonStringList(SINKHOLE_CIDRS)}],
                    "outboundTag": "block-out"
                  }
                ]
              }
            }
            """.trimIndent()
        }
    }
}
