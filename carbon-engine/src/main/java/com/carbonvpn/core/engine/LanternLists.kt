package com.carbonvpn.core.engine

import java.io.File
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lantern's servers for one country.
 *
 * Lantern hands out six servers at a time from a larger pool, and which ones depends on the region
 * asked from: any single list has a given country about one time in three. Several lists are fetched
 * at once here and the country's servers put together in one, so the engine has somewhere to go when
 * one stops. A list that worked is kept, so the next connection starts without fetching at all.
 */
internal class LanternLists(
    private val binary: File,
    /** Shared by the connection and the delay tests, so a test's find serves the connection. */
    private val home: File,
    private val log: (String) -> Unit,
) {
    private val saved = File(home, "saved").apply { mkdirs() }

    /**
     * Fills [data], the engine's own folder, with [country]'s servers; false when Lantern has none
     * to give. The engine rewrites its files as it runs, so [data] is always filled again.
     */
    fun prepare(country: String, data: File, cancelled: () -> Boolean): Boolean {
        val keep = File(saved, country)
        if (keep.isDirectory && System.currentTimeMillis() - keep.lastModified() < KEEP_MS && copy(keep, data)) {
            log("Carbon/Lantern: using the $country servers that worked before")
            return true
        }
        // One fetch at a time: the lists it brings usually hold what the next one waiting wants.
        synchronized(LOCK) {
            if (keep.isDirectory && System.currentTimeMillis() - keep.lastModified() < KEEP_MS && copy(keep, data)) return true
            val merged = fetch(country, cancelled) ?: return false
            return copy(merged, data).also { if (it) replace(merged, keep) }
        }
    }

    /** [country]'s kept servers carried nothing: the next start asks Lantern again. */
    fun forget(country: String) { File(saved, country).deleteRecursively() }

    private fun fetch(country: String, cancelled: () -> Boolean): File? {
        val regions = REGIONS_OF[country].orEmpty() + REGIONS
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(BUDGET_S)
        val found = LinkedHashMap<String, Found>()
        val others = HashMap<String, LinkedHashMap<String, Found>>()
        var base: File? = null
        for (round in 0 until ROUNDS) {
            if (cancelled() || System.nanoTime() >= end) break
            val dirs = (0 until PARALLEL).map { slot ->
                val dir = File(home, "fetch-$slot").apply { mkdirs() }
                val region = regions[(round * PARALLEL + slot) % regions.size]
                dir to thread(name = "carbon-lantern-fetch") { runFetch(dir, region, end, cancelled) }
            }
            dirs.forEach { (_, t) -> t.join() }
            for ((dir, _) in dirs) {
                val servers = runCatching { serversOf(dir, country) }.getOrDefault(emptyList())
                if (servers.isNotEmpty() && base == null) base = File(home, "merged").also { replace(dir, it) }
                servers.forEach { found.putIfAbsent(it.address, it) }
                for (other in COUNTRIES) if (other != country && !File(saved, other).isDirectory) {
                    runCatching { serversOf(dir, other) }.getOrDefault(emptyList())
                        .forEach { others.getOrPut(other) { LinkedHashMap() }.putIfAbsent(it.address, it) }
                }
            }
            log("Carbon/Lantern: ${found.size} $country servers after ${(round + 1) * PARALLEL} lists")
            if (found.values.count { it.rank < WEAK } >= ENOUGH) break
        }
        val target = base ?: return null
        val good = found.values.filter { it.rank < WEAK }.ifEmpty { found.values.toList() }
        // The other countries these lists brought are kept too, where they are worth it.
        for ((other, servers) in others) {
            val usable = servers.values.filter { it.rank < WEAK }
            if (usable.size < ENOUGH) continue
            write(target, usable.sortedBy { it.rank }.take(MOST))
            replace(target, File(saved, other))
        }
        write(target, good.sortedBy { it.rank }.take(MOST))
        return target
    }

    private fun runFetch(dir: File, region: Pair<String, String>, end: Long, cancelled: () -> Boolean) {
        val left = (end - System.nanoTime()).coerceAtMost(TimeUnit.SECONDS.toNanos(FETCH_S))
        if (left <= 0) return
        File(dir, "config.json").delete()
        runCatching {
            val proc = ProcessBuilder(
                binary.absolutePath, "--data", dir.absolutePath, "--device-id", deviceId(dir),
                "--locale", region.first, "--timezone", region.second, "--log-level", "error", "--fetch-only",
            ).directory(dir).redirectErrorStream(true).apply {
                environment()["HOME"] = dir.absolutePath
                environment()["TMPDIR"] = dir.absolutePath
            }.start()
            proc.outputStream.close()
            // Drained so a chatty run never blocks on a full pipe.
            thread(isDaemon = true, name = "carbon-lantern-drain") { runCatching { proc.inputStream.use { s -> val b = ByteArray(4096); while (s.read(b) >= 0) Unit } } }
            val stopAt = System.nanoTime() + left
            while (!proc.waitAtMost(200, TimeUnit.MILLISECONDS)) {
                if (cancelled() || System.nanoTime() >= stopAt) { proc.kill(); break }
            }
        }
    }

    private class Found(val address: String, val rank: Int, val tag: String, val outbound: JSONObject, val location: JSONObject, val server: JSONObject?, val links: Map<String, Any>)

    private fun serversOf(dir: File, country: String): List<Found> {
        val config = JSONObject(File(dir, "config.json").readText())
        val servers = runCatching { JSONArray(File(dir, "servers.json").readText()) }.getOrNull()
        val locations = config.getJSONObject("outbound_locations")
        val outbounds = config.getJSONObject("options").getJSONArray("outbounds")
        return (0 until outbounds.length()).mapNotNull { i ->
            val out = outbounds.getJSONObject(i)
            val tag = out.optString("tag")
            val location = locations.optJSONObject(tag)?.takeIf { it.optString("country_code").equals(country, true) } ?: return@mapNotNull null
            Found(
                address = "${out.optString("server")}:${out.opt("server_port")}",
                rank = rankOf(out.optString("type"), tag),
                tag = tag, outbound = out, location = location,
                server = servers?.let { s -> (0 until s.length()).map { s.getJSONObject(it) }.firstOrNull { it.optString("tag") == tag } },
                links = PER_SERVER.mapNotNull { key -> config.optJSONObject(key)?.opt(tag)?.let { key to it } }.toMap(),
            )
        }
    }

    private fun write(dir: File, servers: List<Found>) {
        val file = File(dir, "config.json")
        val config = JSONObject(file.readText())
        config.getJSONObject("options").put("outbounds", JSONArray(servers.map { it.outbound }))
        config.put("outbound_locations", JSONObject().apply { servers.forEach { put(it.tag, it.location) } })
        for (key in PER_SERVER) if (config.has(key)) {
            config.put(key, JSONObject().apply { servers.forEach { s -> s.links[key]?.let { put(s.tag, it) } } })
        }
        file.writeText(config.toString())
        File(dir, "servers.json").writeText(JSONArray(servers.mapNotNull { it.server }).toString())
    }

    private fun copy(from: File, to: File): Boolean = runCatching {
        to.mkdirs()
        FILES.forEach { name ->
            val source = File(from, name)
            if (source.isFile) source.copyTo(File(to, name), overwrite = true) else File(to, name).delete()
        }
        // These remember the servers of an earlier list.
        listOf("lantern.cache", "nd_last_good.json").forEach { File(to, it).delete() }
        File(to, "config.json").isFile
    }.getOrDefault(false)

    private fun replace(from: File, to: File) {
        to.deleteRecursively()
        if (!copy(from, to)) to.deleteRecursively() else to.setLastModified(System.currentTimeMillis())
    }

    companion object {
        private val LOCK = Any()
        /** The countries the app lists. */
        private val COUNTRIES = listOf("DE", "NL", "SE", "IT", "GB", "US", "CA", "SG", "JP", "KR")
        private const val PARALLEL = 4
        private const val ROUNDS = 3
        private const val FETCH_S = 14L
        /** All fetching together; the engine's own wait and this stay under the start timeout. */
        private const val BUDGET_S = 32L
        private const val ENOUGH = 2
        private const val MOST = 5
        private const val KEEP_MS = 24 * 3600_000L
        private const val WEAK = 5

        private val FILES = listOf("config.json", "config_raw.json", "servers.json", "settings.json", "wg.key", "device_id.txt", "fronted_config.yaml.gz", "fronted_config.yaml.gz.http.json")
        private val PER_SERVER = listOf("bandit_url_overrides", "bandit_report_tokens")

        private val IRAN = "fa-IR" to "Asia/Tehran"
        private val CHINA = "zh-CN" to "Asia/Shanghai"
        private val EMIRATES = "ar-AE" to "Asia/Dubai"
        private val REGIONS = listOf(IRAN, "en-US" to "America/New_York", "en-SG" to "Asia/Singapore", "hi-IN" to "Asia/Kolkata", "en-CA" to "America/Toronto", "fr-FR" to "Europe/Paris")
        /** Where a country turned up most in forty lists (2026-12-22); Korea and Japan only here. */
        private val REGIONS_OF = mapOf(
            "KR" to listOf(CHINA, CHINA, CHINA, CHINA), "JP" to listOf(EMIRATES, CHINA, EMIRATES, CHINA),
            "SG" to listOf(CHINA, CHINA, EMIRATES), "US" to listOf(EMIRATES, EMIRATES),
        )

        /**
         * Lower is better. Plain Hysteria2 on Linode never answered on an Iranian mobile network
         * and the engine tried it first, by name; its Salamander kind ("hysteria2x") always did.
         */
        private fun rankOf(type: String, tag: String): Int = when {
            type == "hysteria2x" -> 0
            type == "vless" -> 1
            type == "shadowsocks" -> 2
            type == "samizdat" -> 3
            type == "hysteria2" && "linode" !in tag -> 2
            type == "vmess" -> 4
            else -> 9
        }

        fun deviceId(dir: File): String {
            val file = File(dir, "device_id.txt")
            runCatching { file.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.length == 16 } }.getOrNull()?.let { return it }
            val made = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            runCatching { dir.mkdirs(); file.writeText(made) }
            return made
        }
    }
}
