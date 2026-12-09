// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
package dev.cluvex.zedsecure.ui.platform

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Suppress("UNUSED_PARAMETER")
fun Modifier.appVerticalScroll(state: ScrollState, barPadding: PaddingValues = PaddingValues(0.dp)): Modifier =
    verticalScroll(state)
