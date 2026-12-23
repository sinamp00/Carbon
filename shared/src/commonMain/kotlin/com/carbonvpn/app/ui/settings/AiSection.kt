package com.carbonvpn.app.ui.settings

import com.carbonvpn.app.domain.ai.AiAppBridge
import com.carbonvpn.app.domain.ai.AiSettings

data class AiSection(
    val settings: AiSettings,
    val onUpdate: (AiSettings) -> Unit,
    val bridge: AiAppBridge,
    val onOpenUrl: (String) -> Unit,

    val languageName: String,
    val languageNative: String,

    val platform: String,
    val appVersion: String,
)
