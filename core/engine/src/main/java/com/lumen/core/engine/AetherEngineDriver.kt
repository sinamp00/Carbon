package com.lumen.core.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Driver for Carbon native secondary engines:
 * - libaether.so v2.4.0 (MASQUE HTTP/2 Fragment, MASQUE Python-TLS, MASQUE-in-MASQUE, Gool, MASQUE HTTP/3, WireGuard)
 * - liblantern.so Radiance v9.0.29 (Lantern Domain-Fronted VLESS Vision/Reality)
 * - libxray.so (Serverless TLS Fragmentation & Anti-Sanction Smart DNS)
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
        get() = process?.isAlive == true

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

        // Clean up any corrupt/placeholder TOML files so libaether.so v2.4.0 can auto-enroll cleanly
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
        val rawProtocol = json?.optString("protocol", "drnet-masque-h2")?.lowercase()?.trim() ?: "drnet-masque-h2"
        val localSocksPort = json?.optInt("localSocksPort", 10808)?.takeIf { it in 1024..65535 } ?: 10808
        val rawPeer = json?.optString("peer", "")?.trim().orEmpty()
        val secondaryDns = json?.optString("secondary_dns", "")?.trim().orEmpty()
        val forceCustomPeer = json?.optBoolean("force_custom_peer", false) == true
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
                startLanternEngine(lanternBin, localSocksPort, country)
                return@withContext
            }
            onLog("Carbon/Lantern: native core not bundled for this ABI; falling back to Aether core")
        }

        when (rawProtocol) {
            "drnet-lantern", "lantern" -> {
                if (lanternBin.isFile) {
                    startLanternEngine(lanternBin, localSocksPort)
                    return@withContext
                }
                onLog("Carbon/Lantern: native core not bundled for this ABI; falling back to Aether core")
            }
            "drnet-serverless-lead", "serverless-lead" -> {
                if (xrayBin.isFile) {
                    val overrideHost = customServerlessHost.takeIf { forceCustomPeer || (it.isNotEmpty() && it != "8.8.8.8") }.orEmpty()
                    startServerlessXrayEngine(xrayBin, localSocksPort, isSniSplit = false, customDnsHost = overrideHost)
                    return@withContext
                }
                onLog("Carbon/Serverless: libxray.so not bundled for this ABI; falling back to Aether core")
            }
            "drnet-serverless-split", "serverless-split" -> {
                if (xrayBin.isFile) {
                    val overrideHost = customServerlessHost.takeIf { forceCustomPeer || (it.isNotEmpty() && it != "94.140.14.14") }.orEmpty()
                    startServerlessXrayEngine(xrayBin, localSocksPort, isSniSplit = true, customDnsHost = overrideHost)
                    return@withContext
                }
                onLog("Carbon/Serverless: libxray.so not bundled for this ABI; falling back to Aether core")
            }
            "drnet-dns", "dns" -> {
                if (xrayBin.isFile) {
                    startDnsTunnelXrayEngine(xrayBin, localSocksPort, primaryDns = rawPeer, secondaryDns = secondaryDns)
                    return@withContext
                }
                throw MissingCoreBinaryException("Xray binary is missing for Smart DNS: ${xrayBin.absolutePath}")
            }
            "drnet-argo", "argo" -> {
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

        when (rawProtocol) {
            "drnet-masque-h2", "masque", "masque-tcp", "masque_tcp", "sina" -> {
                cmd.add("--masque")
                cmd.add("--h2")
                cmd.add("--fragment")
                cmd.add("--scan")
                cmd.add("turbo")
                cmd.add("--dual")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--peer")
                    cmd.add(explicitPeer)
                }
            }
            "drnet-masque-py", "masque-py", "sni-spoof", "spoofing" -> {
                cmd.add("--masque")
                cmd.add("--h2")
                cmd.add("--fragment")
                cmd.add("--scan")
                cmd.add("turbo")
                cmd.add("--dual")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--peer")
                    cmd.add(explicitPeer)
                }
                // Dr.Net h2-py TLS fingerprint shaping (ch/y.java)
                env["AETHER_TLS_CIPHERS"] = "ECDHE-ECDSA-AES256-GCM-SHA384:ECDHE-RSA-AES256-GCM-SHA384:ECDHE-ECDSA-AES128-GCM-SHA256:ECDHE-RSA-AES128-GCM-SHA256:ECDHE-ECDSA-CHACHA20-POLY1305:ECDHE-RSA-CHACHA20-POLY1305"
                env["AETHER_TLS13_CIPHERS"] = "TLS_AES_256_GCM_SHA384:TLS_CHACHA20_POLY1305_SHA256:TLS_AES_128_GCM_SHA256"
                env["AETHER_TLS_GROUPS"] = "X25519:P-256:P-384"
                env["AETHER_TLS_SIGALGS"] = "ecdsa_secp256r1_sha256:rsa_pss_rsae_sha256:rsa_pkcs1_sha256:ecdsa_secp384r1_sha384:rsa_pss_rsae_sha384:rsa_pkcs1_sha384:rsa_pss_rsae_sha512:rsa_pkcs1_sha512"
                env["AETHER_DISABLE_GREASE"] = "1"
                env["AETHER_DISABLE_OCSP_STAPLING"] = "1"
                env["AETHER_DISABLE_SCT"] = "1"
                env["AETHER_DISABLE_EXTENSION_PERMUTATION"] = "1"
            }
            "drnet-mim-h2", "mim", "shroudly" -> {
                cmd.add("--mim")
                cmd.add("--h2")
                cmd.add("--fragment")
                cmd.add("--scan")
                cmd.add("turbo")
                cmd.add("--dual")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--mim-outer")
                    cmd.add(explicitPeer)
                }
            }
            "drnet-gool-h2", "gool" -> {
                cmd.add("--gool")
                cmd.add("--h2")
                cmd.add("--gool-peer")
                cmd.add("162.159.192.1:2408")
                cmd.add("--fragment")
                cmd.add("--scan")
                cmd.add("turbo")
                cmd.add("--dual")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--peer")
                    cmd.add(explicitPeer)
                }
            }
            "drnet-masque-h3", "masque-h3" -> {
                cmd.add("--masque")
                cmd.add("--h3")
                cmd.add("--fragment")
                cmd.add("--scan")
                cmd.add("turbo")
                cmd.add("--dual")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--peer")
                    cmd.add(explicitPeer)
                }
            }
            "drnet-wireguard", "wireguard", "wg" -> {
                cmd.add("--wg")
                cmd.add("--fragment")
                cmd.add("--noize")
                cmd.add("gfw")
                cmd.add("--scan")
                cmd.add("thorough")
                cmd.add("--dual")
                if (explicitPeer.isNotEmpty()) {
                    cmd.add("--peer")
                    cmd.add(explicitPeer)
                }
            }
            else -> {
                cmd.add("--masque")
                cmd.add("--h2")
                cmd.add("--fragment")
                cmd.add("--scan")
                cmd.add("turbo")
                cmd.add("--dual")
            }
        }

        cmd.add("--bind")
        cmd.add("127.0.0.1:$localSocksPort")
        cmd.add("--config")
        cmd.add(aetherToml.absolutePath)
        cmd.add("--masque-config")
        cmd.add(masqueToml.absolutePath)
        cmd.add("--quick-reconnect")

        spawnTrackedProcess(cmd, workDir, env, "Carbon/Aether")
        }
    }

    private fun startLanternEngine(lanternBin: File, localSocksPort: Int, country: String? = null) {
        if (!lanternBin.isFile) {
            throw MissingCoreBinaryException("Lantern binary is missing: ${lanternBin.absolutePath}")
        }
        val lanternDir = File(workDir, "lantern").apply { mkdirs() }
        val deviceIdFile = File(lanternDir, "device_id.txt")
        val deviceId = runCatching {
            deviceIdFile.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.length == 16 }
        }.getOrNull() ?: run {
            val bytes = ByteArray(8)
            SecureRandom().nextBytes(bytes)
            val generated = bytes.joinToString("") { "%02x".format(it) }
            runCatching { deviceIdFile.writeText(generated) }
            generated
        }

        val base = listOf(
            lanternBin.absolutePath,
            "--data", lanternDir.absolutePath,
            "--device-id", deviceId,
            "--locale", "fa-IR",
            "--timezone", "Asia/Tehran",
            "--log-level", "info"
        )
        val env = mapOf(
            "HOME" to lanternDir.absolutePath,
            "TMPDIR" to lanternDir.absolutePath
        )
        val countryArgs = if (country != null) {
            // The engine clears its saved server list when it starts and only picks a country
            // from a list already on disk, so fetch a fresh one first. Lantern hands out a
            // different set of countries on each fetch; ask again a few times for this one.
            // --fallback-auto keeps the connection up when no server there carries traffic on
            // this network (the Dutch and Swedish ones are Hysteria2, which needs UDP).
            val offered = fetchLanternCountries(base, lanternDir, env, country)
            if (country !in offered) {
                onLog("Carbon/Lantern: Lantern offers no $country server right now (${offered.joinToString().ifEmpty { "none" }}); using its own choice")
            }
            listOf("--country", country, "--fallback-auto")
        } else emptyList()
        val cmd = base + listOf("--socks", "127.0.0.1:$localSocksPort", "--wait", "115s") + countryArgs
        spawnTrackedProcess(cmd, lanternDir, env, "Carbon/Lantern")
    }

    /**
     * Runs the engine's fetch-only mode until the saved list carries [country] or the attempts
     * run out. Returns the countries of the last list fetched.
     */
    private fun fetchLanternCountries(
        base: List<String>,
        lanternDir: File,
        env: Map<String, String>,
        country: String
    ): Set<String> {
        var offered = emptySet<String>()
        repeat(LANTERN_FETCH_ATTEMPTS) { attempt ->
            if (isIntentionalStop) return offered
            val builder = ProcessBuilder(base + "--fetch-only").directory(lanternDir).redirectErrorStream(true)
            builder.environment().putAll(env)
            val proc = runCatching { builder.start() }.getOrNull() ?: return offered
            runCatching { proc.outputStream.close() }
            val reader = Thread({
                runCatching {
                    proc.inputStream.bufferedReader().forEachLine { line ->
                        if (line.startsWith("@nd SERVERS")) {
                            offered = java.net.URLDecoder.decode(line.substringAfter("countries=", ""), "UTF-8")
                                .split(',').map { it.trim().uppercase() }.filter { it.length == 2 }.toSet()
                        } else if (line.startsWith("@nd ERROR")) {
                            onLog("Carbon/Lantern: ${java.net.URLDecoder.decode(line, "UTF-8")}")
                        }
                    }
                }
            }, "carbon-lantern-fetch").apply { isDaemon = true; start() }
            if (!proc.waitFor(LANTERN_FETCH_TIMEOUT_S, TimeUnit.SECONDS)) {
                runCatching { proc.destroyForcibly() }
            }
            reader.join(1_000)
            onLog("Carbon/Lantern: fetch ${attempt + 1} offers ${offered.joinToString().ifEmpty { "nothing" }}")
            if (country in offered) return offered
        }
        return offered
    }

    private fun startServerlessXrayEngine(
        xrayBin: File,
        localSocksPort: Int,
        isSniSplit: Boolean,
        customDnsHost: String = ""
    ) {
        val fileName = if (isSniSplit) "drnet_serverless_split.json" else "drnet_serverless_lead.json"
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

    /**
     * geosite.dat and geoip.dat ship as libxraygeosite.so / libxraygeoip.so next to the core (the
     * only place an APK puts files on disk); Xray wants them by their own names in one folder.
     */
    private fun prepareXrayGeoAssets(nativeLibDir: File?): File? = runCatching {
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
        secondaryDns: String
    ) {
        val xrayJson = buildDnsTunnelXrayConfig(localSocksPort, primaryDns, secondaryDns)
        startXrayConfig(xrayBin, "drnet_smart_dns.json", xrayJson, "Carbon/DNS")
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
        tag: String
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
            if (trackGlobalProcesses && !started.isAlive) liveAetherProcesses.remove(started)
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
                current.waitFor(500, TimeUnit.MILLISECONDS)
                if (current.isAlive) {
                    current.destroyForcibly()
                    runCatching { current.waitFor(500, TimeUnit.MILLISECONDS) }
                }
            } catch (_: Exception) {
                if (current.isAlive) runCatching { current.destroyForcibly() }
            }
            if (trackGlobalProcesses && !current.isAlive) liveAetherProcesses.remove(current)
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
            if (p.isAlive) {
                try {
                    p.destroy()
                    p.waitFor(300, TimeUnit.MILLISECONDS)
                    if (p.isAlive) {
                        p.destroyForcibly()
                        runCatching { p.waitFor(300, TimeUnit.MILLISECONDS) }
                    }
                } catch (_: Exception) {}
            }
            it.remove()
        }
    }

    companion object {
        const val DEFAULT_PRIMARY_DNS = "178.22.122.100"
        const val DEFAULT_SECONDARY_DNS = "78.157.42.100"

        private const val LANTERN_FETCH_ATTEMPTS = 4

        private val xrayFlavourCache = ConcurrentHashMap<String, Boolean>()
        private const val SERVERLESS_V68_RESOURCE = "com/lumen/core/engine/serverless_v68.json"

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
                    proc.waitFor(5, TimeUnit.SECONDS)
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
        private const val LANTERN_FETCH_TIMEOUT_S = 25L

        /** `drnet-lantern-nl` -> "NL"; null for every other protocol. */
        fun lanternCountryOf(protocol: String): String? = protocol.lowercase().trim()
            .takeIf { it.startsWith("drnet-lantern-") }
            ?.removePrefix("drnet-lantern-")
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

        /**
         * Smart DNS answers A records only: AAAA answers sent apps to IPv6 first, and on networks
         * without IPv6 (Irancell) every such connection failed while the VPN showed connected.
         * Android's automatic Private DNS upgrades the VPN's DNS server to DNS-over-TLS (853) when
         * it answers there, as Shecan does, which skipped this resolver and its IPv4-only answers;
         * blocking 853 makes Android fall back to plain DNS through the core.
         */
        internal fun buildDnsTunnelXrayConfig(
            localSocksPort: Int,
            primaryDns: String,
            secondaryDns: String = ""
        ): String {
            val primary = extractHost(primaryDns).ifEmpty { DEFAULT_PRIMARY_DNS }
            val secondary = extractHost(secondaryDns)
            val servers = linkedSetOf<String>()
            servers.add(primary.replaceFirst("https://", "https+local://", ignoreCase = true))
            if (secondary.isNotEmpty() && secondary != primary) {
                servers.add(secondary.replaceFirst("https://", "https+local://", ignoreCase = true))
            }
            if (primary != DEFAULT_SECONDARY_DNS && secondary.isEmpty()) {
                servers.add(DEFAULT_SECONDARY_DNS)
            }

            return """
            {
              "log": { "loglevel": "warning" },
              "dns": {
                "hosts": {
                  "dns.google": ["8.8.8.8", "8.8.4.4"],
                  "cloudflare-dns.com": ["1.1.1.1", "1.0.0.1"],
                  "dns.adguard-dns.com": ["94.140.14.14", "94.140.15.15"]
                },
                "servers": [
                  ${jsonStringList(servers.toList())}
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
                      "domainStrategy": "UseIPv4",
                      "tcpKeepAliveIdle": 300,
                      "tcpUserTimeout": 4000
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
