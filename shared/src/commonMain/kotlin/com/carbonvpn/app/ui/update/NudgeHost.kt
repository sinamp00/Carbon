@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.carbonvpn.app.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import com.carbonvpn.app.ui.theme.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carbonvpn.app.core.VpnManager
import com.carbonvpn.app.data.update.Distribution
import com.carbonvpn.app.data.update.NudgePolicy
import com.carbonvpn.app.data.update.UpdateChecker
import com.carbonvpn.app.data.update.UpdateInfo
import com.carbonvpn.app.domain.model.AppSettings
import com.carbonvpn.app.domain.model.ConnectionState
import com.carbonvpn.app.platform.AppInfo
import com.carbonvpn.app.platform.currentTimeMillis
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.*
import kotlinx.coroutines.launch
import com.carbonvpn.app.ui.platform.LocalPlatform
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import com.carbonvpn.app.ui.platform.appVerticalScroll

@Composable
fun NudgeHost(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
) {
    val platform = LocalPlatform.current
    val status by VpnManager.status.collectAsStateWithLifecycle()
    val busy = status.state == ConnectionState.Connecting ||
        status.state == ConnectionState.Reconnecting ||
        status.state == ConnectionState.Disconnecting

    var pendingUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var showRate by remember { mutableStateOf(false) }

    LaunchedEffect(settings.lastUpdateCheckMs) {
        val now = currentTimeMillis()
        if (settings.lastUpdateCheckMs == 0L) {
            onUpdateSettings { it.copy(lastUpdateCheckMs = now) }
            return@LaunchedEffect
        }
        if (now - settings.lastUpdateCheckMs < NudgePolicy.UPDATE_CHECK_INTERVAL_MS) return@LaunchedEffect

        onUpdateSettings { it.copy(lastUpdateCheckMs = now) }
        val socks = if (VpnManager.status.value.state == ConnectionState.Connected) {
            VpnManager.activeSocksPort
        } else {
            null
        }
        val info = UpdateChecker.fetchLatest(
            platform.distribution,
            platform.deviceAbis,
            socks,
            settings.language.tag ?: "en",
        ) ?: return@LaunchedEffect
        if (UpdateChecker.compareVersions(info.versionName, AppInfo.versionName) <= 0) return@LaunchedEffect
        val snoozed = info.versionName == settings.dismissedUpdateVersion &&
            now - settings.dismissedUpdateAtMs < NudgePolicy.UPDATE_DISMISS_SNOOZE_MS
        if (!snoozed) pendingUpdate = info
    }

    LaunchedEffect(settings.successfulConnections, settings.ratePromptLastShownMs) {
        if (platform.distribution != Distribution.PlayStore) return@LaunchedEffect
        if (settings.rateNeverAsk) return@LaunchedEffect
        if (settings.successfulConnections < NudgePolicy.RATE_MIN_CONNECTIONS) return@LaunchedEffect
        val now = currentTimeMillis()
        if (now - settings.ratePromptLastShownMs < NudgePolicy.RATE_INTERVAL_MS) return@LaunchedEffect
        showRate = true
        onUpdateSettings { it.copy(ratePromptLastShownMs = now) }
    }

    // Many never learn that the servers abroad wait for a free account: said once the VPN has
    // worked, and once more some days later.
    val mozilla by com.carbonvpn.app.ui.carbon.CarbonGlobal.state.collectAsStateWithLifecycle()
    var offerMozilla by remember { mutableStateOf(false) }
    LaunchedEffect(status.state, mozilla.known, mozilla.signedIn) {
        if (platform.isComputer || !mozilla.known || mozilla.signedIn || status.state != ConnectionState.Connected) {
            offerMozilla = false
            return@LaunchedEffect
        }
        if (settings.mozillaOffers >= 2 || currentTimeMillis() - settings.mozillaOfferedAtMs < 4 * 86_400_000L) return@LaunchedEffect
        kotlinx.coroutines.delay(4_000)
        offerMozilla = true
        onUpdateSettings { it.copy(mozillaOffers = it.mozillaOffers + 1, mozillaOfferedAtMs = currentTimeMillis()) }
    }
    if (offerMozilla && pendingUpdate == null && !showRate) {
        // Cloudflare lets these out in the country they came from; the others are abroad already.
        val stays = status.serverName in setOf("Turbo", "Python", "Dual Tunnel", "QUIC", "WireGuard")
        com.carbonvpn.app.ui.carbon.MozillaOffer(abroad = !stays) { offerMozilla = false }
    }

    // One request for a star, ever: after a few connections that worked, and not on top of another offer.
    var askStar by remember { mutableStateOf(false) }
    LaunchedEffect(status.state, settings.successfulConnections) {
        if (platform.isComputer || platform.distribution != Distribution.GitHub || settings.starAskedAtMs != 0L) return@LaunchedEffect
        if (status.state != ConnectionState.Connected || settings.successfulConnections < NudgePolicy.STAR_MIN_CONNECTIONS) return@LaunchedEffect
        if (currentTimeMillis() - settings.mozillaOfferedAtMs < NudgePolicy.STAR_AFTER_OFFER_MS) return@LaunchedEffect
        kotlinx.coroutines.delay(12_000)
        if (pendingUpdate != null || showRate || offerMozilla) return@LaunchedEffect
        askStar = true
        onUpdateSettings { it.copy(starAskedAtMs = currentTimeMillis()) }
    }
    if (askStar && pendingUpdate == null) {
        com.carbonvpn.app.ui.settings.StarRequest { askStar = false }
    }

    val update = pendingUpdate
    if (update != null && !busy) {
        UpdateDialog(
            info = update,
            onDismiss = {
                pendingUpdate = null
                onUpdateSettings {
                    it.copy(
                        dismissedUpdateVersion = update.versionName,
                        dismissedUpdateAtMs = currentTimeMillis(),
                    )
                }
            },
        )
    }

    if (showRate && !busy && pendingUpdate == null) {
        RateDialog(
            onDismiss = { showRate = false },
            onNever = {
                showRate = false
                onUpdateSettings { it.copy(rateNeverAsk = true) }
            },
        )
    }
}

@Composable
private fun RateDialog(onDismiss: () -> Unit, onNever: () -> Unit) {
    val platform = LocalPlatform.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(5) {
                    Icon(
                        painterResource(Res.drawable.ic_star),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
        title = { Text(stringResource(Res.string.rate_prompt_title)) },
        text = { Text(stringResource(Res.string.rate_prompt_body)) },
        confirmButton = {
            Button(onClick = { platform.openStorePage(); onDismiss() }) {
                Text(stringResource(Res.string.rate_action_rate))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onNever) { Text(stringResource(Res.string.rate_action_never)) }
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.rate_action_later)) }
            }
        },
    )
}

@Composable
fun ManualUpdateCheckHost(
    settings: AppSettings,
    trigger: Int,
    onFinished: () -> Unit,
) {
    val platform = LocalPlatform.current
    var found by remember { mutableStateOf<UpdateInfo?>(null) }
    val upToDate = stringResource(Res.string.update_up_to_date)
    val failed = stringResource(Res.string.update_check_failed)

    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        val socks = if (VpnManager.status.value.state == ConnectionState.Connected) {
            VpnManager.activeSocksPort
        } else {
            null
        }
        val info = UpdateChecker.fetchLatest(
            platform.distribution,
            platform.deviceAbis,
            socks,
            settings.language.tag ?: "en",
        )
        when {
            info == null -> platform.toast(failed)
            UpdateChecker.compareVersions(info.versionName, AppInfo.versionName) > 0 -> found = info
            else -> platform.toast(upToDate)
        }
        onFinished()
    }

    found?.let { UpdateDialog(info = it, onDismiss = { found = null }) }
}
