// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
// Minimal stand-in for Compose Multiplatform resources so ZedSecure's Glass sources build in
// Carbon's Android-only module: strings come from the copied ZedSecure tables in Carbon's language.
package org.jetbrains.compose.resources

import androidx.compose.runtime.Composable
import com.lumen.ui.screens.LocalStrings
import dev.cluvex.zedsecure.shared.resources.GlassStringTable

class StringResource(val key: String)

@Composable
fun stringResource(resource: StringResource, vararg formatArgs: Any): String {
    val lang = when (val code = LocalStrings.current.localeCode) { "fa", "ru", "zh" -> code; else -> "en" }
    val raw = GlassStringTable[lang]?.get(resource.key) ?: GlassStringTable["en"]?.get(resource.key) ?: resource.key
    return if (formatArgs.isEmpty()) raw else String.format(raw, *formatArgs)
}
