package com.lumen.app.update

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

internal data class AndroidRelease(
    val tag: String,
    val version: String,
    val releaseUrl: String,
    val apkName: String?,
    val apkUrl: String?
)

internal data class AndroidUpdateState(
    val isChecking: Boolean = false,
    val latest: AndroidRelease? = null,
    val updateAvailable: Boolean = false,
    val error: String? = null,
    val checked: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Int? = null,
    val downloadedApkPath: String? = null,
    val installRequestId: Long = 0L
)

internal object AndroidUpdateChecker {
    const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    const val RELEASES_API =
        "https://api.github.com/repos/sinamp00/Carbon/releases?per_page=100"

    fun isAutoCheckDue(nowMs: Long, lastCheckMs: Long): Boolean =
        lastCheckMs <= 0L || nowMs - lastCheckMs >= AUTO_CHECK_INTERVAL_MS

    fun fetch(supportedAbis: List<String>): AndroidRelease {
        val connection = URL(RELEASES_API).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "Carbon-Android-Updater")
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("GitHub returned HTTP $status")
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return selectLatest(body, supportedAbis)
                ?: throw IllegalStateException("No published Android release was found")
        } finally {
            connection.disconnect()
        }
    }

    fun selectLatest(json: String, supportedAbis: List<String>): AndroidRelease? {
        val releases = JSONArray(json)
        return buildList {
            for (index in 0 until releases.length()) {
                val release = releases.optJSONObject(index) ?: continue
                if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
                val tag = release.optString("tag_name").trim()
                val version = androidVersionFromTag(tag) ?: continue
                val assets = release.optJSONArray("assets") ?: JSONArray()
                val apk = selectApkAsset(
                    buildList {
                        for (assetIndex in 0 until assets.length()) {
                            val asset = assets.optJSONObject(assetIndex) ?: continue
                            val name = asset.optString("name").trim()
                            val url = asset.optString("browser_download_url").trim()
                            if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                                add(name to url)
                            }
                        }
                    },
                    supportedAbis
                )
                if (apk == null) continue
                add(
                    AndroidRelease(
                        tag = tag,
                        version = version,
                        releaseUrl = release.optString("html_url").trim(),
                        apkName = apk.first,
                        apkUrl = apk.second
                    )
                )
            }
        }.maxWithOrNull { left, right -> compareVersions(left.version, right.version) }
    }

    fun isNewer(candidate: String, current: String): Boolean =
        compareVersions(candidate, current) > 0

    internal fun androidVersionFromTag(tag: String): String? {
        val cleaned = tag.trim()
            .replace(Regex("^(?:android|carbon|release)[-_/]", RegexOption.IGNORE_CASE), "")
            .removePrefix("v")
            .removePrefix("V")
            .trim()
        return cleaned.takeIf { VERSION.matches(it) }
    }

    internal fun selectApkAsset(
        assets: List<Pair<String, String>>,
        supportedAbis: List<String>
    ): Pair<String, String>? {
        if (assets.isEmpty()) return null
        val normalizedAbis = supportedAbis.map { it.lowercase(Locale.US) }
        normalizedAbis.forEach { abi ->
            val tokenRegex = Regex("(^|[^a-z0-9_])${Regex.escape(abi)}($|[^a-z0-9_])")
            assets.firstOrNull { (name, _) ->
                tokenRegex.containsMatchIn(name.lowercase(Locale.US))
            }?.let { return it }
        }
        val knownAbis = listOf("armeabi-v7a", "arm64-v8a", "x86_64", "x86")
        return assets.firstOrNull { (name, _) ->
            name.contains("universal", ignoreCase = true)
        } ?: assets.firstOrNull { (name, _) ->
            val lower = name.lowercase(Locale.US)
            knownAbis.none { lower.contains(it) }
        }
    }

    internal fun compareVersions(left: String, right: String): Int {
        val (lCore, lPre) = splitVersion(left)
        val (rCore, rPre) = splitVersion(right)
        val count = maxOf(lCore.size, rCore.size)
        for (index in 0 until count) {
            val compared = (lCore.getOrElse(index) { 0 }).compareTo(rCore.getOrElse(index) { 0 })
            if (compared != 0) return compared
        }
        return when {
            lPre == rPre -> 0
            lPre.isEmpty() -> 1
            rPre.isEmpty() -> -1
            else -> comparePreRelease(lPre, rPre)
        }
    }

    private fun splitVersion(value: String): Pair<List<Int>, List<String>> {
        val cleaned = value.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        val dashIndex = cleaned.indexOf('-')
        val coreRaw = if (dashIndex >= 0) cleaned.substring(0, dashIndex) else cleaned
        val preRaw = if (dashIndex >= 0) cleaned.substring(dashIndex + 1).trim() else ""
        val core = VERSION_PART.findAll(coreRaw).map { it.value.toIntOrNull() ?: 0 }.toList()
        val pre = if (preRaw.isBlank()) emptyList() else preRaw.split('.').map(String::trim)
        return core to pre
    }

    private fun comparePreRelease(left: List<String>, right: List<String>): Int {
        val count = maxOf(left.size, right.size)
        for (index in 0 until count) {
            if (index >= left.size) return -1
            if (index >= right.size) return 1
            val a = left[index]
            val b = right[index]
            val aNum = a.toIntOrNull()
            val bNum = b.toIntOrNull()
            val cmp = when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1
                bNum != null -> 1
                else -> a.compareTo(b)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    private val VERSION = Regex("^\\d+(?:\\.\\d+){0,3}(?:[-+][0-9A-Za-z.-]+)?$")
    private val VERSION_PART = Regex("\\d+")
}
