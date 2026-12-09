// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
package dev.cluvex.zedsecure.ui.format

private const val LRI = '\u2066'
private const val PDI = '\u2069'

fun ltrIsolate(text: String): String = if (text.isEmpty()) text else "$LRI$text$PDI"

fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "%d B".format(0)
    bytes < 1_024 -> "%d B".format(bytes)
    bytes < 1_048_576 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1_073_741_824 -> "%.1f MB".format(bytes / 1_048_576.0)
    else -> "%.2f GB".format(bytes / 1_073_741_824.0)
}
