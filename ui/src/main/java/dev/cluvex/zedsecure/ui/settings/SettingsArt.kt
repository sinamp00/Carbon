// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
package dev.cluvex.zedsecure.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable

/** Settings badge key; GlassArtBadge maps the key to ZedSecure's colour and glyph. */
@Immutable
class SettingsArt(val key: String, @DrawableRes val icon: Int? = null)
