package com.carbonvpn.app.ui.carbon

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import com.carbonvpn.app.domain.config.CarbonMethods.ltr
import com.carbonvpn.app.domain.model.AppSettings
import com.carbonvpn.app.ui.components.QrCode
import com.carbonvpn.app.ui.platform.LocalPlatform
import com.carbonvpn.app.ui.settings.AboutFootnote
import com.carbonvpn.app.ui.settings.SettingsActionRow
import com.carbonvpn.app.ui.settings.SettingsArts
import com.carbonvpn.app.ui.settings.SettingsChoiceRow
import com.carbonvpn.app.ui.settings.SettingsGroup
import com.carbonvpn.app.ui.settings.SettingsInfoRow
import com.carbonvpn.app.ui.settings.SettingsMenuRow
import com.carbonvpn.app.ui.settings.SettingsPageScaffold
import com.carbonvpn.app.ui.settings.SettingsSegment
import com.carbonvpn.app.ui.settings.SettingsSwitchRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** VPN sharing as the shared UI sees it; the Android app fills the state and the actions. */
object CarbonShare {
    enum class LinkKind { Hotspot, Usb, Bluetooth, Cable }
    data class Link(val kind: LinkKind, val address: String)

    /**
     * None: the phone has no root. Waiting: it has, and nothing is shared yet. Restart: this run of
     * the hotspot began with the modem forwarding it, which only a new start ends.
     */
    enum class Root { None, Waiting, On, Restart, Denied, Failed }

    /**
     * Devices need no setting because Android itself forwards them into the VPN. SetUp: the helper
     * that arranges it is not running yet. Unsupported: Android 11 or older.
     */
    enum class Auto { Unsupported, Off, SetUp, Waiting, On, Failed }

    /** The one-time pairing, while it goes on. */
    enum class Setup { Idle, NeedsWifi, NeedsNotifications, WaitingForCode, Working, Failed }

    data class State(
        val vpnOn: Boolean = false,
        /** False for the few servers without a local port of their own (OpenConnect, IKEv2). */
        val proxyUsable: Boolean = false,
        val links: List<Link> = emptyList(),
        val port: Int = 8899,
        val root: Root = Root.None,
        val auto: Auto = Auto.Off,
        val setup: Setup = Setup.Idle,
        val wifi: Boolean = false,
        val devices: Int = 0,
        val bytes: Long = 0,
        val portTaken: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    fun publish(state: State) { _state.value = state }

    @Volatile var retryRoot: () -> Unit = {}
    @Volatile var refresh: () -> Unit = {}
    @Volatile var beginSetup: () -> Unit = {}
    @Volatile var cancelSetup: () -> Unit = {}
    @Volatile var openHotspot: () -> Unit = {}
}

/** Words of the Share VPN entry and page, in English or Persian. */
class CarbonShareText(val fa: Boolean) {
    private fun t(en: String, faText: String) = if (fa) faText else en
    val title = t("Share VPN", "اشتراک VPN")
    val summary = t("Hotspot and USB cable, no root needed", "هات‌اسپات و کابل USB، بدون نیاز به روت")
    val switch = t("Share this phone's VPN", "اشتراک VPN این گوشی")
    val off = t("For devices on your hotspot or USB cable", "برای دستگاه‌های وصل به هات‌اسپات یا کابل USB")
    val vpnOff = t("Connect the VPN first", "اول VPN را وصل کنید")
    val noLink = t("Waiting for a hotspot or USB cable", "منتظر هات‌اسپات یا کابل USB")
    val ready = t("Ready", "آماده")
    fun using(n: Int, data: String) = when {
        fa -> "${ltr("$n", true)} دستگاه · $data"
        n == 1 -> "1 device · $data"
        else -> "$n devices · $data"
    }
    val howTitle = t("How it works", "روش کار")
    val steps = listOf(
        t("Turn on this switch and the phone's hotspot", "این کلید و هات‌اسپات گوشی را روشن کنید"),
        t("Join the hotspot with the other device", "دستگاه دیگر را به هات‌اسپات وصل کنید"),
        t("Scan the code that appears here and follow its page", "کدی را که همین‌جا می‌آید اسکن و صفحه‌اش را دنبال کنید"),
    )
    val openHotspot = t("Open hotspot settings", "باز کردن تنظیمات هات‌اسپات")
    val openHotspotWhy = t("Or plug in a USB cable and turn on USB tethering", "یا کابل USB بزنید و اشتراک USB را روشن کنید")
    val connect = t("Set up a device", "راه‌اندازی دستگاه")
    val fallback = t("If a device does not connect", "اگر دستگاهی وصل نشد")
    val byPage = t("Any device", "هر دستگاه")
    val byApp = t("Whole phone", "کل گوشی")
    val pageWhy = t("Join the hotspot, then scan. On a computer, type this address in the browser.",
        "به هات‌اسپات وصل شوید و اسکن کنید. در کامپیوتر، همین نشانی را در مرورگر بزنید.")
    val appWhy = t("Add this code in Carbon or v2rayNG on the other phone. Every app uses the VPN, calls and games too.",
        "این کد را در کربن یا v2rayNG گوشی دیگر اضافه کنید. همهٔ برنامه‌ها از VPN رد می‌شوند، حتی تماس و بازی.")
    val tapCopy = t("Tap to copy", "برای کپی بزنید")
    val copied = t("Copied", "کپی شد")
    val byHand = t("By hand", "دستی")
    val host = t("Proxy address", "نشانی پراکسی")
    val port = t("Port (HTTP and SOCKS5)", "درگاه (HTTP و SOCKS5)")
    val root = t("Nothing to set on other devices", "بدون تنظیم روی دستگاه‌های دیگر")
    val autoOn = t("On: every device goes through the VPN", "روشن: همهٔ دستگاه‌ها از VPN رد می‌شوند")
    val autoOnWhy = t("Devices need nothing: they just join your hotspot or cable", "دستگاه‌ها هیچ کاری لازم ندارند؛ فقط به هات‌اسپات یا کابل وصل شوند")
    val autoWaiting = t("Ready", "آماده")
    val autoWaitingWhy = t("Starts when the VPN connects", "با وصل شدن VPN شروع می‌شود")
    val setupTitle = t("Set up once on this phone", "یک بار روی همین گوشی فعال کنید")
    val setupWhy = t("Then other devices need no setting, calls and games too. No root needed", "بعد از آن دستگاه‌های دیگر هیچ تنظیمی نمی‌خواهند، حتی برای تماس و بازی. روت لازم نیست")
    val setup1 = t("Join a Wi-Fi", "به یک وای‌فای وصل شوید")
    val setup1Why = t("Any Wi-Fi will do, even one without internet. Android allows the next step only then. It is needed for the setup alone, not for sharing later.",
        "هر وای‌فایی خوب است، حتی بدون اینترنت. اندروید فقط در این حالت قدم بعدی را اجازه می‌دهد. وای‌فای فقط برای همین فعال‌سازی لازم است، نه برای اشتراک بعدی.")
    val setup2 = t("Turn on Wireless debugging", "«اشکال‌زدایی بی‌سیم» را روشن کنید")
    val setup2Why = t("The button opens Settings at that very line. Tap the words \"Wireless debugging\" to open its page and turn it on. In the question that follows, tick \"Always allow on this network\" and tap Allow.",
        "دکمهٔ زیر تنظیمات را روی همان ردیف باز می‌کند. روی نوشتهٔ «اشکال‌زدایی بی‌سیم» (Wireless debugging) بزنید تا صفحه‌اش باز شود و روشنش کنید. در پنجره‌ای که می‌آید «همیشه در این شبکه مجاز شود» را تیک بزنید و «اجازه دادن» را بزنید.")
    val setup3 = t("Ask for the six-digit code", "کد شش‌رقمی را بگیرید")
    val setup3Why = t("On that page tap \"Pair device with pairing code\". A window shows six digits. Leave it open: closing it ends the code.",
        "در همان صفحه «جفت کردن دستگاه با کد مرتبط‌سازی» (Pair device with pairing code) را بزنید. پنجره‌ای با شش رقم باز می‌شود. آن را نبندید؛ با بستنش کد باطل می‌شود.")
    val setup4 = t("Type it in Carbon's notification", "کد را در نوتیفیکیشن کربن بنویسید")
    val setup4Why = t("Pull the notifications down over that window. On Carbon's, tap \"Enter code\", type the digits and send. It says Done a few seconds later, and you can turn Wireless debugging off again.",
        "با پنجرهٔ باز، نوار اعلان را پایین بکشید. در نوتیفیکیشن کربن «نوشتن کد» را بزنید، رقم‌ها را بنویسید و بفرستید. چند ثانیه بعد «تمام شد» می‌آید و می‌توانید اشکال‌زدایی بی‌سیم را خاموش کنید.")
    val setupHelpTitle = t("If you get stuck", "اگر گیر کردید")
    val setupHelp = if (fa) listOf(
        "به‌جای آن ردیف، «دربارهٔ تلفن» باز شد: «گزینه‌های توسعه‌دهنده» خاموش است. روی «شمارهٔ ساخت» (Build number) هفت بار بزنید، به کربن برگردید و دوباره دکمه را بزنید. در شیائومی روی «نسخهٔ MIUI / HyperOS» و در سامسونگ داخل «اطلاعات نرم‌افزار» است.",
        "نوتیفیکیشن کربن نیست: نوتیفیکیشن‌های کربن را در تنظیمات گوشی مجاز کنید.",
        "نوتیفیکیشن کد نمی‌خواهد: پنجرهٔ شش رقم باید باز باشد. ببندید و دوباره بازش کنید.",
        "کد قبول نشد: هر بار که پنجره باز شود کد عوض می‌شود؛ کد تازه را بنویسید.",
        "گوشی را خاموش و روشن کردید: یک بار با همان وای‌فای همین صفحه را باز کنید تا خودش دوباره شروع شود. اگر نشد، همین مرحله‌ها را تکرار کنید.",
        "نمی‌خواهید این کار را بکنید: کد QR پایین همین صفحه بدون فعال‌سازی هم کار می‌کند، ولی هر دستگاه یک بار تنظیم می‌خواهد.",
    ).joinToString("\n") { "• $it" } else listOf(
        "About phone opened instead: Developer options are off. Tap Build number seven times, come back to Carbon and tap the button again. On Xiaomi tap the MIUI or HyperOS version; on Samsung it is under Software information.",
        "There is no notification from Carbon: allow Carbon's notifications in the phone's settings.",
        "The notification does not ask for a code: the window with the six digits must be open. Close it and open it again.",
        "The code was refused: it changes each time the window opens; type the new one.",
        "You restarted the phone: open this page once on the same Wi-Fi and it starts by itself. If it does not, repeat these steps.",
        "You would rather not: the QR code on this page works without the setup, but each device is then set up once.",
    ).joinToString("\n") { "• $it" }
    val use1 = t("Turn on the hotspot", "هات‌اسپات را روشن کنید")
    val use1Why = t("Or plug in a USB cable and turn on USB tethering.", "یا کابل USB بزنید و «اشتراک‌گذاری USB» را روشن کنید.")
    val use2 = t("Connect the other device", "دستگاه دیگر را وصل کنید")
    val use2Why = t("A phone, laptop, TV or console joins your hotspot as usual. There is nothing to set on it.", "گوشی، لپ‌تاپ، تلویزیون یا کنسول مثل همیشه به هات‌اسپات شما وصل می‌شود. روی آن هیچ تنظیمی لازم نیست.")
    val use3 = t("Check it once", "یک بار امتحان کنید")
    val use3Why = t("Open a blocked site on that device. The number of devices shows at the top of this page. If one was online before, turn its Wi-Fi off and on.",
        "روی آن دستگاه یک سایت فیلتر را باز کنید. تعداد دستگاه‌ها بالای همین صفحه نوشته می‌شود. اگر دستگاهی از قبل وصل بوده، وای‌فایش را یک بار خاموش و روشن کنید.")
    fun setupState(s: CarbonShare.Setup) = when (s) {
        CarbonShare.Setup.Idle -> t("Start", "شروع")
        CarbonShare.Setup.NeedsWifi -> t("Join a Wi-Fi first, then tap this again.", "اول به یک وای‌فای وصل شوید و بعد دوباره بزنید.")
        CarbonShare.Setup.NeedsNotifications -> t("Allow Carbon's notifications in the phone's settings, then tap this again.", "اول نوتیفیکیشن‌های کربن را در تنظیمات گوشی مجاز کنید و بعد دوباره بزنید.")
        CarbonShare.Setup.WaitingForCode -> t("Waiting for the code", "منتظر کد")
        CarbonShare.Setup.Working -> t("Setting up", "در حال فعال‌سازی")
        CarbonShare.Setup.Failed -> t("The code was right, but starting did not work. Keep Wireless debugging on and try again.", "کد درست بود ولی شروع نشد. اشکال‌زدایی بی‌سیم را روشن بگذارید و دوباره بزنید.")
    }
    val setupCancel = t("Stop waiting", "توقف")
    val setupOpen = t("Open that setting", "باز کردن همان تنظیم")
    val setupEnterCode = t("Enter code", "نوشتن کد")
    val setupSixDigits = t("Six digits", "شش رقم")
    val setupNoteWaiting = t("Open Wireless debugging and tap \"Pair device with pairing code\"", "«اشکال‌زدایی بی‌سیم» را باز کنید و «جفت‌سازی با کد» را بزنید")
    val setupNoteCode = t("Type the six-digit code shown on the screen", "کد شش‌رقمی روی صفحه را اینجا بنویسید")
    val setupNoteWrong = t("That code did not work. Type the one on the screen now", "این کد نشد. کدی را که الان روی صفحه است بنویسید")
    val setupNoteWorking = t("Setting up", "در حال فعال‌سازی")
    val setupNoteDone = t("Done. Devices on your hotspot now go through the VPN by themselves", "تمام شد. دستگاه‌های هات‌اسپات شما حالا خودشان از VPN رد می‌شوند")
    val setupNoteFailed = t("Did not work. Open Share VPN in Carbon and try again", "نشد. در کربن «اشتراک VPN» را باز کنید و دوباره امتحان کنید")
    fun rootTitle(r: CarbonShare.Root) = when (r) {
        CarbonShare.Root.On -> t("On: every device goes through the VPN", "روشن: همهٔ دستگاه‌ها از VPN رد می‌شوند")
        CarbonShare.Root.Restart -> t("Turn the hotspot or USB off and on once", "هات‌اسپات یا USB را یک بار خاموش و روشن کنید")
        CarbonShare.Root.Denied -> t("Needs root access", "دسترسی روت لازم دارد")
        CarbonShare.Root.Failed -> t("Routing did not start", "مسیردهی شروع نشد")
        else -> t("Starts with the hotspot", "با روشن شدن هات‌اسپات شروع می‌شود")
    }
    fun rootWhy(r: CarbonShare.Root) = when (r) {
        CarbonShare.Root.On -> t("Devices need no proxy", "دستگاه‌ها به پراکسی نیاز ندارند")
        CarbonShare.Root.Restart -> t("Then devices need no setup at all. Until then, use the code below", "بعد از آن دستگاه‌ها هیچ تنظیمی نمی‌خواهند. تا آن موقع از کد پایین استفاده کنید")
        CarbonShare.Root.Denied -> t("Allow Carbon in KernelSU or Magisk, then tap here", "در KernelSU یا Magisk به کربن اجازه بدهید و اینجا بزنید")
        CarbonShare.Root.Failed -> t("Tap to try again. The code below still works", "برای امتحان دوباره بزنید. کد پایین همچنان کار می‌کند")
        else -> t("This phone has root, so devices will need nothing", "این گوشی روت دارد، پس دستگاه‌ها هیچ تنظیمی نمی‌خواهند")
    }
    val infoTitle = t("Good to know", "خوب است بدانید")
    val info = t(
        "With the one-time setup on this phone, other devices need nothing. Without it, set up each device with the code: browsers and most apps follow the proxy, calls and games need the whole-phone code. When you leave, turn that device's proxy off again.",
        "با فعال‌سازی یک‌بارهٔ همین گوشی، دستگاه‌های دیگر هیچ تنظیمی نمی‌خواهند. بدون آن، هر دستگاه را با کد تنظیم کنید: مرورگر و بیشتر برنامه‌ها از پراکسی رد می‌شوند؛ تماس و بازی کد «کل گوشی» را لازم دارند. وقتی کارتان تمام شد، پراکسی آن دستگاه را خاموش کنید.",
    )
    val infoAuto = if (fa) listOf(
        "اگر VPN را قطع کنید، آن دستگاه‌ها تا وصل شدن دوباره از اینترنت معمولی شما استفاده می‌کنند.",
        "حجم مصرفی مثل همیشه از همین گوشی کم می‌شود.",
        "برای بازی و تماس، سرور «کوئیک» یا «مسک موزیلا» بهتر است؛ سرورهای معمولی موزیلا فقط چند پورت را باز می‌کنند.",
        "اگر دستگاهی وصل نشد، کد QR همین صفحه را امتحان کنید.",
    ).joinToString("\n") { "• $it" } else listOf(
        "If you disconnect the VPN, those devices use your normal internet until it is back.",
        "Data comes out of this phone's plan, as usual.",
        "For games and calls pick QUIC or Mozilla MASQUE; Mozilla's plain servers open only a few ports.",
        "If a device does not connect, try the QR code on this page.",
    ).joinToString("\n") { "• $it" }
    val safety = t("Only devices on your own hotspot or cable can use it.", "فقط دستگاه‌های وصل به هات‌اسپات یا کابل خودتان می‌توانند استفاده کنند.")
    val portTaken = t("Another app is using port 8899. Close it and turn this off and on.", "یک برنامهٔ دیگر درگاه 8899 را گرفته. آن را ببندید و این کلید را خاموش و روشن کنید.")
    val noProxy = t("The current server can only be shared with root. Pick another server.", "سرور فعلی فقط با روت قابل اشتراک است. سرور دیگری انتخاب کنید.")
    fun kind(k: CarbonShare.LinkKind) = when (k) {
        CarbonShare.LinkKind.Hotspot -> t("Hotspot", "هات‌اسپات")
        CarbonShare.LinkKind.Usb -> t("USB cable", "کابل USB")
        CarbonShare.LinkKind.Bluetooth -> t("Bluetooth", "بلوتوث")
        CarbonShare.LinkKind.Cable -> t("Network cable", "کابل شبکه")
    }

    companion object {
        @Composable
        fun current(): CarbonShareText = CarbonShareText(Locale.current.language == "fa")
    }
}

/** Settings › Share VPN, in each design's own settings style. */
@Composable
fun CarbonSharePage(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val t = CarbonShareText.current()
    val s by CarbonShare.state.collectAsState()
    val on = settings.hotspotSharing
    val platform = LocalPlatform.current
    var linkIndex by rememberSaveable { mutableStateOf(0) }
    var wholePhone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(on) { CarbonShare.refresh() }
    val link = s.links.getOrNull(linkIndex) ?: s.links.firstOrNull()
    val copy = { value: String -> platform.copyToClipboard(value); platform.toast(t.copied) }

    SettingsPageScaffold(title = t.title, art = SettingsArts.Share, contentPadding = contentPadding, modifier = modifier) {
        SettingsGroup {
            SettingsSwitchRow(
                title = t.switch,
                summary = when {
                    !on -> t.off
                    !s.vpnOn -> t.vpnOff
                    s.portTaken -> t.portTaken
                    link == null -> t.noLink
                    s.devices > 0 -> t.using(s.devices, ltr(megabytes(s.bytes), t.fa))
                    else -> t.ready
                },
                checked = on,
                onCheckedChange = { v -> onUpdate { it.copy(hotspotSharing = v) } },
            )
            if (on && link == null && s.auto != CarbonShare.Auto.On && s.auto != CarbonShare.Auto.Waiting) {
                SettingsMenuRow(title = t.openHotspot, subtitle = t.openHotspotWhy, art = SettingsArts.Share) { CarbonShare.openHotspot() }
            }
        }
        when (s.auto) {
            CarbonShare.Auto.On -> SettingsGroup(t.root) { SettingsInfoRow(title = t.autoOn, body = t.autoOnWhy) }
            CarbonShare.Auto.Waiting -> SettingsGroup(t.root) { SettingsInfoRow(title = t.autoWaiting, body = t.autoWaitingWhy) }
            CarbonShare.Auto.SetUp -> {
                val busy = s.setup == CarbonShare.Setup.WaitingForCode
                val problem = s.setup in setOf(CarbonShare.Setup.NeedsWifi, CarbonShare.Setup.NeedsNotifications, CarbonShare.Setup.Failed)
                SettingsGroup(t.setupTitle) {
                    SettingsInfoRow(title = t.root, body = t.setupWhy)
                    GuideSteps(listOf(
                        GuideStep(t.setup1, t.setup1Why, done = s.wifi),
                        GuideStep(
                            t.setup2, if (problem) t.setupState(s.setup) else t.setup2Why,
                            action = if (busy) t.setupCancel else t.setupOpen, primary = !busy, enabled = s.setup != CarbonShare.Setup.Working,
                        ) { if (busy) CarbonShare.cancelSetup() else CarbonShare.beginSetup() },
                        GuideStep(t.setup3, t.setup3Why),
                        GuideStep(t.setup4, if (busy || s.setup == CarbonShare.Setup.Working) t.setupState(s.setup) + "\n" + t.setup4Why else t.setup4Why),
                    ))
                }
                SettingsGroup { SettingsInfoRow(title = t.setupHelpTitle, body = t.setupHelp) }
            }
            else -> Unit
        }
        if (on && s.root != CarbonShare.Root.None) {
            SettingsGroup(t.root) {
                SettingsActionRow(title = t.rootTitle(s.root), summary = t.rootWhy(s.root)) {
                    if (s.root == CarbonShare.Root.Restart) CarbonShare.openHotspot()
                    if (s.root == CarbonShare.Root.Denied || s.root == CarbonShare.Root.Failed) CarbonShare.retryRoot()
                }
            }
        }
        val hands = s.auto == CarbonShare.Auto.On || s.auto == CarbonShare.Auto.Waiting
        if (on && hands) {
            SettingsGroup(t.howTitle) {
                GuideSteps(listOf(
                    GuideStep(t.use1, t.use1Why, done = link != null, action = if (link == null) t.openHotspot else null, primary = true) { CarbonShare.openHotspot() },
                    GuideStep(t.use2, t.use2Why, done = s.devices > 0),
                    GuideStep(t.use3, t.use3Why),
                ))
            }
        }
        if (!on || !s.vpnOn || link == null) {
            if (!hands) SettingsGroup {
                SettingsInfoRow(title = t.howTitle, body = t.steps.mapIndexed { i, step -> "${i + 1}. $step" }.joinToString("\n"))
            }
        } else if (!s.proxyUsable) {
            SettingsGroup { SettingsInfoRow(title = t.switch, body = t.noProxy) }
        } else {
            val page = "http://${link.address}:${s.port}"
            val app = "socks://${link.address}:${s.port}#Carbon"
            val shown = if (wholePhone) app else page
            SettingsGroup(if (s.root == CarbonShare.Root.On || s.auto == CarbonShare.Auto.On) t.fallback else t.connect) {
                if (s.links.size > 1) {
                    SettingsChoiceRow(
                        title = t.kind(link.kind),
                        summary = null,
                        options = s.links.mapIndexed { i, l -> i to t.kind(l.kind) },
                        selected = s.links.indexOf(link),
                        onSelected = { linkIndex = it },
                    )
                }
                SettingsChoiceRow(
                    title = if (wholePhone) t.byApp else t.byPage,
                    summary = if (wholePhone) t.appWhy else t.pageWhy,
                    options = listOf(false to t.byPage, true to t.byApp),
                    selected = wholePhone,
                    onSelected = { wholePhone = it },
                )
                SettingsSegment {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        QrCode(shown, Modifier.widthIn(max = 232.dp).clip(RoundedCornerShape(20.dp)))
                    }
                }
                SettingsActionRow(title = ltr(shown, t.fa), summary = t.tapCopy) { copy(shown) }
            }
            SettingsGroup(t.byHand) {
                SettingsActionRow(title = t.host, summary = ltr(link.address, t.fa)) { copy(link.address) }
                SettingsActionRow(title = t.port, summary = ltr("${s.port}", t.fa)) { copy("${s.port}") }
            }
        }
        SettingsGroup { SettingsInfoRow(title = t.infoTitle, body = if (s.auto == CarbonShare.Auto.On) t.infoAuto else t.info) }
        AboutFootnote(t.safety)
    }
}

private fun megabytes(bytes: Long): String = when {
    bytes < 1_000_000 -> "${bytes / 1_000} KB"
    bytes < 1_000_000_000 -> "${bytes / 100_000 / 10.0} MB"
    else -> "${bytes / 10_000_000 / 100.0} GB"
}
