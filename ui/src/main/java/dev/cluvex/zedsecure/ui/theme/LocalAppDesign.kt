// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
package dev.cluvex.zedsecure.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import dev.cluvex.zedsecure.domain.model.AppDesign

/** Provided by Carbon's theme: Glass when the user picked the Liquid Glass design. */
val LocalAppDesign = staticCompositionLocalOf { AppDesign.Old }
