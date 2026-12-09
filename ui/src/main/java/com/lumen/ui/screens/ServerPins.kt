package com.lumen.ui.screens

import androidx.compose.runtime.compositionLocalOf

/**
 * Servers the user pinned to the top of the list. Provided once at the app root so every
 * server card (grid, list, glass) can offer "Pin to top" without threading a callback through
 * each screen.
 */
class ServerPins(val ids: Set<String>, val toggle: (String) -> Unit) {
    fun isPinned(id: String) = id in ids
}

val LocalServerPins = compositionLocalOf { ServerPins(emptySet()) {} }

internal fun pinMenuLabel(pinned: Boolean, localeCode: String): String = when {
    localeCode == "fa" && pinned -> "برداشتن سنجاق"
    localeCode == "fa" -> "سنجاق به بالا"
    localeCode == "ru" && pinned -> "Открепить"
    localeCode == "ru" -> "Закрепить сверху"
    localeCode == "zh" && pinned -> "取消置顶"
    localeCode == "zh" -> "置顶"
    pinned -> "Unpin"
    else -> "Pin to top"
}
