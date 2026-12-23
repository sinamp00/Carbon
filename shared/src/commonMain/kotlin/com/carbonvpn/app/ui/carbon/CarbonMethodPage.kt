package com.carbonvpn.app.ui.carbon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.data.config.ConfigRepository
import com.carbonvpn.app.domain.config.CarbonEngineProfile
import com.carbonvpn.app.domain.config.CarbonMethods
import com.carbonvpn.app.ui.bento.Bento
import com.carbonvpn.app.ui.glass.Glass
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.noir.Noir
import com.carbonvpn.app.ui.noir.NoirButton
import com.carbonvpn.app.ui.noir.NoirButtonKind
import com.carbonvpn.app.ui.settings.AboutFootnote
import com.carbonvpn.app.ui.settings.SettingsArts
import com.carbonvpn.app.ui.settings.SettingsBusyIndicator
import com.carbonvpn.app.ui.settings.SettingsEditRow
import com.carbonvpn.app.ui.settings.SettingsGroup
import com.carbonvpn.app.ui.settings.SettingsInfoRow
import com.carbonvpn.app.ui.settings.SettingsMenuRow
import com.carbonvpn.app.ui.settings.SettingsPageScaffold
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** State and hooks of the DNS, Serverless and SNI Spoof pages. */
object CarbonMethodUi {
    /** What a real test of one option found. */
    data class Result(
        /** Each site's time to answer in ms; -1 when it did not open. */
        val sites: Map<String, Long> = emptyMap(),
        /** A DNS option's usual answer time, or -1 when it does not answer. */
        val dnsMs: Long = -1,
        /** The resolver's answers for blocked sites are the real ones, not the filter's. */
        val honest: Boolean = false,
        /** It answers, but gave nothing at all for a blocked site. */
        val silent: Boolean = false,
        val blocksAds: Boolean = false,
    ) {
        val opened: Int get() = sites.values.count { it >= 0 }
        val ms: Long get() = if (dnsMs >= 0) dnsMs else sites.values.filter { it >= 0 }.sorted().let { it.getOrNull(it.size / 2) ?: -1 }
        val works: Boolean get() = dnsMs >= 0 || opened > 0

        /** Higher is better: what it opens first, then how fast. */
        val score: Long get() = if (!works) -1 else (if (honest) 1_000_000 else 0) + opened * 1_000_000L + 100_000 - ms.coerceAtMost(99_999)
    }

    /** The sites a test opens, all blocked in Iran, with the names shown for them. */
    val SITES: Map<String, String> = linkedMapOf(
        "www.youtube.com/generate_204" to "YouTube",
        "www.instagram.com/robots.txt" to "Instagram",
        "x.com/robots.txt" to "X",
        "discord.com/robots.txt" to "Discord",
    )

    private val _kind = MutableStateFlow(CarbonMethods.Kind.Dns)
    val kind: StateFlow<CarbonMethods.Kind> = _kind.asStateFlow()

    /** Results by option, kept until the app closes. */
    val results = MutableStateFlow<Map<CarbonEngineProfile, Result>>(emptyMap())

    @Volatile var checker: suspend (CarbonEngineProfile, List<String>) -> Result = { _, _ -> Result() }
    @Volatile var openPage: () -> Unit = {}
    /** Makes the server with this id the active one and goes Home. */
    @Volatile var onUse: (String) -> Unit = {}
    /** The active server's option changed: a running connection has to restart. */
    @Volatile var onActiveChanged: () -> Unit = {}

    fun open(kind: CarbonMethods.Kind) { _kind.value = kind; openPage() }
}

/** The words of the three pages, in English or Persian. */
private class MethodText(val fa: Boolean, kind: CarbonMethods.Kind) {
    private fun t(en: String, faText: String) = if (fa) faText else en
    val title = when (kind) {
        CarbonMethods.Kind.Dns -> "DNS"
        CarbonMethods.Kind.Serverless -> t("Serverless", "سرورلس")
        CarbonMethods.Kind.Spoof -> t("SNI Spoof", "اسپوف SNI")
    }
    val subtitle = when (kind) {
        CarbonMethods.Kind.Dns -> t("Choose who turns site names into addresses", "انتخاب کنید نشانی سایت‌ها را چه کسی پیدا کند")
        CarbonMethods.Kind.Serverless -> t("Opens blocked sites with no server in between", "باز کردن سایت‌های فیلتر، بدون هیچ سروری در میان")
        CarbonMethods.Kind.Spoof -> t("The filter sees an allowed site's name", "فیلتر به‌جای سایت شما نام یک سایت مجاز را می‌بیند")
    }
    val main = when (kind) {
        CarbonMethods.Kind.Spoof -> t("Name shown to the filter", "نامی که فیلتر می‌بیند")
        else -> t("Method", "روش")
    }
    val encrypted = t("Encrypted", "رمزشده")
    val plain = t("Plain", "معمولی")
    val own = t("Your own", "دلخواه شما")
    val ownTitle = if (kind == CarbonMethods.Kind.Dns) t("DNS address", "نشانی DNS") else t("Site name", "نام سایت")
    val ownHint = if (kind == CarbonMethods.Kind.Dns) t("1.1.1.1 or https://…", "نشانی IP یا لینک DoH") else "www.example.com"
    val ownBad = if (kind == CarbonMethods.Kind.Dns) t("Not an IP address or https:// link", "این نه نشانی IP است و نه لینک DoH")
        else t("Not a site name", "این نام سایت نیست")
    val use = t("Use it", "استفاده")
    val inUse = t("In use", "در حال استفاده")
    val chosen = t("Chosen", "انتخاب شده")
    val test = t("Test all", "تست همه")
    val stop = t("Stop", "توقف")
    val best = t("best here", "بهترین اینجا")
    val closed = t("Did not answer on this network", "روی این شبکه جواب نداد")
    val honest = t("Real answers for blocked sites", "برای سایت‌های فیلتر، نشانی واقعی می‌دهد")
    val rewritten = t("Your operator changes its answers for blocked sites", "اپراتور جواب سایت‌های فیلتر را عوض می‌کند")
    val silent = t("Did not answer for a blocked site", "برای سایت فیلتر جواب نداد")
    val ads = t("blocks ads", "تبلیغ را می‌بندد")
    val noSite = t("Opened none of the test sites", "هیچ‌کدام از سایت‌های تست باز نشد")
    fun ms(v: Long) = if (fa) "\u2066$v ms\u2069" else "$v ms"
    val infoTitle = t("Your IP stays the same", "آی‌پی شما عوض نمی‌شود")
    val info = when (kind) {
        CarbonMethods.Kind.Dns -> t(
            "This is not a VPN. DNS only finds addresses; a site blocked by its name stays closed, so use Serverless for that. Encrypted DNS is safe from changed answers. Plain DNS is faster for games.",
            "این گزینه VPN نیست. DNS فقط نشانی سایت را پیدا می‌کند؛ سایتی که با نامش فیلتر شده بسته می‌ماند و برای آن سرورلس را بزنید. جواب DNS رمزشده دستکاری نمی‌شود. DNS معمولی برای بازی سریع‌تر است.",
        )
        CarbonMethods.Kind.Serverless -> t(
            "This is not a VPN. The first packet is cut up so the filter cannot read the site's name. Sites that are blocked by address, such as Telegram, or that refuse Iran, stay closed.",
            "این گزینه VPN نیست. بستهٔ اول تکه می‌شود تا فیلتر نام سایت را نخواند. سایت‌هایی که با نشانی فیلتر شده‌اند، مثل تلگرام، و سایت‌هایی که خودشان ایران را بسته‌اند باز نمی‌شوند.",
        )
        CarbonMethods.Kind.Spoof -> t(
            "This is not a VPN. A decoy with the allowed name goes out first, then the real request. Any site your network allows works as the name. Telegram and sites that refuse Iran stay closed.",
            "این گزینه VPN نیست. اول یک بستهٔ ساختگی با نام سایت مجاز می‌رود و بعد درخواست واقعی. نام هر سایتی که شبکهٔ شما باز می‌گذارد به کار می‌آید. تلگرام و سایت‌هایی که خودشان ایران را بسته‌اند باز نمی‌شوند.",
        )
    }
    val tested = if (kind == CarbonMethods.Kind.Dns) t("The test asks each DNS on this network, one by one.", "تست، هر DNS را جداگانه روی همین شبکه می‌پرسد.")
        else t("The test really opens these sites: ", "تست واقعاً این سایت‌ها را باز می‌کند: ") + CarbonMethodUi.SITES.values.joinToString(if (fa) "، " else ", ") { CarbonMethods.ltr(it, fa) }
}

/** One page for each of DNS, Serverless and SNI Spoof, in every design's own settings style. */
@Composable
fun CarbonMethodPage(repository: ConfigRepository?, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val kind by CarbonMethodUi.kind.collectAsState()
    val fa = Locale.current.language == "fa"
    val t = remember(kind, fa) { MethodText(fa, kind) }
    val profiles = repository?.profiles?.collectAsState()?.value.orEmpty()
    val activeId = repository?.activeId?.collectAsState()?.value
    val current = profiles.firstOrNull { it.id == kind.id }?.carbonSettings()
    val results by CarbonMethodUi.results.collectAsState()
    var custom by remember(kind) { mutableStateOf(repository?.getExtra(kind.customKey).orEmpty()) }
    var badCustom by remember(kind) { mutableStateOf(false) }
    val customSettings = remember(kind, custom) { CarbonMethods.custom(kind, custom) }
    val options = remember(kind) { CarbonMethods.options(kind) }

    val scope = rememberCoroutineScope()
    var job by remember(kind) { mutableStateOf<Job?>(null) }
    var waiting by remember(kind) { mutableStateOf<Set<CarbonEngineProfile>>(emptySet()) }

    fun choose(settings: CarbonEngineProfile) {
        if (settings == current) return
        repository?.setCarbonMethod(kind, settings, results[settings]?.takeIf { it.works }?.ms?.toInt())
        if (activeId == kind.id) CarbonMethodUi.onActiveChanged()
    }
    fun testAll() {
        val all = options.map { it.settings } + listOfNotNull(customSettings)
        waiting = all.toSet()
        CarbonMethodUi.results.update { it - all.toSet() }
        job = scope.launch {
            try {
                // Each test runs an engine; two at a time keep the times honest.
                val permits = Semaphore(2)
                kotlinx.coroutines.coroutineScope {
                    all.forEach { s ->
                        launch {
                            permits.withPermit {
                                val r = CarbonMethodUi.checker(s, CarbonMethodUi.SITES.keys.toList())
                                CarbonMethodUi.results.update { it + (s to r) }
                                waiting = waiting - s
                            }
                        }
                    }
                }
            } finally {
                waiting = emptySet()
                job = null
            }
        }
    }

    val best = if (job != null) null else (options.map { it.settings } + listOfNotNull(customSettings))
        .filter { results[it]?.works == true }.maxByOrNull { results.getValue(it).score }

    @Composable
    fun row(name: String, about: String, settings: CarbonEngineProfile) {
        val result = results[settings]
        val chosen = current?.protocol == settings.protocol && current.peer == settings.peer
        SettingsMenuRow(
            title = if (settings == best) "$name · ${t.best}" else name,
            subtitle = listOfNotNull(about.ifBlank { null }, result?.let { summary(it, kind, t) }).joinToString("\n").ifBlank { null },
            trailing = {
                Row(
                    Modifier.semantics { selected = chosen },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (settings in waiting) SettingsBusyIndicator()
                    else if (result != null) Text(
                        if (result.works) t.ms(result.ms) else "✕",
                        color = if (result.works) softColor() else badColor(),
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    )
                    if (chosen) Icon(GlassIcons.Check, contentDescription = t.chosen, tint = accentColor(), modifier = Modifier.size(20.dp))
                }
            },
        ) { choose(settings) }
    }

    SettingsPageScaffold(
        title = t.title,
        // What is chosen, which may be far down the page.
        subtitle = current?.let { "${t.chosen}: ${CarbonMethods.label(kind, it, fa)}" } ?: t.subtitle,
        art = when (kind) {
            CarbonMethods.Kind.Dns -> SettingsArts.Dns
            CarbonMethods.Kind.Serverless -> SettingsArts.Fragment
            CarbonMethods.Kind.Spoof -> SettingsArts.Privacy
        },
        contentPadding = contentPadding,
        modifier = modifier,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val active = activeId == kind.id
            MethodButton(if (active) t.inUse else t.use, primary = true, enabled = !active, modifier = Modifier.weight(1f)) {
                CarbonMethodUi.onUse(kind.id)
            }
            MethodButton(if (job != null) t.stop else t.test, primary = false, enabled = true, modifier = Modifier.weight(1f)) {
                job?.cancel() ?: testAll()
            }
        }
        options.groupBy { it.group }.forEach { (group, members) ->
            SettingsGroup(when (group) {
                CarbonMethods.Group.Encrypted -> t.encrypted
                CarbonMethods.Group.Plain -> t.plain
                CarbonMethods.Group.Main -> t.main
            }) {
                members.forEach { o ->
                    val about = if (fa) o.aboutFa else o.about
                    val tech = CarbonMethods.ltr(o.tech, fa).takeIf { kind != CarbonMethods.Kind.Serverless }
                    row(if (fa) o.nameFa else o.name, listOfNotNull(tech, about.ifBlank { null }).joinToString(" · "), o.settings)
                }
            }
        }
        if (kind != CarbonMethods.Kind.Serverless) {
            SettingsGroup(t.own) {
                customSettings?.let { row(CarbonMethods.ltr(custom, fa), "", it) }
                SettingsEditRow(
                    title = t.ownTitle,
                    value = custom,
                    placeholder = if (badCustom) t.ownBad else t.ownHint,
                    onValueChanged = { raw ->
                        val value = raw.trim()
                        val settings = CarbonMethods.custom(kind, value)
                        badCustom = value.isNotEmpty() && settings == null
                        if (value.isEmpty() || settings != null) {
                            val replaced = customSettings
                            custom = if (kind == CarbonMethods.Kind.Spoof) settings?.peer.orEmpty() else value
                            repository?.putExtra(kind.customKey, custom.ifEmpty { null })
                            if (settings != null) choose(settings)
                            // Clearing the value in use goes back to the first option.
                            else if (replaced != null && replaced.peer == current?.peer && CarbonMethods.optionOf(kind, replaced) == null) choose(options.first().settings)
                        }
                    },
                )
            }
        }
        SettingsGroup {
            SettingsInfoRow(title = t.infoTitle, body = t.subtitle + ". " + t.info)
        }
        AboutFootnote(t.tested)
    }
}

private fun summary(r: CarbonMethodUi.Result, kind: CarbonMethods.Kind, t: MethodText): String = when {
    !r.works -> if (kind == CarbonMethods.Kind.Dns) t.closed else t.noSite
    kind == CarbonMethods.Kind.Dns -> (if (r.honest) t.honest else if (r.silent) t.silent else t.rewritten) + if (r.blocksAds) " · ${t.ads}" else ""
    else -> r.sites.entries.joinToString(" · ") { (site, ms) ->
        CarbonMethods.ltr("${if (ms >= 0) "✓" else "✕"}\u00A0${CarbonMethodUi.SITES[site] ?: site}", t.fa)
    }
}

@Composable
private fun accentColor(): Color = when {
    Noir.active -> Noir.colors.accent
    Glass.active -> Glass.colors.tint
    else -> MaterialTheme.colorScheme.primary
}

@Composable
private fun softColor(): Color = when {
    Noir.active -> Noir.colors.text2
    Glass.active -> Glass.colors.label2
    Bento.active -> Bento.colors.muted
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun badColor(): Color = if (Noir.active) Noir.colors.bad else MaterialTheme.colorScheme.error

@Composable
private fun MethodButton(text: String, primary: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    when {
        Noir.active -> NoirButton(text, onClick, modifier, kind = if (primary) NoirButtonKind.Primary else NoirButtonKind.Secondary, enabled = enabled)
        primary -> Button(onClick, modifier.height(52.dp), enabled = enabled) { Text(text, maxLines = 1) }
        else -> FilledTonalButton(onClick, modifier.height(52.dp), enabled = enabled) { Text(text, maxLines = 1) }
    }
}
