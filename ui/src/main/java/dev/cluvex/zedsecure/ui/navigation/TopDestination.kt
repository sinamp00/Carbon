// Carbon adapter for ZedSecure's Glass tab bar (AGPL-3.0, see LICENSE and NOTICE).
// ZedSecure's own navigation model is replaced by Carbon's four tabs; the extra
// destinations are kept so the original icon mapping stays unchanged.
package dev.cluvex.zedsecure.ui.navigation

import androidx.compose.runtime.Composable
import com.lumen.ui.screens.LocalStrings
import com.lumen.ui.screens.NetworkInfoText

enum class TopDestination(val route: String) {
    Home("dashboard"),
    Servers("servers"),
    Subscriptions("subscriptions"),
    Vault("vault"),
    SpeedTest("speedtest"),
    Map("network"),
    Logs("logs"),
    Routing("routing"),
    Apps("apps"),
    Settings("settings");

    companion object {
        fun fromRoute(route: String): TopDestination = entries.firstOrNull { it.route == route } ?: Home
    }
}

/** Localised tab label from Carbon's strings. */
@Composable
fun TopDestination.label(): String {
    val s = LocalStrings.current
    return when (this) {
        TopDestination.Home -> s.home
        TopDestination.Servers -> s.servers
        TopDestination.Map -> NetworkInfoText.TITLE.inLanguage(s.localeCode)
        TopDestination.Settings -> s.settings
        TopDestination.Logs -> s.logs
        TopDestination.Routing -> s.routing
        else -> name
    }
}
