package com.carbonvpn.app.data

import android.content.Context
import java.io.File

/**
 * Settings, servers and keys kept under the app's former names, moved to today's before anything
 * opens them. Files are renamed, never copied, so nothing is lost if this is cut short: the next
 * start goes on where it stopped.
 */
object OldNames {
    private val MOVED = mapOf(
        "zed_configs" to "carbon_configs",
        "zed_settings" to "carbon_settings",
        "zed_ssh_keys" to "carbon_ssh_keys",
        "zed_local_secrets" to "carbon_local_secrets",
        "zed_geo_seed" to "carbon_geo_seed",
        "lumen_prefs" to "carbon_prefs",
    )

    fun move(context: Context) {
        val data = File(context.applicationInfo.dataDir)
        val prefs = File(data, "shared_prefs")
        val values = File(data, "files/kv")
        for ((old, new) in MOVED) {
            rename(File(prefs, "$old.xml"), File(prefs, "$new.xml"))
            // Android's own copy of a half-written file: it wins over the file when present.
            rename(File(prefs, "$old.xml.bak"), File(prefs, "$new.xml.bak"))
            rename(File(values, old), File(values, new))
        }
    }

    private fun rename(from: File, to: File) {
        if (from.exists() && !to.exists()) runCatching { from.renameTo(to) }
    }
}
