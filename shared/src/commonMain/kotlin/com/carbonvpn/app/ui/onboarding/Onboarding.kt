@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.carbonvpn.app.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import com.carbonvpn.app.ui.theme.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.domain.model.AppLanguage
import com.carbonvpn.app.domain.model.AppSettings
import com.carbonvpn.app.domain.model.BentoConnect
import com.carbonvpn.app.domain.model.RoutingPresets
import com.carbonvpn.app.domain.model.RulesetItem
import com.carbonvpn.app.domain.model.ThemeMode
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.*
import com.carbonvpn.app.ui.bento.Bento
import com.carbonvpn.app.ui.noir.Noir
import com.carbonvpn.app.ui.bento.BentoBadge
import com.carbonvpn.app.ui.bento.BentoCard
import com.carbonvpn.app.ui.bento.BentoCaption
import com.carbonvpn.app.ui.bento.BentoFlag
import com.carbonvpn.app.ui.bento.BentoPill
import com.carbonvpn.app.ui.bento.BentoSearchField
import com.carbonvpn.app.ui.bento.BentoShapes
import com.carbonvpn.app.ui.bento.BentoType
import com.carbonvpn.app.ui.bento.PalettePicker
import com.carbonvpn.app.ui.components.MorphingBlob
import com.carbonvpn.app.ui.platform.appVerticalScroll
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

const val ONBOARDING_VERSION = 2

private const val LAST_STEP = 5

/** What someone wants Carbon for, asked once: it decides the first server. */
enum class Wish { Abroad, Bypass, Mozilla }

private enum class RegionSource { Sim, MobileNetwork, Network, Language }

private data class RegionGuess(val code: String, val source: RegionSource)

private fun localGuesses(platform: com.carbonvpn.app.ui.platform.Platform): List<RegionGuess> = buildList {
    platform.simCountry?.let { add(RegionGuess(it, RegionSource.Sim)) }
    platform.mobileNetworkCountry?.let { add(RegionGuess(it, RegionSource.MobileNetwork)) }
    java.util.Locale.getDefault().country.uppercase()
        .takeIf { it.length == 2 && it.all { ch -> ch in 'A'..'Z' } }
        ?.let { add(RegionGuess(it, RegionSource.Language)) }
}

@Composable
private fun rememberRegionGuesses(): List<RegionGuess> {
    val platform = com.carbonvpn.app.ui.platform.LocalPlatform.current
    var guesses by remember { mutableStateOf(localGuesses(platform)) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val viaVpn = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.carbonvpn.app.core.VpnManager.deviceVpnActive()
        }
        if (viaVpn) return@LaunchedEffect
        val info = kotlinx.coroutines.withTimeoutOrNull(NETWORK_LOOKUP_MS) {
            runCatching { com.carbonvpn.app.data.net.NetworkInfoRepository().fetchInfo(force = true) }.getOrNull()
        } ?: return@LaunchedEffect
        if (info.underVpn) return@LaunchedEffect
        val code = info.countryCode?.trim()?.uppercase()?.takeIf { it.length == 2 } ?: return@LaunchedEffect
        guesses = guesses + RegionGuess(code, RegionSource.Network)
    }
    return guesses
}

private const val NETWORK_LOOKUP_MS = 8_000L

@Composable
fun OnboardingFlow(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onStartTour: () -> Unit,
    onFinish: () -> Unit,
    replay: Boolean = false,
    onWish: (Wish) -> Unit = {},
) {
    val c = Bento.colors
    var step by rememberSaveable { mutableIntStateOf(0) }
    var region by rememberSaveable { mutableStateOf(settings.regionCode) }
    var picked by rememberSaveable { mutableStateOf(settings.regionCode.isNotBlank()) }
    val guesses = rememberRegionGuesses()
    val best = guesses.minByOrNull { it.source.ordinal }
    androidx.compose.runtime.LaunchedEffect(best) {
        if (!picked && best != null) region = best.code
    }
    var directLocal by rememberSaveable { mutableStateOf(true) }
    var blockAds by rememberSaveable { mutableStateOf(true) }
    var blockQuic by rememberSaveable { mutableStateOf(true) }
    var directTorrent by rememberSaveable { mutableStateOf(true) }
    var proxyAll by rememberSaveable { mutableStateOf(false) }
    var applyRules by rememberSaveable { mutableStateOf(!replay) }

    val options = RoutingPresets.RegionOptions(directLocal, blockAds, blockQuic, directTorrent, proxyAll)
    val preview = remember(region, options) { RoutingPresets.forRegion(region, options) }

    val asks = !com.carbonvpn.app.ui.platform.LocalPlatform.current.isComputer && !replay
    var wish by rememberSaveable { mutableStateOf(Wish.Abroad) }

    fun commit() {
        if (asks) onWish(wish)
        onUpdate {
            val next = it.copy(
                regionCode = region,
                geoFilesSource = if (it.regionCode.equals(region, ignoreCase = true)) it.geoFilesSource
                else com.carbonvpn.app.domain.model.GeoFilesSource.forCountry(region),
                geoSourceMatched = true,
            )
            if (!applyRules) next
            else next.copy(
                rulesets = RoutingPresets.apply(it.rulesets, RoutingPresets.forRegion(region, options)),
                routingSeeded = true,
                routingMigrated = true,
            )
        }
    }

    Box(Modifier.fillMaxSize().background(c.ground)) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 12.dp, bottom = 12.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                StepTrail(step, LAST_STEP + 1, Modifier.weight(1f))
                if (step < LAST_STEP) {
                    Text(
                        stringResource(Res.string.onb_skip_tour),
                        style = MaterialTheme.typography.labelLarge,
                        color = c.muted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button, onClick = onFinish)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally { w -> if (forward) w / 5 else -w / 5 } + fadeIn()) togetherWith
                        (slideOutHorizontally { w -> if (forward) -w / 5 else w / 5 } + fadeOut())
                },
                label = "onboarding-step",
                modifier = Modifier.weight(1f),
            ) { current ->
                when (current) {
                    0 -> WelcomeStep(settings, onLanguage)
                    1 -> WishStep(wish) { wish = it }
                    2 -> RegionStep(
                        region = region,
                        detectedBy = if (picked) null else guesses.filter { it.code == region }.minByOrNull { it.source.ordinal }?.source,
                        guesses = guesses,
                    ) {
                        region = it
                        picked = true
                    }
                    3 -> RulesStep(
                        region = region,
                        preview = preview,
                        replay = replay,
                        applyRules = applyRules,
                        onApplyRules = { applyRules = it },
                        directLocal = directLocal,
                        onDirectLocal = { directLocal = it },
                        blockAds = blockAds,
                        onBlockAds = { blockAds = it },
                        blockQuic = blockQuic,
                        onBlockQuic = { blockQuic = it },
                        directTorrent = directTorrent,
                        onDirectTorrent = { directTorrent = it },
                        proxyAll = proxyAll,
                        onProxyAll = { proxyAll = it },
                    )
                    4 -> LookStep(settings, onUpdate)
                    else -> ReadyStep(region, applyRules, preview.size)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (step > 0) {
                    FlowButton(stringResource(Res.string.onb_back), primary = false) { step -= if (step == 2 && !asks) 2 else 1 }
                }
                Spacer(Modifier.weight(1f))
                if (step == LAST_STEP) {
                    FlowButton(stringResource(Res.string.onb_finish), primary = false, compact = true) {
                        commit()
                        onFinish()
                    }
                    FlowButton(stringResource(Res.string.onb_start_tour), primary = true, compact = true) {
                        commit()
                        onStartTour()
                    }
                } else {
                    FlowButton(stringResource(Res.string.onb_next), primary = true, enabled = step != 2 || region.isNotBlank()) { step += if (step == 0 && !asks) 2 else 1 }
                }
            }
        }
    }
}

@Composable
private fun StepTrail(current: Int, total: Int, modifier: Modifier) {
    val c = Bento.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(total) { i ->
            val width by animateDpAsState(if (i == current) 34.dp else 10.dp, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "trail-width")
            val color by animateColorAsState(if (i <= current) c.lime else c.surface2, label = "trail-color")
            Box(Modifier.height(10.dp).width(width).clip(RoundedCornerShape(5.dp)).background(color))
        }
    }
}

@Composable
private fun FlowButton(label: String, primary: Boolean, enabled: Boolean = true, compact: Boolean = false, onClick: () -> Unit) {
    val c = Bento.colors
    val container by animateColorAsState(
        when {
            !enabled -> c.surface2
            primary -> c.lime
            else -> c.surface
        },
        label = "flow-button-bg",
    )
    Box(
        Modifier
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(27.dp))
            .background(container)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 18.dp else 26.dp, vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            maxLines = 1,
            softWrap = false,
            style = MaterialTheme.typography.titleMedium,
            color = when {
                !enabled -> c.muted
                primary -> c.onLime
                else -> c.ink
            },
        )
    }
}

@Composable
private fun StepTitle(title: String, body: String) {
    val c = Bento.colors
    if (Noir.active) {
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = com.carbonvpn.app.ui.noir.NoirType.hero(38.sp), color = c.ink)
            Text(body, style = com.carbonvpn.app.ui.noir.NoirType.body(15.sp), color = c.muted)
        }
        return
    }
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = BentoType.title(34.sp), color = c.ink)
        Text(body, style = BentoType.body().copy(fontSize = 15.sp, lineHeight = 22.sp), color = c.muted)
    }
}

@Composable
private fun WelcomeStep(settings: AppSettings, onLanguage: (AppLanguage) -> Unit) {
    val c = Bento.colors
    Column(
        Modifier.fillMaxSize().appVerticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (Noir.active) NoirWelcomeHero() else BentoCard(
            tone = c.stageTone,
            shape = BentoShapes.card(),
            motif = MaterialShapes.Flower,
            motifSize = 220.dp,
            contentPadding = PaddingValues(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MorphingBlob(
                progress = 0.35f,
                brush = androidx.compose.ui.graphics.SolidColor(com.carbonvpn.app.ui.carbon.CarbonMarkColors.tile()),
                startShape = MaterialShapes.Cookie9Sided,
                endShape = MaterialShapes.SoftBurst,
                modifier = Modifier.size(76.dp),
            ) {
                Icon(painterResource(Res.drawable.ic_carbon_glyph), contentDescription = null, tint = com.carbonvpn.app.ui.carbon.CarbonMarkColors.mark(), modifier = Modifier.size(34.dp))
            }
            Text(stringResource(Res.string.app_name), style = BentoType.title(40.sp), color = c.onStage)
            Text(stringResource(Res.string.onb_welcome_body), style = BentoType.body().copy(fontSize = 15.sp, lineHeight = 22.sp), color = c.onStage.copy(alpha = 0.88f))
        }
        OnbCaption(stringResource(Res.string.onb_lang_title))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 2) {
            listOf(
                AppLanguage.System to stringResource(Res.string.settings_language_system),
                AppLanguage.Persian to "فارسی",
                AppLanguage.English to "English",
                AppLanguage.Chinese to "中文",
                AppLanguage.Russian to "Русский",
                AppLanguage.Spanish to "Español",
            ).forEach { (lang, label) ->
                ChoiceTile(label, settings.language == lang, Modifier.weight(1f)) {
                    if (settings.language != lang) onLanguage(lang)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun FeaturedDesignTile(label: String, badge: String, selected: Boolean, onClick: () -> Unit) {
    val c = Bento.colors
    val container by animateColorAsState(if (selected) c.lime else c.surface, label = "featured-bg")
    val content by animateColorAsState(if (selected) c.onLime else c.ink, label = "featured-fg")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clip(BentoShapes.small())
            .background(container)
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.headlineSmall, color = content, maxLines = 1, modifier = Modifier.weight(1f))
        Box(
            Modifier.clip(RoundedCornerShape(10.dp)).background(content).padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(badge, style = MaterialTheme.typography.labelLarge, color = container, maxLines = 1)
        }
    }
}

@Composable
private fun ChoiceTile(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Bento.colors
    if (Noir.active) {
        val shape = RoundedCornerShape(Noir.corner * 0.7f)
        Box(
            modifier
                .heightIn(min = 56.dp)
                .clip(shape)
                .background(if (selected) c.lime else c.surface)
                .border(1.dp, if (selected) c.lime else c.line, shape)
                .semantics { this.selected = selected }
                .clickable(role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(label, style = com.carbonvpn.app.ui.noir.NoirType.headline(16.sp), color = if (selected) c.onLime else c.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    val container by animateColorAsState(if (selected) c.lime else c.surface, label = "choice-bg")
    val content by animateColorAsState(if (selected) c.onLime else c.ink, label = "choice-fg")
    Box(
        modifier
            .heightIn(min = 58.dp)
            .clip(BentoShapes.small())
            .background(container)
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun regionSourceLabel(source: RegionSource): String = stringResource(
    when (source) {
        RegionSource.Sim -> Res.string.onb_region_from_sim
        RegionSource.MobileNetwork -> Res.string.onb_region_from_mobile
        RegionSource.Network -> Res.string.onb_region_from_network
        RegionSource.Language -> Res.string.onb_region_from_language
    },
)

@Composable
private fun WishStep(wish: Wish, onWish: (Wish) -> Unit) {
    val c = Bento.colors
    val fa = androidx.compose.ui.text.intl.Locale.current.language == "fa"
    Column(Modifier.fillMaxSize().appVerticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepTitle(
            if (fa) "کربن را برای چه می‌خواهید؟" else "What do you want Carbon for?",
            if (fa) "سرور اول را همین انتخاب می‌کند. هر وقت خواستید از «سرورها» عوضش کنید." else "This picks your first server. Change it in Servers whenever you like.",
        )
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WishTile(
                com.carbonvpn.app.ui.glass.GlassIcons.Globe, if (fa) "آی‌پی خارج، بدون حساب" else "An IP abroad, no account",
                if (fa) "سایت‌ها شما را در کشور دیگری می‌بینند. نه ایمیل می‌خواهد، نه ورود" else "Sites see you in another country. No email, no sign-in",
                wish == Wish.Abroad,
            ) { onWish(Wish.Abroad) }
            WishTile(
                com.carbonvpn.app.ui.glass.GlassIcons.Bolt, if (fa) "فقط رد شدن از فیلتر" else "Just past the filter",
                if (fa) "توربو: سریع و پایدار؛ آی‌پی شما معمولاً ایران می‌ماند" else "Turbo: quick and steady; your IP usually stays in Iran",
                wish == Wish.Bypass,
            ) { onWish(Wish.Bypass) }
            WishTile(
                com.carbonvpn.app.ui.glass.GlassIcons.Star, if (fa) "پرسرعت، با آی‌پی خارج" else "Fast, with an IP abroad",
                if (fa) "سرورهای موزیلا در ده‌ها شهر. یک حساب رایگان می‌خواهد؛ حدود دو دقیقه، قدم به قدم" else "Mozilla's servers in dozens of cities. Needs a free account: about two minutes, step by step",
                wish == Wish.Mozilla,
            ) { onWish(Wish.Mozilla) }
        }
    }
}

@Composable
private fun WishTile(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, why: String, on: Boolean, onClick: () -> Unit) {
    val c = Bento.colors
    val shape = RoundedCornerShape(24.dp)
    val fill by animateColorAsState(if (on) c.lime else c.surface, label = "wish")
    val ink by animateColorAsState(if (on) c.onLime else c.ink, label = "wish-ink")
    Row(
        Modifier.fillMaxWidth().clip(shape).background(fill).border(1.dp, if (on) c.lime else c.line, shape).semantics { selected = on }
            .clickable(role = Role.RadioButton, onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        androidx.compose.material3.Icon(icon, null, tint = ink, modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ink)
            Text(why, style = BentoType.body().copy(fontSize = 13.5.sp, lineHeight = 20.sp), color = ink.copy(alpha = 0.72f))
        }
    }
}

@Composable
private fun RegionStep(region: String, detectedBy: RegionSource?, guesses: List<RegionGuess>, onPick: (String) -> Unit) {
    val c = Bento.colors
    var query by rememberSaveable { mutableStateOf("") }
    val all = remember { java.util.Locale.getISOCountries().toList() }
    val named = remember(all) { all.map { it to com.carbonvpn.app.ui.servers.countryName(it) }.sortedBy { it.second.lowercase() } }
    val needle = query.trim().lowercase()
    val shown = if (needle.isEmpty()) named else named.filter { (code, name) -> name.lowercase().contains(needle) || code.lowercase() == needle }
    Column(Modifier.fillMaxSize()) {
        StepTitle(stringResource(Res.string.onb_region_title), stringResource(Res.string.onb_region_body))
        Spacer(Modifier.height(12.dp))
        if (region.isBlank()) {
            Text(
                stringResource(Res.string.onb_region_needed),
                style = BentoType.body(),
                color = c.lime,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(10.dp))
        } else {
            BentoCard(
                tone = c.stageTone,
                modifier = Modifier.padding(horizontal = 20.dp),
                shape = BentoShapes.small(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BentoFlag(region, size = 46.dp, corner = 15.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            detectedBy?.let { stringResource(Res.string.onb_region_detected, regionSourceLabel(it)) }
                                ?: stringResource(Res.string.onb_region_picked),
                            style = BentoType.caption(),
                            color = c.onStage.copy(alpha = 0.8f),
                        )
                        Text(com.carbonvpn.app.ui.servers.countryName(region), style = BentoType.title(22.sp), color = c.onStage, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (detectedBy != null) {
                            Text(stringResource(Res.string.onb_region_change_hint), style = BentoType.body().copy(fontSize = 12.5.sp), color = c.onStage.copy(alpha = 0.75f))
                        }
                    }
                    BentoPill(region, c.lime, c.onLime, numeric = true)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        val others = guesses.distinctBy { it.code }.filter { it.code != region }
        if (others.isNotEmpty()) {
            FlowRow(
                Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                others.forEach { guess ->
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(c.surface)
                            .clickable(role = Role.Button) { onPick(guess.code) }
                            .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BentoFlag(guess.code, size = 26.dp, corner = 9.dp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(com.carbonvpn.app.ui.servers.countryName(guess.code), style = MaterialTheme.typography.labelLarge, color = c.ink, maxLines = 1)
                            Text(regionSourceLabel(guess.source), style = MaterialTheme.typography.labelSmall, color = c.muted, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        BentoSearchField(query, { query = it }, stringResource(Res.string.onb_region_search), Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(8.dp))
        val list = rememberLazyListState()
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(shown, key = { it.first }) { (code, name) ->
                val active = code == region
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(BentoShapes.small())
                        .background(if (active) c.selected else c.surface)
                        .semantics { selected = active }
                        .clickable(role = Role.RadioButton) { onPick(code) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BentoFlag(code, size = 34.dp, corner = 11.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(name, style = MaterialTheme.typography.bodyLarge, color = c.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(code, style = BentoType.number(13.sp), color = c.muted)
                }
            }
        }
    }
}

@Composable
private fun RulesStep(
    region: String,
    preview: List<RulesetItem>,
    replay: Boolean,
    applyRules: Boolean,
    onApplyRules: (Boolean) -> Unit,
    directLocal: Boolean,
    onDirectLocal: (Boolean) -> Unit,
    blockAds: Boolean,
    onBlockAds: (Boolean) -> Unit,
    blockQuic: Boolean,
    onBlockQuic: (Boolean) -> Unit,
    directTorrent: Boolean,
    onDirectTorrent: (Boolean) -> Unit,
    proxyAll: Boolean,
    onProxyAll: (Boolean) -> Unit,
) {
    val c = Bento.colors
    val country = if (region.isBlank()) "" else com.carbonvpn.app.ui.servers.countryName(region)
    Column(
        Modifier.fillMaxSize().appVerticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StepTitle(stringResource(Res.string.onb_rules_title), stringResource(Res.string.onb_rules_body))
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (replay) {
                RuleSwitch(stringResource(Res.string.onb_rules_apply), stringResource(Res.string.onb_rules_apply_sum), applyRules, true, onApplyRules)
            }
            val live = applyRules
            RuleSwitch(
                stringResource(Res.string.onb_rules_proxy_all),
                stringResource(Res.string.onb_rules_proxy_all_sum),
                proxyAll,
                live,
                onProxyAll,
            )
            if (region.isNotBlank()) {
                RuleSwitch(
                    stringResource(Res.string.onb_rules_local, country),
                    stringResource(Res.string.onb_rules_local_sum),
                    directLocal && !proxyAll,
                    live && !proxyAll,
                    onDirectLocal,
                    flag = region,
                )
            }
            RuleSwitch(stringResource(Res.string.onb_rules_ads), stringResource(Res.string.onb_rules_ads_sum), blockAds, live, onBlockAds)
            RuleSwitch(stringResource(Res.string.onb_rules_quic), stringResource(Res.string.onb_rules_quic_sum), blockQuic, live, onBlockQuic)
            RuleSwitch(stringResource(Res.string.onb_rules_torrent), stringResource(Res.string.onb_rules_torrent_sum), directTorrent && !proxyAll, live && !proxyAll, onDirectTorrent)
            if (live) {
                BentoCard(tone = c.surfaceTone, shape = BentoShapes.small(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.onb_rules_preview, preview.size), style = BentoType.caption(), color = c.muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        preview.forEach { rule ->
                            val (bg, fg) = when (rule.outboundTag) {
                                RulesetItem.OUTBOUND_BLOCK -> c.pink.container to c.pink.content
                                RulesetItem.OUTBOUND_DIRECT -> c.cyan.container to c.cyan.content
                                else -> c.violet.container to c.violet.content
                            }
                            BentoPill(rule.remarks, bg, fg)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RuleSwitch(
    title: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    flag: String? = null,
) {
    val c = Bento.colors
    if (Noir.active) {
        val shape = RoundedCornerShape(Noir.corner * 0.7f)
        Row(
            Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.line, shape)
                .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (flag != null) {
                BentoFlag(flag, size = 34.dp, corner = 10.dp)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = com.carbonvpn.app.ui.noir.NoirType.headline(16.sp), color = if (enabled) c.ink else c.muted)
                Text(summary, style = com.carbonvpn.app.ui.noir.NoirType.body(12.5.sp), color = c.muted)
            }
            Spacer(Modifier.width(10.dp))
            com.carbonvpn.app.ui.noir.NoirSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled)
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(BentoShapes.small())
            .background(c.surface)
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (flag != null) {
            BentoFlag(flag, size = 36.dp, corner = 12.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLargeEmphasized, color = if (enabled) c.ink else c.muted)
            Text(summary, style = BentoType.body().copy(fontSize = 12.5.sp), color = c.muted)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = c.lime, checkedThumbColor = c.onLime),
        )
    }
}

@Composable
private fun LookStep(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Column(
        Modifier.fillMaxSize().appVerticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StepTitle(stringResource(Res.string.onb_look_title), stringResource(Res.string.onb_look_body))
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OnbCaption(stringResource(Res.string.onb_design_title))
            // Noir is the newest design: it leads, larger and marked new.
            FeaturedDesignTile(
                label = stringResource(Res.string.noir_settings_design_name),
                badge = stringResource(Res.string.onb_design_new),
                selected = settings.appDesign == com.carbonvpn.app.domain.model.AppDesign.Noir,
            ) { onUpdate { it.copy(appDesign = com.carbonvpn.app.domain.model.AppDesign.Noir) } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 2) {
                listOf(
                    com.carbonvpn.app.domain.model.AppDesign.Arcade to stringResource(Res.string.arcade_design_name),
                    *com.carbonvpn.app.ui.settings.SkinNames.map { it.first to stringResource(it.second) }.toTypedArray(),
                    com.carbonvpn.app.domain.model.AppDesign.Glass to stringResource(Res.string.glass_design_name),
                    com.carbonvpn.app.domain.model.AppDesign.Bento to stringResource(Res.string.home_design_bento),
                    com.carbonvpn.app.domain.model.AppDesign.Pixel to stringResource(Res.string.home_design_pixel),
                    com.carbonvpn.app.domain.model.AppDesign.Old to stringResource(Res.string.home_design_old),
                ).forEach { (design, label) ->
                    ChoiceTile(label, settings.appDesign == design, Modifier.weight(1f)) { onUpdate { it.copy(appDesign = design) } }
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OnbCaption(stringResource(Res.string.onb_theme_title))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    ThemeMode.System to stringResource(Res.string.settings_theme_system),
                    ThemeMode.Light to stringResource(Res.string.settings_theme_light),
                    ThemeMode.Dark to stringResource(Res.string.settings_theme_dark),
                ).forEach { (mode, label) ->
                    ChoiceTile(label, settings.themeMode == mode, Modifier.weight(1f)) { onUpdate { it.copy(themeMode = mode) } }
                }
            }
        }
        if (settings.appDesign == com.carbonvpn.app.domain.model.AppDesign.Bento) {
        Box(Modifier.padding(horizontal = 20.dp).clip(RoundedCornerShape(22.dp))) {
            PalettePicker(settings, settings.bento.palette) { palette -> onUpdate { it.copy(bento = it.bento.copy(palette = palette)) } }
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OnbCaption(stringResource(Res.string.bento_connect_title))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
                listOf(
                    BentoConnect.Slide to stringResource(Res.string.bento_connect_slide),
                    BentoConnect.Morph to stringResource(Res.string.bento_connect_morph),
                    BentoConnect.Rail to stringResource(Res.string.bento_connect_rail),
                    BentoConnect.Hold to stringResource(Res.string.bento_connect_hold),
                    BentoConnect.Tile to stringResource(Res.string.bento_connect_tile),
                    BentoConnect.Button to stringResource(Res.string.bento_connect_button),
                ).forEach { (style, label) ->
                    ChoiceTile(label, settings.bento.connect == style, Modifier.weight(1f)) {
                        onUpdate { it.copy(bento = it.bento.copy(connect = style)) }
                    }
                }
            }
        }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ReadyStep(region: String, applyRules: Boolean, rules: Int) {
    val c = Bento.colors
    Column(
        Modifier.fillMaxSize().appVerticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (Noir.active) NoirReadyHero() else BentoCard(
            tone = c.limeTone,
            shape = BentoShapes.card(),
            motif = MaterialShapes.Sunny,
            motifSize = 210.dp,
            contentPadding = PaddingValues(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BentoBadge(
                shape = MaterialShapes.Cookie6Sided,
                container = c.onLime,
                content = c.lime,
                icon = Res.drawable.ic_check,
                size = 58.dp,
            )
            Text(stringResource(Res.string.onb_ready_title), style = BentoType.title(34.sp), color = c.onLime)
            Text(stringResource(Res.string.onb_tour_body), style = BentoType.body().copy(fontSize = 15.sp, lineHeight = 22.sp), color = c.onLime.copy(alpha = 0.85f))
        }
        if (region.isNotBlank()) {
            BentoCard(tone = c.surfaceTone, shape = BentoShapes.small(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BentoFlag(region, size = 40.dp, corner = 13.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(com.carbonvpn.app.ui.servers.countryName(region), style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text(
                            if (applyRules) stringResource(Res.string.onb_ready_rules, rules) else stringResource(Res.string.onb_ready_kept),
                            style = BentoType.body(),
                            color = c.muted,
                        )
                    }
                }
            }
        }
        Text(stringResource(Res.string.onb_tour_note), style = BentoType.body(), color = c.muted)
    }
}

/** A section label: Bento's caption, or Noir's monospace capitals. */
@Composable
private fun OnbCaption(text: String) {
    if (Noir.active) {
        Text(
            if (Noir.latin) text.uppercase() else text,
            style = com.carbonvpn.app.ui.noir.NoirType.mono(12.sp),
            color = Bento.colors.muted,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
    } else {
        BentoCaption(text)
    }
}

/** Noir's first screen: the wordmark and CARBON on the flap board. */
@Composable
private fun NoirWelcomeHero() {
    val c = Bento.colors
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            stringResource(Res.string.app_name),
            style = com.carbonvpn.app.ui.noir.NoirType.hero(40.sp).copy(fontFamily = Noir.fonts.wide, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 0.sp),
            color = c.ink,
        )
        com.carbonvpn.app.ui.noir.NoirBoardDisplay(text = "CARBON 4", tone = c.ink, description = "Carbon 4")
        Text(stringResource(Res.string.onb_welcome_body), style = com.carbonvpn.app.ui.noir.NoirType.body(15.sp), color = c.muted)
    }
}

/** Noir's last screen: READY on the flap board. */
@Composable
private fun NoirReadyHero() {
    val c = Bento.colors
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        com.carbonvpn.app.ui.noir.NoirBoardDisplay(text = "READY", tone = c.ink, description = stringResource(Res.string.onb_ready_title))
        Text(stringResource(Res.string.onb_ready_title), style = com.carbonvpn.app.ui.noir.NoirType.hero(34.sp), color = c.ink)
        Text(stringResource(Res.string.onb_tour_body), style = com.carbonvpn.app.ui.noir.NoirType.body(15.sp), color = c.muted)
    }
}
