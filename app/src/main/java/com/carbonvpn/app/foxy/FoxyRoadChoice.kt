package com.carbonvpn.app.foxy

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Which connections take the fast road ([FoxyFastPath]) while there is one.
 *
 * It carries ten times as much on a line that slows Mozilla down, but it is the longer way: a new
 * connection opens in 0.65 s on it and in 0.3 s on the ordinary one (Irancell 5G, 2026-12-23). So
 * places known to send little, which is most of what a phone talks to, keep to the short way, and
 * the rest go fast. What a place is like is learnt from what it sent, and forgotten with the app.
 */
internal object FoxyRoadChoice {
    /** The person asked for the fast road always. */
    @Volatile var everything = false

    /** Called when a connection turns out to be a big download. */
    @Volatile var onHeavy: (() -> Unit)? = null

    private const val HEAVY_BYTES = 1_500_000L
    private const val LIGHT_BYTES = 400_000L
    private const val MOST_PLACES = 4_000

    private const val UPLOAD_BYTES = 700_000L
    private const val UPLOADS_FOR_MS = 10 * 60_000L

    private val light = ConcurrentHashMap<String, Boolean>()
    private val uploaders = ConcurrentHashMap<String, Long>()

    /** Where phones send their photos, videos and files; other places are learnt from what they are sent. */
    private val UPLOAD_NAMES = listOf(
        "upload", "rupload.", "mmg.whatsapp.net", "media.whatsapp", "photosdata-pa.googleapis.com", "content.dropboxapi.com",
        "ooklaserver.net", "speed.cloudflare.com",
    )

    fun wantsFast(authority: String): Boolean = everything || light[place(authority)] != true || uploads(authority)

    /** Whether big uploads go there now. Other places, Telegram's for one, get it only for a while after one. */
    fun uploads(authority: String): Boolean {
        val name = place(authority)
        return System.currentTimeMillis() - (uploaders[name] ?: 0L) < UPLOADS_FOR_MS || UPLOAD_NAMES.any { it in name }
    }

    private fun place(authority: String): String = authority.substringBeforeLast(':').lowercase()

    /** Counts what one connection carries, both ways. */
    class Weight(authority: String) {
        private val name = place(authority)
        private val bytes = AtomicLong()
        private val up = AtomicLong()

        fun sent(n: Int) {
            val after = up.addAndGet(n.toLong())
            if (after - n < UPLOAD_BYTES && after >= UPLOAD_BYTES) {
                if (uploaders.size >= MOST_PLACES) uploaders.clear()
                uploaders[name] = System.currentTimeMillis()
            }
            add(n)
        }

        fun add(n: Int) {
            val after = bytes.addAndGet(n.toLong())
            if (after - n < HEAVY_BYTES && after >= HEAVY_BYTES) { remember(name, false); onHeavy?.invoke() }
        }

        /** Small answers make a place light, unless something big came from it before. */
        fun ended() { if (bytes.get() in 1 until LIGHT_BYTES && light[name] == null) remember(name, true) }
    }

    private fun remember(name: String, small: Boolean) {
        if (light.size >= MOST_PLACES) light.clear()
        light[name] = small
    }
}
