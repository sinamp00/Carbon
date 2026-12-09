package com.lumen.ui.components

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.lumen.ui.screens.ThemePreset

/**
 * Optional photo-quality theme logos supplied by the app owner.
 *
 * Drop a PNG/WebP into app/src/main/res/drawable-nodpi/ with one of these names and the app shows
 * it instead of the hand-drawn vector emblem:
 *  - theme_logo_barcelona.png  (Barcelona theme)
 *  - theme_logo_gta_vi.png     (GTA VI theme)
 * Missing files simply fall back to the vector emblem.
 */
object ThemeLogoImages {
    const val BARCELONA = "theme_logo_barcelona"
    const val GTA_VI = "theme_logo_gta_vi"
}

@SuppressLint("DiscouragedApi") // the files are optional, so they cannot be referenced via R
@Composable
fun themeLogoPainter(preset: ThemePreset, barcaActive: Boolean = true, gtaActive: Boolean = true): Painter? {
    val name = when {
        preset == ThemePreset.BARCELONA && barcaActive -> ThemeLogoImages.BARCELONA
        preset == ThemePreset.GTA_VI && gtaActive -> ThemeLogoImages.GTA_VI
        else -> return null
    }
    val context = LocalContext.current
    val id = remember(name) { context.resources.getIdentifier(name, "drawable", context.packageName) }
    return if (id != 0) painterResource(id) else null
}
