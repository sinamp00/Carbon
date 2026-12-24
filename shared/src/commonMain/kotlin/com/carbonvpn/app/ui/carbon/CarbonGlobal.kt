package com.carbonvpn.app.ui.carbon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.intl.Locale
import com.carbonvpn.app.ui.settings.SettingsArts
import com.carbonvpn.app.ui.settings.SettingsGroup
import com.carbonvpn.app.ui.settings.SettingsMenuRow
import com.carbonvpn.app.ui.settings.SettingsPageScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Mozilla's servers as the shared UI sees them. The Android app fills the state and plugs in
 * the actions.
 */
object CarbonGlobal {
    data class State(
        val signedIn: Boolean = false,
        val email: String? = null,
        val quota: String? = null,
        val cities: Int = 0,
        val busy: Boolean = false,
        val liveStatus: String? = null,
        /** False until the app has looked: nobody is told to sign in before that. */
        val known: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    fun publish(state: State) { _state.value = state }

    @Volatile var openSignIn: () -> Unit = {}
    @Volatile var signOut: () -> Unit = {}
    @Volatile var refresh: () -> Unit = {}

    /** Opens Settings › Mozilla; the main screen plugs it in. */
    @Volatile var openPage: () -> Unit = {}

    /** Picks the best server abroad that needs no account, and connects; the main screen plugs it in. */
    @Volatile var useFree: () -> Unit = {}

    /** Picks "Mozilla Auto" and goes Home, ready to connect; the main screen plugs it in. */
    @Volatile var useAuto: () -> Unit = {}

    /** One Mozilla tunnel setting, as Carbon 3 had them. */
    data class Option(
        val id: String,
        val value: String,
        val kind: Kind,
        /** (id, label) pairs for [Kind.Choice]. */
        val choices: List<Pair<String, String>> = emptyList(),
        /** "tunnel" or "bridge": which section of the page it sits in. */
        val group: String = "tunnel",
        /** Shown under the title instead of the value, when set. */
        val note: String? = null,
    ) {
        enum class Kind { Choice, Text, Toggle, Action }
        val label: String get() = choices.firstOrNull { it.first == value }?.second ?: value
    }

    private val _options = MutableStateFlow<List<Option>>(emptyList())
    val options: StateFlow<List<Option>> = _options.asStateFlow()
    fun publishOptions(options: List<Option>) { _options.value = options }

    @Volatile var setOption: (id: String, value: String) -> Unit = { _, _ -> }
}

/** The words of the Mozilla page and of the Servers sign-in row, in English or Persian. */
class CarbonGlobalText(private val fa: Boolean) {
    val title = if (fa) "موزیلا" else "Mozilla"
    val summary = if (fa) "سرورهای رایگان با آی‌پی خارج" else "Free servers with an IP abroad"
    val account = if (fa) "حساب" else "Account"
    val signIn = if (fa) "ورود به حساب موزیلا" else "Sign in to Mozilla"
    val signInWhy = if (fa) "برای وصل شدن به سرورهای موزیلا لازم است" else "Needed for the Mozilla servers"
    val signOut = if (fa) "خروج از حساب" else "Sign out"
    val servers = if (fa) "سرورها" else "Servers"
    val refresh = if (fa) "به‌روزرسانی فهرست سرورها" else "Refresh the server list"
    fun cities(n: Int) = if (fa) "$n شهر در فهرست سرورها" else "$n cities in the server list"
    val quota = if (fa) "حجم باقی‌مانده" else "Data left"
    val note = if (fa)
        "سرورهای موزیلا از شبکهٔ موزیلا می‌آیند و آی‌پی شما را عوض می‌کنند. ورود فقط در صفحهٔ خود موزیلا انجام می‌شود و رمز شما به کربن نمی‌رسد."
    else
        "Mozilla's servers run on Mozilla's network and change your IP. Signing in happens on Mozilla's own page; Carbon never sees your password."
    val serversRowTitle = if (fa) "فعال‌سازی سرورهای موزیلا" else "Activate the Mozilla servers"
    val serversRowSub = if (fa) "رایگان · آی‌پی خارج · حدود دو دقیقه" else "Free · an IP abroad · about two minutes"

    val offerTitle = if (fa) "آی‌پی خارج هم می‌خواهید؟" else "Want an IP abroad too?"
    val offerBody = if (fa)
        "الان فیلتر را رد کرده‌اید، ولی سایت‌ها شما را هنوز در ایران می‌بینند. با یک دکمه می‌توانید آی‌پی خارج بگیرید. اگر دو دقیقه وقت بگذارید و یک حساب رایگان موزیلا بسازید، ده‌ها شهر هم دارید."
    else "You are past the filter, but sites still see you in Iran. One tap gives you an IP abroad. Take two minutes to make a free Mozilla account and you have dozens of cities."
    val fasterTitle = if (fa) "شهرهای بیشتر می‌خواهید؟" else "Want more cities?"
    val fasterBody = if (fa) "الان با یک سرور بدون حساب وصل هستید. با یک حساب رایگان موزیلا ده‌ها شهر دارید و دانلودهای سنگین هم از مسیر سریع‌تری می‌روند. حدود دو دقیقه کار دارد و قدم به قدم راهنمایی‌تان می‌کنیم."
        else "You are on a server that needs no account. With a free Mozilla account you get dozens of cities, and big downloads take a quicker road. It takes about two minutes and we take you through it."
    val offerFree = if (fa) "همین حالا، بدون حساب" else "Right now, no account"
    val freeWhy = if (fa) "یک کشور خارجی، بدون ایمیل و ورود" else "A country abroad, with no email and no sign-in"
    val offerYes = if (fa) "ده‌ها شهر، با حساب رایگان" else "Dozens of cities, free account"
    val offerLater = if (fa) "بعداً" else "Later"

    // Activating Mozilla, step by step.
    val activate = if (fa) "فعال‌سازی، قدم به قدم" else "Activate, step by step"
    val why = if (fa) "چرا موزیلا؟" else "Why Mozilla?"
    val whyBody = if (fa)
        "توربو و پایتون فیلتر را رد می‌کنند، ولی آی‌پی شما معمولاً ایران می‌ماند. سرورهای موزیلا آی‌پی شما را به کشوری مثل فرانسه، آلمان یا آمریکا عوض می‌کنند، پس سایت‌هایی که ایران را بسته‌اند هم باز می‌شوند. فقط یک حساب رایگان موزیلا (فایرفاکس) لازم است و یک بار فعال‌سازی کافی است."
    else
        "Turbo and Python get past the filter, but your IP usually stays in Iran. Mozilla's servers change it to a country such as France, Germany or the US, so sites that refuse Iran open too. It takes a free Mozilla (Firefox) account, once."
    val noAccount = if (fa) "بدون حساب می‌شود؟" else "Can it work without an account?"
    val noAccountBody = if (fa)
        "نه. موزیلا سرورهایش را روی اندروید فقط به کسی می‌دهد که وارد حساب شده باشد. اگر حساب نمی‌خواهید، این‌ها در فهرست سرورها بدون هیچ حسابی آی‌پی خارج می‌دهند: «سایفون»، «گول» و سرورهای «لنترن»."
    else
        "No. On Android, Mozilla gives its servers only to someone who is signed in. If you want no account, these in the server list give an IP abroad without one: \"Psiphon\", \"Gool\" and the \"Lantern\" servers."
    val previewNext = if (fa) "مرحلهٔ بعد" else "Next"
    val previewAgain = if (fa) "از اول" else "Again"
    fun number(n: Int): String = if (fa) "${'۰' + n}" else "$n"
    val step1 = if (fa) "ایمیل را در صفحهٔ موزیلا بنویسید" else "Type your email on Mozilla's page"
    val step1Body = if (fa)
        "صفحهٔ خود موزیلا داخل کربن باز می‌شود. ایمیل را بنویسید و Sign up or sign in را بزنید. اگر جیمیل دارید، دکمهٔ گوگل هم هست و رمز تازه نمی‌خواهد. اگر باز نشد یا سفید ماند، در «سرورها» توربو را وصل کنید و دوباره این دکمه را بزنید."
    else "Mozilla's own page opens inside Carbon. Type your email and tap Sign up or sign in. The Google button works too and needs no new password. If it does not open or stays blank, connect Turbo in Servers and tap this again."
    val step1Action = if (fa) "ورود یا ساخت حساب" else "Sign in"
    val step2 = if (fa) "رمز را وارد کنید" else "Enter a password"
    val step2Body = if (fa)
        "اگر حساب فایرفاکس دارید، همان رمز را بزنید. اگر ندارید، همان‌جا یک رمز تازه بسازید. با دکمهٔ گوگل یا اپل، مرورگر باز می‌شود؛ وقتی نوشت Device connected، نوار «برگشت به کربن» را بزنید."
    else "With a Firefox account, use its password; without one, make a new password right there. The Google and Apple buttons open the browser; once it says Device connected, tap the \"Back to Carbon\" bar."
    val step3 = if (fa) "کد تأیید را از ایمیل بردارید" else "Get the code from your email"
    val step3Body = if (fa)
        "موزیلا یک کد به ایمیلتان می‌فرستد. به برنامهٔ ایمیل بروید، کد را ببینید و به کربن برگردید؛ صفحهٔ ورود را نبندید. اگر نیامد، پوشهٔ Spam (هرزنامه) را ببینید."
    else "Mozilla emails you a code. Look at it in your mail app and come back to Carbon; do not close the sign-in page. If it is not there, check Spam."
    val step4 = if (fa) "وصل شوید" else "Connect"
    val step4Body = if (fa)
        "صفحهٔ ورود خودش بسته می‌شود و شهرهای موزیلا به «سرورها» اضافه می‌شوند. «موزیلا خودکار» سریع‌ترین شهر را پیدا می‌کند."
    else "The sign-in page closes by itself and Mozilla's cities join your Servers. \"Mozilla Auto\" finds the fastest one."
    val ready = if (fa) "موزیلا فعال است" else "Mozilla is active"
    val useAuto = if (fa) "استفاده از سریع‌ترین شهر" else "Use the fastest city"
    val useAutoWhy = if (fa) "«موزیلا خودکار» انتخاب می‌شود؛ بعد «اتصال» را بزنید" else "Picks \"Mozilla Auto\"; then tap Connect"
    val help = if (fa) "اگر گیر کردید" else "If you get stuck"
    val helpBody = if (fa) listOf(
        "رایگان است: برای این سرورها پولی نمی‌دهید. اگر حسابتان سقف حجم داشته باشد، بعد از ورود همین‌جا نوشته می‌شود.",
        "رمز شما فقط به موزیلا می‌رود و کربن آن را نمی‌بیند.",
        "وارد شدید ولی شهرها نیامدند: «به‌روزرسانی فهرست سرورها» را بزنید.",
        "وصل نمی‌شود: یک شهر دیگر را امتحان کنید. اگر هیچ‌کدام وصل نشد، «رلهٔ کلادفلر» برای همین است؛ بعد از ورود، پایین همین صفحه می‌آید.",
        "تماس یا بازی کار نمی‌کند: «مسک موزیلا» را انتخاب کنید که همهٔ پورت‌ها را باز می‌کند.",
    ).joinToString("\n") { "• $it" } else listOf(
        "It is free: you pay nothing for these servers. If your account has a data limit, it shows here after you sign in.",
        "Your password goes to Mozilla only; Carbon never sees it.",
        "Signed in but no cities: tap \"Refresh the server list\".",
        "It does not connect: try another city. If none does, the Cloudflare relay is made for that; it is on this page once you sign in.",
        "Calls or games do not work: pick \"Mozilla MASQUE\", which opens every port.",
    ).joinToString("\n") { "• $it" }
    val serversRowSignedIn = if (fa) "موزیلا" else "Mozilla"
    val tunnel = if (fa) "تنظیمات تونل" else "Tunnel settings"
    val bridge = if (fa) "رلهٔ کلادفلر (ورکر شخصی)" else "Cloudflare relay (your own Worker)"
    val bridgeWhy = if (fa)
        "فقط وقتی لازم است که سرورهای موزیلا روی اینترنت شما وصل نشوند. اتصال به موزیلا از راه یک «ورکر» رایگان در حساب کلادفلر خودتان می‌رود. ورکر می‌بیند به کدام سرور و چقدر داده رفته، ولی محتوا و رمزها را نمی‌بیند. یک بار ساختنش حدود پنج دقیقه کار دارد و یک کامپیوتر یا مرورگر گوشی کافی است."
    else
        "You need this only when Mozilla's servers do not connect on your internet. The connection goes through a free \"Worker\" in your own Cloudflare account. The Worker sees which server and how much data, never the content or passwords. Making it once takes about five minutes, in a browser on the phone or a computer."
    val relay1 = if (fa) "وارد کلادفلر شوید" else "Sign in to Cloudflare"
    val relay1Body = if (fa) "با ایمیل یک حساب رایگان بسازید یا وارد شوید. کارت بانکی لازم نیست." else "Make a free account with your email, or sign in. No bank card needed."
    val relay1Action = if (fa) "باز کردن کلادفلر" else "Open Cloudflare"
    val relay2 = if (fa) "یک ورکر بسازید" else "Create a Worker"
    val relay2Body = if (fa)
        "در منوی کناری Workers & Pages را باز کنید (شاید زیر Compute باشد)، بعد Create و بعد Start with Hello World (یا Create Worker). یک نام ساده مثل my-relay بدهید و Deploy را بزنید."
    else "In the side menu open Workers & Pages (it may sit under Compute), then Create, then Start with Hello World (or Create Worker). Give it a plain name such as my-relay and tap Deploy."
    val relay3 = if (fa) "کد کربن را داخلش بگذارید" else "Put Carbon's code in it"
    val relay3Body = if (fa)
        "دکمهٔ زیر را بزنید تا کد کپی شود. در صفحهٔ ورکر Edit code را بزنید، همهٔ نوشته‌های قبلی را پاک کنید، کد را بچسبانید و دوباره Deploy را بزنید. کلید محرمانهٔ شما داخل کد هست؛ آن را به کسی ندهید."
    else "Tap below to copy the code. On the Worker's page tap Edit code, delete everything there, paste, and Deploy again. Your secret key is inside the code; do not give it to anyone."
    val relay3Action = if (fa) "کپی کد ورکر" else "Copy the Worker code"
    val relay4 = if (fa) "نشانی ورکر را به کربن بدهید" else "Give Carbon the Worker's address"
    val relay4Body = if (fa)
        "بعد از Deploy یک نشانی مثل my-relay.name.workers.dev می‌بینید. آن را کپی کنید و بالای همین راهنما، در «نشانی ورکر»، بگذارید. کلید لازم نیست؛ کربن خودش اضافه‌اش می‌کند، رله را روشن می‌کند و آزمایشش می‌کند."
    else "After Deploy you see an address such as my-relay.name.workers.dev. Copy it and put it in \"Worker address\", just above this guide. No key needed: Carbon adds it, turns the relay on and tests it."
    val relayHelp = if (fa) "اگر رله کار نکرد" else "If the relay does not work"
    val relayHelpBody = if (fa) listOf(
        "«کلید یکی نیست»: کد را دوباره کپی و به‌جای کد قبلی بچسبانید و Deploy را بزنید.",
        "«به ورکر نمی‌رسد»: نشانی‌های workers.dev در بعضی اینترنت‌ها بسته‌اند. اگر دامنه دارید، در صفحهٔ ورکر، Settings و بعد Domains & Routes، آن را وصل کنید و همان را به کربن بدهید.",
        "«سهمیهٔ امروز تمام شد»: حساب رایگان روزی ۱۰۰ هزار اتصال دارد و فردا دوباره باز می‌شود.",
        "رله با HTTP/2 کار می‌کند، پس «مسک موزیلا» از راه آن وصل نمی‌شود.",
    ).joinToString("\n") { "• $it" } else listOf(
        "\"The key does not match\": copy the code again, paste it over the old one and Deploy.",
        "\"The Worker cannot be reached\": workers.dev is blocked on some networks. If you own a domain, add it on the Worker's page under Settings, Domains & Routes, and give Carbon that.",
        "\"Today's allowance is used up\": a free account has 100,000 connections a day; it opens again tomorrow.",
        "The relay speaks HTTP/2, so \"Mozilla MASQUE\" does not connect through it.",
    ).joinToString("\n") { "• $it" }
    val signOutConfirm = if (fa) "از حساب موزیلا خارج شوید؟ سرورهای موزیلا تا ورود دوباره پنهان می‌شوند." else "Sign out of Mozilla? The Mozilla servers stay hidden until you sign in again."
    val cancel = if (fa) "انصراف" else "Cancel"
    val save = if (fa) "ذخیره" else "Save"
    val on = if (fa) "روشن" else "On"
    val off = if (fa) "خاموش" else "Off"
    val empty = if (fa) "خالی" else "Not set"
    fun optionTitle(id: String): String = when (id) {
        "http" -> if (fa) "نسخهٔ HTTP" else "HTTP version"
        "fast_path" -> if (fa) "مسیر تا سرور موزیلا" else "Road to Mozilla's servers"
        "h3_pool" -> if (fa) "تعداد نشست‌های HTTP/3" else "HTTP/3 session pool"
        "udp_relay" -> if (fa) "عبور UDP" else "UDP relay"
        "direct_relay" -> if (fa) "رلهٔ مستقیم (بدون Xray)" else "Direct relay (skip FrontCore)"
        "dns" -> if (fa) "DNS تونل" else "Tunnel DNS"
        "custom_doh" -> if (fa) "نشانی DoH دلخواه" else "Custom DoH URL"
        "ipmode" -> if (fa) "حالت IP" else "IP mode"
        "fragment" -> if (fa) "تکه‌تکه کردن TLS" else "TLS fragment"
        "utls" -> if (fa) "اثر انگشت TLS (uTLS)" else "TLS fingerprint (uTLS)"
        "relayer" -> if (fa) "رله‌کننده" else "Relayer"
        "edge" -> if (fa) "آدرس اج دلخواه" else "Custom edge address"
        "upstream" -> if (fa) "پراکسی بالادستی (socks5://host:port)" else "Upstream proxy (socks5://host:port)"
        "mtu" -> "MTU"
        "probe" -> if (fa) "آدرس تست تأخیر" else "Latency test URL"
        "lan" -> if (fa) "شبکهٔ محلی بیرون از تونل" else "Bypass local network"
        "sync" -> if (fa) "همگام‌سازی تنظیمات از موزیلا" else "Sync config from Mozilla"
        "bridge" -> if (fa) "اتصال از راه ورکر کلادفلر" else "Connect through your Cloudflare Worker"
        "bridge_code" -> if (fa) "کپی کد ورکر" else "Copy the Worker code"
        "bridge_add" -> if (fa) "نشانی ورکر" else "Worker address"
        "bridge_always" -> if (fa) "همیشه از راه ورکر" else "Always use the Worker"
        "bridge_check" -> if (fa) "آزمایش رله" else "Test the relay"
        "bridge_clear" -> if (fa) "حذف ورکرها" else "Remove the Workers"
        else -> id
    }

    val liveStatusTitle = if (fa) "وضعیت زندهٔ اتصال" else "Live connection status"
    val bridgeGuideTitle = if (fa) "ساخت رله، قدم به قدم" else "Make the relay, step by step"

    companion object {
        @Composable
        fun current(): CarbonGlobalText = CarbonGlobalText(Locale.current.language == "fa")
    }
}

/** Settings › Mozilla, styled natively across Material, Glass, Noir, and Bento. */
@Composable
fun CarbonGlobalPage(contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val t = CarbonGlobalText.current()
    val s by CarbonGlobal.state.collectAsState()
    val options by CarbonGlobal.options.collectAsState()
    var confirmSignOut by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    SettingsPageScaffold(
        title = t.title,
        subtitle = t.summary,
        art = SettingsArts.Global,
        contentPadding = contentPadding,
        modifier = modifier,
    ) {
        val platform = com.carbonvpn.app.ui.platform.LocalPlatform.current
        if (s.signedIn) {
            SettingsGroup(t.ready) {
                com.carbonvpn.app.ui.settings.SettingsActionRow(title = t.useAuto, summary = t.useAutoWhy, art = SettingsArts.Global) { CarbonGlobal.useAuto() }
                com.carbonvpn.app.ui.settings.SettingsActionRow(
                    title = s.email ?: t.account,
                    summary = listOfNotNull(s.quota?.let { "${t.quota}: $it" }, t.cities(s.cities)).joinToString(" · "),
                    art = SettingsArts.Privacy,
                ) { CarbonGlobal.refresh() }
                com.carbonvpn.app.ui.settings.SettingsActionRow(title = t.refresh, art = SettingsArts.Update) { CarbonGlobal.refresh() }
                com.carbonvpn.app.ui.settings.SettingsActionRow(title = t.signOut) { confirmSignOut = true }
            }
        } else {
            SettingsGroup { com.carbonvpn.app.ui.settings.SettingsInfoRow(title = t.why, body = t.whyBody) }
            SettingsGroup(t.activate) {
                MozillaPreview(t) { CarbonGlobal.openSignIn() }
            }
            SettingsGroup {
                com.carbonvpn.app.ui.settings.SettingsInfoRow(title = t.noAccount, body = t.noAccountBody)
                com.carbonvpn.app.ui.settings.SettingsActionRow(title = t.offerFree, summary = t.freeWhy, art = SettingsArts.Map) { CarbonGlobal.useFree() }
            }
        }
        SettingsGroup { com.carbonvpn.app.ui.settings.SettingsInfoRow(title = t.help, body = t.helpBody) }
        // The knobs mean nothing before there is an account to use them with.
        val tunnelOptions = if (s.signedIn) options.filter { it.group == "tunnel" } else emptyList()
        if (tunnelOptions.isNotEmpty() || !s.liveStatus.isNullOrBlank()) {
            SettingsGroup(t.tunnel) {
                s.liveStatus?.takeIf { it.isNotBlank() }?.let { status ->
                    com.carbonvpn.app.ui.settings.SettingsInfoRow(
                        title = t.liveStatusTitle,
                        body = status,
                    )
                }
                tunnelOptions.forEach { o -> NativeOptionRow(o, t) }
            }
        }
        val bridgeOptions = options.filter { it.group == "bridge" }
        if (bridgeOptions.isNotEmpty() && s.signedIn) {
            SettingsGroup(t.bridge) {
                com.carbonvpn.app.ui.settings.SettingsInfoRow(title = t.bridge, body = t.bridgeWhy)
                bridgeOptions.forEach { o -> NativeOptionRow(o, t) }
            }
            SettingsGroup(t.bridgeGuideTitle) {
                GuideSteps(listOf(
                    GuideStep(t.relay1, t.relay1Body, action = t.relay1Action) { platform.openUri("https://dash.cloudflare.com/sign-up") },
                    GuideStep(t.relay2, t.relay2Body),
                    GuideStep(t.relay3, t.relay3Body, action = t.relay3Action) { CarbonGlobal.setOption("bridge_code", "") },
                    GuideStep(t.relay4, t.relay4Body),
                ))
            }
            SettingsGroup { com.carbonvpn.app.ui.settings.SettingsInfoRow(title = t.relayHelp, body = t.relayHelpBody) }
        }
        com.carbonvpn.app.ui.settings.AboutFootnote(t.note)
    }
    if (confirmSignOut) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { androidx.compose.material3.Text(t.signOut) },
            text = { androidx.compose.material3.Text(t.signOutConfirm) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { confirmSignOut = false; CarbonGlobal.signOut() }) { androidx.compose.material3.Text(t.signOut) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmSignOut = false }) { androidx.compose.material3.Text(t.cancel) } },
        )
    }
}

/** Renders one Mozilla option using the app's native theme-aware settings rows. */
@Composable
private fun NativeOptionRow(o: CarbonGlobal.Option, t: CarbonGlobalText) {
    when (o.kind) {
        CarbonGlobal.Option.Kind.Toggle -> com.carbonvpn.app.ui.settings.SettingsSwitchRow(
            title = t.optionTitle(o.id),
            summary = o.note,
            checked = o.value == "true",
            onCheckedChange = { CarbonGlobal.setOption(o.id, it.toString()) },
        )
        CarbonGlobal.Option.Kind.Choice -> com.carbonvpn.app.ui.settings.SettingsListRow(
            title = t.optionTitle(o.id),
            options = o.choices,
            selected = o.value,
            onSelected = { CarbonGlobal.setOption(o.id, it) },
        )
        CarbonGlobal.Option.Kind.Text -> com.carbonvpn.app.ui.settings.SettingsEditRow(
            title = t.optionTitle(o.id),
            value = o.value,
            numeric = o.id == "mtu",
            placeholder = o.note ?: t.empty,
            onValueChanged = { CarbonGlobal.setOption(o.id, it.trim()) },
        )
        CarbonGlobal.Option.Kind.Action -> com.carbonvpn.app.ui.settings.SettingsActionRow(
            title = t.optionTitle(o.id),
            summary = o.note,
            onClick = { CarbonGlobal.setOption(o.id, "") },
        )
    }
}

/** The Servers list's "activate Mozilla" row while Mozilla has no account, per design. */
@Composable
fun CarbonGlobalSignInRow(modifier: Modifier = Modifier) {
    val t = CarbonGlobalText.current()
    val s by CarbonGlobal.state.collectAsState()
    val noir = com.carbonvpn.app.ui.noir.Noir.active
    val glass = com.carbonvpn.app.ui.glass.Glass.active
    val bento = com.carbonvpn.app.ui.bento.Bento.active
    val shape = com.carbonvpn.app.ui.theme.RoundedCornerShape(
        when { noir -> com.carbonvpn.app.ui.noir.Noir.corner; glass -> 22.dp; bento -> 20.dp; else -> 16.dp },
    )
    val (fill, ink, soft, edge) = when {
        noir -> com.carbonvpn.app.ui.noir.Noir.colors.let { listOf(it.raised2, it.text, it.text2, it.line) }
        glass -> com.carbonvpn.app.ui.glass.Glass.colors.let { listOf(it.cell, it.label, it.label2, it.separator) }
        bento -> com.carbonvpn.app.ui.bento.Bento.colors.let { listOf(it.surface, it.ink, it.muted, androidx.compose.ui.graphics.Color.Transparent) }
        else -> androidx.compose.material3.MaterialTheme.colorScheme.let { listOf(it.surfaceContainerHigh, it.onSurface, it.onSurfaceVariant, androidx.compose.ui.graphics.Color.Transparent) }
    }
    androidx.compose.foundation.layout.Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fill)
            .border(1.dp, edge, shape)
            .clickable { CarbonGlobal.openPage() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.material3.Icon(com.carbonvpn.app.ui.glass.GlassIcons.Globe, null, tint = ink, modifier = Modifier.size(24.dp))
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            androidx.compose.material3.Text(if (s.signedIn) t.serversRowSignedIn else t.serversRowTitle, color = ink, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
            androidx.compose.material3.Text(
                if (s.signedIn) listOfNotNull(s.email, s.quota?.let { "${t.quota}: $it" }).joinToString(" · ").ifBlank { t.summary } else t.serversRowSub,
                color = soft, fontSize = 13.sp, maxLines = 2,
            )
        }
        androidx.compose.material3.Text("›", color = soft, fontSize = 22.sp)
    }
}
