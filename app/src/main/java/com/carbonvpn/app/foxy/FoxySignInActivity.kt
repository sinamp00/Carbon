package com.carbonvpn.app.foxy

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.carbonvpn.app.CarbonApp
import com.carbonvpn.app.domain.model.AppDesign
import com.carbonvpn.app.domain.model.ThemeMode
import com.carbonvpn.app.ui.theme.CarbonTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Mozilla account sign-in for Mozilla. The page itself is Mozilla's; the frame around it
 * follows the app's design (Bento, Glass, Noir, Old). Firefox Accounts hands the session token
 * over its WebChannel, which [FoxyAuthRepository] turns into the account Mozilla uses.
 */
class FoxySignInActivity : ComponentActivity() {
    /** The sign-in open in the browser, kept through Android closing Carbon meanwhile. */
    private var browser: FoxyBrowserSignIn? = null
    private var browserState by mutableStateOf(BrowserStep.None)
    private var opened = false

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        browser?.let { outState.putStringArray("browser", arrayOf(it.url, it.state, it.verifier)) }
        outState.putString("step", browserState.name)
        outState.putBoolean("opened", opened)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == FoxyBrowserSignIn.ACTION_BACK) finishBrowser(intent.data)
    }

    override fun onResume() {
        super.onResume()
        // Back from the browser without the bar's tap.
        if (opened && browserState == BrowserStep.Open) browserState = BrowserStep.NotYet
    }

    private fun openBrowser(fa: Boolean, white: Boolean) {
        val repo = FoxyManager.getInstance(this).authRepository
        val signIn = browser ?: repo.browserSignIn().also { browser = it }
        opened = signIn.open(this, fa, white)
        browserState = if (opened) BrowserStep.Open else BrowserStep.NoBrowser
    }

    private fun finishBrowser(address: Uri?) {
        val signIn = browser
        val code = signIn?.codeIn(address)
        if (code == null) {
            if (browserState != BrowserStep.Working) browserState = BrowserStep.NotYet
            return
        }
        browserState = BrowserStep.Working
        val foxy = FoxyManager.getInstance(this)
        lifecycleScope.launch {
            foxy.authRepository.completeFromOAuthCode(code, signIn.verifier, accept = foxy::accepts).onSuccess {
                foxy.refreshAccountAndServers()
                setResult(RESULT_OK)
                finish()
            }.onFailure {
                android.util.Log.w("Carbon", "Browser sign-in: ${it.javaClass.simpleName} ${it.message?.take(160)}")
                // A code works once and for minutes: the next try starts a fresh one.
                browser = null
                browserState = BrowserStep.Failed
            }
        }
    }

    private fun pasteAddress() {
        val clip = getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
        finishBrowser(clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()?.let(Uri::parse))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let { s ->
            s.getStringArray("browser")?.takeIf { it.size == 3 }?.let { browser = FoxyBrowserSignIn(it[0], it[1], it[2]) }
            opened = s.getBoolean("opened")
            browserState = runCatching { BrowserStep.valueOf(s.getString("step").orEmpty()) }.getOrDefault(BrowserStep.None)
            if (browserState == BrowserStep.Working) browserState = BrowserStep.NotYet
        }
        if (savedInstanceState != null && intent?.action == FoxyBrowserSignIn.ACTION_BACK) finishBrowser(intent.data)
        enableEdgeToEdge()
        val repo = (application as CarbonApp).container.settingsRepository
        val foxy = FoxyManager.getInstance(this)
        setContent {
            val settings by repo.settings.collectAsStateWithLifecycle()
            val dark = when (settings.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            val lang = settings.language.tag ?: resources.configuration.locales[0].language
            CarbonTheme(
                darkTheme = dark,
                dynamicColor = settings.dynamicColor,
                accentColor = settings.accentColor,
                amoledBlack = settings.amoledBlack,
                colorStyle = settings.colorStyle,
                colorContrast = settings.colorContrast,
                design = settings.appDesign,
                bento = settings.bento,
                glass = settings.glass,
                noir = settings.noir,
                reduceMotion = settings.reduceMotion,
                animateColors = !settings.reduceMotion,
                languageTag = lang,
                fontScale = settings.uiFontScale.scale,
                font = settings.uiFont,
                uiScale = settings.uiScale,
            ) {
                SignInScreen(
                    design = settings.appDesign,
                    dark = dark,
                    fa = lang.startsWith("fa"),
                    foxy = foxy,
                    browser = browserState,
                    onBrowser = { open -> if (open) openBrowser(lang.startsWith("fa"), !dark) else browserState = BrowserStep.Ask },
                    onPaste = ::pasteAddress,
                    onEmail = { browserState = BrowserStep.None },
                    onDone = { signedIn ->
                        if (signedIn) foxy.refreshAccountAndServers()
                        setResult(if (signedIn) RESULT_OK else RESULT_CANCELED)
                        finish()
                    },
                )
            }
        }
    }

    companion object {
        fun open(context: Context) {
            context.startActivity(
                Intent(context, FoxySignInActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

/** Where the sign-in through the phone's browser stands. */
private enum class BrowserStep { None, Ask, Open, NotYet, Working, Failed, NoBrowser }

private const val HOOK_JS = """
(function() {
  if (window.__foxyHook) return; window.__foxyHook = true;
  function fwd(e) {
    try {
      var h = (location.hostname || '').toLowerCase();
      if (h !== 'accounts.firefox.com' && !h.endsWith('.firefox.com')) return;
      var d = e && e.detail; var p = (typeof d === 'string') ? d : JSON.stringify(d);
      if (window.foxyWebChannel) window.foxyWebChannel.postMessage(p, location.href);
    } catch (x) {}
  }
  window.addEventListener('WebChannelMessageToChrome', fwd);
  document.addEventListener('WebChannelMessageToChrome', fwd);
})();
"""

/** Which of email, password and code Mozilla's address stands for. Its pages: "/", "signin", "signup", "confirm_signup_code"… */
internal fun signInStep(url: String?): Int {
    val path = runCatching { java.net.URI(url.orEmpty().substringBefore('?').substringBefore('#')).path }.getOrNull().orEmpty().trim('/').lowercase()
    return when {
        "code" in path || "totp" in path || "confirm" in path || "verify" in path || "recovery" in path -> 2
        path.startsWith("signin") || path.startsWith("signup") || "password" in path -> 1
        else -> 0
    }
}

private data class Frame(
    val background: Brush,
    val headerShape: Shape,
    val headerFill: Color,
    val headerBorder: Color,
    val pageShape: Shape,
    val ink: Color,
    val soft: Color,
    val accent: Color,
    val gutter: Int,
)

@Composable
private fun frameFor(design: AppDesign, dark: Boolean): Frame {
    val cs = MaterialTheme.colorScheme
    return when (design) {
        AppDesign.Glass -> Frame(
            background = Brush.verticalGradient(
                if (dark) listOf(Color(0xFF0E1630), Color(0xFF1B0F2E), Color(0xFF07090F))
                else listOf(Color(0xFFDCE6FF), Color(0xFFF1E4FF), Color(0xFFF7F8FC))
            ),
            headerShape = RoundedCornerShape(28.dp),
            headerFill = if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.55f),
            headerBorder = if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.9f),
            pageShape = RoundedCornerShape(28.dp),
            ink = cs.onSurface, soft = cs.onSurfaceVariant, accent = cs.primary,
            gutter = 12,
        )
        AppDesign.Noir, AppDesign.Arcade, AppDesign.Ascii, AppDesign.Xp -> com.carbonvpn.app.ui.noir.Noir.colors.let { c ->
            Frame(
                background = Brush.verticalGradient(listOf(c.ground, c.ground)),
                headerShape = com.carbonvpn.app.ui.theme.RoundedCornerShape(22.dp),
                headerFill = c.raised,
                headerBorder = c.line2,
                pageShape = com.carbonvpn.app.ui.theme.RoundedCornerShape(22.dp),
                ink = c.text, soft = c.text2, accent = c.accent, gutter = 12,
            )
        }
        AppDesign.Old -> Frame(
            background = Brush.verticalGradient(listOf(cs.surface, cs.surface)),
            headerShape = RectangleShape,
            headerFill = cs.surfaceContainer,
            headerBorder = Color.Transparent,
            pageShape = RectangleShape,
            ink = cs.onSurface, soft = cs.onSurfaceVariant, accent = cs.primary,
            gutter = 0,
        )
        else -> Frame( // Bento / Carbon
            background = Brush.verticalGradient(listOf(cs.surface, cs.surface)),
            headerShape = RoundedCornerShape(24.dp),
            headerFill = cs.surfaceContainerHigh,
            headerBorder = Color.Transparent,
            pageShape = RoundedCornerShape(24.dp),
            ink = cs.onSurface, soft = cs.onSurfaceVariant, accent = cs.primary,
            gutter = 12,
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SignInScreen(
    design: AppDesign,
    dark: Boolean,
    fa: Boolean,
    foxy: FoxyManager,
    browser: BrowserStep,
    onBrowser: (open: Boolean) -> Unit,
    onPaste: () -> Unit,
    onEmail: () -> Unit,
    onDone: (Boolean) -> Unit,
) {
    val f = frameFor(design, dark)
    val scope = rememberCoroutineScope()
    val loginUrl = remember { FoxyRemoteConfig.snapshot.endpoints.controlPlane.login }
    val ua = remember { FoxyRemoteConfig.snapshot.formattedBrowserUa(FoxyRemoteConfig.cachedFirefoxMajor) }
    var progress by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var handled by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }

    var step by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }

    val title = if (fa) "ورود به حساب موزیلا" else "Sign in to Mozilla"
    val hint = when (step) {
        0 -> if (fa) "ایمیل را بنویسید و Sign up or sign in را بزنید. اگر حساب ندارید همین‌جا ساخته می‌شود. دکمهٔ گوگل هم کار می‌کند."
            else "Type your email and tap Sign up or sign in. Without an account, one is made right here. Google works too."
        1 -> if (fa) "رمز حساب موزیلا را بزنید، یا برای حساب تازه یک رمز بسازید. رمز فقط به موزیلا می‌رود."
            else "Enter your Mozilla password, or make one for a new account. It goes to Mozilla only."
        else -> if (fa) "موزیلا یک کد به ایمیلتان فرستاد. کد را ببینید، برگردید و همین‌جا بنویسید. پوشهٔ Spam را هم ببینید."
            else "Mozilla emailed you a code. Look at it, come back and type it here. Check Spam too."
    }

    fun again() {
        failed = false
        status = null
        handled = false
        busy = false
        web?.loadUrl(loginUrl)
    }

    BackHandler {
        val wv = web
        if (browser != BrowserStep.None) onEmail() else if (wv != null && wv.canGoBack()) wv.goBack() else onDone(false)
    }
    DisposableEffect(Unit) { onDispose { runCatching { web?.stopLoading(); web?.destroy() } } }

    fun reply(wv: WebView, channel: String, command: String, messageId: String?, data: String) {
        val msg = JSONObject().put("id", channel).put("message", JSONObject().apply {
            put("command", command)
            if (messageId != null) put("messageId", messageId)
            put("data", JSONObject(data))
        }).toString()
        val js = "(function(){var d=$msg;window.dispatchEvent(new CustomEvent('WebChannelMessageToContent',{detail:d}));" +
            "document.dispatchEvent(new CustomEvent('WebChannelMessageToContent',{detail:d}));})();"
        wv.post { wv.evaluateJavascript(js, null) }
    }

    fun onToken(token: String, email: String?) {
        scope.launch(Dispatchers.Main.immediate) {
            if (handled) return@launch
            handled = true
            busy = true
            status = email ?: (if (fa) "در حال ورود…" else "Signing in…")
            runCatching {
                foxy.authRepository.loginFromSessionToken(token, email).collect { event ->
                    when (event) {
                        is FoxyLoginEvent.PendingVerification -> status =
                            if (fa) "ایمیل یا تأیید دومرحله‌ای را ببینید (${event.email ?: ""})"
                            else "Check your email or 2FA to confirm (${event.email ?: ""})"
                        is FoxyLoginEvent.Authenticated -> onDone(true)
                        is FoxyLoginEvent.Failed -> { handled = false; busy = false; failed = true; status = event.message }
                    }
                }
            }.onFailure {
                handled = false; busy = false; failed = true
                status = it.message ?: (if (fa) "ورود ناموفق بود" else "Sign-in failed")
            }
        }
    }

    Box(Modifier.fillMaxSize().background(f.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            // Header in the design's own style.
            val headerMod = Modifier
                .padding(horizontal = f.gutter.dp, vertical = if (f.gutter > 0) 8.dp else 0.dp)
                .fillMaxWidth()
                .clip(f.headerShape)
                .background(f.headerFill)
                .let { if (f.headerBorder != Color.Transparent) it.border(1.dp, f.headerBorder, f.headerShape) else it }
                .padding(horizontal = 16.dp, vertical = 14.dp)
            Column(headerMod) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title, color = f.ink, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onDone(false) }) {
                        Text(if (fa) "بستن" else "Close", color = f.accent)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (if (fa) listOf("ایمیل", "رمز", "کد تأیید") else listOf("Email", "Password", "Code")).forEachIndexed { i, name ->
                        val lit = i <= step
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(com.carbonvpn.app.ui.theme.RoundedCornerShape(2.dp)).background(if (lit) f.accent else f.soft.copy(alpha = 0.3f)))
                            Text(name, color = if (lit) f.ink else f.soft, fontSize = 11.5.sp, fontWeight = if (i == step) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = f.accent)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(status ?: hint, color = f.soft, fontSize = 13.sp, lineHeight = 20.sp)
                }
                // Mozilla keeps its Google button below the fold, and most people here have a Gmail.
                if (step == 0 && browser == BrowserStep.None && !busy) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp).height(46.dp).clip(com.carbonvpn.app.ui.theme.RoundedCornerShape(23.dp))
                            .background(Color.White).clickable(role = androidx.compose.ui.semantics.Role.Button) { onBrowser(false) },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GoogleG(Modifier.size(19.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(if (fa) "ورود با گوگل (جیمیل)" else "Continue with Google", color = Color(0xFF1F1F1F), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = (f.gutter + 8).dp).height(2.dp),
                    color = f.accent,
                    trackColor = Color.Transparent,
                )
            }
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .padding(start = f.gutter.dp, end = f.gutter.dp, bottom = f.gutter.dp)
                    .clip(f.pageShape)
            ) {
                androidx.compose.runtime.key(round) { AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            web = this
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = ua
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            val wv = this
                            addJavascriptInterface(object {
                                @JavascriptInterface
                                fun postMessage(raw: String) = postMessage(raw, "https://accounts.firefox.com")

                                @JavascriptInterface
                                fun postMessage(raw: String, origin: String) {
                                    val host = runCatching { Uri.parse(origin).host?.lowercase() }.getOrNull()
                                    if (host != "accounts.firefox.com" && host?.endsWith(".firefox.com") != true) return
                                    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return
                                    val channel = root.optString("id", "account_updates")
                                    val msg = root.optJSONObject("message") ?: return
                                    val command = msg.optString("command")
                                    val id = msg.optString("messageId").takeIf { it.isNotEmpty() }
                                    val data = msg.optJSONObject("data")
                                    when (command) {
                                        "fxaccounts:fxa_status" ->
                                            reply(wv, channel, command, id, """{"capabilities":{},"signedInUser":null}""")
                                        "fxaccounts:can_link_account" -> reply(wv, channel, command, id, """{"ok":true}""")
                                        "fxaccounts:login", "fxaccounts:oauth_login" -> {
                                            reply(wv, channel, command, id, """{"ok":true}""")
                                            val token = (data?.optString("sessionToken")?.trim()?.takeIf { it.isNotEmpty() }
                                                ?: data?.optString("token")?.trim())
                                                ?.takeIf { it.matches(Regex("^[0-9a-fA-F]{64}$")) }
                                            if (token != null) onToken(token, data?.optString("email")?.takeIf { it.isNotBlank() })
                                        }
                                    }
                                }
                            }, "foxyWebChannel")
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) { progress = newProgress }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    // Mozilla moves between its forms without loading a page; the address still tells which.
                                    step = signInStep(url)
                                    if (!busy && !failed) status = null
                                }
                                override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                                    // The phone ran short of memory and closed the page, not the app: say so and offer it again.
                                    failed = true
                                    view?.let { (it.parent as? android.view.ViewGroup)?.removeView(it); it.destroy() }
                                    web = null
                                    round++
                                    return true
                                }
                                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                    view?.evaluateJavascript(HOOK_JS, null)
                                }
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    runCatching { CookieManager.getInstance().flush() }
                                    view?.evaluateJavascript(HOOK_JS, null)
                                }
                                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: android.webkit.WebResourceError?) {
                                    if (request?.isForMainFrame != true) return
                                    failed = true
                                    status = if (fa) "صفحهٔ موزیلا باز نشد. «دوباره» را بزنید. اگر باز هم نشد، این پنجره را ببندید، در «سرورها» توربو را وصل کنید و برگردید."
                                    else "Mozilla's page did not open. Tap Try again. If it still does not, close this, connect Turbo in Servers and come back."
                                }
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val uri = request?.url ?: return false
                                    val scheme = uri.scheme?.lowercase().orEmpty()
                                    if (scheme != "https" && scheme != "http") return true
                                    val host = uri.host?.lowercase().orEmpty()
                                    if (host.endsWith("firefox.com") || host.endsWith("mozilla.org")) return false
                                    if (host == "accounts.google.com" || host == "appleid.apple.com") {
                                        // Google and Apple sign people in only in a browser: Carbon opens one that brings the result back.
                                        onBrowser(false)
                                        return true
                                    }
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    return true
                                }
                            }
                            loadUrl(loginUrl)
                        }
                    },
                ) }
                if (browser != BrowserStep.None) BrowserPanel(browser, f, fa, { onBrowser(true) }, onPaste, onEmail)
                else if (failed) {
                    Column(
                        Modifier.fillMaxSize().background(f.background).padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    ) {
                        androidx.compose.material3.Icon(com.carbonvpn.app.ui.glass.GlassIcons.Globe, null, tint = f.soft, modifier = Modifier.size(40.dp))
                        Text(if (fa) "صفحهٔ موزیلا باز نشد" else "Mozilla's page did not open", color = f.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        androidx.compose.material3.Button(onClick = ::again) { Text(if (fa) "دوباره" else "Try again") }
                    }
                }
            }
        }
    }
}

/** Google's G in its four colours, as its rules ask of a sign-in button. */
@Composable
private fun GoogleG(modifier: Modifier) = androidx.compose.foundation.Canvas(modifier) {
    val w = size.minDimension; val s = w * 0.2f
    val box = androidx.compose.ui.geometry.Size(w - s, w - s); val at = androidx.compose.ui.geometry.Offset(s / 2f, s / 2f)
    fun arc(color: Long, from: Float, sweep: Float) = drawArc(Color(color), from, sweep, false, at, box, style = androidx.compose.ui.graphics.drawscope.Stroke(s))
    arc(0xFFEA4335, 195f, 120f); arc(0xFFFBBC05, 150f, 46f); arc(0xFF34A853, 45f, 106f); arc(0xFF4285F4, 0f, 46f)
    drawRect(Color(0xFF4285F4), androidx.compose.ui.geometry.Offset(w * 0.5f, w * 0.5f - s / 2f), androidx.compose.ui.geometry.Size(w * 0.5f, s))
}

/** What the browser is for, before it opens, and what to do when the person comes back without the result. */
@Composable
private fun BrowserPanel(step: BrowserStep, f: Frame, fa: Boolean, onOpen: () -> Unit, onPaste: () -> Unit, onEmail: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(f.background).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 26.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (step == BrowserStep.Working) {
            Column(Modifier.fillMaxWidth().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                CircularProgressIndicator(color = f.accent)
                Text(if (fa) "در حال ورود…" else "Signing in…", color = f.ink, fontSize = 16.sp)
            }
            return@Column
        }
        Text(
            when (step) {
                BrowserStep.NotYet -> if (fa) "ورود هنوز تمام نشده" else "Not signed in yet"
                BrowserStep.Failed -> if (fa) "ورود کامل نشد" else "The sign-in did not finish"
                BrowserStep.NoBrowser -> if (fa) "مرورگری پیدا نشد" else "No browser found"
                else -> if (fa) "ورود با گوگل یا اپل" else "Sign in with Google or Apple"
            },
            color = f.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
        )
        Text(
            when (step) {
                BrowserStep.NotYet -> if (fa) "دوباره بازش کنید و از همان‌جا ادامه دهید. وقتی صفحه نوشت Device connected، نوار پایین را بزنید. اگر نوار را نمی‌بینید، منوی مرورگر همان گزینه را دارد."
                    else "Open it again and carry on from there. Once the page says Device connected, tap the bar at the bottom. If you see no bar, the browser's menu has the same choice."
                BrowserStep.Failed -> if (fa) "موزیلا جواب نداد یا کد ورود کهنه شده بود. دوباره امتحان کنید. اگر باز هم نشد، در «سرورها» توربو را وصل کنید و برگردید."
                    else "Mozilla did not answer, or the sign-in code was too old. Try again. If it still fails, connect Turbo in Servers and come back."
                BrowserStep.NoBrowser -> if (fa) "گوگل و اپل فقط در مرورگر اجازهٔ ورود می‌دهند. یک مرورگر مثل کروم نصب کنید، یا با ایمیل وارد شوید."
                    else "Google and Apple let you sign in only in a browser. Install one such as Chrome, or sign in with your email."
                else -> if (fa) "گوگل و اپل فقط در مرورگر اجازهٔ ورود می‌دهند. کربن مرورگر را باز می‌کند و نتیجه را از آن می‌گیرد."
                    else "Google and Apple let you sign in only in a browser. Carbon opens it and takes the result from there."
            },
            color = f.soft, fontSize = 14.sp, lineHeight = 23.sp,
        )
        if (step == BrowserStep.Ask || step == BrowserStep.Open) {
            (if (fa) listOf(
                "در صفحهٔ موزیلا دکمهٔ گوگل یا اپل را بزنید",
                "حساب خودتان را انتخاب کنید",
                "وقتی نوشت Device connected، نوار «برگشت به کربن» پایین صفحه را بزنید",
            ) else listOf(
                "On Mozilla's page, tap Google or Apple",
                "Choose your account",
                "Once it says Device connected, tap the \"Back to Carbon\" bar at the bottom",
            )).forEachIndexed { i, line ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(30.dp).clip(com.carbonvpn.app.ui.theme.RoundedCornerShape(15.dp)).background(f.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) { Text(if (fa) "${'۱' + i}" else "${i + 1}", color = f.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(12.dp))
                    Text(line, color = f.ink, fontSize = 14.5.sp, lineHeight = 22.sp, modifier = Modifier.weight(1f))
                }
            }
            Text(
                if (fa) "موزیلا آنجا می‌نویسد Firefox for Android؛ طبیعی است." else "Mozilla calls it Firefox for Android there; that is expected.",
                color = f.soft, fontSize = 12.5.sp, lineHeight = 20.sp,
            )
        }
        if (step != BrowserStep.NoBrowser) androidx.compose.material3.Button(
            onClick = onOpen, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(52.dp),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = f.accent, contentColor = if (f.accent.luminance() > 0.45f) Color.Black else Color.White),
        ) {
            Text(if (step == BrowserStep.Ask) (if (fa) "باز کردن مرورگر" else "Open the browser") else (if (fa) "باز کردن دوباره" else "Open it again"), fontWeight = FontWeight.SemiBold)
        }
        if (step == BrowserStep.NotYet) TextButton(onClick = onPaste, modifier = Modifier.fillMaxWidth()) {
            Text(if (fa) "نشانی صفحهٔ آخر را کپی کرده‌ام" else "I copied the last page's address", color = f.accent)
        }
        TextButton(onClick = onEmail, modifier = Modifier.fillMaxWidth()) {
            Text(if (fa) "ورود با ایمیل" else "Sign in with email instead", color = f.accent)
        }
    }
}
