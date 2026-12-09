// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
package dev.cluvex.zedsecure.ui.components

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf

/** Back action of the current settings sub-page; null on a top-level page. */
val LocalPageBack: ProvidableCompositionLocal<(() -> Unit)?> = compositionLocalOf { null }
