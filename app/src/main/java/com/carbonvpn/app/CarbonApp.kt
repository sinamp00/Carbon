package com.carbonvpn.app

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.svg.SvgDecoder
import com.carbonvpn.app.core.XrayController
import com.carbonvpn.app.core.platform.LocaleManager
import com.carbonvpn.app.data.settings.SettingsRepository
import com.carbonvpn.app.di.AppContainer

class CarbonApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun attachBaseContext(base: Context) {
        // First of all: the next line already reads the settings.
        com.carbonvpn.app.data.OldNames.move(base)
        super.attachBaseContext(LocaleManager.wrap(base, SettingsRepository.readLanguageTag(base)))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        LocaleManager.reassert(SettingsRepository.readLanguageTag(this))
        kotlin.concurrent.thread(name = "icon") { runCatching { com.carbonvpn.app.core.AppIcons.followTheme(this, newConfig) }; com.carbonvpn.app.core.CarbonPictureWidget.refresh(this, true) }
    }

    override fun onCreate() {
        super.onCreate()
        com.carbonvpn.app.core.PlatformHttpGuard.install()
        kotlin.concurrent.thread(name = "icon") {
            runCatching { com.carbonvpn.app.core.AppIcons.heal(this); com.carbonvpn.app.core.AppIcons.followTheme(this) }
        }

        // Before the server list is read.
        com.carbonvpn.app.domain.config.CarbonBuiltIns.hasLantern = java.io.File(applicationInfo.nativeLibraryDir, "liblantern.so").isFile
        container = AppContainer(this)
        // Carbon's engines read the same geo files Settings > Asset files keeps current.
        com.carbonvpn.core.engine.AetherEngineDriver.geoAssetDir =
            com.carbonvpn.app.data.assets.GeoAssetsRepository(this).assetDir
        com.carbonvpn.core.engine.AetherEngineDriver.lanternHome = noBackupFilesDir
        // Carbon's engines are pinged by starting them briefly.
        com.carbonvpn.app.data.net.CarbonPing.prober = { profile, url ->
            com.carbonvpn.app.core.CarbonEngineController.probe(this, profile, url)
        }

        // The DNS, Serverless and SNI Spoof pages test their options the same way.
        com.carbonvpn.app.ui.carbon.CarbonMethodUi.checker = { settings, sites ->
            com.carbonvpn.app.core.CarbonMethodCheck.run(this, settings, sites)
        }

        // Every Carbon Global city joins the server list, and follows Mozilla's list.
        val foxy = com.carbonvpn.app.foxy.FoxyManager.getInstance(this)
        kotlinx.coroutines.MainScope().launch {
            foxy.countries.collect { countries ->
                val cities = countries.flatMap { country ->
                    country.cities.filter { it.hosts.isNotEmpty() }.map { city ->
                        com.carbonvpn.app.domain.config.CarbonBuiltIns.FoxyCity(
                            country.code,
                            country.name,
                            city.code,
                            city.name,
                            isAnycast = city.hosts.any {
                                // Mozilla's own catch-all entry; Carbon's added doors share its
                                // hostname but live in their own locations (US, HK, hub).
                                (it.hostname.equals(com.carbonvpn.app.foxy.FoxyDoors.CATCH_ALL, ignoreCase = true) &&
                                    country.code.length == 2 && !country.code.equals("hk", true) &&
                                    city.hosts.all { h -> h.hostname.equals(com.carbonvpn.app.foxy.FoxyDoors.CATCH_ALL, true) }) ||
                                    it.host == "23.235.42.11"
                            },
                        )
                    }
                }.sortedWith(compareBy({ it.countryName }, { it.cityName }))
                container.configRepository.setFoxyServers(cities)
            }
        }
        if (foxy.hasPersistedSession()) foxy.refreshServers()
        // The shared UI's view of Carbon Global: account, data left and the city count.
        val global = com.carbonvpn.app.ui.carbon.CarbonGlobal
        global.openSignIn = { com.carbonvpn.app.foxy.FoxySignInActivity.open(this) }
        global.signOut = { foxy.signOut() }
        global.refresh = { foxy.refreshAccountAndServers() }
        global.setOption = { id, v -> CarbonGlobalOptions.set(this, foxy, id, v) }
        kotlinx.coroutines.MainScope().launch {
            kotlinx.coroutines.flow.combine(foxy.settingsStore.settings, foxy.workerBridge.state) { s, b -> s to b }.collect { (s, b) ->
                val fa = container.settingsRepository.settings.value.language.tag?.startsWith("fa")
                    ?: (java.util.Locale.getDefault().language == "fa")
                global.publishOptions(
                    CarbonGlobalOptions.of(
                        s = s,
                        b = b,
                        fa = fa,
                        h3PoolSize = foxy.settingsStore.h3PoolSize,
                        udpRelay = foxy.settingsStore.udpRelay,
                        skipFrontCore = foxy.settingsStore.skipFrontCore,
                        fastPath = s.fastPath,
                    )
                )
            }
        }
        kotlinx.coroutines.MainScope().launch {
            kotlinx.coroutines.flow.combine(foxy.uiState, foxy.countries, foxy.liveStatus, foxy.fastPath.speeds) { ui, countries, live, speeds ->
                Triple(ui, countries, live to speeds)
            }.collect { (ui, countries, liveAndSpeeds) ->
                val (live, speeds) = liveAndSpeeds
                val quota = when {
                    ui.isUnlimitedQuota -> "∞"
                    ui.quotaRemainingBytes != null -> android.text.format.Formatter.formatShortFileSize(this@CarbonApp, ui.quotaRemainingBytes!!)
                    else -> null
                }
                val liveText = live?.let {
                    buildString {
                        append(it.protocol)
                        if (it.sni.isNotBlank()) append(" · ").append(it.sni)
                        if (it.edgeIp.isNotBlank()) append(" (").append(it.edgeIp).append(":").append(it.port).append(")")
                        append(" · ").append(it.poolSize).append('/').append(it.maxPool)
                        if (it.resumed) append(" · resumed")
                        if (it.lastHandshakeMs > 0L) append(" · ").append(it.lastHandshakeMs).append("ms")
                        speeds?.let { (plain, fast) ->
                            append(if (java.util.Locale.getDefault().language == "fa") "\nمسیر سریع از داخل کلادفلر روشن است" else "\nFast road inside Cloudflare is on")
                            if (fast > 0) append(" · ").append("%.1f → %.1f MB/s".format(java.util.Locale.US, plain, fast))
                        }
                    }
                }
                global.publish(com.carbonvpn.app.ui.carbon.CarbonGlobal.State(
                    signedIn = ui.signedIn || foxy.hasPersistedSession(),
                    email = ui.email,
                    quota = quota,
                    cities = countries.sumOf { it.cities.size },
                    busy = ui.isLoadingServers || ui.isRefreshingAccount,
                    liveStatus = liveText,
                    known = true,
                ))
            }
        }

        com.carbonvpn.core.vpn.VpnShare.init(this, container.settingsRepository.settings.map { it.hotspotSharing })

        XrayController.warmUp(this)
        runCatching {
            getSystemService(android.app.NotificationManager::class.java)
                ?.cancel(com.carbonvpn.app.core.VpnNotifications.NOTIFICATION_ID)
        }
        runCatching { com.carbonvpn.app.core.Ikev2Controller.reconcileAtLaunch(this) }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(SvgDecoder.Factory()) }
            .build()
}
