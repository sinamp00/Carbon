package com.lumen.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import dev.cluvex.zedsecure.ui.glass.sheetOpaque
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ui.components.Motif
import com.lumen.ui.components.expressiveShape
import com.lumen.ui.theme.IosEmoji
import com.lumen.ui.theme.LumenMono
import com.lumen.ui.theme.expressivePalette
import java.util.Locale
import kotlin.math.roundToInt

@Immutable
data class FoxyServerUi(
    val host: String,
    val hostname: String,
    val port: Int,
    val countryCode: String,
    val countryName: String,
    val cityCode: String,
    val cityName: String
)

@Immutable
data class FoxyCityUi(
    val code: String,
    val name: String,
    val hosts: List<FoxyServerUi>,
    val pingMs: Int? = null,
    val isPinging: Boolean = false
)

@Immutable
data class FoxyCountryUi(
    val code: String,
    val name: String,
    val cities: List<FoxyCityUi>
)

@Immutable
data class FoxyUiState(
    val isHydrated: Boolean = false,
    val signedIn: Boolean = false,
    val email: String? = null,
    val quotaRemainingBytes: Long? = null,
    val quotaMaxBytes: Long? = null,
    val isUnlimitedQuota: Boolean = false,
    val isRefreshingAccount: Boolean = false,
    val isSyncingConfig: Boolean = false,
    val isLoadingServers: Boolean = false,
    val configVersion: Int = 3,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val countries: List<FoxyCountryUi> = emptyList(),
    val selectedCountryCode: String = "",
    val selectedCityCode: String = "",
    val selectedHost: String = "",
    val selectedHostname: String = "",
    val selectedPort: Int = 2499,
    val isCarbonFoxyActive: Boolean = false,
    // Settings snapshot rendered directly
    val relayerProvider: String = "AUTOMATIC",
    val customRelayerUrl: String = "",
    val relayerFailoverEnabled: Boolean = true,
    val relayedEndpoints: Set<String> = emptySet(),
    val dnsProvider: String = "CLOUDFLARE",
    val customDohUrl: String = "",
    val bootstrapDnsProvider: String = "ALIDNS",
    val customBootstrapDohUrl: String = "",
    val tlsFragmentMode: String = "OFF",
    val fragmentFallbackDelayMs: Int = 300,
    val utlsFingerprint: String = "firefox",
    val httpVersion: String = "HTTP_2",
    val ipMode: String = "DUAL_STACK",
    val customEdgeAddress: String = "",
    val mtu: Int = 1280,
    val bypassLocalNetwork: Boolean = true,
    val localProxyEnabled: Boolean = false,
    val localProxyPort: Int = 10808,
    val latencyProbeUrl: String = "https://www.gstatic.com/generate_204",
    val upstreamProxyEnabled: Boolean = false,
    val upstreamProxyType: String = "SOCKS5",
    val upstreamProxyHost: String = "",
    val upstreamProxyPort: Int = 1080,
    val upstreamProxyUsername: String = "",
    val upstreamProxyPassword: String = ""
)

@Immutable
data class FoxyUiCallbacks(
    val onBack: () -> Unit,
    val onOpenBrowserLogin: () -> Unit,
    val onRefreshAccount: () -> Unit,
    val onSignOut: () -> Unit,
    val onSyncRemoteConfig: () -> Unit,
    val onRefreshServers: () -> Unit,
    val onPingAllCities: () -> Unit,
    val onPingCity: (countryCode: String, cityCode: String) -> Unit,
    val onSelectBestServer: () -> Unit,
    val onSelectCity: (countryCode: String, cityCode: String) -> Unit,
    val onActivateInCarbon: () -> Unit,
    val onUpdateRelayer: (provider: String, customUrl: String, failover: Boolean, endpoints: Set<String>) -> Unit,
    val onUpdateDns: (provider: String, customUrl: String) -> Unit,
    val onUpdateBootstrapDns: (provider: String, customUrl: String) -> Unit,
    val onUpdateTlsFragment: (mode: String, delayMs: Int) -> Unit,
    val onUpdateUtls: (fingerprint: String) -> Unit,
    val onUpdateHttpVersion: (version: String) -> Unit,
    val onUpdateIpMode: (mode: String) -> Unit,
    val onUpdateCustomEdge: (address: String) -> Unit,
    val onUpdateMtu: (mtu: Int) -> Unit,
    val onToggleBypassLan: (Boolean) -> Unit,
    val onUpdateLocalProxy: (enabled: Boolean, port: Int) -> Unit,
    val onUpdateLatencyProbeUrl: (url: String) -> Unit,
    val onUpdateUpstreamProxy: (enabled: Boolean, type: String, host: String, port: Int, user: String, pass: String) -> Unit
)

private enum class MozillaDialogKind {
    NONE,
    SIGN_OUT,
    RELAYER,
    DNS,
    BOOTSTRAP_DNS,
    TLS_FRAGMENT,
    UTLS,
    HTTP_VERSION,
    IP_MODE,
    CUSTOM_EDGE,
    MTU,
    LOCAL_PROXY,
    LATENCY_PROBE,
    UPSTREAM_PROXY
}

/**
 * Bespoke Carbon-styled Mozilla settings embedded cleanly inside [SettingsScreen].
 * All server selection and latency probing live inline in the Servers tab.
 */
@Composable
internal fun MozillaSettingsSection(
    state: FoxyUiState,
    callbacks: FoxyUiCallbacks,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val isFa = s.localeCode == "fa"
    val art = expressivePalette()
    var activeDialog by remember { mutableStateOf(MozillaDialogKind.NONE) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (dev.cluvex.zedsecure.ui.glass.Glass.active) {
            state.errorMessage?.takeIf { it.isNotBlank() }?.let { GlassGroupFootnote(it, dev.cluvex.zedsecure.ui.glass.Glass.colors.red) }
            state.statusMessage?.takeIf { it.isNotBlank() }?.let { GlassGroupFootnote(it) }
        } else state.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        if (!dev.cluvex.zedsecure.ui.glass.Glass.active) state.statusMessage?.takeIf { it.isNotBlank() }?.let { info ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = info,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        val accountSectionTitle = if (s.localeCode == "fa") "دسترسی سرورهای جهانی کربن" else "Carbon Global Access"
        if (dev.cluvex.zedsecure.ui.glass.Glass.active) {
            GlassFoxyAccount(state, callbacks, accountSectionTitle) { activeDialog = MozillaDialogKind.SIGN_OUT }
        } else {
        SectionHeader(accountSectionTitle)
        SettingsPanel(
            title = if (state.signedIn) s.foxySignedIn else s.foxyNotSignedIn,
            index = "01",
            container = if (state.signedIn) art.coral.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceContainerLow,
            ink = MaterialTheme.colorScheme.onSurface
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(expressiveShape(Motif.Clover))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.foxyTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = state.email?.takeIf { it.isNotBlank() }
                            ?: if (state.signedIn) accountSectionTitle else s.foxyNeedLoginDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (state.signedIn) {
                if (state.isUnlimitedQuota) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = "${s.foxyQuotaRemaining}: ${s.foxyQuotaUnlimited}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                } else if (state.quotaMaxBytes != null && state.quotaMaxBytes > 0L) {
                    val rem = (state.quotaRemainingBytes ?: 0L).coerceAtLeast(0L)
                    val frac = (rem.toFloat() / state.quotaMaxBytes.toFloat()).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = s.foxyQuotaRemaining,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${formatQuotaBytes(rem)} / ${formatQuotaBytes(state.quotaMaxBytes)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = LumenMono,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = callbacks.onRefreshAccount,
                        enabled = !state.isRefreshingAccount,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (state.isRefreshingAccount) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        } else {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(s.foxyRefreshStatus, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { activeDialog = MozillaDialogKind.SIGN_OUT },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = s.foxySignOut,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(s.foxySignOut, color = MaterialTheme.colorScheme.error, maxLines = 1)
                    }
                }
            } else {
                Button(
                    onClick = callbacks.onOpenBrowserLogin,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(s.foxySignInFirefox, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        }
        SectionHeader(s.foxyTunnelSettings)
        SettingsCard {
            MozillaMenuRow(
                icon = Icons.Rounded.Hub,
                title = s.foxyRelayerTitle,
                value = buildString {
                    append(state.relayerProvider)
                    if (state.relayedEndpoints.isNotEmpty()) {
                        append(" (${state.relayedEndpoints.joinToString()})")
                    }
                },
                onClick = { activeDialog = MozillaDialogKind.RELAYER }
            )
            MozillaMenuRow(
                icon = Icons.Rounded.Dns,
                title = s.foxyDnsTitle,
                value = if (isFa) {
                    "تونل: ${state.dnsProvider} · بوت‌استرپ: ${state.bootstrapDnsProvider}"
                } else {
                    "Tunnel: ${state.dnsProvider} · Bootstrap: ${state.bootstrapDnsProvider}"
                },
                onClick = { activeDialog = MozillaDialogKind.DNS }
            )
            MozillaMenuRow(
                icon = Icons.Rounded.Http,
                title = s.foxyHttpVersionTitle,
                value = foxyHttpVersionLabel(state.httpVersion),
                onClick = { activeDialog = MozillaDialogKind.HTTP_VERSION }
            )
            MozillaMenuRow(
                icon = Icons.Rounded.Security,
                title = s.foxyTlsFragmentTitle,
                value = if (state.tlsFragmentMode == "OFF") {
                    if (isFa) "خاموش" else "OFF"
                } else {
                    "${state.tlsFragmentMode} (${state.fragmentFallbackDelayMs}ms)"
                },
                onClick = { activeDialog = MozillaDialogKind.TLS_FRAGMENT }
            )
            MozillaMenuRow(
                icon = Icons.Rounded.Tune,
                title = s.foxyUtlsTitle,
                value = state.utlsFingerprint,
                onClick = { activeDialog = MozillaDialogKind.UTLS }
            )
            MozillaMenuRow(
                icon = Icons.Rounded.Lan,
                title = s.foxyIpModeTitle,
                value = state.ipMode,
                onClick = { activeDialog = MozillaDialogKind.IP_MODE }
            )
            MozillaMenuRow(
                icon = Icons.Rounded.SettingsEthernet,
                title = s.foxyCustomEdgeTitle,
                value = state.customEdgeAddress.ifBlank { s.auto },
                onClick = { activeDialog = MozillaDialogKind.CUSTOM_EDGE }
            )
            MozillaMenuRow(
                icon = Icons.Rounded.SettingsEthernet,
                title = s.foxyUpstreamProxyTitle,
                value = if (state.upstreamProxyEnabled) {
                    "${state.upstreamProxyType}://${state.upstreamProxyHost}:${state.upstreamProxyPort}"
                } else {
                    if (isFa) "خاموش" else "OFF"
                },
                onClick = { activeDialog = MozillaDialogKind.UPSTREAM_PROXY }
            )
            MozillaMenuRow(
                icon = Icons.Rounded.Tune,
                title = s.foxyMtuTitle,
                value = if (isFa) "${state.mtu} بایت" else "${state.mtu} bytes",
                onClick = { activeDialog = MozillaDialogKind.MTU }
            )
            PreferenceSwitchRow(
                title = s.foxyBypassLanTitle,
                description = if (isFa) "ترافیک شبکهٔ محلی و LAN بدون عبور از تونل ارسال می‌شود" else "Keep local network & LAN traffic direct",
                icon = Icons.Rounded.Lan,
                checked = state.bypassLocalNetwork,
                onChange = callbacks.onToggleBypassLan
            )
            MozillaMenuRow(
                icon = Icons.Rounded.SettingsEthernet,
                title = s.foxyLocalProxyTitle,
                value = if (state.localProxyEnabled) {
                    "127.0.0.1:${state.localProxyPort}"
                } else {
                    if (isFa) "خاموش" else "OFF"
                },
                onClick = { activeDialog = MozillaDialogKind.LOCAL_PROXY }
            )
            MozillaMenuRow(
                icon = Icons.Rounded.Speed,
                title = s.foxyLatencyProbeTitle,
                value = state.latencyProbeUrl,
                onClick = { activeDialog = MozillaDialogKind.LATENCY_PROBE }
            )
            MozillaMenuRow(
                icon = Icons.Rounded.CloudSync,
                title = s.foxyConfigSyncAction,
                value = if (state.isSyncingConfig) s.checkingUpdates else "v${state.configVersion}",
                onClick = { if (!state.isSyncingConfig) callbacks.onSyncRemoteConfig() }
            )
            if (state.signedIn) {
                MozillaMenuRow(
                    icon = Icons.Rounded.Refresh,
                    title = if (s.localeCode == "fa") "به‌روزرسانی فهرست سرورهای جهانی کربن" else "Refresh Carbon global server list",
                    value = if (state.isLoadingServers) s.checkingUpdates else "${state.countries.sumOf { it.cities.size }}",
                    onClick = { if (!state.isLoadingServers) callbacks.onRefreshServers() }
                )
            }
        }
    }

    when (activeDialog) {
        MozillaDialogKind.NONE -> Unit
        MozillaDialogKind.SIGN_OUT -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MozillaDialogKind.NONE },
                title = { Text(s.foxySignOut) },
                text = { Text(s.foxySignOutConfirm) },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = {
                            activeDialog = MozillaDialogKind.NONE
                            callbacks.onSignOut()
                        }
                    ) {
                        Text(s.foxySignOut)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MozillaDialogKind.NONE }) { Text(s.cancel) }
                }
            )
        }
        MozillaDialogKind.RELAYER -> {
            val providers = listOf("AUTOMATIC", "CLOUDFLARE", "VERCEL", "CUSTOM", "DIRECT")
            val allRoutes = listOf("guardian", "controlPlane", "serverList", "config")
            var provider by remember { mutableStateOf(state.relayerProvider) }
            var customUrl by remember { mutableStateOf(state.customRelayerUrl) }
            var failover by remember { mutableStateOf(state.relayerFailoverEnabled) }
            var endpoints by remember { mutableStateOf(state.relayedEndpoints) }

            AlertDialog(
                onDismissRequest = { activeDialog = MozillaDialogKind.NONE },
                title = { Text(s.foxyRelayerTitle) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Column(Modifier.selectableGroup()) {
                            providers.forEach { p ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(selected = provider == p, role = Role.RadioButton) { provider = p }
                                        .padding(vertical = 4.dp)
                                ) {
                                    RadioButton(selected = provider == p, onClick = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(p)
                                }
                            }
                        }
                        if (provider == "CUSTOM") {
                            ExpressiveTextField(
                                value = customUrl,
                                onValueChange = { customUrl = it },
                                label = { Text("https://my-relayer.workers.dev") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .toggleable(value = failover, role = Role.Switch) { failover = it }
                                .padding(top = 6.dp)
                        ) {
                            Text(
                                if (isFa) "جایگزینی خودکار هنگام مسدودسازی / کد ۴۵۱" else "Auto failover on block / 451",
                                modifier = Modifier.weight(1f)
                            )
                            LumenSwitch(checked = failover, onCheckedChange = null)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (isFa) "مسیرهای عبوری از بازپخش (خالی = پیش‌فرض):" else "Relayed routes (empty = default):",
                            style = MaterialTheme.typography.labelMedium
                        )
                        allRoutes.forEach { route ->
                            val isSelectedRoute = route in endpoints
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .toggleable(value = isSelectedRoute, role = Role.Checkbox) { checked ->
                                        endpoints = if (checked) endpoints + route else endpoints - route
                                    }
                            ) {
                                Checkbox(
                                    checked = isSelectedRoute,
                                    onCheckedChange = null
                                )
                                if (dev.cluvex.zedsecure.ui.glass.Glass.active) Spacer(Modifier.width(10.dp))
                                Text(route, fontFamily = LumenMono)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        callbacks.onUpdateRelayer(provider, customUrl, failover, endpoints)
                        activeDialog = MozillaDialogKind.NONE
                    }) { Text(s.saveAction) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MozillaDialogKind.NONE }) { Text(s.cancel) }
                }
            )
        }
        MozillaDialogKind.DNS, MozillaDialogKind.BOOTSTRAP_DNS -> {
            val providers = listOf("CLOUDFLARE", "ALIDNS", "DNSPOD", "GOOGLE", "QUAD9", "ADGUARD", "MOZILLA", "DIRECT_SYSTEM", "CUSTOM")
            var editingBootstrap by remember { mutableStateOf(activeDialog == MozillaDialogKind.BOOTSTRAP_DNS) }
            var tunnelDns by remember { mutableStateOf(state.dnsProvider) }
            var customTunnel by remember { mutableStateOf(state.customDohUrl) }
            var bootstrapDns by remember { mutableStateOf(state.bootstrapDnsProvider) }
            var customBootstrap by remember { mutableStateOf(state.customBootstrapDohUrl) }

            AlertDialog(
                onDismissRequest = { activeDialog = MozillaDialogKind.NONE },
                title = { Text(s.foxyDnsTitle) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { editingBootstrap = false },
                                border = if (!editingBootstrap) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                            ) { Text(if (isFa) "DNS تونل" else "Tunnel DNS") }
                            OutlinedButton(
                                onClick = { editingBootstrap = true },
                                border = if (editingBootstrap) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                            ) { Text(if (isFa) "DNS بوت‌استرپ" else "Bootstrap DNS") }
                        }
                        Spacer(Modifier.height(8.dp))
                        val current = if (editingBootstrap) bootstrapDns else tunnelDns
                        providers.forEach { p ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .selectable(selected = current == p, role = Role.RadioButton) {
                                        if (editingBootstrap) bootstrapDns = p else tunnelDns = p
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                RadioButton(selected = current == p, onClick = null)
                                Spacer(Modifier.width(8.dp))
                                Text(foxyDnsProviderLabel(p))
                            }
                        }
                        if (current == "CUSTOM") {
                            ExpressiveTextField(
                                value = if (editingBootstrap) customBootstrap else customTunnel,
                                onValueChange = {
                                    if (editingBootstrap) customBootstrap = it else customTunnel = it
                                },
                                label = { Text("https://.../dns-query") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        callbacks.onUpdateDns(tunnelDns, customTunnel)
                        callbacks.onUpdateBootstrapDns(bootstrapDns, customBootstrap)
                        activeDialog = MozillaDialogKind.NONE
                    }) { Text(s.saveAction) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MozillaDialogKind.NONE }) { Text(s.cancel) }
                }
            )
        }
        MozillaDialogKind.TLS_FRAGMENT -> {
            val modes = listOf("OFF", "RECORD", "PACKET", "COMBINED")
            var mode by remember { mutableStateOf(state.tlsFragmentMode) }
            var delayMs by remember { mutableFloatStateOf(state.fragmentFallbackDelayMs.toFloat()) }
            AlertDialog(
                onDismissRequest = { activeDialog = MozillaDialogKind.NONE },
                title = { Text(s.foxyTlsFragmentTitle) },
                text = {
                    Column {
                        modes.forEach { m ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(selected = mode == m, role = Role.RadioButton) { mode = m }
                                    .padding(vertical = 4.dp)
                            ) {
                                RadioButton(selected = mode == m, onClick = null)
                                Spacer(Modifier.width(8.dp))
                                Text(m)
                            }
                        }
                        if (mode == "PACKET" || mode == "COMBINED") {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (isFa) "تأخیر جایگزین: ${delayMs.roundToInt()} میلی‌ثانیه" else "Fallback delay: ${delayMs.roundToInt()} ms",
                                fontFamily = LumenMono
                            )
                            Slider(
                                value = delayMs,
                                onValueChange = { delayMs = it },
                                valueRange = 50f..2000f
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        callbacks.onUpdateTlsFragment(mode, delayMs.roundToInt())
                        activeDialog = MozillaDialogKind.NONE
                    }) { Text(s.saveAction) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MozillaDialogKind.NONE }) { Text(s.cancel) }
                }
            )
        }
        MozillaDialogKind.UTLS -> {
            val fps = listOf("firefox", "chrome", "safari", "ios", "edge", "android", "random", "none")
            MozillaRadioListDialog(
                title = s.foxyUtlsTitle,
                options = fps,
                selected = state.utlsFingerprint,
                onDismiss = { activeDialog = MozillaDialogKind.NONE },
                onSelect = {
                    callbacks.onUpdateUtls(it)
                    activeDialog = MozillaDialogKind.NONE
                }
            )
        }
        MozillaDialogKind.HTTP_VERSION -> {
            MozillaRadioListDialog(
                title = s.foxyHttpVersionTitle,
                options = listOf("HTTP_3", "HTTP_2", "HTTP_1_1"),
                selected = state.httpVersion,
                optionLabel = ::foxyHttpVersionLabel,
                onDismiss = { activeDialog = MozillaDialogKind.NONE },
                onSelect = {
                    callbacks.onUpdateHttpVersion(it)
                    activeDialog = MozillaDialogKind.NONE
                }
            )
        }
        MozillaDialogKind.IP_MODE -> {
            MozillaRadioListDialog(
                title = s.foxyIpModeTitle,
                options = listOf("DUAL_STACK", "PREFER_IPV4", "IPV4_ONLY", "IPV6_ONLY"),
                selected = state.ipMode,
                onDismiss = { activeDialog = MozillaDialogKind.NONE },
                onSelect = {
                    callbacks.onUpdateIpMode(it)
                    activeDialog = MozillaDialogKind.NONE
                }
            )
        }
        MozillaDialogKind.CUSTOM_EDGE -> {
            var edge by remember { mutableStateOf(state.customEdgeAddress) }
            AlertDialog(
                onDismissRequest = { activeDialog = MozillaDialogKind.NONE },
                title = { Text(s.foxyCustomEdgeTitle) },
                text = {
                    ExpressiveTextField(
                        value = edge,
                        onValueChange = { edge = it },
                        label = {
                            Text(if (isFa) "نشانی IPv4 / IPv6 / میزبان (خالی = خودکار)" else "IPv4 / IPv6 / Host (blank = auto)")
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = LumenMono),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        callbacks.onUpdateCustomEdge(edge)
                        activeDialog = MozillaDialogKind.NONE
                    }) { Text(s.saveAction) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MozillaDialogKind.NONE }) { Text(s.cancel) }
                }
            )
        }
        MozillaDialogKind.MTU -> {
            var mtu by remember { mutableFloatStateOf(state.mtu.toFloat()) }
            AlertDialog(
                onDismissRequest = { activeDialog = MozillaDialogKind.NONE },
                title = { Text(s.foxyMtuTitle) },
                text = {
                    Column {
                        Text(
                            if (isFa) "${mtu.roundToInt()} بایت" else "${mtu.roundToInt()} bytes",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = LumenMono)
                        )
                        Slider(
                            value = mtu,
                            onValueChange = { mtu = it },
                            valueRange = 1200f..1500f
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        callbacks.onUpdateMtu(mtu.roundToInt())
                        activeDialog = MozillaDialogKind.NONE
                    }) { Text(s.saveAction) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MozillaDialogKind.NONE }) { Text(s.cancel) }
                }
            )
        }
        MozillaDialogKind.LOCAL_PROXY -> {
            var enabled by remember { mutableStateOf(state.localProxyEnabled) }
            var portText by remember { mutableStateOf(state.localProxyPort.toString()) }
            AlertDialog(
                onDismissRequest = { activeDialog = MozillaDialogKind.NONE },
                title = { Text(s.foxyLocalProxyTitle) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .toggleable(value = enabled, role = Role.Switch) { enabled = it }
                        ) {
                            Text(
                                if (isFa) "فعال‌سازی SOCKS5/HTTP محلی" else "Enable local SOCKS5/HTTP",
                                modifier = Modifier.weight(1f)
                            )
                            LumenSwitch(checked = enabled, onCheckedChange = null)
                        }
                        ExpressiveTextField(
                            value = portText,
                            onValueChange = { portText = it.filter(Char::isDigit) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            label = {
                                Text(if (isFa) "${s.portLabel} (1024-65535)" else "${s.portLabel} (1024-65535)")
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = LumenMono),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val port = portText.toIntOrNull()?.coerceIn(1024, 65535) ?: state.localProxyPort
                        callbacks.onUpdateLocalProxy(enabled, port)
                        activeDialog = MozillaDialogKind.NONE
                    }) { Text(s.saveAction) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MozillaDialogKind.NONE }) { Text(s.cancel) }
                }
            )
        }
        MozillaDialogKind.LATENCY_PROBE -> {
            var url by remember { mutableStateOf(state.latencyProbeUrl) }
            AlertDialog(
                onDismissRequest = { activeDialog = MozillaDialogKind.NONE },
                title = { Text(s.foxyLatencyProbeTitle) },
                text = {
                    ExpressiveTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("https://www.gstatic.com/generate_204") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = LumenMono),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        callbacks.onUpdateLatencyProbeUrl(url)
                        activeDialog = MozillaDialogKind.NONE
                    }) { Text(s.saveAction) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MozillaDialogKind.NONE }) { Text(s.cancel) }
                }
            )
        }
        MozillaDialogKind.UPSTREAM_PROXY -> {
            var enabled by remember { mutableStateOf(state.upstreamProxyEnabled) }
            var type by remember { mutableStateOf(state.upstreamProxyType) }
            var host by remember { mutableStateOf(state.upstreamProxyHost) }
            var port by remember { mutableStateOf(state.upstreamProxyPort.toString()) }
            var user by remember { mutableStateOf(state.upstreamProxyUsername) }
            var pass by remember { mutableStateOf(state.upstreamProxyPassword) }

            AlertDialog(
                onDismissRequest = { activeDialog = MozillaDialogKind.NONE },
                title = { Text(s.foxyUpstreamProxyTitle) },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .toggleable(value = enabled, role = Role.Switch) { enabled = it }
                        ) {
                            Text(
                                if (isFa) "فعال‌سازی پیش‌گذرگاه (Upstream Proxy)" else "Enable Upstream Proxy",
                                modifier = Modifier.weight(1f)
                            )
                            LumenSwitch(checked = enabled, onCheckedChange = null)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("SOCKS5", "HTTP").forEach { kind ->
                                OutlinedButton(
                                    onClick = { type = kind },
                                    border = if (type == kind) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                                ) { Text(kind) }
                            }
                        }
                        ExpressiveTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text(if (isFa) "میزبان" else "Host") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = LumenMono),
                            modifier = Modifier.fillMaxWidth()
                        )
                        ExpressiveTextField(
                            value = port,
                            onValueChange = { port = it.filter(Char::isDigit) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            label = { Text(s.portLabel) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = LumenMono),
                            modifier = Modifier.fillMaxWidth()
                        )
                        ExpressiveTextField(
                            value = user,
                            onValueChange = { user = it },
                            label = {
                                Text(if (isFa) "${s.socks5Login} (اختیاری)" else "${s.socks5Login} (optional)")
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ExpressiveTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = {
                                Text(if (isFa) "${s.socks5PasswordLabel} (اختیاری)" else "${s.socks5PasswordLabel} (optional)")
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        callbacks.onUpdateUpstreamProxy(
                            enabled,
                            type,
                            host,
                            port.toIntOrNull()?.coerceIn(1, 65535) ?: 1080,
                            user,
                            pass
                        )
                        activeDialog = MozillaDialogKind.NONE
                    }) { Text(s.saveAction) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MozillaDialogKind.NONE }) { Text(s.cancel) }
                }
            )
        }
    }
}

@Composable
private fun MozillaMenuRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit
) {
    if (dev.cluvex.zedsecure.ui.glass.Glass.active) {
        dev.cluvex.zedsecure.ui.glass.GlassRow(
            title = title, subtitle = value.takeIf { it.isNotBlank() },
            leading = { dev.cluvex.zedsecure.ui.glass.GlassBadge(glassBadgeColor(title), icon = icon) },
            chevron = true, onClick = onClick, modifier = Modifier.glassGroupMember(),
        )
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconTile(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (value.isNotBlank()) {
                Text(
                    value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun MozillaRadioListDialog(
    title: String,
    options: List<String>,
    selected: String,
    optionLabel: (String) -> String = { it },
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val s = LocalStrings.current
    var pick by remember(selected) { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup()) {
                options.forEach { opt ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = pick.equals(opt, ignoreCase = true), role = Role.RadioButton) {
                                pick = opt
                            }
                    ) {
                        RadioButton(selected = pick.equals(opt, ignoreCase = true), onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(optionLabel(opt))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSelect(pick) }) { Text(s.saveAction) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}

internal fun foxyHttpVersionLabel(version: String): String = when (version.uppercase()) {
    "HTTP_3" -> "HTTP/3 (QUIC)"
    "HTTP_2" -> "HTTP/2"
    "HTTP_1_1" -> "HTTP/1.1"
    else -> version
}

internal fun foxyDnsProviderLabel(id: String): String = when (id.uppercase()) {
    "CLOUDFLARE" -> "CLOUDFLARE (1.1.1.1)"
    "ALIDNS" -> "ALIDNS (223.5.5.5)"
    "DNSPOD" -> "DNSPOD (1.12.12.12)"
    "GOOGLE" -> "GOOGLE (8.8.8.8)"
    "QUAD9" -> "QUAD9 (9.9.9.9)"
    "ADGUARD" -> "ADGUARD (94.140.14.14)"
    "MOZILLA" -> "CARBON DoH"
    "DIRECT_SYSTEM" -> "System DNS"
    "CUSTOM" -> "Custom DoH"
    else -> id
}

private fun formatQuotaBytes(bytes: Long): String {
    val mb = 1024.0 * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        else -> String.format(Locale.US, "%d KB", (bytes / 1024L).coerceAtLeast(1L))
    }
}

/** The Carbon Global account in the Liquid Glass design: one grouped card with its actions. */
@Composable
private fun GlassFoxyAccount(state: FoxyUiState, callbacks: FoxyUiCallbacks, sectionTitle: String, onSignOut: () -> Unit) {
    val s = LocalStrings.current
    val c = dev.cluvex.zedsecure.ui.glass.Glass.colors
    GlassSectionCaption(sectionTitle)
    GlassStackGroup {
        dev.cluvex.zedsecure.ui.glass.GlassRow(
            title = s.foxyTitle,
            subtitle = state.email?.takeIf { it.isNotBlank() } ?: if (state.signedIn) s.foxySignedIn else s.foxyNeedLoginDesc,
            leading = {
                dev.cluvex.zedsecure.ui.glass.GlassBadge(dev.cluvex.zedsecure.ui.glass.IosColors.blue(c.dark),
                    icon = dev.cluvex.zedsecure.ui.glass.GlassIcons.Globe)
            },
            value = if (state.signedIn) s.foxySignedIn else null,
            modifier = Modifier.glassGroupMember(),
        )
        if (state.signedIn) {
            if (state.isUnlimitedQuota) {
                dev.cluvex.zedsecure.ui.glass.GlassRow(title = s.foxyQuotaRemaining, value = s.foxyQuotaUnlimited,
                    modifier = Modifier.glassGroupMember())
            } else if (state.quotaMaxBytes != null && state.quotaMaxBytes > 0L) {
                val rem = (state.quotaRemainingBytes ?: 0L).coerceAtLeast(0L)
                val frac = (rem.toFloat() / state.quotaMaxBytes.toFloat()).coerceIn(0f, 1f)
                Column(Modifier.fillMaxWidth().glassGroupMember().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(s.foxyQuotaRemaining, style = dev.cluvex.zedsecure.ui.glass.GlassType.body(), color = c.label)
                        Text("${formatQuotaBytes(rem)} / ${formatQuotaBytes(state.quotaMaxBytes)}",
                            style = dev.cluvex.zedsecure.ui.glass.GlassType.body(), color = c.label2)
                    }
                    LinearProgressIndicator(progress = { frac }, color = c.tint, trackColor = c.fill,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
                }
            }
            GlassActionRow(s.foxyRefreshStatus, callbacks.onRefreshAccount, enabled = !state.isRefreshingAccount,
                icon = dev.cluvex.zedsecure.ui.glass.GlassIcons.Refresh)
            GlassActionRow(s.foxySignOut, onSignOut, color = c.red)
        } else {
            GlassActionRow(s.foxySignInFirefox, callbacks.onOpenBrowserLogin, icon = dev.cluvex.zedsecure.ui.glass.GlassIcons.Globe)
        }
    }
}

/*
 * Liquid Glass versions of the Material dialog pieces this screen uses. They shadow the Material
 * names inside this file, so every Carbon Global dialog follows the glass design while Glass is on
 * and stays Material otherwise.
 */
private val LocalGlassDialogAction = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
private fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    if (!dev.cluvex.zedsecure.ui.glass.Glass.active) {
        androidx.compose.material3.AlertDialog(onDismissRequest = onDismissRequest, confirmButton = confirmButton,
            modifier = modifier, dismissButton = dismissButton, title = title, text = text)
        return
    }
    val c = dev.cluvex.zedsecure.ui.glass.Glass.colors
    val type = dev.cluvex.zedsecure.ui.glass.GlassType
    val maxHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.82f).dp
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier.fillMaxWidth(0.88f).heightIn(max = maxHeight)
                .clip(RoundedCornerShape(26.dp)).background(c.sheetOpaque)
                .border(0.5.dp, c.separator, RoundedCornerShape(26.dp))
        ) {
            Column(Modifier.weight(1f, fill = false).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp)) {
                if (title != null) {
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides c.label) {
                        androidx.compose.material3.ProvideTextStyle(type.headline().copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center)) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { title() }
                        }
                    }
                }
                if (text != null) {
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides c.label) {
                        androidx.compose.material3.ProvideTextStyle(type.subhead()) { Box(Modifier.fillMaxWidth()) { text() } }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(c.separator))
            androidx.compose.runtime.CompositionLocalProvider(LocalGlassDialogAction provides true) {
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                    if (dismissButton != null) {
                        Box(Modifier.weight(1f)) { dismissButton() }
                        Box(Modifier.fillMaxHeight().width(0.5.dp).background(c.separator))
                    }
                    Box(Modifier.weight(1f)) { confirmButton() }
                }
            }
        }
    }
}

/** A dialog action drawn as an iOS alert button: tinted text across its half of the bar. */
@Composable
private fun GlassDialogActionButton(
    onClick: () -> Unit, enabled: Boolean, bold: Boolean, color: Color,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides color) {
            androidx.compose.material3.ProvideTextStyle(dev.cluvex.zedsecure.ui.glass.GlassType.body().copy(
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)) { content() }
        }
    }
}

@Composable
private fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape = ButtonDefaults.shape,
    colors: androidx.compose.material3.ButtonColors = ButtonDefaults.buttonColors(),
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    if (LocalGlassDialogAction.current) {
        val c = dev.cluvex.zedsecure.ui.glass.Glass.colors
        val destructive = colors.containerColor == MaterialTheme.colorScheme.error
        GlassDialogActionButton(onClick, enabled, bold = true, color = if (destructive) c.red else c.tint, content = content)
        return
    }
    androidx.compose.material3.Button(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape,
        colors = colors, content = content)
}

@Composable
private fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    if (LocalGlassDialogAction.current) {
        GlassDialogActionButton(onClick, enabled, bold = false, color = dev.cluvex.zedsecure.ui.glass.Glass.colors.tint, content = content)
        return
    }
    androidx.compose.material3.TextButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
}

/** Choice buttons inside the dialogs; a border marks the chosen one. Glass draws them as capsules. */
@Composable
private fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape = ButtonDefaults.outlinedShape,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    if (dev.cluvex.zedsecure.ui.glass.Glass.active) {
        val c = dev.cluvex.zedsecure.ui.glass.Glass.colors
        val capsule = dev.cluvex.zedsecure.ui.glass.GlassShapes.capsule
        val selected = border != null
        Row(
            modifier.heightIn(min = 36.dp).clip(capsule)
                .then(if (selected) Modifier.background(c.tint) else Modifier.background(c.fill))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides if (selected) Color.White else c.label) {
                androidx.compose.material3.ProvideTextStyle(dev.cluvex.zedsecure.ui.glass.GlassType.subhead()
                    .copy(fontWeight = FontWeight.SemiBold)) { content() }
            }
        }
        return
    }
    androidx.compose.material3.OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape,
        border = border, content = content)
}

@Composable
private fun RadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    if (dev.cluvex.zedsecure.ui.glass.Glass.active) {
        dev.cluvex.zedsecure.ui.glass.GlassRadio(selected, modifier)
        return
    }
    androidx.compose.material3.RadioButton(selected = selected, onClick = onClick, modifier = modifier)
}

@Composable
private fun Checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    if (dev.cluvex.zedsecure.ui.glass.Glass.active) {
        dev.cluvex.zedsecure.ui.glass.GlassRadio(checked, modifier)
        return
    }
    androidx.compose.material3.Checkbox(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier)
}
