package com.carbonvpn.app.ui.settings

import com.carbonvpn.app.domain.model.ConnectButtonStyle
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.connect_style_bar
import com.carbonvpn.app.shared.resources.connect_style_hero
import com.carbonvpn.app.shared.resources.connect_style_icon
import com.carbonvpn.app.shared.resources.connect_style_pill
import com.carbonvpn.app.shared.resources.connect_style_ring
import com.carbonvpn.app.shared.resources.connect_style_switch
import org.jetbrains.compose.resources.StringResource

fun ConnectButtonStyle.labelRes(): StringResource = when (this) {
    ConnectButtonStyle.Pill -> Res.string.connect_style_pill
    ConnectButtonStyle.Hero -> Res.string.connect_style_hero
    ConnectButtonStyle.Ring -> Res.string.connect_style_ring
    ConnectButtonStyle.Bar -> Res.string.connect_style_bar
    ConnectButtonStyle.Icon -> Res.string.connect_style_icon
    ConnectButtonStyle.Switch -> Res.string.connect_style_switch
}
