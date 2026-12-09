package com.lumen.app.update

import com.lumen.ui.screens.CarbonAnnouncement
import com.lumen.ui.screens.CarbonAnnouncementLevel
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

internal sealed interface AnnouncementFetchResult {
    data class Active(val announcement: CarbonAnnouncement) : AnnouncementFetchResult
    data object Inactive : AnnouncementFetchResult
    data object Unreachable : AnnouncementFetchResult
}

/**
 * Fetches live service announcements published in the sinamp00/Carbon GitHub repository.
 * Tries GitHub Pages, raw GitHub, and jsDelivr mirrors so carrier SNI filtering on a
 * single domain does not block outage notices.
 */
internal object GitHubAnnouncementClient {
    const val MIN_REFRESH_INTERVAL_MS = 2L * 60L * 1000L

    private val ENDPOINTS = listOf(
        "https://raw.githubusercontent.com/sinamp00/Carbon/main/announcement.json",
        "https://sinamp00.github.io/Carbon/announcement.json",
        "https://raw.githubusercontent.com/sinamp00/Carbon/main/docs/announcement.json",
        "https://cdn.jsdelivr.net/gh/sinamp00/Carbon@main/announcement.json"
    )

    fun fetch(): AnnouncementFetchResult {
        val cacheBuster = System.currentTimeMillis() / 60_000L
        var gotHttp404All = true
        var anyHttpResponse = false

        for (baseUrl in ENDPOINTS) {
            val separator = if ('?' in baseUrl) '&' else '?'
            val fullUrl = if (baseUrl.contains("jsdelivr.net")) baseUrl else "$baseUrl${separator}cb=$cacheBuster"
            val connection = runCatching { URL(fullUrl).openConnection() as HttpURLConnection }.getOrNull() ?: continue
            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 4_000
                connection.readTimeout = 4_500
                connection.useCaches = false
                connection.setRequestProperty("Cache-Control", "no-cache")
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", "Carbon-Android-Announcement")
                val code = connection.responseCode
                anyHttpResponse = true
                if (code == 404) {
                    continue
                }
                gotHttp404All = false
                if (code !in 200..299) {
                    continue
                }
                val body = readBoundedUtf8(connection.inputStream, 32_768)
                val trimmed = body.trim()
                // ISP block pages often return HTTP 200 HTML; keep trying fallback mirrors
                // instead of treating non-JSON garbage as an authoritative Inactive notice.
                if (!trimmed.startsWith("{") || runCatching { JSONObject(trimmed) }.isFailure) {
                    continue
                }
                val parsed = parseJson(trimmed) ?: return AnnouncementFetchResult.Inactive
                return AnnouncementFetchResult.Active(parsed)
            } catch (_: Exception) {
                gotHttp404All = false
            } finally {
                runCatching { connection.disconnect() }
            }
        }
        return if (anyHttpResponse && gotHttp404All) {
            AnnouncementFetchResult.Inactive
        } else {
            AnnouncementFetchResult.Unreachable
        }
    }

    private fun readBoundedUtf8(input: java.io.InputStream, maxBytes: Int): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(2048)
        input.use { stream ->
            var remaining = maxBytes
            while (remaining > 0) {
                val read = stream.read(buf, 0, minOf(buf.size, remaining))
                if (read <= 0) break
                out.write(buf, 0, read)
                remaining -= read
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    internal fun parseJson(raw: String): CarbonAnnouncement? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
        val json = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null

        val fallbackMsg = json.optString("message").trim()
            .ifEmpty { json.optString("text").trim() }
            .ifEmpty { json.optString("body").trim() }
        val msgFa = json.optString("message_fa").trim().ifEmpty { fallbackMsg }
        val msgEn = json.optString("message_en").trim().ifEmpty { fallbackMsg.ifEmpty { msgFa } }
        val resolvedFa = msgFa.ifEmpty { msgEn }

        val active = if (json.has("active")) {
            json.optBoolean("active", false)
        } else if (json.has("enabled")) {
            json.optBoolean("enabled", false)
        } else {
            resolvedFa.isNotEmpty()
        }
        if (!active || resolvedFa.isBlank()) return null

        val titleFallback = json.optString("title").trim()
        val titleFa = json.optString("title_fa").trim()
            .ifEmpty { titleFallback }
            .ifEmpty { "اطلاعیه کربن" }
        val titleEn = json.optString("title_en").trim()
            .ifEmpty { titleFallback }
            .ifEmpty { "Carbon Notice" }

        val level = when (json.optString("level", json.optString("severity", "warning")).trim().lowercase()) {
            "critical", "error", "urgent", "danger" -> CarbonAnnouncementLevel.CRITICAL
            "info", "normal" -> CarbonAnnouncementLevel.INFO
            else -> CarbonAnnouncementLevel.WARNING
        }

        val actionUrl = json.optString("action_url", json.optString("url", "")).trim()
            .takeIf { it.startsWith("https://") || it.startsWith("http://") }
            .orEmpty()
        val actionLabelFa = json.optString("action_label_fa", json.optString("action_label", "")).trim()
        val actionLabelEn = json.optString("action_label_en", json.optString("action_label", "")).trim()

        val explicitId = json.optString("id").trim()
        val id = explicitId.ifEmpty { stableHash("$titleFa|$resolvedFa|$msgEn") }

        return CarbonAnnouncement(
            id = id,
            level = level,
            titleFa = titleFa.take(120),
            messageFa = resolvedFa.take(1_200),
            titleEn = titleEn.take(120),
            messageEn = msgEn.ifEmpty { resolvedFa }.take(1_200),
            actionLabelFa = actionLabelFa.take(48),
            actionLabelEn = actionLabelEn.take(48),
            actionUrl = actionUrl.take(512)
        )
    }

    private fun stableHash(text: String): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        digest.take(8).joinToString("") { "%02x".format(it) }
    }.getOrDefault(text.hashCode().toUInt().toString(16))
}
