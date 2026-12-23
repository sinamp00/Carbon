@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.carbonvpn.app.ui.servers

import androidx.compose.foundation.border
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.*
import com.carbonvpn.app.data.config.ConfigRepository
import com.carbonvpn.app.data.net.GeoLookup
import com.carbonvpn.app.data.net.PingCoordinator
import com.carbonvpn.app.data.net.PingService
import com.carbonvpn.app.core.AutoSelect
import com.carbonvpn.app.domain.config.AutoSelectIds
import com.carbonvpn.app.domain.config.ConfigParseException
import com.carbonvpn.app.domain.config.VpnProfile
import com.carbonvpn.app.ui.onboarding.TourTargets
import com.carbonvpn.app.ui.onboarding.tourTarget
import com.carbonvpn.app.ui.glass.glassChrome
import com.carbonvpn.app.ui.platform.LocalPlatform
import com.carbonvpn.app.ui.format.formatBytes
import com.carbonvpn.app.ui.components.MorphingBlob
import com.carbonvpn.app.ui.components.PageHeader
import com.carbonvpn.app.ui.theme.Personalization
import com.carbonvpn.app.ui.theme.readableOn
import com.carbonvpn.app.ui.theme.CarbonGradients
import com.carbonvpn.app.ui.theme.pingColor
import com.carbonvpn.app.ui.theme.ZedLime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.carbonvpn.app.ui.platform.mouseDragScroll
import com.carbonvpn.app.ui.platform.mouseWheelScroll
import com.carbonvpn.app.ui.platform.onSecondaryClick
import com.carbonvpn.app.ui.platform.GridScrollbar
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.draw.clip
import androidx.compose.material3.CircularProgressIndicator
import com.carbonvpn.app.ui.platform.appVerticalScroll
import com.carbonvpn.app.ui.platform.mouseDragScrollVertical
import com.carbonvpn.app.ui.platform.rememberAppSheetState
import com.carbonvpn.app.ui.noir.noirServersRise

@Composable
fun ServersScreen(
    repository: ConfigRepository,
    contentPadding: PaddingValues,
    onServerActivated: () -> Unit,
    modifier: Modifier = Modifier,
    twoColumns: Boolean = false,
    showAllGroup: Boolean = true,
    confirmRemove: Boolean = true,

    realPingConcurrency: Int = 16,
    delayTestUrl: String = "",
    autoTestAfterUpdate: Boolean = false,
    autoRemoveInvalidAfterTest: Boolean = false,
    autoSortAfterTest: Boolean = false,

    personalization: Personalization = Personalization.Default,
    reduceMotion: Boolean = false,
    detectServerLocation: Boolean = false,
    onDetectServerLocation: ((Boolean) -> Unit)? = null,
) {
    val platform = LocalPlatform.current
    // Carbon: one list of every server, no group tabs (subscriptions live in the menu).
    @Suppress("NAME_SHADOWING") val showAllGroup = true
    val scope = rememberCoroutineScope()
    val entranceStart = remember { System.currentTimeMillis() }
    val design = com.carbonvpn.app.ui.theme.LocalAppDesign.current
    val bento = design == com.carbonvpn.app.domain.model.AppDesign.Bento
    val glass = design == com.carbonvpn.app.domain.model.AppDesign.Glass
    val noir = design == com.carbonvpn.app.domain.model.AppDesign.Noir
    val modern = bento || glass || noir
    val springIn = !reduceMotion && (design == com.carbonvpn.app.domain.model.AppDesign.Pixel || modern)
    var query by rememberSaveable { mutableStateOf("") }
    var noirOpenId by rememberSaveable { mutableStateOf<String?>(null) }
    val noirConnection = if (noir) com.carbonvpn.app.ui.noir.rememberNoirServersConnection()
    else com.carbonvpn.app.domain.model.ConnectionState.Idle
    val glassSearch = com.carbonvpn.app.ui.glass.LocalGlassSearch.current
    val lockedCannotShare = stringResource(Res.string.locked_cannot_share)

    fun toastImportFailure(e: Throwable) {
        if (e is ConfigRepository.SubscriptionNotFetchedException) {
            scope.launch {
                platform.toast(
                    if (e.savedForLater) getString(Res.string.subs_saved_unreachable, e.name)
                    else getString(Res.string.subs_failed),
                )
            }
            return
        }
        val ovpn = (e as? com.carbonvpn.app.domain.config.OvpnConfig.UnsupportedException)?.reason
        val res = when {
            ovpn != null -> when (ovpn) {
                com.carbonvpn.app.domain.config.OvpnConfig.Reason.NoRemote -> Res.string.import_err_ovpn_no_remote
                com.carbonvpn.app.domain.config.OvpnConfig.Reason.Tap -> Res.string.import_err_ovpn_tap
                com.carbonvpn.app.domain.config.OvpnConfig.Reason.ExternalFiles -> Res.string.import_err_ovpn_files
                com.carbonvpn.app.domain.config.OvpnConfig.Reason.UnsupportedCredentials ->
                    Res.string.import_err_ovpn_creds
            }

            e is com.carbonvpn.app.domain.config.AmneziaLink.UnsupportedException -> when (e.reason) {
                com.carbonvpn.app.domain.config.AmneziaLink.Reason.Backup ->
                    Res.string.import_err_amnezia_backup
                com.carbonvpn.app.domain.config.AmneziaLink.Reason.Subscription ->
                    Res.string.import_err_amnezia_subscription
                com.carbonvpn.app.domain.config.AmneziaLink.Reason.NoRunnableContainer ->
                    Res.string.import_err_amnezia_unsupported
            }
            else -> when ((e as? ConfigParseException)?.reason) {
                ConfigParseException.Reason.UnsupportedSsCipher -> Res.string.import_err_ss_cipher
                ConfigParseException.Reason.MissingSsCipher -> Res.string.import_err_ss_no_cipher
                ConfigParseException.Reason.UnsupportedSsPlugin -> Res.string.import_err_ss_plugin
                else -> Res.string.config_invalid
            }
        }
        scope.launch { platform.toast(getString(res)) }
    }

    fun toastRes(res: StringResource, vararg args: Any) {
        scope.launch { platform.toast(getString(res, *args)) }
    }

    val customJsonInvalid = stringResource(Res.string.custom_json_invalid)
    val singBoxJsonInvalid = stringResource(Res.string.singbox_json_invalid)

    var obfuscateCandidates by remember { mutableStateOf<List<String>>(emptyList()) }

    var ovpnPrompt by remember { mutableStateOf<OvpnPrompt?>(null) }

    suspend fun offerObfuscationAfter(block: suspend () -> Unit) {
        val before = repository.profiles.value.map { it.id }.toSet()
        block()
        val fresh = repository.profiles.value.map { it.id }.filterNot { it in before }
        if (fresh.isNotEmpty()) obfuscateCandidates = repository.plainWireguardAmong(fresh)
    }

    fun importScanned(text: String) {
        scope.launch(kotlinx.coroutines.Dispatchers.Default) {
            var outcome: Result<com.carbonvpn.app.data.config.ConfigRepository.PastedImport>? = null
            offerObfuscationAfter { outcome = repository.importPasted(text) }
            outcome!!
                .onSuccess { r ->
                    platform.toast(
                        when {
                            r.subscription -> getString(Res.string.subs_imported, r.subscriptionName, r.count)
                            r.count > 0 -> getString(Res.string.servers_imported, r.count)

                            r.duplicates > 0 -> getString(Res.string.servers_already_added, r.duplicates)
                            else -> getString(Res.string.config_invalid)
                        },
                    )
                }
                .onFailure { toastImportFailure(it) }
        }
    }

    suspend fun importArchive(bytes: ByteArray) {
        val entries = withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.carbonvpn.app.data.config.ConfigArchive.entries(bytes)
        }
        if (entries.isEmpty()) {
            toastRes(Res.string.archive_no_configs)
            return
        }
        var outcome: com.carbonvpn.app.data.config.ConfigRepository.ArchiveImport? = null
        withContext(kotlinx.coroutines.Dispatchers.Default) {
            offerObfuscationAfter { outcome = repository.importArchive(entries) }
        }
        val r = outcome ?: return
        platform.toast(
            when {
                r.added > 0 -> getString(Res.string.archive_imported, r.added, entries.size)
                r.duplicates > 0 -> getString(Res.string.servers_already_added, r.duplicates)
                else -> getString(Res.string.archive_no_configs)
            },
        )
    }

    suspend fun importPicked(picked: com.carbonvpn.app.ui.platform.FilePick) {
        if (com.carbonvpn.app.data.config.ConfigArchive.isZip(picked.bytes)) {
            importArchive(picked.bytes)
            return
        }
        val text = picked.bytes.decodeToString()
        if (text.isBlank()) {
            toastRes(Res.string.config_invalid)
            return
        }
        val fileName = picked.name.substringBeforeLast('.').takeIf { it.isNotBlank() }

        val namedOvpn = picked.name.endsWith(".ovpn", ignoreCase = true)
        val info = runCatching {
            com.carbonvpn.app.domain.config.OvpnConfig
                .takeIf { namedOvpn || it.looksLikeOvpn(text) }?.inspect(text)
        }
        info.onFailure {
            toastImportFailure(it)

            if (namedOvpn) return
        }
        val ovpn = info.getOrNull()
        if (ovpn != null && ovpn.needsCredentials && !ovpn.hasInlineCredentials) {
            ovpnPrompt = OvpnPrompt(text = text, name = fileName ?: ovpn.name)
            return
        }
        if (ovpn != null) {
            repository.addOvpn(text, name = fileName ?: ovpn.name)
                .onSuccess { platform.toast(getString(Res.string.servers_imported, 1)) }
                .onFailure { toastImportFailure(it) }
            return
        }
        withContext(kotlinx.coroutines.Dispatchers.Default) { repository.importPasted(text) }
            .onSuccess { r ->
                platform.toast(
                    when {
                        r.subscription -> getString(Res.string.subs_imported, r.subscriptionName, r.count)
                        r.count > 0 -> getString(Res.string.servers_imported, r.count)
                        r.duplicates > 0 -> getString(Res.string.servers_already_added, r.duplicates)
                        else -> getString(Res.string.config_invalid)
                    },
                )
            }
            .onFailure { toastImportFailure(it) }
    }

    fun importFromFile() {
        scope.launch {
            importPicked(platform.pickFileBytes() ?: return@launch)
        }
    }

    androidx.compose.runtime.LaunchedEffect(platform) {
        platform.droppedFiles.collect { pending ->
            if (pending.isEmpty()) return@collect
            platform.takeDroppedFiles().forEach { file ->
                androidx.compose.runtime.snapshotFlow { ovpnPrompt }.first { it == null }
                importPicked(file)
            }
        }
    }

    fun importFromClipboard() {
        val text = platform.readClipboard()
        if (text.isNullOrBlank()) {
            toastRes(Res.string.paste_empty)
            return
        }

        scope.launch(kotlinx.coroutines.Dispatchers.Default) {
            var outcome: Result<com.carbonvpn.app.data.config.ConfigRepository.PastedImport>? = null
            offerObfuscationAfter { outcome = repository.importPasted(text) }
            outcome!!
                .onSuccess { r ->
                    platform.toast(
                        when {
                            r.subscription -> getString(Res.string.subs_imported, r.subscriptionName, r.count)
                            r.count > 0 -> getString(Res.string.servers_imported, r.count)

                            r.duplicates > 0 -> getString(Res.string.servers_already_added, r.duplicates)
                            else -> getString(Res.string.config_invalid)
                        },
                    )
                }
                .onFailure { toastImportFailure(it) }
        }
    }
    val profiles by repository.profiles.collectAsStateWithLifecycle()
    val subscriptions by repository.subscriptions.collectAsStateWithLifecycle()
    val activeId by repository.activeId.collectAsStateWithLifecycle()

    var showAddSheet by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(false) }

    var fanOpen by remember { mutableStateOf(false) }
    var showSubs by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<VpnProfile?>(null) }
    var deleteTarget by remember { mutableStateOf<VpnProfile?>(null) }
    var updating by remember { mutableStateOf(false) }
    var pingMenu by remember { mutableStateOf(false) }

    val pingProgress by PingCoordinator.progress.collectAsStateWithLifecycle()
    val testing = pingProgress != null

    var showRealDelayNote by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    var confirmDeleteInvalid by remember { mutableStateOf<Int?>(null) }
    var editTarget by remember { mutableStateOf<VpnProfile?>(null) }
    var editAsJson by remember(editTarget?.id) { mutableStateOf(false) }

    var moveTarget by remember { mutableStateOf<VpnProfile?>(null) }

    var qrTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showCustomJson by remember { mutableStateOf(false) }
    var showPsiphon by remember { mutableStateOf(false) }
    var showDnsTunnel by remember { mutableStateOf(false) }
    var showMasterDns by remember { mutableStateOf(false) }
    var showOpenConnect by remember { mutableStateOf(false) }
    var showIkev2 by remember { mutableStateOf(false) }
    var showSsh by remember { mutableStateOf(false) }
    var showSniSpoof by remember { mutableStateOf(false) }
    var showProxyChain by remember { mutableStateOf(false) }
    var showCrossChain by remember { mutableStateOf(false) }
    var showWarp by remember { mutableStateOf(false) }

    val servers = profiles.filterNot { it.isLocked }

    val chainCandidates = servers.filter {
        it.rawPayload() != null && (!it.isCustom || it.isServerless) && !it.isManagedTunnel && !it.isProxyChain &&
            !it.isSingBoxConfig
    }

    val spoofCandidates = servers.filter {
        it.rawPayload() != null && !it.isManagedTunnel && !it.isProxyChain &&
            !it.isCrossChain && !it.isSniSpoof && !it.isIkev2
    }
    val crossCarriers = servers.filter { it.canCarryChain && !it.isCrossChain }
    val crossExits = servers.filter { it.canDialThroughProxy && !it.isCrossChain }

    val udpMismatchTemplate = stringResource(Res.string.crosschain_udp_unsupported)
    val crossPairError: (VpnProfile, VpnProfile) -> String? = { inner, outer ->
        repository.udpMismatch(inner, outer)?.let {
            udpMismatchTemplate.replace("%1\$s", it.protocol).replace("%2\$s", it.carrier)
        }
    }

    val activeGroupIndex: () -> Int = {
        val active = when {
            activeId != null && AutoSelectIds.isAuto(activeId) ->
                runCatching { AutoSelectIds.subscriptionOf(activeId!!) }.getOrNull().orEmpty()
            else -> profiles.firstOrNull { it.id == activeId }?.subscriptionId.orEmpty()
        }
        when {
            active.isEmpty() -> if (showAllGroup) 0 else 1
            else -> subscriptions.indexOfFirst { it.id == active }.takeIf { it >= 0 }?.plus(2)
                ?: if (showAllGroup) 0 else 1
        }
    }

    var groupIndex by rememberSaveable { mutableIntStateOf(0) }
    var updatingSubId by remember { mutableStateOf<String?>(null) }
    val openSubscription = subscriptions.getOrNull(groupIndex - 2)
    var openSubscriptionId by remember { mutableStateOf(openSubscription?.id) }
    LaunchedEffect(groupIndex) { openSubscriptionId = subscriptions.getOrNull(groupIndex - 2)?.id }
    LaunchedEffect(subscriptions) {
        val id = openSubscriptionId ?: return@LaunchedEffect
        val index = subscriptions.indexOfFirst { it.id == id }
        when {
            index >= 0 && index + 2 != groupIndex -> groupIndex = index + 2
            index < 0 -> groupIndex = activeGroupIndex()
        }
    }

    fun afterUpdatePlan() = com.carbonvpn.app.data.config.SubscriptionAutoUpdate.AfterUpdate(
        test = autoTestAfterUpdate,
        removeInvalid = autoRemoveInvalidAfterTest,
        sort = autoSortAfterTest,
        concurrency = realPingConcurrency,
        delayUrl = delayTestUrl,
        detectCountry = detectServerLocation,
    )

    fun updateSubscription(sub: com.carbonvpn.app.domain.config.Subscription) {
        if (updatingSubId != null) return
        updatingSubId = sub.id
        scope.launch {
            repository.updateSubscription(sub.id)
                .onSuccess {
                    platform.toast(getString(Res.string.servers_imported, it))
                    if (autoTestAfterUpdate) {
                        com.carbonvpn.app.data.config.SubscriptionAutoUpdate.startTest(repository, afterUpdatePlan())
                    }
                }
                .onFailure { platform.toast(getString(Res.string.subs_failed)) }
            updatingSubId = null
        }
    }

    LaunchedEffect(Unit) { groupIndex = activeGroupIndex() }
    LaunchedEffect(showAllGroup) {
        if (!showAllGroup && groupIndex == 0) groupIndex = activeGroupIndex()
    }

    val globalSignedIn = com.carbonvpn.app.ui.carbon.CarbonGlobal.state.collectAsStateWithLifecycle().value.signedIn
    // Carbon: Automatic, pinned, then by ping with timeouts last.
    val shown = com.carbonvpn.app.domain.config.CarbonBuiltIns.listOrder(when {
        subscriptions.isEmpty() || groupIndex == 0 -> servers
        groupIndex == 1 -> servers.filter { it.subscriptionId.isEmpty() }
        else -> subscriptions.getOrNull(groupIndex - 2)?.let { sub ->
            servers.filter { it.subscriptionId == sub.id }
        } ?: servers
    }.filter { globalSignedIn || !com.carbonvpn.app.domain.config.CarbonBuiltIns.needsMozilla(it) }) // Carbon: no Global servers while signed out

    val headerCount = shown.size

    val autoScope: String? = when {
        subscriptions.isEmpty() || groupIndex == 0 -> null
        groupIndex == 1 -> ""
        else -> subscriptions.getOrNull(groupIndex - 2)?.id
    }
    val autoId = AutoSelectIds.of(autoScope)
    val autoMembers = remember(profiles, autoScope) { repository.autoSelectMembers(autoScope) }
    val autoSession by AutoSelect.session.collectAsStateWithLifecycle()
    val autoLive = autoSession?.takeIf { it.profileId == autoId }
    val autoLabel = when (autoScope) {
        null -> stringResource(Res.string.auto_group_all)
        "" -> stringResource(Res.string.group_manual)
        else -> subscriptions.firstOrNull { it.id == autoScope }?.name.orEmpty()
    }

    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }

    var moveSelectionTo by remember { mutableStateOf(false) }
    var confirmDeleteSelection by remember { mutableStateOf(false) }
    val shownIds = shown.map { it.id }

    androidx.compose.runtime.LaunchedEffect(shownIds) {
        if (selecting) selected = selected.intersect(shownIds.toSet())
    }
    var showAutoSheet by remember { mutableStateOf(false) }
    if (showAutoSheet) {
        AutoSelectSheet(
            groupLabel = autoLabel,
            members = autoMembers,
            live = autoLive,
            onDismiss = { showAutoSheet = false },
        )
    }

    if (showRealDelayNote) {
        AlertDialog(
            onDismissRequest = { showRealDelayNote = false },
            confirmButton = {
                TextButton(onClick = { showRealDelayNote = false }) {
                    Text(stringResource(Res.string.action_ok))
                }
            },
            icon = { Icon(painterResource(Res.drawable.ic_speed), contentDescription = null) },
            title = { Text(stringResource(Res.string.real_delay_note_title)) },
            text = {
                Text(
                    stringResource(Res.string.real_delay_note_body),

                    textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                    lineHeight = androidx.compose.material3.MaterialTheme.typography.bodyMedium
                        .fontSize * 1.55f,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
        )
    }

    // Carbon: the ping button runs the real delay test at once (no TCP option, no menu).
    val startRealPing: () -> Unit = {
        PingCoordinator.start(
            profiles = shown,
            useRealDelay = true,
            concurrency = realPingConcurrency,
            delayUrl = delayTestUrl,
            chainConfig = repository::chainProbeConfig,

            clearPings = { repository.clearPings(it, persist = false) },
            detectCountry = detectServerLocation,
            onResult = { id, ms, cc -> repository.setPing(id, ms, cc, persist = false) },
            flush = { repository.flushProfiles() },

            onFinished = {
                com.carbonvpn.app.data.config.SubscriptionAutoUpdate
                    .afterTest(repository, autoRemoveInvalidAfterTest, autoSortAfterTest)
            },
        )
    }

    val pingMenuItems: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = stringResource(Res.string.ping_tcp_all),
            icon = null,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Speed,
            onClick = {
                pingMenu = false

                PingCoordinator.start(
                    profiles = shown,
                    useRealDelay = false,
                    concurrency = realPingConcurrency,
                    delayUrl = delayTestUrl,
                    chainConfig = repository::chainProbeConfig,

                    clearPings = { repository.clearPings(it, persist = false) },
                    detectCountry = detectServerLocation,
                    onResult = { id, ms, cc -> repository.setPing(id, ms, cc, persist = false) },
                    flush = { repository.flushProfiles() },

                    onFinished = { if (autoSortAfterTest) repository.sortByTestResults() },
                )
            },
        )
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = stringResource(Res.string.ping_real_all),
            icon = null,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Bolt,
            onClick = {
                pingMenu = false
                PingCoordinator.start(
                    profiles = shown,
                    useRealDelay = true,
                    concurrency = realPingConcurrency,
                    delayUrl = delayTestUrl,
                    chainConfig = repository::chainProbeConfig,

                    clearPings = { repository.clearPings(it, persist = false) },
                    detectCountry = detectServerLocation,
                    onResult = { id, ms, cc -> repository.setPing(id, ms, cc, persist = false) },
                    flush = { repository.flushProfiles() },

                    onFinished = {
                        com.carbonvpn.app.data.config.SubscriptionAutoUpdate
                            .afterTest(repository, autoRemoveInvalidAfterTest, autoSortAfterTest)
                    },
                )
            },
        )
    }
    val overflowItems: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = stringResource(Res.string.subs_update_all),
            icon = Res.drawable.ic_schedule,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Sync,
            enabled = subscriptions.isNotEmpty() && !updating,
            onClick = {
                overflowOpen = false
                updating = true

                scope.launch(kotlinx.coroutines.Dispatchers.Default) {
                    val n = repository.updateAllSubscriptions()
                    updating = false
                    toastRes(Res.string.subs_updated, n)
                    if (autoTestAfterUpdate) {
                        com.carbonvpn.app.data.config.SubscriptionAutoUpdate.startTest(repository, afterUpdatePlan())
                    }
                }
            },
        )
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = stringResource(Res.string.select_multiple),
            icon = Res.drawable.ic_check_circle,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.CheckCircle,
            enabled = shown.isNotEmpty(),
            onClick = {
                overflowOpen = false
                selecting = true
                selected = emptySet()
            },
        )
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = stringResource(Res.string.sort_by_results),
            icon = Res.drawable.ic_tune,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Sort,
            onClick = {
                overflowOpen = false
                repository.sortByTestResults()
            },
        )
        com.carbonvpn.app.ui.glass.CarbonMenuDivider()
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = stringResource(Res.string.del_duplicates),
            icon = Res.drawable.ic_delete,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Copy,
            destructive = true,
            onClick = {
                overflowOpen = false
                val n = repository.removeDuplicates()
                toastRes(Res.string.removed_count, n)
            },
        )
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = stringResource(Res.string.del_invalid),
            icon = Res.drawable.ic_delete,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Trash,
            destructive = true,
            onClick = {
                overflowOpen = false
                scope.launch {
                    confirmDeleteInvalid = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        repository.invalidCount()
                    }
                }
            },
        )
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = stringResource(Res.string.export_all),
            icon = Res.drawable.ic_ios_share,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Share,
            onClick = {
                overflowOpen = false
                val payload = repository.exportAllPayloads()
                if (payload.isBlank()) {
                    toastRes(Res.string.nothing_to_export)
                } else {
                    platform.shareText(payload)
                }
            },
        )
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = stringResource(Res.string.del_all),
            icon = Res.drawable.ic_delete,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Trash,
            destructive = true,
            onClick = {
                overflowOpen = false
                confirmDeleteAll = true
            },
        )
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
            Spacer(Modifier.height(8.dp))
            if (noir) {
                com.carbonvpn.app.ui.noir.NoirServersTopBar(
                    title = stringResource(Res.string.nav_servers),
                    count = if (servers.isEmpty()) null else stringResource(Res.string.servers_count, headerCount),
                    testing = testing,
                    onPing = { if (testing) PingCoordinator.cancel() else startRealPing() },
                    pingMenuOpen = pingMenu,
                    onPingMenuDismiss = { pingMenu = false },
                    pingMenu = pingMenuItems,
                    onAdd = { showAddSheet = true },
                    onAddLongPress = { importFromClipboard() },
                    moreMenuOpen = overflowOpen,
                    onMore = { overflowOpen = true },
                    onMoreMenuDismiss = { overflowOpen = false },
                    moreMenu = {
                        if (onDetectServerLocation != null) {
                            com.carbonvpn.app.ui.glass.CarbonMenuItem(
                                text = stringResource(Res.string.bento_detect_location_title),
                                icon = null,
                                glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Pin,
                                checked = detectServerLocation,
                                onClick = {
                                    overflowOpen = false
                                    onDetectServerLocation(!detectServerLocation)
                                },
                            )
                        }
                        com.carbonvpn.app.ui.glass.CarbonMenuDivider()
                        overflowItems()
                    },
                )
                if (servers.isNotEmpty()) {
                    com.carbonvpn.app.ui.noir.NoirSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(Res.string.bento_search_servers),
                        clearLabel = stringResource(Res.string.action_clear),
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                    )
                }
            } else if (glass) {
                val gc = com.carbonvpn.app.ui.glass.Glass.colors
                Row(
                    Modifier.fillMaxWidth().padding(start = 0.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Carbon: the title sits on the toolbar row instead of below it.
                    com.carbonvpn.app.ui.glass.GlassLargeTitle(stringResource(Res.string.nav_servers), Modifier.weight(1f))
                    Row(
                        Modifier
                            .height(44.dp)
                            .glassChrome(gc, com.carbonvpn.app.ui.glass.GlassShapes.capsule)
                            .padding(horizontal = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            com.carbonvpn.app.ui.glass.GlassToolIcon(
                                icon = if (testing) com.carbonvpn.app.ui.glass.GlassIcons.Stop else com.carbonvpn.app.ui.glass.GlassIcons.Bolt,
                                label = stringResource(if (testing) Res.string.ping_stop else Res.string.ping_test),
                                onClick = { if (testing) PingCoordinator.cancel() else startRealPing() },
                                modifier = Modifier.tourTarget(TourTargets.SERVERS_PING),
                            )
                            DropdownMenu(
                                expanded = pingMenu,
                                onDismissRequest = { pingMenu = false },
                                shape = RoundedCornerShape(24.dp),
                                containerColor = gc.menu,
                            ) {
                                pingMenuItems()
                            }
                        }
                        com.carbonvpn.app.ui.glass.GlassToolIcon(
                            icon = com.carbonvpn.app.ui.glass.GlassIcons.Plus,
                            label = stringResource(Res.string.servers_add),
                            onClick = { showAddSheet = true },
                            modifier = Modifier.tourTarget(TourTargets.SERVERS_ADD),
                        )
                        Box {
                            com.carbonvpn.app.ui.glass.GlassToolIcon(
                                icon = com.carbonvpn.app.ui.glass.GlassIcons.More,
                                label = stringResource(Res.string.servers_actions),
                                onClick = { overflowOpen = true },
                                modifier = Modifier.tourTarget(TourTargets.SERVERS_MORE),
                            )
                            DropdownMenu(
                                expanded = overflowOpen,
                                onDismissRequest = { overflowOpen = false },
                                shape = RoundedCornerShape(24.dp),
                                containerColor = gc.menu,
                            ) {
                                if (onDetectServerLocation != null) {
                                    com.carbonvpn.app.ui.glass.CarbonMenuItem(
                                        text = stringResource(Res.string.bento_detect_location_title),
                                        icon = null,
                                        glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Pin,
                                        checked = detectServerLocation,
                                        onClick = {
                                            overflowOpen = false
                                            onDetectServerLocation(!detectServerLocation)
                                        },
                                    )
                                }
                                com.carbonvpn.app.ui.glass.CarbonMenuDivider()
                                overflowItems()
                            }
                        }
                    }
                }
            } else if (bento) {
                com.carbonvpn.app.ui.bento.BentoTopBar(title = stringResource(Res.string.nav_servers)) {
                    Box {
                        if (testing) {
                            com.carbonvpn.app.ui.bento.BentoIconButton(
                                Res.drawable.ic_close,
                                stringResource(Res.string.ping_stop),
                                { PingCoordinator.cancel() },
                            )
                        } else {
                            com.carbonvpn.app.ui.bento.BentoIconButton(
                                Res.drawable.ic_speed,
                                stringResource(Res.string.ping_test),
                                { if (testing) PingCoordinator.cancel() else startRealPing() },
                                modifier = Modifier.tourTarget(TourTargets.SERVERS_PING),
                            )
                        }
                        DropdownMenu(
                            expanded = pingMenu,
                            onDismissRequest = { pingMenu = false },
                            shape = com.carbonvpn.app.ui.glass.carbonMenuShape(MaterialTheme.shapes.largeIncreased),
                            containerColor = com.carbonvpn.app.ui.glass.carbonMenuContainer(),
                        ) {
                            pingMenuItems()
                        }
                    }
                    Box {
                        com.carbonvpn.app.ui.bento.BentoIconButton(
                            Res.drawable.ic_more_vert,
                            stringResource(Res.string.servers_actions),
                            { overflowOpen = true },
                            modifier = Modifier.tourTarget(TourTargets.SERVERS_MORE),
                        )
                        DropdownMenu(
                            expanded = overflowOpen,
                            onDismissRequest = { overflowOpen = false },
                            shape = com.carbonvpn.app.ui.glass.carbonMenuShape(MaterialTheme.shapes.largeIncreased),
                            containerColor = com.carbonvpn.app.ui.glass.carbonMenuContainer(),
                        ) {
                            overflowItems()
                        }
                    }
                    com.carbonvpn.app.ui.bento.MotifButton(
                        shape = androidx.compose.material3.MaterialShapes.Clover4Leaf,
                        container = com.carbonvpn.app.ui.bento.Bento.colors.lime,
                        content = com.carbonvpn.app.ui.bento.Bento.colors.onLime,
                        icon = Res.drawable.ic_add,
                        label = stringResource(Res.string.servers_add),
                        onClick = { showAddSheet = true },
                        onLongClick = { importFromClipboard() },
                        modifier = Modifier.tourTarget(TourTargets.SERVERS_ADD),
                    )
                }
                if (servers.isNotEmpty()) {
                    com.carbonvpn.app.ui.bento.BentoSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(Res.string.bento_search_servers),
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    )
                }
            } else Row(
                Modifier.fillMaxWidth().padding(end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    PageHeader(
                        title = stringResource(Res.string.nav_servers),
                        subtitle = if (servers.isEmpty()) null
                        else stringResource(Res.string.servers_count, headerCount),

                        singleLine = true,
                    )
                }
                Box {
                    IconButton(
                        enabled = !testing,
                        onClick = { if (testing) PingCoordinator.cancel() else startRealPing() },
                        modifier = Modifier.tourTarget(TourTargets.SERVERS_PING),
                    ) {
                        Icon(
                            painterResource(Res.drawable.ic_speed),
                            contentDescription = stringResource(Res.string.ping_test),
                        )
                    }
                    DropdownMenu(
                        expanded = pingMenu,
                        onDismissRequest = { pingMenu = false },
                        shape = com.carbonvpn.app.ui.glass.carbonMenuShape(MaterialTheme.shapes.largeIncreased),
                        containerColor = com.carbonvpn.app.ui.glass.carbonMenuContainer(),
                    ) {
                        pingMenuItems()
                    }
                }

                if (testing) {
                    IconButton(onClick = { PingCoordinator.cancel() }) {
                        Icon(
                            painterResource(Res.drawable.ic_close),
                            contentDescription = stringResource(Res.string.ping_stop),
                        )
                    }
                }

                if (openSubscription != null) {
                    if (updatingSubId == openSubscription.id) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    } else {
                        IconButton(onClick = { updateSubscription(openSubscription) }, enabled = updatingSubId == null) {
                            Icon(
                                painterResource(Res.drawable.ic_sync),
                                contentDescription = stringResource(Res.string.subs_update),
                            )
                        }
                    }
                } else {
                    IconButton(onClick = { showRealDelayNote = true }) {
                        Icon(
                            painterResource(Res.drawable.ic_info),
                            contentDescription = stringResource(Res.string.real_delay_note_title),
                        )
                    }
                }
                if (false) IconButton(
                    onClick = { showSubs = true },
                    modifier = Modifier.tourTarget(TourTargets.SERVERS_SUBS),
                ) {
                    Icon(
                        painterResource(Res.drawable.ic_add_link),
                        contentDescription = stringResource(Res.string.subs_title),
                    )
                }
                Box {
                    IconButton(
                        onClick = { overflowOpen = true },
                        modifier = Modifier.tourTarget(TourTargets.SERVERS_MORE),
                    ) {
                        Icon(
                            painterResource(Res.drawable.ic_more_vert),
                            contentDescription = stringResource(Res.string.servers_actions),
                        )
                    }
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false },
                        shape = com.carbonvpn.app.ui.glass.carbonMenuShape(MaterialTheme.shapes.largeIncreased),
                        containerColor = com.carbonvpn.app.ui.glass.carbonMenuContainer(),
                    ) {
                        overflowItems()
                    }
                }
            }

            pingProgress?.let { p ->
                if (noir) {
                    com.carbonvpn.app.ui.noir.NoirServersPingProgress(real = p.real, done = p.done, total = p.total)
                    return@let
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                    Text(
                        stringResource(
                            if (p.real) Res.string.ping_progress_real else Res.string.ping_progress_tcp,
                            p.done,
                            p.total,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(

                        progress = { if (p.total <= 0) 0f else (p.done.toFloat() / p.total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Carbon: the tabs show once there is something besides Carbon's own servers to reach.
            if (servers.any { it.subscriptionId != com.carbonvpn.app.domain.config.CarbonBuiltIns.SUBSCRIPTION_ID } || subscriptions.size > 1) {
                val counts = remember(servers) { servers.groupingBy { it.subscriptionId }.eachCount() }

                val manualCount = counts[""] ?: 0
                LaunchedEffect(showAllGroup) { if (!showAllGroup && groupIndex == 0) groupIndex = if (manualCount > 0) 1 else 2 }

                val groupRow = androidx.compose.foundation.lazy.rememberLazyListState()
                androidx.compose.foundation.lazy.LazyRow(
                    state = groupRow,
                    contentPadding = PaddingValues(horizontal = if (noir) 16.dp else 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().tourTarget(TourTargets.SERVERS_GROUPS)
                        .mouseDragScroll(groupRow)
                        .mouseWheelScroll(groupRow),
                ) {
                    if (showAllGroup) {
                        item(key = "group-all") {
                            GroupTab(
                                label = stringResource(Res.string.group_all),
                                count = servers.size,
                                selected = groupIndex == 0,
                                onClick = { groupIndex = 0 },
                            )
                        }
                    }
                    if (manualCount > 0 || groupIndex == 1) {
                        item(key = "group-manual") {
                            GroupTab(
                                label = stringResource(Res.string.group_manual),
                                count = manualCount,
                                selected = groupIndex == 1,
                                onClick = { groupIndex = 1 },
                            )
                        }
                    }
                    itemsIndexed(subscriptions, key = { _, sub -> sub.id }) { index, sub ->
                        var menuOpen by remember { mutableStateOf(false) }
                        Box {
                            GroupTab(
                                label = sub.name,
                                count = counts[sub.id] ?: 0,
                                selected = groupIndex == index + 2,
                                onClick = { groupIndex = index + 2 },
                                // Carbon's own servers have no link to update and nothing to edit.
                                onMenu = if (sub.id == com.carbonvpn.app.domain.config.CarbonBuiltIns.SUBSCRIPTION_ID) null else ({ menuOpen = true }),
                            )
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                shape = com.carbonvpn.app.ui.glass.carbonMenuShape(MaterialTheme.shapes.largeIncreased),
                                containerColor = com.carbonvpn.app.ui.glass.carbonMenuContainer(),
                            ) {
                                com.carbonvpn.app.ui.glass.CarbonMenuItem(
                                    text = stringResource(Res.string.subs_update),
                                    icon = Res.drawable.ic_sync,
                                    glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Sync,
                                    enabled = updatingSubId == null,
                                    onClick = {
                                        menuOpen = false
                                        updateSubscription(sub)
                                    },
                                )
                                com.carbonvpn.app.ui.glass.CarbonMenuItem(
                                    text = stringResource(Res.string.subs_title),
                                    icon = Res.drawable.ic_edit,
                                    glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Pencil,
                                    onClick = {
                                        menuOpen = false
                                        showSubs = true
                                    },
                                )
                            }
                        }
                    }
                    item(key = "group-manage") { ManageGroups(Modifier.tourTarget(TourTargets.SERVERS_SUBS)) { showSubs = true } }
                }
            }

            if (noir) com.carbonvpn.app.ui.noir.NoirServersSelectionBar(
                visible = selecting,
                count = selected.size,
                allSelected = selected.size == shownIds.size && shownIds.isNotEmpty(),
                canMove = subscriptions.isNotEmpty(),
                onToggleAll = { selected = if (selected.size == shownIds.size) emptySet() else shownIds.toSet() },
                onMove = { moveSelectionTo = true },
                onDelete = { confirmDeleteSelection = true },
                onClose = {
                    selecting = false
                    selected = emptySet()
                },
            ) else androidx.compose.animation.AnimatedVisibility(visible = selecting) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(Res.string.select_count, selected.size),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            selected = if (selected.size == shownIds.size) emptySet() else shownIds.toSet()
                        }) {
                            Text(
                                stringResource(
                                    if (selected.size == shownIds.size && shownIds.isNotEmpty()) {
                                        Res.string.select_none
                                    } else {
                                        Res.string.select_all
                                    },
                                ),
                            )
                        }
                        IconButton(
                            onClick = { moveSelectionTo = true },
                            enabled = selected.isNotEmpty() && subscriptions.isNotEmpty(),
                        ) {
                            Icon(
                                painterResource(Res.drawable.ic_add_link),
                                contentDescription = stringResource(Res.string.groups_move),
                            )
                        }
                        IconButton(
                            onClick = { confirmDeleteSelection = true },
                            enabled = selected.isNotEmpty(),
                        ) {
                            Icon(
                                painterResource(Res.drawable.ic_delete),
                                contentDescription = stringResource(Res.string.action_delete),
                            )
                        }
                        IconButton(onClick = { selecting = false; selected = emptySet() }) {
                            Icon(
                                painterResource(Res.drawable.ic_close),
                                contentDescription = stringResource(Res.string.action_cancel),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            val swipeLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
            val swipeThreshold = with(LocalDensity.current) { 64.dp.toPx() }
            val groupSwipe = if (true) {
                Modifier
            } else {
                Modifier.pointerInput(subscriptions.size, showAllGroup, swipeLtr) {
                    var travelled = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { _: androidx.compose.ui.geometry.Offset -> travelled = 0f },
                        onDragEnd = {
                            val lowest = if (showAllGroup) 0 else 1
                            val highest = subscriptions.size + 1
                            val forward = if (swipeLtr) travelled <= -swipeThreshold else travelled >= swipeThreshold
                            val back = if (swipeLtr) travelled >= swipeThreshold else travelled <= -swipeThreshold
                            when {
                                forward -> groupIndex = (groupIndex + 1).coerceAtMost(highest)
                                back -> groupIndex = (groupIndex - 1).coerceAtLeast(lowest)
                            }
                        },
                    ) { _: androidx.compose.ui.input.pointer.PointerInputChange, delta: Float ->
                        travelled += delta
                    }
                }
            }

            if (shown.isEmpty() && noir) {
                com.carbonvpn.app.ui.noir.NoirServersEmptyState(
                    onAdd = { showAddSheet = true },
                    onPaste = { importFromClipboard() },
                    modifier = Modifier.fillMaxSize().then(groupSwipe)
                        .padding(bottom = contentPadding.calculateBottomPadding()),
                )
            } else if (shown.isEmpty()) {
                EmptyState(
                    Modifier.fillMaxSize().then(groupSwipe)
                        .padding(bottom = contentPadding.calculateBottomPadding()),
                )
            } else {
                val gridPadding = PaddingValues(
                    start = if (modern) 16.dp else 20.dp,
                    end = if (modern) 16.dp else 20.dp,
                    top = if (modern) 4.dp else 0.dp,
                    bottom = contentPadding.calculateBottomPadding() + if (modern) 16.dp else 88.dp,
                )

                val card: @Composable (VpnProfile, Int, Int) -> Unit = { profile, position, count ->
                    val onCardClick = {
                        if (selecting) {
                            selected = if (profile.id in selected) selected - profile.id
                            else selected + profile.id
                        } else if (com.carbonvpn.app.domain.config.CarbonMethods.kindOf(profile) != null) {
                            com.carbonvpn.app.ui.carbon.CarbonMethodUi.open(com.carbonvpn.app.domain.config.CarbonMethods.kindOf(profile)!!)
                        } else {
                            repository.setActive(profile.id)
                            onServerActivated()
                        }
                    }
                    val shareLink = runCatching { repository.shareLinkOf(profile) }.getOrNull()
                    val onShare = {
                        val pl = runCatching { repository.shareLinkOf(profile) }.getOrNull()
                        if (pl == null) platform.toast(lockedCannotShare) else platform.shareText(pl)
                    }
                    val onShareQr = {
                        qrTarget = runCatching { repository.shareLinkOf(profile) }.getOrNull()
                            ?.let { profile.name to it }
                    }
                    val onRename = { renameTarget = profile }
                    val onEdit = {
                        val method = com.carbonvpn.app.domain.config.CarbonMethods.kindOf(profile)
                        if (method != null) com.carbonvpn.app.ui.carbon.CarbonMethodUi.open(method) else editTarget = profile
                    }
                    val onMoveGroup = { moveTarget = profile }
                    val onPingTcp: () -> Unit = {
                        scope.launch(kotlinx.coroutines.Dispatchers.Default) {
                            repository.clearPings(listOf(profile.id), persist = false)
                            val ms = PingService.tcpPing(profile.address, profile.port)
                            val cc = if (ms > 0 && detectServerLocation) GeoLookup.countryOf(profile.address) else null
                            repository.setPing(profile.id, if (ms > 0) ms.toInt() else PingService.FAILED_PING, cc)
                        }
                    }
                    val onPingReal: () -> Unit = {
                        scope.launch(kotlinx.coroutines.Dispatchers.Default) {
                            repository.clearPings(listOf(profile.id), persist = false)
                            val ms = PingService.realDelay(
                                profile,
                                url = delayTestUrl.ifBlank { com.carbonvpn.app.data.net.NetworkInfoRepository.DELAY_TEST_URL },
                            )
                            val cc = if (ms > 0 && detectServerLocation) GeoLookup.countryOf(profile.address) else null
                            repository.setPing(profile.id, if (ms > 0) ms.toInt() else PingService.FAILED_PING, cc)
                        }
                    }
                    val onDelete = {
                        if (confirmRemove) deleteTarget = profile else repository.remove(profile.id)
                    }
                    val subscriptionName: String? = null // Carbon: no subscription label on rows
                    val isFaLocale = androidx.compose.ui.text.intl.Locale.current.language == "fa"
                    val shownName = com.carbonvpn.app.domain.config.CarbonBuiltIns.displayName(profile, isFaLocale)
                    val shownTransport = com.carbonvpn.app.domain.config.CarbonBuiltIns.displayLabel(profile, isFaLocale)
                    if (noir) {
                        val typeLabel = if (profile.isCustom) stringResource(Res.string.servers_custom_config) else shownTransport
                        val moveGroup = if (subscriptions.isNotEmpty()) onMoveGroup else null
                        com.carbonvpn.app.ui.noir.NoirServersRow(
                            profile = profile,
                            displayName = shownName,
                            detail = if (groupIndex == 0 && subscriptionName != null) {
                                typeLabel.removeSuffix(" · sing-box") + " · " + subscriptionName +
                                    if (typeLabel.endsWith(" · sing-box")) " · sing-box" else ""
                            } else {
                                typeLabel
                            },
                            country = if (detectServerLocation) com.carbonvpn.app.domain.config.ProfileCountry.of(profile) else null,
                            subscription = subscriptionName,
                            active = profile.id == activeId,
                            connection = noirConnection,
                            selecting = selecting,
                            selected = profile.id in selected,
                            expanded = noirOpenId == profile.id,
                            onExpandedChange = { noirOpenId = if (it) profile.id else null },
                            onClick = onCardClick,
                            canShare = shareLink != null,
                            onPingReal = onPingReal,
                            onPingTcp = onPingTcp,
                            onShare = onShare,
                            onShareQr = onShareQr,
                            onEdit = onEdit,
                            onRename = onRename,
                            onMoveGroup = moveGroup,
                            onDelete = onDelete,
                            tag = if (com.carbonvpn.app.domain.config.CarbonBuiltIns.keepsIp(profile)) stringResource(Res.string.carbon_same_ip) else null,
                            onTogglePin = { repository.togglePin(profile.id) },
                            onToggleCdnDecoy = { repository.toggleCdnDecoy(profile.id) },
                        ) { close ->
                            ServerMenuItems(
                                profile = profile,
                                shareLink = shareLink,
                                onShare = onShare,
                                onShareQr = onShareQr,
                                onEdit = onEdit,
                                onRename = onRename,
                                onMoveGroup = moveGroup,
                                onPingTcp = onPingTcp,
                                onPingReal = onPingReal,
                                onDelete = onDelete,
                                close = close,
                                onTogglePin = { repository.togglePin(profile.id) },
                                onToggleCdnDecoy = { repository.toggleCdnDecoy(profile.id) },
                            )
                        }
                    } else if (glass) {
                        val typeLabel = if (profile.isCustom) stringResource(Res.string.servers_custom_config) else shownTransport
                        com.carbonvpn.app.ui.glass.GlassServerRow(
                            name = shownName,
                            detail = if (groupIndex == 0 && subscriptionName != null) {
                                typeLabel.removeSuffix(" · sing-box") + " · " + subscriptionName +
                                    if (typeLabel.endsWith(" · sing-box")) " · sing-box" else ""
                            } else {
                                typeLabel
                            },
                            country = if (detectServerLocation) com.carbonvpn.app.domain.config.ProfileCountry.of(profile) else null,
                            pingMs = profile.lastPingMs,
                            active = profile.id == activeId,
                            selecting = selecting,
                            selected = profile.id in selected,
                            position = position,
                            count = count,
                            twoColumns = twoColumns,
                            onClick = onCardClick,
                            modifier = if (twoColumns) Modifier.fillMaxHeight() else Modifier,
                            emoji = com.carbonvpn.app.domain.config.CarbonBuiltIns.emojiOf(profile, withFlag = detectServerLocation),
                            tag = if (com.carbonvpn.app.domain.config.CarbonBuiltIns.keepsIp(profile)) stringResource(Res.string.carbon_same_ip) else null,
                            pinned = profile.pinned,
                        ) { close ->
                            ServerMenuItems(
                                profile = profile,
                                shareLink = shareLink,
                                onShare = onShare,
                                onShareQr = onShareQr,
                                onEdit = onEdit,
                                onRename = onRename,
                                onMoveGroup = onMoveGroup,
                                onPingTcp = onPingTcp,
                                onPingReal = onPingReal,
                                onDelete = onDelete,
                                close = close,
                                onTogglePin = { repository.togglePin(profile.id) },
                                onToggleCdnDecoy = { repository.toggleCdnDecoy(profile.id) },
                            )
                        }
                    } else if (bento) {
                        val typeLabel = if (profile.isCustom) stringResource(Res.string.servers_custom_config) else shownTransport
                        com.carbonvpn.app.ui.bento.BentoServerRow(
                            name = shownName,
                            detail = if (groupIndex == 0 && subscriptionName != null) {
                                typeLabel.removeSuffix(" · sing-box") + " · " + subscriptionName +
                                    if (typeLabel.endsWith(" · sing-box")) " · sing-box" else ""
                            } else {
                                typeLabel
                            },
                            country = if (detectServerLocation) com.carbonvpn.app.domain.config.ProfileCountry.of(profile) else null,
                            pingMs = profile.lastPingMs,
                            showPing = personalization.showServerPing,
                            active = profile.id == activeId,
                            selecting = selecting,
                            selected = profile.id in selected,
                            shape = if (twoColumns) com.carbonvpn.app.ui.bento.BentoShapes.small()
                            else com.carbonvpn.app.ui.bento.BentoShapes.row(position, count),
                            onClick = onCardClick,
                            modifier = if (twoColumns) Modifier.fillMaxHeight() else Modifier,
                            tag = if (com.carbonvpn.app.domain.config.CarbonBuiltIns.keepsIp(profile)) stringResource(Res.string.carbon_same_ip) else null,
                            pinned = profile.pinned,
                        ) { close ->
                            ServerMenuItems(
                                profile = profile,
                                shareLink = shareLink,
                                onShare = onShare,
                                onShareQr = onShareQr,
                                onEdit = onEdit,
                                onRename = onRename,
                                onMoveGroup = onMoveGroup,
                                onPingTcp = onPingTcp,
                                onPingReal = onPingReal,
                                onDelete = onDelete,
                                close = close,
                                onTogglePin = { repository.togglePin(profile.id) },
                                onToggleCdnDecoy = { repository.toggleCdnDecoy(profile.id) },
                            )
                        }
                    } else {
                        ServerCard(
                            modifier = if (twoColumns) Modifier.fillMaxHeight() else Modifier,
                            profile = profile,
                            active = profile.id == activeId,
                            personalization = personalization,
                            subscriptionName = subscriptionName,
                            selecting = selecting,
                            isSelected = profile.id in selected,
                            onClick = onCardClick,
                            shareLink = shareLink,
                            onShare = onShare,
                            onShareQr = onShareQr,
                            onRename = onRename,
                            onEdit = onEdit,
                            onMoveGroup = onMoveGroup,
                            onPingTcp = onPingTcp,
                            onPingReal = onPingReal,
                            onDelete = onDelete,
                        )
                    }
                }

                val gridState = rememberLazyGridState()
                val noirEntrance = remember(groupIndex) { System.currentTimeMillis() }
                var order by remember { mutableStateOf(shown) }
                LaunchedEffect(shown) { order = shown }
                val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->

                    val fromIndex = order.indexOfFirst { it.id == from.key }
                    val toIndex = order.indexOfFirst { it.id == to.key }
                    if (fromIndex >= 0 && toIndex >= 0) {
                        order = order.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = if (noir) com.carbonvpn.app.ui.noir.NoirServersColumns(twoColumns) else GridCells.Fixed(if (twoColumns) 2 else 1),
                        modifier = Modifier.fillMaxSize().then(groupSwipe).mouseDragScrollVertical(gridState),
                        contentPadding = gridPadding,
                        horizontalArrangement = Arrangement.spacedBy(if (modern) 8.dp else personalization.density.gapDp.dp),
                        verticalArrangement = Arrangement.spacedBy(
                            when {
                                noir -> com.carbonvpn.app.ui.noir.noirServersGap()
                                glass && !twoColumns -> 0.dp
                                bento && !twoColumns -> 2.dp
                                modern -> 8.dp
                                else -> personalization.density.gapDp.dp
                            },
                        ),
                    ) {
                        if (false && noir && openSubscription != null) { // Carbon: no subscription card
                            item(key = "provider-${openSubscription.id}", span = { GridItemSpan(maxLineSpan) }) {
                                com.carbonvpn.app.ui.noir.NoirServersProviderCard(
                                    sub = openSubscription,
                                    serverCount = shown.size,
                                    updatedAgo = com.carbonvpn.app.ui.bento.bentoUpdatedAgo(openSubscription.lastUpdated),
                                    updating = updatingSubId == openSubscription.id,
                                    onUpdate = { updateSubscription(openSubscription) },
                                    onManage = { showSubs = true },
                                    onOpenUrl = { platform.openUri(it) },
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                        }
                        if (false && glass && openSubscription != null) { // Carbon: no subscription card
                            item(key = "provider-${openSubscription.id}", span = { GridItemSpan(maxLineSpan) }) {
                                com.carbonvpn.app.ui.glass.GlassProviderCard(
                                    sub = openSubscription,
                                    serverCount = shown.size,
                                    updatedAgo = com.carbonvpn.app.ui.bento.bentoUpdatedAgo(openSubscription.lastUpdated),
                                    updating = updatingSubId == openSubscription.id,
                                    animate = !reduceMotion,
                                    onUpdate = { updateSubscription(openSubscription) },
                                    onManage = { showSubs = true },
                                    onOpenUrl = { platform.openUri(it) },
                                    modifier = Modifier.padding(bottom = 12.dp),
                                )
                            }
                        }
                        if (false && bento && openSubscription != null) { // Carbon: no subscription card
                            item(key = "provider-${openSubscription.id}", span = { GridItemSpan(maxLineSpan) }) {
                                com.carbonvpn.app.ui.bento.BentoProviderCard(
                                    sub = openSubscription,
                                    serverCount = shown.size,
                                    updatedAgo = com.carbonvpn.app.ui.bento.bentoUpdatedAgo(openSubscription.lastUpdated),
                                    updating = updatingSubId == openSubscription.id,
                                    onUpdate = { updateSubscription(openSubscription) },
                                    onManage = { showSubs = true },
                                    onOpenUrl = { platform.openUri(it) },
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                        }
                        if (!globalSignedIn) { // Carbon: once signed in, Mozilla lives in Settings only
                            item(key = "global-sign-in", span = { GridItemSpan(maxLineSpan) }) {
                                com.carbonvpn.app.ui.carbon.CarbonGlobalSignInRow(Modifier.padding(bottom = 10.dp))
                            }
                        }
                        if (autoMembers.size >= 2) {
                            item(key = "auto-select", span = { GridItemSpan(maxLineSpan) }) {
                                AutoSelectCard(
                                    groupLabel = autoLabel,
                                    memberCount = autoMembers.size,
                                    active = activeId == autoId,
                                    live = autoLive,
                                    memberName = { id -> profiles.firstOrNull { it.id == id }?.name },
                                    onSelect = {
                                        repository.setActive(autoId)
                                        onServerActivated()
                                    },
                                    onDetails = { showAutoSheet = true },
                                    personalization = personalization,
                                    modifier = if (modern) Modifier.padding(bottom = if (glass) 12.dp else 8.dp) else Modifier,
                                )
                            }
                        }
                        val needle = (if (glass) glassSearch?.query.orEmpty() else query).trim().lowercase()
                        val visibleOrder = if (needle.isEmpty()) order else order.filter { p ->
                            p.name.lowercase().contains(needle) || (!p.isCarbon && p.address.lowercase().contains(needle)) ||
                                p.transportLabel.lowercase().contains(needle) || p.protocol.lowercase().contains(needle)
                        }
                        if (noir && needle.isNotEmpty() && visibleOrder.isEmpty()) {
                            item(key = "noir-no-match", span = { GridItemSpan(maxLineSpan) }) {
                                com.carbonvpn.app.ui.noir.NoirServersNoMatch(onClear = { query = "" })
                            }
                        }
                        gridItemsIndexed(visibleOrder, key = { _, p -> p.id }) { position, profile ->
                            ReorderableItem(reorderState, key = profile.id) {
                                Box(

                                    Modifier
                                        .then(
                                            if (noir) Modifier.noirServersRise(position, noirEntrance)
                                            else Modifier.springEntrance(position, entranceStart, springIn),
                                        )
                                        .then(if (twoColumns && !noir) Modifier.fillMaxHeight() else Modifier)

                                        .then(if (position == 0) Modifier.tourTarget(TourTargets.SERVER_CARD) else Modifier)
                                        .then(

                                            if (selecting || needle.isNotEmpty()) Modifier
                                            else Modifier.longPressDraggableHandle(
                                                onDragStopped = { repository.reorder(order.map { it.id }) },
                                            ),
                                        ),
                                ) {
                                    card(profile, position, visibleOrder.size)
                                }
                            }
                        }
                    }
                    GridScrollbar(
                        state = gridState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(
                                top = gridPadding.calculateTopPadding(),
                                bottom = gridPadding.calculateBottomPadding(),
                                end = 2.dp,
                            ),
                    )
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = fanOpen,
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) { fanOpen = false },
            )
        }

        if (!modern) Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = contentPadding.calculateBottomPadding() + 14.dp),
        ) {
            SpeedDialAction(
                visible = fanOpen,
                delayMs = 90,
                icon = Res.drawable.ic_edit,
                label = stringResource(Res.string.servers_add_manual),
            ) {
                fanOpen = false
                showManual = true
            }
            SpeedDialAction(
                visible = fanOpen,
                delayMs = 45,
                icon = Res.drawable.ic_content_paste,
                label = stringResource(Res.string.servers_add_clipboard),
            ) {
                fanOpen = false
                importFromClipboard()
            }
            SpeedDialAction(
                visible = fanOpen,
                delayMs = 0,
                icon = Res.drawable.ic_more_vert,
                label = stringResource(Res.string.servers_add_more),
            ) {
                fanOpen = false
                showAddSheet = true
            }

            val rotation by androidx.compose.animation.core.animateFloatAsState(
                if (fanOpen) 45f else 0f, label = "fabRotation",
            )
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(56.dp)
                    .tourTarget(TourTargets.SERVERS_ADD)
                    .combinedClickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = androidx.compose.material3.ripple(),
                        onClick = { showAddSheet = true },
                        onLongClick = { fanOpen = true },
                    ),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(Res.drawable.ic_add),
                        stringResource(Res.string.servers_add),
                        modifier = Modifier.graphicsLayer { rotationZ = rotation },
                    )
                }
            }
        }
    }

    ovpnPrompt?.let { prompt ->
        var username by remember(prompt) { mutableStateOf("") }
        var password by remember(prompt) { mutableStateOf("") }
        val save = {
            val text = prompt.text
            val name = prompt.name
            val user = username
            val pass = password
            ovpnPrompt = null
            scope.launch {
                repository.addOvpn(text, name = name, username = user, password = pass)
                    .onSuccess { platform.toast(getString(Res.string.servers_imported, 1)) }
                    .onFailure { toastImportFailure(it) }
            }
            Unit
        }
        AlertDialog(
            onDismissRequest = { ovpnPrompt = null },
            title = { Text(stringResource(Res.string.ovpn_credentials_title)) },
            text = {
                Column {
                    Text(stringResource(Res.string.ovpn_credentials_body, prompt.name))
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        singleLine = true,
                        label = { Text(stringResource(Res.string.ovpn_username)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        singleLine = true,
                        label = { Text(stringResource(Res.string.ovpn_password)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = save) { Text(stringResource(Res.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { ovpnPrompt = null }) { Text(stringResource(Res.string.action_cancel)) }
            },
        )
    }

    if (showAddSheet) {
        AddServerSheet(
            onDismiss = { showAddSheet = false },
            onPasteLink = {
                showAddSheet = false
                importFromClipboard()
            },
            onImportFile = {
                showAddSheet = false
                importFromFile()
            },
            onScanQr = {
                showAddSheet = false
                platform.scanQrCode { text -> if (text != null) importScanned(text) }
            },
            onScanQrImage = {
                showAddSheet = false
                platform.scanQrFromImage { text -> if (text != null) importScanned(text) }
            },
            onManual = {
                showAddSheet = false
                showManual = true
            },
            onCustom = {
                showAddSheet = false
                showCustomJson = true
            },
            onPsiphon = {
                showAddSheet = false
                showPsiphon = true
            },
            onDnsTunnel = {
                showAddSheet = false
                showDnsTunnel = true
            },
            onMasterDns = {
                showAddSheet = false
                showMasterDns = true
            },
            onOpenConnect = {
                showAddSheet = false
                showOpenConnect = true
            },
            onIkev2 = {
                showAddSheet = false
                showIkev2 = true
            },
            onTor = {
                showAddSheet = false
                repository.addTor("Tor")

                toastRes(Res.string.tor_added)
            },
            onSsh = {
                showAddSheet = false
                showSsh = true
            },
            onWarp = {
                showAddSheet = false
                showWarp = true
            },
            onSniSpoof = {
                showAddSheet = false
                showSniSpoof = true
            },
            onProxyChain = {
                showAddSheet = false
                showProxyChain = true
            },
            onCrossChain = {
                showAddSheet = false
                showCrossChain = true
            },
            onSubscription = {
                showAddSheet = false
                showSubs = true
            },
        )
    }

    if (showWarp) {
        WarpDialog(
            onDismiss = { showWarp = false },
            onRegistered = { link ->
                showWarp = false
                repository.importText(link)
                    .onSuccess { toastRes(Res.string.warp_added) }
                    .onFailure { toastImportFailure(it) }
            },
        )
    }

    if (showManual) {
        ManualConfigSheet(
            onDismiss = { showManual = false },
            onSave = { link ->
                showManual = false
                repository.importText(link)
                    .onSuccess { toastRes(Res.string.servers_imported, it) }
                    .onFailure { toastImportFailure(it) }
            },
        )
    }

    if (showDnsTunnel) {
        DnsTunnelSheet(
            repository = repository,
            onDismiss = { showDnsTunnel = false },
            onSave = { name, settings ->
                showDnsTunnel = false
                repository.addDnsTunnel(settings, name)
                onServerActivated()
            },
        )
    }

    if (showMasterDns) {
        MasterDnsSheet(
            repository = repository,
            onDismiss = { showMasterDns = false },
            onSave = { name, settings ->
                showMasterDns = false
                repository.addMasterDns(settings, name)
                onServerActivated()
            },
        )
    }

    if (showOpenConnect) {
        OpenConnectSheet(
            onDismiss = { showOpenConnect = false },
            onSave = { name, settings ->
                showOpenConnect = false
                repository.addOpenConnect(settings, name)
                onServerActivated()
            },
        )
    }

    if (showIkev2) {
        Ikev2Sheet(
            onDismiss = { showIkev2 = false },
            onSave = { name, settings ->
                showIkev2 = false
                repository.addIkev2(settings, name)
                onServerActivated()
            },
        )
    }

    if (showSsh) {
        SshSheet(
            onDismiss = { showSsh = false },
            onSave = { name, settings ->
                showSsh = false
                repository.addSsh(settings, name)
                onServerActivated()
            },
        )
    }

    if (showSniSpoof) {
        SniSpoofSheet(
            candidates = spoofCandidates,
            onDismiss = { showSniSpoof = false },
            onSave = { name, settings ->
                showSniSpoof = false
                repository.addSniSpoof(settings, name)
                onServerActivated()
            },
        )
    }

    if (showProxyChain) {
        ProxyChainSheet(
            candidates = chainCandidates,
            onDismiss = { showProxyChain = false },
            onSave = { name, memberIds ->
                showProxyChain = false
                repository.addProxyChain(memberIds, name)
                onServerActivated()
            },
        )
    }

    if (showCrossChain) {
        CrossChainSheet(
            exits = crossExits,
            carriers = crossCarriers,
            pairError = crossPairError,
            onDismiss = { showCrossChain = false },
            onSave = { name, innerId, outerId ->
                showCrossChain = false
                repository.addCrossChain(innerId = innerId, outerId = outerId, name = name)
                onServerActivated()
            },
        )
    }

    if (showPsiphon) {
        PsiphonSheet(
            onDismiss = { showPsiphon = false },
            onSave = { name, settings ->
                showPsiphon = false
                repository.addPsiphon(settings, name)
                onServerActivated()
            },
        )
    }

    if (showSubs) {
        SubscriptionsSheet(
            repository = repository,
            onDismiss = { showSubs = false },
        )
    }

    if (showCustomJson) {
        RawJsonSheet(
            title = stringResource(Res.string.servers_add_custom),
            initial = "",
            onDismiss = { showCustomJson = false },
            onSave = { text ->
                repository.importText(text).fold(
                    onSuccess = { count ->
                        if (count > 0) {
                            toastRes(Res.string.servers_imported, count)
                            showCustomJson = false
                            null
                        } else {
                            customJsonInvalid
                        }
                    },
                    onFailure = { it.message?.take(160)?.ifBlank { null } ?: customJsonInvalid },
                )
            },
            allowList = true,
        )
    }

    if (obfuscateCandidates.isNotEmpty()) {
        val pending = obfuscateCandidates
        AlertDialog(
            onDismissRequest = { obfuscateCandidates = emptyList() },
            title = { Text(stringResource(Res.string.wg_obfuscate_title)) },
            text = { Text(stringResource(Res.string.wg_obfuscate_body, pending.size)) },
            confirmButton = {
                TextButton(onClick = {
                    val n = repository.enableWireguardObfuscation(pending)
                    obfuscateCandidates = emptyList()
                    toastRes(Res.string.wg_obfuscate_done, n)
                }) { Text(stringResource(Res.string.wg_obfuscate_enable)) }
            },
            dismissButton = {
                TextButton(onClick = { obfuscateCandidates = emptyList() }) {
                    Text(stringResource(Res.string.wg_obfuscate_keep))
                }
            },
        )
    }

    qrTarget?.let { (qrTitle, qrText) ->
        com.carbonvpn.app.ui.components.QrDialog(
            title = qrTitle,
            text = qrText,
            copyLabel = stringResource(Res.string.action_copy),
            shareLabel = stringResource(Res.string.action_share),
            closeLabel = stringResource(Res.string.action_close),
            unsupportedLabel = stringResource(Res.string.qr_too_large),
            onCopy = { platform.copyToClipboard(qrText); toastRes(Res.string.copied) },
            onShare = { platform.shareText(qrText) },
            onDismiss = { qrTarget = null },
        )
    }

    editTarget?.let { target ->
        val singBoxFormLink = remember(target.id, editAsJson) { if (editAsJson) null else singBoxFormLinkOf(target) }
        val singBoxExtras = remember(target.id, editAsJson) {
            if (editAsJson) {
                null
            } else {
                (target.source as? com.carbonvpn.app.domain.config.ProfileSource.SingBox)?.json
                    ?.let { com.carbonvpn.app.domain.config.SingBoxLinks.fragmentExtras(it) }
            }
        }
        when {
            singBoxFormLink != null -> {
                ManualConfigSheet(
                    initialSingBoxLink = singBoxFormLink,
                    onEditJson = { editAsJson = true },
                    onDismiss = { editTarget = null },
                    onSave = { link ->
                        val updated = runCatching {
                            VpnProfile.fromAnyLink(
                                link = link,
                                id = target.id,
                                addedAt = target.addedAt,
                                subscriptionId = target.subscriptionId,
                            )
                        }.getOrNull()
                        if (updated == null) {
                            toastRes(Res.string.config_invalid)
                        } else {
                            val kept = singBoxExtras?.let { extras ->
                                (updated.source as? com.carbonvpn.app.domain.config.ProfileSource.SingBox)?.let { src ->
                                    updated.copy(source = src.copy(json = com.carbonvpn.app.domain.config.SingBoxLinks.withExtras(src.json, extras)))
                                }
                            } ?: updated
                            repository.update(kept.copy(lastPingMs = target.lastPingMs, countryCode = target.countryCode))
                            toastRes(Res.string.saved)
                        }
                        editTarget = null
                    },
                )
            }
            target.isSingBox && target.standardLink == null || target.isSingBoxConfig -> {
                val source = target.source
                RawJsonSheet(
                    title = stringResource(Res.string.singbox_json_title),
                    initial = when (source) {
                        is com.carbonvpn.app.domain.config.ProfileSource.SingBox -> source.json
                        is com.carbonvpn.app.domain.config.ProfileSource.SingBoxConfig -> source.json
                        else -> ""
                    },
                    onDismiss = { editTarget = null },
                    onSave = { text ->
                        repository.updateSingBox(target.id, text).fold(
                            onSuccess = {
                                toastRes(Res.string.saved)
                                editTarget = null
                                null
                            },
                            onFailure = { it.message?.take(160)?.ifBlank { null } ?: singBoxJsonInvalid },
                        )
                    },
                    flavour = JsonFlavour.SingBox,
                )
            }
            target.isCustom -> {
                RawJsonSheet(
                    title = stringResource(Res.string.custom_json_title),
                    initial = target.rawPayload().orEmpty(),
                    onDismiss = { editTarget = null },
                    onSave = { text ->
                        repository.updateRawJson(target.id, text).fold(
                            onSuccess = {
                                toastRes(Res.string.saved)
                                editTarget = null
                                null
                            },
                            onFailure = { it.message?.take(160)?.ifBlank { null } ?: customJsonInvalid },
                        )
                    },
                )
            }

            target.isPsiphon -> {
                PsiphonSheet(
                    initial = target.psiphonSettings(),
                    initialName = target.name,
                    onDismiss = { editTarget = null },
                    onSave = { name, settings ->
                        repository.addPsiphon(settings, name, id = target.id)
                        toastRes(Res.string.saved)
                        editTarget = null
                    },
                )
            }
            target.isDnsTunnel -> {
                DnsTunnelSheet(
                    initial = target.dnsTunnelSettings(),
                    initialName = target.name,
                    repository = repository,
                    onDismiss = { editTarget = null },
                    onSave = { name, settings ->

                        repository.addDnsTunnel(settings, name, id = target.id)
                        toastRes(Res.string.saved)
                        editTarget = null
                    },
                )
            }
            target.isMasterDns -> {
                MasterDnsSheet(
                    initial = target.masterDnsSettings(),
                    initialName = target.name,
                    repository = repository,
                    onDismiss = { editTarget = null },
                    onSave = { name, settings ->
                        repository.addMasterDns(settings, name, id = target.id)
                        toastRes(Res.string.saved)
                        editTarget = null
                    },
                )
            }
            target.isOpenConnect -> {
                OpenConnectSheet(
                    initial = target.openConnectSettings(),
                    initialName = target.name,
                    onDismiss = { editTarget = null },
                    onSave = { name, settings ->
                        repository.addOpenConnect(settings, name, id = target.id)
                        toastRes(Res.string.saved)
                        editTarget = null
                    },
                )
            }
            target.isIkev2 -> {
                Ikev2Sheet(
                    initial = target.ikev2Settings(),
                    initialName = target.name,
                    onDismiss = { editTarget = null },
                    onSave = { name, settings ->
                        repository.addIkev2(settings, name, id = target.id)
                        toastRes(Res.string.saved)
                        editTarget = null
                    },
                )
            }
            target.isSniSpoof -> {
                SniSpoofSheet(
                    candidates = spoofCandidates,
                    initial = target.sniSpoofSettings(),
                    initialName = target.name,
                    onDismiss = { editTarget = null },
                    onSave = { name, settings ->
                        repository.addSniSpoof(settings, name, id = target.id)
                        toastRes(Res.string.saved)
                        editTarget = null
                    },
                )
            }
            target.isProxyChain -> {
                ProxyChainSheet(
                    candidates = chainCandidates,
                    initialName = target.name,
                    initialMemberIds = target.proxyChainSettings().orEmpty(),
                    onDismiss = { editTarget = null },
                    onSave = { name, memberIds ->
                        repository.addProxyChain(memberIds, name, id = target.id)
                        toastRes(Res.string.saved)
                        editTarget = null
                    },
                )
            }
            target.isCrossChain -> {
                val (inId, outId) = target.crossChainSettings() ?: ("" to "")
                CrossChainSheet(
                    exits = crossExits,
                    carriers = crossCarriers,
                    pairError = crossPairError,
                    initialName = target.name,
                    initialInnerId = inId,
                    initialOuterId = outId,
                    onDismiss = { editTarget = null },
                    onSave = { name, innerId, outerId ->
                        repository.addCrossChain(innerId, outerId, name, id = target.id)
                        toastRes(Res.string.saved)
                        editTarget = null
                    },
                )
            }
            target.isSsh -> {
                SshSheet(
                    initial = target.sshSettings(),
                    initialName = target.name,
                    onDismiss = { editTarget = null },
                    onSave = { name, settings ->
                        repository.update(
                            VpnProfile.fromSsh(settings = settings, id = target.id, addedAt = target.addedAt, name = name),
                        )
                        toastRes(Res.string.saved)
                        editTarget = null
                    },
                )
            }
            else -> {
                val parsed = remember(target.id) { target.linkServer }
                if (parsed == null) {
                    LaunchedEffect(target.id) {
                        toastRes(Res.string.edit_unsupported)
                        editTarget = null
                    }
                } else {
                    ManualConfigSheet(
                        initial = parsed,
                        onDismiss = { editTarget = null },
                        onSave = { link ->
                            val updated = runCatching {
                                VpnProfile.fromAnyLink(
                                    link = link,
                                    id = target.id,
                                    addedAt = target.addedAt,
                                    subscriptionId = target.subscriptionId,
                                )
                            }.getOrNull()
                            if (updated == null) {
                                toastRes(Res.string.config_invalid)
                            } else {
                                repository.update(updated.copy(lastPingMs = target.lastPingMs))
                                toastRes(Res.string.saved)
                            }
                            editTarget = null
                        },
                    )
                }
            }
        }
    }

    renameTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        val save = {
            repository.rename(target.id, name.trim().ifBlank { target.name })
            renameTarget = null
        }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(Res.string.servers_rename)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = save) { Text(stringResource(Res.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }

    confirmDeleteInvalid?.let { count ->
        AlertDialog(
            onDismissRequest = { confirmDeleteInvalid = null },
            icon = { Icon(painterResource(Res.drawable.ic_delete), null) },
            title = { Text(stringResource(Res.string.del_invalid)) },
            text = { Text(stringResource(Res.string.del_invalid_confirm, count)) },
            confirmButton = {
                TextButton(
                    enabled = count > 0,
                    onClick = {
                        confirmDeleteInvalid = null
                        scope.launch {
                            val removed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                repository.removeInvalid()
                            }
                            toastRes(Res.string.removed_count, removed)
                        }
                    },
                ) { Text(stringResource(Res.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteInvalid = null }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            icon = { Icon(painterResource(Res.drawable.ic_delete), null) },
            title = { Text(stringResource(Res.string.del_all)) },
            text = { Text(stringResource(Res.string.del_all_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false

                    val removed = servers.size
                    repository.removeAll { !it.isLocked }
                    toastRes(Res.string.removed_count, removed)
                }) { Text(stringResource(Res.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }

    if (moveSelectionTo) {
        AlertDialog(
            onDismissRequest = { moveSelectionTo = false },
            title = { Text(stringResource(Res.string.groups_move)) },
            text = {
                Column {
                    listOf("" to stringResource(Res.string.groups_manual)).plus(
                        subscriptions.map { it.id to it.name },
                    ).forEach { (id, label) ->
                        TextButton(
                            onClick = {
                                val moved = selected.size
                                repository.moveToGroup(selected, id)
                                moveSelectionTo = false
                                selecting = false
                                selected = emptySet()
                                toastRes(Res.string.select_moved, moved)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(label, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { moveSelectionTo = false }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }

    if (confirmDeleteSelection) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSelection = false },
            title = { Text(stringResource(Res.string.action_delete)) },
            text = { Text(stringResource(Res.string.select_delete_confirm, selected.size)) },
            confirmButton = {
                TextButton(onClick = {
                    val n = selected.size
                    repository.removeAll(selected)
                    confirmDeleteSelection = false
                    selecting = false
                    selected = emptySet()
                    toastRes(Res.string.removed_count, n)
                }) { Text(stringResource(Res.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelection = false }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }

    moveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text(stringResource(Res.string.groups_move)) },
            text = {
                Column {
                    listOf("" to stringResource(Res.string.groups_manual)).plus(
                        subscriptions.map { it.id to it.name },
                    ).forEach { (id, label) ->
                        TextButton(
                            onClick = {
                                repository.moveToGroup(target.id, id)
                                moveTarget = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                label,
                                modifier = Modifier.weight(1f),
                                fontWeight = if (target.subscriptionId == id) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { moveTarget = null }) { Text(stringResource(Res.string.action_cancel)) }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            icon = { Icon(painterResource(Res.drawable.ic_delete), null) },
            title = { Text(stringResource(Res.string.servers_delete_confirm_title)) },
            text = { Text(stringResource(Res.string.servers_delete_confirm_body, target.name)) },
            confirmButton = {
                TextButton(onClick = {
                    repository.remove(target.id)
                    deleteTarget = null
                }) { Text(stringResource(Res.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }
}

/** Ends the row of groups: where links and groups are added and changed. It is no group itself, so it has no name there. */
@Composable
private fun ManageGroups(modifier: Modifier, onClick: () -> Unit) {
    val look = com.carbonvpn.app.ui.settings.AiLook.current()
    Box(
        modifier.size(width = 48.dp, height = 40.dp).clip(RoundedCornerShape(50)).background(look.fill).border(1.dp, look.line, RoundedCornerShape(50))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(com.carbonvpn.app.ui.glass.GlassIcons.Pencil, stringResource(Res.string.subs_title), tint = look.soft, modifier = Modifier.size(17.dp)) }
}

@Composable
private fun GroupTab(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onMenu: (() -> Unit)? = null,
) {
    if (com.carbonvpn.app.ui.noir.Noir.active) {
        com.carbonvpn.app.ui.noir.NoirChip(
            label = label,
            selected = selected,
            onClick = onClick,
            count = count,
            onLongClick = onMenu,
            modifier = if (onMenu != null) Modifier.onSecondaryClick(onMenu) else Modifier,
        )
        return
    }
    if (com.carbonvpn.app.ui.glass.Glass.active) {
        com.carbonvpn.app.ui.glass.GlassGroupChip(
            label = label,
            count = count,
            selected = selected,
            onClick = onClick,
            onLongClick = onMenu,
            modifier = if (onMenu != null) Modifier.onSecondaryClick(onMenu) else Modifier,
        )
        return
    }
    if (com.carbonvpn.app.ui.bento.Bento.active) {
        com.carbonvpn.app.ui.bento.BentoChip(
            label = label,
            selected = selected,
            onClick = onClick,
            onLongClick = onMenu,
            trailing = count.toString(),
            modifier = if (onMenu != null) Modifier.onSecondaryClick(onMenu) else Modifier,
        )
        return
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .combinedClickable(onClick = onClick, onLongClick = onMenu)
            .then(if (onMenu != null) Modifier.onSecondaryClick(onMenu) else Modifier),
    ) {
        Text(
            text = "$label  $count",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun ServerCard(
    profile: VpnProfile,
    active: Boolean,
    subscriptionName: String?,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onShareQr: () -> Unit,

    shareLink: String?,
    onRename: () -> Unit,
    onEdit: () -> Unit,

    onMoveGroup: (() -> Unit)? = null,

    selecting: Boolean = false,
    isSelected: Boolean = false,
    onPingTcp: () -> Unit,
    onPingReal: () -> Unit,
    onDelete: () -> Unit,
    personalization: Personalization = Personalization.Default,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val container = if (active) {
        personalization.serverActiveColor ?: MaterialTheme.colorScheme.primaryContainer
    } else {
        personalization.serverCardColor ?: MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val onContainer = when {
        active && personalization.serverActiveColor != null -> personalization.serverActiveColor.readableOn()
        !active && personalization.serverCardColor != null -> personalization.serverCardColor.readableOn()
        else -> MaterialTheme.colorScheme.onSurface
    }
    val vPad = personalization.density.cardVerticalDp.dp
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(personalization.cornerStyle.serverCardDp.dp),
        color = if (selecting && isSelected) MaterialTheme.colorScheme.secondaryContainer else container,
        contentColor = if (selecting && isSelected) MaterialTheme.colorScheme.onSecondaryContainer else onContainer,

        border = if (selecting && isSelected) {
            androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },

        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = vPad, bottom = vPad),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtle = onContainer.copy(alpha = 0.72f)

                val typeLabel = if (profile.isCustom) {
                    stringResource(Res.string.servers_custom_config)
                } else {
                    profile.transportLabel
                }

                Text(
                    text = buildString {
                        append(typeLabel)
                        // Carbon's own servers keep an engine's name there, not an address.
                        if (profile.address.isNotBlank() && profile.address != "-" && !com.carbonvpn.app.domain.config.CarbonBuiltIns.isBuiltIn(profile)) {
                            append("  •  ")
                            append(profile.address)
                            if (profile.port > 0) append(":${profile.port}")
                        }
                        if (subscriptionName != null) append("  •  $subscriptionName")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = if (personalization.monospaceAddress) FontFamily.Monospace else null,
                    color = subtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (personalization.showServerUsage && (profile.bytesDown > 0 || profile.bytesUp > 0)) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            Res.string.servers_usage,
                            formatBytes(profile.bytesDown),
                            formatBytes(profile.bytesUp),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = subtle.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            profile.lastPingMs?.takeIf { personalization.showServerPing }?.let { ping ->

                Text(
                    text = if (ping < 0) "$ping" else "$ping ms",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,

                    color = pingColor(ping, container),
                )
                Spacer(Modifier.width(4.dp))
            }
            if (active) {
                Icon(
                    painterResource(Res.drawable.ic_check_circle),
                    contentDescription = stringResource(Res.string.config_active),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        painterResource(Res.drawable.ic_more_vert),
                        contentDescription = stringResource(Res.string.servers_actions),
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = com.carbonvpn.app.ui.glass.carbonMenuShape(MaterialTheme.shapes.largeIncreased),
                    containerColor = com.carbonvpn.app.ui.glass.carbonMenuContainer(),
                ) {
                    ServerMenuItems(
                        profile = profile,
                        shareLink = shareLink,
                        onShare = onShare,
                        onShareQr = onShareQr,
                        onEdit = onEdit,
                        onRename = onRename,
                        onMoveGroup = onMoveGroup,
                        onPingTcp = onPingTcp,
                        onPingReal = onPingReal,
                        onDelete = onDelete,
                        close = { menuOpen = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedDialAction(
    visible: Boolean,
    delayMs: Int,
    icon: DrawableResource,
    label: String,
    onClick: () -> Unit,
) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200, delayMs)) +
            androidx.compose.animation.scaleIn(
                androidx.compose.animation.core.tween(200, delayMs),
                initialScale = 0.6f,
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f),
            ),
        exit = androidx.compose.animation.fadeOut() +
            androidx.compose.animation.scaleOut(targetScale = 0.6f),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 2.dp,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shadowElevation = 4.dp,
                modifier = Modifier.size(44.dp).clickable(onClick = onClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun AddServerSheet(
    onDismiss: () -> Unit,
    onPasteLink: () -> Unit,
    onImportFile: () -> Unit,
    onScanQr: () -> Unit,
    onScanQrImage: () -> Unit,
    onManual: () -> Unit,
    onCustom: () -> Unit,
    onPsiphon: () -> Unit,
    onDnsTunnel: () -> Unit,
    onMasterDns: () -> Unit,
    onOpenConnect: () -> Unit,
    onIkev2: () -> Unit,
    onTor: () -> Unit,
    onSsh: () -> Unit,
    onWarp: () -> Unit,
    onSniSpoof: () -> Unit,
    onProxyChain: () -> Unit,
    onCrossChain: () -> Unit,
    onSubscription: () -> Unit,
) {
    if (com.carbonvpn.app.ui.noir.Noir.active) {
        com.carbonvpn.app.ui.noir.NoirServersAddSheet(
            onDismiss, onPasteLink, onImportFile, onScanQr, onScanQrImage, onManual, onCustom, onPsiphon, onDnsTunnel,
            onMasterDns, onOpenConnect, onIkev2, onTor, onSsh, onWarp, onSniSpoof, onProxyChain, onCrossChain, onSubscription,
        )
        return
    }
    if (com.carbonvpn.app.ui.glass.Glass.active) {
        GlassAddServerSheet(
            onDismiss, onPasteLink, onImportFile, onScanQr, onScanQrImage, onManual, onCustom, onPsiphon, onDnsTunnel,
            onMasterDns, onOpenConnect, onIkev2, onTor, onSsh, onWarp, onSniSpoof, onProxyChain, onCrossChain, onSubscription,
        )
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberAppSheetState()) {
        Column(
            Modifier
                .fillMaxWidth()
                .appVerticalScroll(rememberScrollState())
                .padding(bottom = 26.dp),
        ) {
            Text(
                stringResource(Res.string.servers_add),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    FreeBadge()
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(Res.string.add_free_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }

            OptionGroup(Res.string.add_group_import)
            Option(Res.drawable.ic_content_paste, Res.string.servers_add_clipboard, onPasteLink)
            Option(Res.drawable.ic_description, Res.string.servers_add_file, onImportFile)

            if (LocalPlatform.current.supportsQrScan) {
                Option(Res.drawable.ic_qr_code_2, Res.string.servers_add_scan_qr, onScanQr)
            }
            Option(Res.drawable.ic_add_link, Res.string.servers_add_scan_image, onScanQrImage)
            Option(Res.drawable.ic_edit, Res.string.servers_add_manual, onManual)
            Option(Res.drawable.ic_description, Res.string.servers_add_custom, onCustom)

            OptionGroup(Res.string.add_group_tunnels)
            Option(Res.drawable.ic_bolt, Res.string.psiphon_add_title, onPsiphon, free = true)
            Option(Res.drawable.ic_speed, Res.string.ssh_add_title, onSsh)
            Option(Res.drawable.ic_public, Res.string.warp_add_title, onWarp, free = true)
            if (LocalPlatform.current.supportsSniSpoof) Option(Res.drawable.ic_bolt, Res.string.snispoof_add_title, onSniSpoof)

            OptionGroup(Res.string.add_group_dns)
            Option(Res.drawable.ic_public, Res.string.dns_tunnel_add_title, onDnsTunnel)
            Option(Res.drawable.ic_public, Res.string.master_dns_add_title, onMasterDns)

            OptionGroup(Res.string.add_group_vpn)
            Option(Res.drawable.ic_lock, Res.string.openconnect_add_title, onOpenConnect)
            Option(Res.drawable.ic_lock, Res.string.ikev2_add_title, onIkev2)

            OptionGroup(Res.string.add_group_chains)
            Option(Res.drawable.ic_add_link, Res.string.proxychain_add_title, onProxyChain)
            Option(Res.drawable.ic_add_link, Res.string.crosschain_add_title, onCrossChain)

            OptionGroup(Res.string.add_group_subscription)
            Option(Res.drawable.ic_add_link, Res.string.subs_add, onSubscription)
        }
    }
}

@Composable
private fun GlassAddServerSheet(
    onDismiss: () -> Unit,
    onPasteLink: () -> Unit,
    onImportFile: () -> Unit,
    onScanQr: () -> Unit,
    onScanQrImage: () -> Unit,
    onManual: () -> Unit,
    onCustom: () -> Unit,
    onPsiphon: () -> Unit,
    onDnsTunnel: () -> Unit,
    onMasterDns: () -> Unit,
    onOpenConnect: () -> Unit,
    onIkev2: () -> Unit,
    onTor: () -> Unit,
    onSsh: () -> Unit,
    onWarp: () -> Unit,
    onSniSpoof: () -> Unit,
    onProxyChain: () -> Unit,
    onCrossChain: () -> Unit,
    onSubscription: () -> Unit,
) {
    val ios = com.carbonvpn.app.ui.glass.IosColors
    val icons = com.carbonvpn.app.ui.glass.GlassIcons
    val free = stringResource(Res.string.add_free_badge)
    val platform = LocalPlatform.current
    com.carbonvpn.app.ui.glass.GlassSheet(
        title = stringResource(Res.string.servers_add),
        sheetState = rememberAppSheetState(),
        onDismiss = onDismiss,
    ) {
        com.carbonvpn.app.ui.glass.GlassFooter(stringResource(Res.string.add_free_hint), Modifier.padding(bottom = 4.dp))
        com.carbonvpn.app.ui.glass.GlassSheetGroup(stringResource(Res.string.add_group_import)) {
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.servers_add_clipboard), ios.blue(false), icons.Clipboard, onPasteLink)
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.servers_add_file), ios.teal(false), icons.Folder, onImportFile)
            if (platform.supportsQrScan) {
                com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.servers_add_scan_qr), ios.gray(false), icons.QrFill, onScanQr)
            }
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.servers_add_scan_image), ios.indigo(false), icons.Qr, onScanQrImage)
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.servers_add_manual), ios.orange(false), icons.Pencil, onManual)
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.servers_add_custom), ios.gray(false), icons.Code, onCustom)
        }
        com.carbonvpn.app.ui.glass.GlassSheetGroup(stringResource(Res.string.add_group_tunnels)) {
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.psiphon_add_title), ios.green(false), icons.Bolt, onPsiphon, badge = free)
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.ssh_add_title), ios.gray(false), icons.Code, onSsh)
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.warp_add_title), ios.orange(false), icons.Cloud, onWarp, badge = free)
            if (platform.supportsSniSpoof) {
                com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.snispoof_add_title), ios.pink(false), icons.Wand, onSniSpoof)
            }
        }
        com.carbonvpn.app.ui.glass.GlassSheetGroup(stringResource(Res.string.add_group_dns)) {
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.dns_tunnel_add_title), ios.blue(false), icons.Globe, onDnsTunnel)
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.master_dns_add_title), ios.teal(false), icons.Globe, onMasterDns)
        }
        com.carbonvpn.app.ui.glass.GlassSheetGroup(stringResource(Res.string.add_group_vpn)) {
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.openconnect_add_title), ios.indigo(false), icons.LockShield, onOpenConnect)
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.ikev2_add_title), ios.blue(false), icons.Lock, onIkev2)
        }
        com.carbonvpn.app.ui.glass.GlassSheetGroup(stringResource(Res.string.add_group_chains)) {
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.proxychain_add_title), ios.mint(false), icons.Link, onProxyChain)
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.crosschain_add_title), ios.purple(false), icons.Merge, onCrossChain)
        }
        com.carbonvpn.app.ui.glass.GlassSheetGroup(stringResource(Res.string.add_group_subscription)) {
            com.carbonvpn.app.ui.glass.GlassSheetRow(stringResource(Res.string.subs_add), ios.purple(false), icons.Subscriptions, onSubscription)
        }
    }
}

@Composable
private fun OptionGroup(labelRes: StringResource) {
    Text(
        stringResource(labelRes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 4.dp),
    )
}

@Composable
private fun Option(iconRes: DrawableResource, labelRes: StringResource, onClick: () -> Unit, free: Boolean = false) {
    Surface(onClick = onClick, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(iconRes), null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(18.dp))
            Text(stringResource(labelRes), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
            if (free) {
                Spacer(Modifier.width(10.dp))
                FreeBadge()
            }
        }
    }
}

@Composable
private fun FreeBadge() {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.tertiary) {
        Text(
            stringResource(Res.string.add_free_badge),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onTertiary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        MorphingBlob(progress = 0.35f, brush = CarbonGradients.idle, modifier = Modifier.size(136.dp)) {
            Icon(
                painterResource(Res.drawable.ic_dns),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(50.dp),
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            stringResource(Res.string.servers_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(Res.string.servers_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RawJsonSheet(
    title: String,
    initial: String,
    onDismiss: () -> Unit,

    onSave: (String) -> String?,

    flavour: JsonFlavour = JsonFlavour.Xray,

    allowList: Boolean = false,
) {
    val platform = LocalPlatform.current
    var text by remember { mutableStateOf(initial) }

    val parsed = remember(text) {
        runCatching { JsonEditor.json.parseToJsonElement(com.carbonvpn.app.domain.config.Jsonc.strip(text)) }
    }
    val lines = remember(text) { text.count { it == '\n' } + 1 }

    var saveError by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(text) { saveError = null }

    val usable = remember(text, flavour) {
        parsed.isSuccess && when (flavour) {
            JsonFlavour.Xray -> com.carbonvpn.app.domain.config.CustomConfig.looksLikeCustomJson(text) &&
                (allowList || parsed.getOrNull() is kotlinx.serialization.json.JsonObject)
            JsonFlavour.SingBox ->
                com.carbonvpn.app.domain.config.SingBoxJson.shapeOf(text) !=
                    com.carbonvpn.app.domain.config.SingBoxJson.Shape.None
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,

        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AssistChip(
                    onClick = { parsed.getOrNull()?.let { text = JsonEditor.pretty.encodeToString(it) } },
                    enabled = parsed.isSuccess,
                    label = { Text(stringResource(Res.string.json_format)) },
                )
                AssistChip(
                    onClick = { parsed.getOrNull()?.let { text = JsonEditor.json.encodeToString(it) } },
                    enabled = parsed.isSuccess,
                    label = { Text(stringResource(Res.string.json_minify)) },
                )
                AssistChip(
                    onClick = { platform.copyToClipboard(text) },
                    label = { Text(stringResource(Res.string.action_copy)) },
                )
                AssistChip(
                    onClick = { platform.readClipboard()?.takeIf { it.isNotBlank() }?.let { text = it } },
                    label = { Text(stringResource(Res.string.json_paste)) },
                )
            }

            Text(
                text = saveError ?: parsed.fold(
                    onSuccess = {
                        if (usable) {
                            stringResource(Res.string.json_valid, lines)
                        } else when (flavour) {
                            JsonFlavour.Xray -> stringResource(Res.string.custom_json_invalid)
                            JsonFlavour.SingBox -> stringResource(Res.string.singbox_json_invalid)
                        }
                    },
                    onFailure = {
                        stringResource(Res.string.json_broken, it.message?.take(120).orEmpty())
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = if (usable && saveError == null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(Res.string.custom_json_hint)) },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                ),
                isError = text.isNotBlank() && !usable,

                modifier = Modifier.fillMaxWidth().weight(1f),
            )

            Button(
                onClick = { saveError = onSave(text.trim()) },
                enabled = usable,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Text(stringResource(Res.string.action_save), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private enum class JsonFlavour { Xray, SingBox }

private object JsonEditor {
    val json = kotlinx.serialization.json.Json { prettyPrint = false }
    val pretty = kotlinx.serialization.json.Json { prettyPrint = true }
}

private data class OvpnPrompt(val text: String, val name: String)

@Composable
private fun Modifier.springEntrance(index: Int, startedAt: Long, enabled: Boolean): Modifier {
    if (!enabled || System.currentTimeMillis() - startedAt > ENTRANCE_WINDOW_MS) return this
    val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(index.coerceAtMost(ENTRANCE_STAGGER_LIMIT) * ENTRANCE_STEP_MS)
        reveal.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 380f))
    }
    return graphicsLayer {
        val v = reveal.value
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * 26.dp.toPx()
        val s = 0.96f + 0.04f * v
        scaleX = s
        scaleY = s
    }
}

private const val ENTRANCE_WINDOW_MS = 800L
private const val ENTRANCE_STAGGER_LIMIT = 12
private const val ENTRANCE_STEP_MS = 45L

private fun singBoxFormLinkOf(profile: VpnProfile): String? {
    val source = profile.source as? com.carbonvpn.app.domain.config.ProfileSource.SingBox ?: return null
    source.link?.let { link -> return link.takeIf { com.carbonvpn.app.domain.config.SingBoxLinks.handles(it) } }
    val root = runCatching {
        kotlinx.serialization.json.Json.parseToJsonElement(com.carbonvpn.app.domain.config.Jsonc.strip(source.json))
    }.getOrNull() as? kotlinx.serialization.json.JsonObject ?: return null
    if (root.containsKey("endpoints")) return null
    val outbound = (root["outbounds"] as? kotlinx.serialization.json.JsonArray)?.singleOrNull()
        as? kotlinx.serialization.json.JsonObject ?: return null
    if (!com.carbonvpn.app.domain.config.SingBoxLinks.formEditable(outbound)) return null
    val tag = (outbound["tag"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: profile.name
    return com.carbonvpn.app.domain.config.SingBoxLinks.build(outbound, tag)
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ServerMenuItems(
    profile: VpnProfile,
    shareLink: String?,
    onShare: () -> Unit,
    onShareQr: () -> Unit,
    onEdit: () -> Unit,
    onRename: () -> Unit,
    onMoveGroup: (() -> Unit)?,
    onPingTcp: () -> Unit,
    onPingReal: () -> Unit,
    onDelete: () -> Unit,
    close: () -> Unit,
    onTogglePin: (() -> Unit)? = null,
    onToggleCdnDecoy: (() -> Unit)? = null,
) {
    // Carbon: send a CDN-hosted server through Cloudflare with the SNI decoy.
    if (onToggleCdnDecoy != null && !profile.isCarbon && profile.source is com.carbonvpn.app.domain.config.ProfileSource.Link) {
        val fa = androidx.compose.ui.text.intl.Locale.current.language == "fa"
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = (if (profile.cdnDecoy) "✓ " else "") + (if (fa) "عبور از کلادفلر (ضد فیلتر)" else "Through Cloudflare (past the filter)"),
            icon = Res.drawable.ic_speed,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Globe,
            onClick = { close(); onToggleCdnDecoy() },
        )
    }
    onTogglePin?.let { toggle ->
        com.carbonvpn.app.ui.glass.CarbonMenuItem(
            text = stringResource(if (profile.pinned) Res.string.carbon_unpin else Res.string.carbon_pin),
            icon = Res.drawable.ic_push_pin,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Pin,
            onClick = { close(); toggle() },
        )
    }
    com.carbonvpn.app.ui.glass.CarbonMenuItem(
        text = stringResource(Res.string.action_share),
        icon = Res.drawable.ic_ios_share,
        glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Share,

        enabled = shareLink != null,
        onClick = { close(); onShare() },
    )
    com.carbonvpn.app.ui.glass.CarbonMenuItem(
        text = stringResource(Res.string.action_share_qr),
        icon = Res.drawable.ic_qr_code_2,
        glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Qr,
        enabled = shareLink != null,
        onClick = { close(); onShareQr() },
    )
    com.carbonvpn.app.ui.glass.CarbonMenuItem(
        text = stringResource(Res.string.action_edit),
        icon = Res.drawable.ic_edit,
        glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Pencil,
        enabled = profile.isEditable,
        onClick = { close(); onEdit() },
    )
    com.carbonvpn.app.ui.glass.CarbonMenuItem(
        text = stringResource(Res.string.servers_rename),
        icon = Res.drawable.ic_description,
        glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Doc,
        onClick = { close(); onRename() },
    )
    // Carbon: no group move here.

    if ((!profile.isManagedTunnel || profile.isSingBoxConfig) && !profile.isDnsBasedTunnel) {
        if (false) com.carbonvpn.app.ui.glass.CarbonMenuItem( // Carbon: no per-server delay test
            text = stringResource(Res.string.ping_real),
            icon = Res.drawable.ic_bolt,
            glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Bolt,
            onClick = { close(); onPingReal() },
        )
    }
    com.carbonvpn.app.ui.glass.CarbonMenuDivider()
    com.carbonvpn.app.ui.glass.CarbonMenuItem(
        text = stringResource(Res.string.action_delete),
        icon = Res.drawable.ic_delete,
        glassIcon = com.carbonvpn.app.ui.glass.GlassIcons.Trash,
        destructive = true,
        onClick = { close(); onDelete() },
    )
}
