package com.carbonvpn.app.ui

import com.carbonvpn.app.ui.platform.BackHandler
import com.carbonvpn.app.ui.home.HomeFabCluster
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.carbonvpn.app.data.config.ConfigRepository
import com.carbonvpn.app.domain.config.effectiveLocalProxyPort
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.auto_group_all
import com.carbonvpn.app.shared.resources.auto_title_for
import com.carbonvpn.app.shared.resources.tour_done
import com.carbonvpn.app.shared.resources.tour_next
import com.carbonvpn.app.shared.resources.tour_skip
import com.carbonvpn.app.domain.model.AppLanguage
import com.carbonvpn.app.domain.model.AppSettings
import com.carbonvpn.app.ui.servers.ServersScreen
import com.carbonvpn.app.ui.theme.toPersonalization
import com.carbonvpn.app.ui.connection.ConnectionViewModel
import com.carbonvpn.app.ui.easteregg.SpaceScreen
import com.carbonvpn.app.ui.home.HomeScreen
import com.carbonvpn.app.ui.motion.transitionDecoration
import com.carbonvpn.app.ui.navigation.TopDestination
import com.carbonvpn.app.ui.settings.SettingsScreen
import com.carbonvpn.app.ui.update.NudgeHost
import com.carbonvpn.app.ui.vault.VaultImportHost
import com.carbonvpn.app.ui.vault.VaultScreen

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainScaffold(
    settings: AppSettings,
    configRepository: ConfigRepository,
    onToggleConnection: () -> Unit,

    onActiveServerChanged: () -> Unit = {},
    onImportZsx: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onLanguage: (AppLanguage) -> Unit,

    aiBridge: com.carbonvpn.app.domain.ai.AiAppBridge? = null,
    appVersion: String = "",
) {
    val platform = com.carbonvpn.app.ui.platform.LocalPlatform.current
    var current by rememberSaveable { mutableStateOf(TopDestination.Home) }

    var setupDone by rememberSaveable {
        mutableStateOf(settings.onboardingVersion >= com.carbonvpn.app.ui.onboarding.ONBOARDING_VERSION)
    }
    var tourStep by rememberSaveable { mutableStateOf(-1) }
    var replaySetup by rememberSaveable { mutableStateOf(false) }
    var spaceUnlocked by rememberSaveable { mutableStateOf(false) }

    var deepLinkOrigin by rememberSaveable { mutableStateOf<TopDestination?>(null) }

    var pendingSettingsPage by rememberSaveable {
        mutableStateOf(com.carbonvpn.app.ui.settings.SettingsPage.Root)
    }
    val bento = settings.appDesign == com.carbonvpn.app.domain.model.AppDesign.Bento
    val glass = settings.appDesign == com.carbonvpn.app.domain.model.AppDesign.Glass
    val noir = settings.appDesign.noirLayout
    val tabs = androidx.compose.runtime.remember(settings.navTabs, platform.supportsPerAppProxy) {
        val available = com.carbonvpn.app.domain.model.NavTab.entries
            .filter { it != com.carbonvpn.app.domain.model.NavTab.Apps || platform.supportsPerAppProxy }
            // Carbon has no Vault.
            .filter { it != com.carbonvpn.app.domain.model.NavTab.Vault }
            .toSet()
        com.carbonvpn.app.domain.model.NavTabs.parse(settings.navTabs, available).map { TopDestination.of(it) }
    }
    fun orderOf(destination: TopDestination): Int = tabs.indexOf(destination).takeIf { it >= 0 } ?: (tabs.size + destination.ordinal)
    val barStyle = if (bento) settings.bento.navStyle else settings.navBarStyle
    val dock = bento && barStyle == com.carbonvpn.app.domain.model.NavBarStyle.Dock
    var dockShown by rememberSaveable { mutableStateOf(true) }
    var glassMini by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(current) {
        dockShown = true
        glassMini = false
    }
    androidx.compose.runtime.LaunchedEffect(platform) {
        platform.droppedFiles.collect { if (it.isNotEmpty()) current = TopDestination.Servers }
    }
    val glassSearch = androidx.compose.runtime.remember { com.carbonvpn.app.ui.glass.GlassSearchState() }
    val glassShrink = settings.glass.shrinkTabBar
    val glassScroll = androidx.compose.runtime.remember(glassShrink) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (glassShrink) {
                    // Carbon: the dock keeps its full size while scrolling.
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    val autoHide = settings.bento.dockAutoHide
    val dockScroll = androidx.compose.runtime.remember(autoHide) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (autoHide) {
                    if (consumed.y < -4f) dockShown = false else if (consumed.y > 4f || available.y > 24f) dockShown = true
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    val noirAutoHide = settings.noir.dockAutoHide
    val noirScroll = androidx.compose.runtime.remember(noirAutoHide) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (noirAutoHide) {
                    if (consumed.y < -4f) dockShown = false else if (consumed.y > 4f || available.y > 24f) dockShown = true
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    val connectionVm: ConnectionViewModel = viewModel { ConnectionViewModel() }
    val homeVm: com.carbonvpn.app.ui.home.HomeViewModel = viewModel { com.carbonvpn.app.ui.home.HomeViewModel() }
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    val profiles by configRepository.profiles.collectAsStateWithLifecycle()
    val subscriptions by configRepository.subscriptions.collectAsStateWithLifecycle()
    val activeId by configRepository.activeId.collectAsStateWithLifecycle()

    val activeProfile = androidx.compose.runtime.remember(profiles, subscriptions, activeId) {
        activeId?.let { configRepository.profile(it) }
    }
    val autoSession by com.carbonvpn.app.core.AutoSelect.session.collectAsStateWithLifecycle()
    val exitGeneration = autoSession?.takeIf { it.profileId == activeProfile?.id }?.exitGeneration ?: 0

    val lockedNote = activeProfile?.takeIf { it.isLocked }?.note

    val mtuHint = androidx.compose.runtime.remember(activeProfile) {
        val parsed = activeProfile?.linkServer
        val host = parsed?.address?.takeIf { it.isNotBlank() } ?: activeProfile?.address.orEmpty()
        com.carbonvpn.app.data.net.MtuServerHint(
            host = host,
            overhead = parsed
                ?.let { com.carbonvpn.app.data.net.MtuOverheads.ofServer(it) }
                ?: com.carbonvpn.app.data.net.MtuOverheads.worstCase(),
        )
    }

    VaultImportHost(
        repository = configRepository,
        onImported = { current = TopDestination.Vault },
    )

    com.carbonvpn.app.ui.servers.DeepLinkImportHost(
        repository = configRepository,
        onImported = { current = TopDestination.Servers },
    )

    NudgeHost(settings = settings, onUpdateSettings = onUpdateSettings)

    BackHandler(enabled = current != TopDestination.Home) { current = TopDestination.Home }

    BackHandler(enabled = glass && glassSearch.active) { glassSearch.close() }

    BackHandler(enabled = tourStep >= 0) {
        tourStep = -1
        current = TopDestination.Home
    }

    if (spaceUnlocked) {
        SpaceScreen(onExit = { spaceUnlocked = false })
        return
    }

    if (!setupDone) {
        com.carbonvpn.app.ui.onboarding.OnboardingLook {
            com.carbonvpn.app.ui.onboarding.OnboardingFlow(
            settings = settings,
            onUpdate = onUpdateSettings,
            onLanguage = onLanguage,
            replay = replaySetup || settings.onboardingVersion > 0,
            onWish = { wish ->
                val builtIns = com.carbonvpn.app.domain.config.CarbonBuiltIns
                when (wish) {
                    com.carbonvpn.app.ui.onboarding.Wish.Abroad -> configRepository.setActive(builtIns.freeAbroad())
                    com.carbonvpn.app.ui.onboarding.Wish.Bypass -> configRepository.setActive(builtIns.ID_PREFIX + "masque-h2")
                    com.carbonvpn.app.ui.onboarding.Wish.Mozilla -> {
                        pendingSettingsPage = com.carbonvpn.app.ui.settings.SettingsPage.Global
                        current = TopDestination.Settings
                    }
                }
            },
            onStartTour = {
                onUpdateSettings {
                    it.copy(onboardingVersion = com.carbonvpn.app.ui.onboarding.ONBOARDING_VERSION)
                }
                setupDone = true
                replaySetup = false
                current = TopDestination.Home
                pendingSettingsPage = com.carbonvpn.app.ui.settings.SettingsPage.Root
                tourStep = 0
            },
            onFinish = {
                onUpdateSettings {
                    it.copy(onboardingVersion = com.carbonvpn.app.ui.onboarding.ONBOARDING_VERSION)
                }
                setupDone = true
                replaySetup = false
            },
        )
        }
        return
    }

    val serverTargets = androidx.compose.runtime.remember(profiles) {
        profiles.filter { it.standardLink != null }.map { it.id to it.name }
    }
    val groupTargets = listOf(
        com.carbonvpn.app.domain.config.AutoSelectIds.ALL to
            stringResource(Res.string.auto_title_for, stringResource(Res.string.auto_group_all)),
    ) + subscriptions.map { sub ->
        com.carbonvpn.app.domain.config.AutoSelectIds.of(sub.id) to stringResource(Res.string.auto_title_for, sub.name)
    }

    val glassChrome = if (glass) com.carbonvpn.app.ui.glass.rememberGlassChrome() else null
    val noirBackdrop = if (noir && settings.noir.blur && com.kyant.backdrop.isRenderEffectSupported()) {
        com.kyant.backdrop.backdrops.rememberLayerBackdrop()
    } else {
        null
    }
    Box(Modifier.fillMaxSize().then(if (com.carbonvpn.app.ui.theme.PixelMode.craft) with(com.carbonvpn.app.ui.noir.CraftGround) { Modifier.dirt() } else if (com.carbonvpn.app.ui.theme.SkinShape.xp) with(com.carbonvpn.app.ui.noir.XpPalette) { Modifier.drawPane(com.carbonvpn.app.ui.noir.Noir.colors.accent) } else Modifier)) {
    if (glassChrome != null) {
        com.carbonvpn.app.ui.glass.GlassWallpaperLayer(glassChrome.wall)
    }
    Scaffold(
        containerColor = if (glass || com.carbonvpn.app.ui.theme.PixelMode.craft || com.carbonvpn.app.ui.theme.SkinShape.xp) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (!dock && !glass && !noir) {
                com.carbonvpn.app.ui.navigation.CarbonNavBar(
                    style = barStyle,
                    tabs = tabs,
                    current = current,
                    onSelect = { current = it },
                )
            }
        },
    ) { scaffoldPadding ->
      val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
      val innerPadding = if (dock || glass || noir) {
          PaddingValues(
              start = scaffoldPadding.calculateStartPadding(layoutDirection),
              top = scaffoldPadding.calculateTopPadding(),
              end = scaffoldPadding.calculateEndPadding(layoutDirection),
              bottom = scaffoldPadding.calculateBottomPadding() + if (glass) {
                  com.carbonvpn.app.ui.glass.GlassTabBarHeight + com.carbonvpn.app.ui.glass.GlassTabBarMargin + 10.dp
              } else if (noir) {
                  com.carbonvpn.app.ui.noir.NoirDockMetrics.reserve(
                      settings.noir.statusPill && current != TopDestination.Home && activeProfile != null,
                  )
              } else {
                  com.carbonvpn.app.ui.bento.BentoDockHeight + com.carbonvpn.app.ui.bento.BentoDockMargin + 8.dp
              },
          )
      } else {
          scaffoldPadding
      }
      androidx.compose.foundation.layout.Box(
          Modifier
              .fillMaxSize()
              .then(
                  when {
                      dock -> Modifier.nestedScroll(dockScroll)
                      glassChrome != null -> Modifier
                          .nestedScroll(glassScroll)
                          .layerBackdrop(glassChrome.page)
                      noir -> Modifier
                          .nestedScroll(noirScroll)
                          .then(if (noirBackdrop != null) Modifier.layerBackdrop(noirBackdrop) else Modifier)
                      else -> Modifier
                  },
              ),
      ) {
      androidx.compose.runtime.CompositionLocalProvider(
          com.carbonvpn.app.ui.glass.LocalGlassSearch provides (if (glass) glassSearch else null),
      ) {
        val sign = com.carbonvpn.app.ui.motion.layoutSign()
        AnimatedContent(
            targetState = current,
            transitionSpec = {
                com.carbonvpn.app.ui.motion.screenTransition(
                    style = settings.screenTransition,
                    forward = orderOf(targetState) >= orderOf(initialState),
                    direction = sign,
                    reduceMotion = settings.reduceMotion,
                ).using(SizeTransform(clip = false))
            },
            label = "top-destination",
            modifier = Modifier.fillMaxSize(),
        ) { dest ->

            val decoration = transitionDecoration(
                style = settings.screenTransition,
                forward = orderOf(dest) >= orderOf(current),
                direction = sign,
                reduceMotion = settings.reduceMotion,
            )
            Box(decoration) {
            when (dest) {
                TopDestination.Home -> {
                  // Carbon's own servers read here as they do in the list.
                  val fa = androidx.compose.ui.text.intl.Locale.current.language == "fa"
                  val shownName = { p: com.carbonvpn.app.domain.config.VpnProfile -> com.carbonvpn.app.domain.config.CarbonBuiltIns.displayName(p, fa) }
                  val shownLabel = { p: com.carbonvpn.app.domain.config.VpnProfile -> com.carbonvpn.app.domain.config.CarbonBuiltIns.displayLabel(p, fa).removeSuffix(" · sing-box") }
                  val homeName = activeProfile?.let { p ->
                      if (p.isAutoSelect) {
                          stringResource(
                              Res.string.auto_title_for,
                              com.carbonvpn.app.ui.servers.autoSelectGroupLabel(p),
                          )
                      } else shownName(p)
                  }
                  val homeDetail = activeProfile?.takeIf { it.isAutoSelect }?.let { p ->
                      autoSession?.takeIf { it.profileId == p.id }?.let { session ->
                          com.carbonvpn.app.ui.servers.autoSelectLiveLine(session) { id ->
                              profiles.firstOrNull { it.id == id }?.let(shownName)
                          }
                      }
                  }
                  HomeScreen(
                    connectionVm = connectionVm,
                    homeVm = homeVm,
                    activeConfigName = homeName,
                    exitGeneration = exitGeneration,
                    activeConfigDetail = homeDetail,
                    lockedNote = lockedNote,
                    localProxyAddress = if (settings.runMode == com.carbonvpn.app.domain.model.RunMode.ProxyOnly) {
                        "127.0.0.1:${com.carbonvpn.app.core.VpnManager.activeSocksPort ?: settings.effectiveLocalProxyPort}"
                    } else null,
                    activeLocked = activeProfile?.isLocked == true,
                    reduceMotion = settings.reduceMotion,

                    showConnectionInfo = activeProfile?.isDnsTunnel != true,
                    ipApiUrl = settings.ipApiUrl,
                    delayTestUrl = settings.delayTestUrl,

                    personalization = settings.toPersonalization(),
                    connectStyle = settings.connectButtonStyle,
                    design = settings.appDesign,
                    originCode = settings.verifiedOriginCode,
                    showLocation = settings.detectServerLocation,
                    contentPadding = innerPadding,
                    onToggleConnection = onToggleConnection,

                    onBrowseConfigs = {
                        current = if (activeProfile?.isLocked == true) TopDestination.Vault
                        else TopDestination.Servers
                    },
                    onSecretUnlocked = { spaceUnlocked = true },
                    bentoActive = activeProfile?.let { p ->
                        com.carbonvpn.app.ui.bento.BentoActiveServer(
                            name = homeName ?: shownName(p),
                            detail = homeDetail ?: shownLabel(p),
                            country = if (settings.detectServerLocation) com.carbonvpn.app.domain.config.ProfileCountry.of(p) else null,
                            engine = autoSession
                                ?.takeIf { p.isAutoSelect && it.profileId == p.id }
                                ?.selectedProfileId
                                ?.let { id -> profiles.firstOrNull { it.id == id } }
                                ?.engineLabel
                                // Carbon: its own servers say just "Lantern", not "Lantern · Carbon".
                                ?: if (p.isCarbon) "" else p.engineLabel,
                            locked = p.isLocked,
                            subscription = p.subscriptionId.ifBlank { p.autoSelectSettings()?.subscriptionId.orEmpty() }
                                .takeIf { it.isNotBlank() }
                                ?.let { id -> subscriptions.firstOrNull { it.id == id } },
                        )
                    },
                    bentoPicks = androidx.compose.runtime.remember(profiles, activeId, settings.detectServerLocation, fa) {
                        profiles
                            .filter { !it.isLocked && it.id != activeId && (it.lastPingMs ?: 0) > 0 }
                            .sortedBy { it.lastPingMs }
                            .take(3)
                            .map {
                                com.carbonvpn.app.ui.bento.BentoServerPick(
                                    id = it.id,
                                    name = shownName(it),
                                    detail = shownLabel(it),
                                    country = if (settings.detectServerLocation) com.carbonvpn.app.domain.config.ProfileCountry.of(it) else null,
                                    pingMs = it.lastPingMs,
                                )
                            }
                    },
                    onPickServer = { id ->
                        configRepository.setActive(id)
                        onActiveServerChanged()
                    },
                    onOpenSpeedTest = {
                        if (TopDestination.SpeedTest in tabs) {
                            current = TopDestination.SpeedTest
                        } else {
                            deepLinkOrigin = current
                            pendingSettingsPage = com.carbonvpn.app.ui.settings.SettingsPage.SpeedTest
                            current = TopDestination.Settings
                        }
                    },
                    onOpenMap = {
                        if (TopDestination.Map in tabs) {
                            current = TopDestination.Map
                        } else {
                            deepLinkOrigin = current
                            pendingSettingsPage = com.carbonvpn.app.ui.settings.SettingsPage.Map
                            current = TopDestination.Settings
                        }
                    },
                  )
                }
                TopDestination.Servers -> ServersScreen(
                    repository = configRepository,
                    contentPadding = innerPadding,
                    twoColumns = settings.doubleColumnDisplay,
                    showAllGroup = settings.groupAllDisplay,
                    confirmRemove = settings.confirmRemove,
                    realPingConcurrency = settings.realPingConcurrency,
                    delayTestUrl = settings.delayTestUrl,
                    autoTestAfterUpdate = settings.autoTestAfterUpdate,
                    autoRemoveInvalidAfterTest = settings.autoRemoveInvalidAfterTest,
                    autoSortAfterTest = settings.autoSortAfterTest,
                    personalization = settings.toPersonalization(),
                    reduceMotion = settings.reduceMotion,
                    onServerActivated = {
                        if (settings.homeAfterSelect) current = TopDestination.Home

                        onActiveServerChanged()
                    },
                    detectServerLocation = settings.detectServerLocation,
                    onDetectServerLocation = { v -> onUpdateSettings { it.copy(detectServerLocation = v) } },
                )
                TopDestination.Vault -> VaultScreen(
                    repository = configRepository,
                    contentPadding = innerPadding,
                    onImportRequested = onImportZsx,
                    onActiveChanged = onActiveServerChanged,
                )
                TopDestination.Subscriptions -> com.carbonvpn.app.ui.navigation.SubscriptionsTabPage(configRepository, innerPadding)
                TopDestination.Logs -> com.carbonvpn.app.ui.navigation.LogsTabPage(innerPadding)
                TopDestination.SpeedTest -> com.carbonvpn.app.ui.components.ProvidePageBack(null) {
                    com.carbonvpn.app.ui.speedtest.SpeedTestScreen(
                        contentPadding = innerPadding,
                        unsupported = activeProfile?.isDnsBasedTunnel == true,
                    )
                }
                TopDestination.Map -> com.carbonvpn.app.ui.components.ProvidePageBack(null) {
                    com.carbonvpn.app.ui.map.MapScreen(
                        contentPadding = innerPadding,
                        reduceMotion = settings.reduceMotion,
                        ipApiUrl = settings.ipApiUrl,
                        personalization = settings.toPersonalization(),
                        savedOriginCode = settings.verifiedOriginCode,
                        savedOriginLabel = settings.verifiedOriginLabel,
                        onRealLocation = { code, label ->
                            if (code != settings.verifiedOriginCode || label != settings.verifiedOriginLabel) {
                                onUpdateSettings { it.copy(verifiedOriginCode = code, verifiedOriginLabel = label) }
                            }
                        },
                    )
                }
                TopDestination.Routing -> com.carbonvpn.app.ui.components.ProvidePageBack(null) {
                    com.carbonvpn.app.ui.settings.RoutingScreen(
                        settings,
                        innerPadding,
                        onUpdateSettings,
                        Modifier,
                        serverTargets,
                        groupTargets,
                    )
                }
                TopDestination.Apps -> com.carbonvpn.app.ui.components.ProvidePageBack(null) {
                    com.carbonvpn.app.ui.settings.PerAppProxyScreen(settings, innerPadding, onUpdateSettings, Modifier)
                }
                TopDestination.Settings -> SettingsScreen(
                    settings = settings,
                    configRepository = configRepository,
                    contentPadding = innerPadding,
                    onUpdate = onUpdateSettings,
                    onLanguage = onLanguage,
                    initialPage = pendingSettingsPage,
                    onDeepLinkBack = deepLinkOrigin?.let { origin ->
                        {
                            current = origin
                            deepLinkOrigin = null
                        }
                    },
                    onInitialPageConsumed = {
                        pendingSettingsPage = com.carbonvpn.app.ui.settings.SettingsPage.Root
                    },
                    // A bar hidden by scrolling one page would stay away on a page too short to scroll.
                    onPageShown = { dockShown = true },

                    serverTargets = serverTargets,
                    autoCountries = androidx.compose.runtime.remember(profiles) {
                        profiles.mapNotNull { com.carbonvpn.app.domain.config.ProfileCountry.of(it) }.distinct()
                    },
                    groupTargets = groupTargets,
                    dnsTunnelActive = activeProfile?.isDnsBasedTunnel == true,

                    onReplayTour = {
                        current = TopDestination.Home
                        tourStep = 0
                    },
                    onReplaySetup = {
                        replaySetup = true
                        setupDone = false
                    },
                    onOpenVault = null,

                    mtuHint = mtuHint,
                    ai = aiBridge?.let { bridge ->
                        com.carbonvpn.app.ui.settings.AiSection(
                            settings = settings.ai,
                            onUpdate = { next -> onUpdateSettings { it.copy(ai = next) } },
                            bridge = bridge,
                            onOpenUrl = { url -> platform.openUri(url) },

                            languageName = languageEnglishName(settings.language),
                            languageNative = languageNativeName(settings.language),
                            platform = "Android",
                            appVersion = appVersion,
                        )
                    },
                )
            }
            }
        }

        com.carbonvpn.app.ui.carbon.CarbonMethodUi.openPage = {
            deepLinkOrigin = current
            pendingSettingsPage = com.carbonvpn.app.ui.settings.SettingsPage.Method
            current = TopDestination.Settings
        }
        com.carbonvpn.app.ui.carbon.CarbonMethodUi.onUse = { id ->
            configRepository.setActive(id)
            deepLinkOrigin = null
            current = TopDestination.Home
            onActiveServerChanged()
        }
        com.carbonvpn.app.ui.carbon.CarbonMethodUi.onActiveChanged = onActiveServerChanged
        com.carbonvpn.app.ui.carbon.CarbonGlobal.useFree = {
            configRepository.setActive(com.carbonvpn.app.domain.config.CarbonBuiltIns.freeAbroad())
            deepLinkOrigin = null
            current = TopDestination.Home
            onActiveServerChanged()
        }
        com.carbonvpn.app.ui.carbon.CarbonGlobal.useAuto = {
            configRepository.setActive(com.carbonvpn.app.domain.config.CarbonBuiltIns.ID_PREFIX + "foxy")
            deepLinkOrigin = null
            current = TopDestination.Home
            onActiveServerChanged()
        }
        com.carbonvpn.app.ui.carbon.CarbonGlobal.openPage = {
            deepLinkOrigin = current
            pendingSettingsPage = com.carbonvpn.app.ui.settings.SettingsPage.Global
            current = TopDestination.Settings
        }
        val vpnStatus by com.carbonvpn.app.core.VpnManager.status.collectAsStateWithLifecycle()
        val detailsOpen by homeVm.expanded.collectAsStateWithLifecycle()
        HomeFabCluster(
            // Carbon: no floating Map / Speed test circles on Home.
            visible = false && current == TopDestination.Home && !bento && !glass && !noir &&
                !(detailsOpen && settings.appDesign == com.carbonvpn.app.domain.model.AppDesign.Pixel),
            showSpeedTest = vpnStatus.state == com.carbonvpn.app.domain.model.ConnectionState.Connected &&
                activeProfile?.isDnsBasedTunnel != true,
            reduceMotion = settings.reduceMotion,
            atEnd = settings.speedFabAtEnd,
            yFraction = settings.speedFabY,
            onMove = { end, y -> onUpdateSettings { it.copy(speedFabAtEnd = end, speedFabY = y) } },
            onOpenMap = {
                deepLinkOrigin = current
                pendingSettingsPage = com.carbonvpn.app.ui.settings.SettingsPage.Map
                current = TopDestination.Settings
            },
            onOpenSpeedTest = {
                deepLinkOrigin = current
                pendingSettingsPage = com.carbonvpn.app.ui.settings.SettingsPage.SpeedTest
                current = TopDestination.Settings
            },
            modifier = Modifier.padding(innerPadding),
        )
      }
      }
    }

    if (dock) {
        com.carbonvpn.app.ui.bento.BentoDock(
            tabs = tabs,
            current = current,
            onSelect = { current = it },
            visible = dockShown || !autoHide,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (glassChrome != null) {
        com.carbonvpn.app.ui.glass.GlassTopEdge(glassChrome.combined, Modifier.align(Alignment.TopCenter))
        com.carbonvpn.app.ui.glass.GlassTabBar(
            tabs = tabs,
            current = current,
            onSelect = {
                glassSearch.close()
                current = it
            },
            backdrop = glassChrome.combined,
            minimized = glassMini,
            onExpand = { glassMini = false },
            search = glassSearch,
            onOpenSearch = {
                if (current != TopDestination.Servers && current != TopDestination.Settings) current = TopDestination.Servers
                glassSearch.active = true
            },
            modifier = Modifier.align(Alignment.BottomCenter),
            tilt = com.carbonvpn.app.ui.glass.rememberGlassTilt(settings.glass.motionHighlights),
        )
    }

    if (noir) {
        com.carbonvpn.app.ui.noir.NoirDockChrome(
            tabs = tabs,
            current = current,
            onSelect = { current = it },
            dockVisible = dockShown || !settings.noir.dockAutoHide,
            backdrop = noirBackdrop,
            ui = connectionVm.ui,
            info = homeVm.info,
            serverName = activeProfile?.let { p ->
                if (p.isAutoSelect) {
                    stringResource(
                        Res.string.auto_title_for,
                        com.carbonvpn.app.ui.servers.autoSelectGroupLabel(p),
                    )
                } else {
                    p.name
                }
            },
            serverCountry = activeProfile?.takeIf { settings.detectServerLocation }?.let {
                com.carbonvpn.app.domain.config.ProfileCountry.of(it)
            },
            exitGeneration = exitGeneration,
            locatesExit = activeProfile?.isDnsTunnel != true,
            onLocate = { key -> homeVm.refresh(settleDelayMs = 300, exitKey = key) },
            onOpenHome = { current = TopDestination.Home },
            modifier = Modifier.fillMaxSize(),
        )
    }

    val tourSteps = com.carbonvpn.app.ui.onboarding.rememberTourSteps()
    if (tourStep in tourSteps.indices) {
        val step = tourSteps[tourStep]

        val finish = {
            tourStep = -1
            current = TopDestination.Home
        }
        val advance = { if (tourStep >= tourSteps.lastIndex) finish() else tourStep += 1 }
        androidx.compose.runtime.LaunchedEffect(tourStep) {
            dockShown = true
            current = when (step.destination) {
                com.carbonvpn.app.ui.onboarding.TourDestination.Home -> TopDestination.Home
                com.carbonvpn.app.ui.onboarding.TourDestination.Servers -> TopDestination.Servers
                com.carbonvpn.app.ui.onboarding.TourDestination.Settings -> TopDestination.Settings
            }
        }
        com.carbonvpn.app.ui.onboarding.TourOverlay(
            step = step,
            index = tourStep,
            total = tourSteps.size,
            nextLabel = if (tourStep == tourSteps.lastIndex) {
                stringResource(Res.string.tour_done)
            } else {
                stringResource(Res.string.tour_next)
            },
            skipLabel = stringResource(Res.string.tour_skip),
            onNext = advance,
            onSkip = finish,

            onTargetMissing = advance,
        )
    }
    }
}

private fun languageEnglishName(language: AppLanguage): String = when (language) {
    AppLanguage.Persian -> "Persian"
    AppLanguage.Chinese -> "Chinese"
    AppLanguage.Russian -> "Russian"
    AppLanguage.Spanish -> "Spanish"
    AppLanguage.English -> "English"

    AppLanguage.System -> "the language the user writes in"
}

private fun languageNativeName(language: AppLanguage): String = when (language) {
    AppLanguage.Persian -> "فارسی"
    AppLanguage.Chinese -> "中文"
    AppLanguage.Russian -> "Русский"
    AppLanguage.Spanish -> "Español"
    AppLanguage.English -> "English"
    AppLanguage.System -> ""
}
