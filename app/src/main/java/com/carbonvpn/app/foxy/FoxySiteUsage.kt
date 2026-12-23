package com.carbonvpn.app.foxy

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Bytes one site used through Carbon Global, as shown on the usage screen. */
data class FoxySiteUsageEntry(
    val site: String,
    val uploaded: Long,
    val downloaded: Long,
    val lastSeenMs: Long
) {
    val total: Long get() = uploaded + downloaded
}

/**
 * Per-site data use of Carbon Global, counted at the local relay where every proxied
 * connection's destination is known. Hosts are folded into their site (`i.ytimg.com` and
 * `www.youtube.com` stay apart, `r3---sn-x.googlevideo.com` becomes `googlevideo.com`), kept in
 * memory, and written to [file] at most every [FLUSH_INTERVAL_MS] and when the relay stops.
 */
object FoxySiteUsage {
    private const val MAX_SITES = 400
    private const val FLUSH_INTERVAL_MS = 30_000L

    private class Counter {
        val up = AtomicLong()
        val down = AtomicLong()
        @Volatile var lastSeenMs = 0L
    }

    private val counters = ConcurrentHashMap<String, Counter>()
    private val dirty = AtomicBoolean(false)
    private val loaded = AtomicBoolean(false)
    private val lastFlushMs = AtomicLong(0L)
    private val _sinceMs = AtomicLong(System.currentTimeMillis())

    @Volatile private var file: File? = null

    private val _version = MutableStateFlow(0L)
    /** Changes whenever the totals were written; the usage screen re-reads on change. */
    val version: StateFlow<Long> = _version.asStateFlow()

    val countingSinceMs: Long get() = _sinceMs.get()

    fun attach(target: File) {
        file = target
        if (!loaded.compareAndSet(false, true)) return
        runCatching {
            if (!target.isFile) return@runCatching
            val root = JSONObject(target.readText())
            _sinceMs.set(root.optLong("since", System.currentTimeMillis()))
            val sites = root.optJSONArray("sites") ?: JSONArray()
            for (i in 0 until sites.length()) {
                val o = sites.optJSONObject(i) ?: continue
                val site = o.optString("site").takeIf { it.isNotBlank() } ?: continue
                val c = counters.getOrPut(site) { Counter() }
                c.up.addAndGet(o.optLong("up").coerceAtLeast(0L))
                c.down.addAndGet(o.optLong("down").coerceAtLeast(0L))
                c.lastSeenMs = maxOf(c.lastSeenMs, o.optLong("seen"))
            }
        }
    }

    /** Called from relay worker threads with byte deltas of one connection to [authority]. */
    fun record(authority: String, uploaded: Long, downloaded: Long) {
        if (uploaded <= 0L && downloaded <= 0L) return
        val site = siteOf(hostOf(authority)) ?: return
        val c = counters.getOrPut(site) { Counter() }
        if (uploaded > 0) c.up.addAndGet(uploaded)
        if (downloaded > 0) c.down.addAndGet(downloaded)
        c.lastSeenMs = System.currentTimeMillis()
        dirty.set(true)
        if (counters.size > MAX_SITES + 50) prune()
        val now = System.currentTimeMillis()
        val last = lastFlushMs.get()
        if (now - last >= FLUSH_INTERVAL_MS && lastFlushMs.compareAndSet(last, now)) flush()
    }

    fun snapshot(): List<FoxySiteUsageEntry> = counters.entries
        .map { (site, c) -> FoxySiteUsageEntry(site, c.up.get(), c.down.get(), c.lastSeenMs) }
        .sortedByDescending { it.total }

    fun reset() {
        counters.clear()
        _sinceMs.set(System.currentTimeMillis())
        dirty.set(true)
        flush()
    }

    @Synchronized
    fun flush() {
        if (!dirty.getAndSet(false)) return
        val target = file ?: return
        runCatching {
            val sites = JSONArray()
            snapshot().take(MAX_SITES).forEach { e ->
                sites.put(JSONObject().put("site", e.site).put("up", e.uploaded).put("down", e.downloaded).put("seen", e.lastSeenMs))
            }
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(JSONObject().put("since", _sinceMs.get()).put("sites", sites).toString())
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText())
                tmp.delete()
            }
        }
        _version.value = System.currentTimeMillis()
    }

    private fun prune() {
        val keep = snapshot().take(MAX_SITES).mapTo(HashSet()) { it.site }
        counters.keys.retainAll(keep)
    }

    /** `example.com:443` / `[2001:db8::1]:443` / `1.2.3.4:80` -> host without port or brackets. */
    fun hostOf(authority: String): String {
        val a = authority.trim()
        if (a.startsWith("[")) return a.substringAfter('[').substringBefore(']')
        val colons = a.count { it == ':' }
        return if (colons == 1) a.substringBefore(':') else a
    }

    private val SECOND_LEVEL = setOf(
        "co", "com", "net", "org", "gov", "edu", "ac", "or", "ne", "go", "gen", "id", "sch", "info", "biz"
    )

    /** Folds a host into the site a person would recognise; IP literals stay as they are. */
    fun siteOf(host: String): String? {
        val h = host.trim().trimEnd('.').lowercase()
        if (h.isEmpty()) return null
        if (h.contains(':') || h.all { it.isDigit() || it == '.' }) return h
        val labels = h.split('.').filter { it.isNotEmpty() }
        if (labels.size <= 2) return labels.joinToString(".")
        val tld = labels.last()
        val second = labels[labels.size - 2]
        val take = if (tld.length == 2 && second in SECOND_LEVEL) 3 else 2
        return labels.takeLast(take).joinToString(".")
    }
}
