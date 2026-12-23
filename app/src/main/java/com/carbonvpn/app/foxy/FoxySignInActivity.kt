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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

private data class Frame(
    val background: Brush,
    val headerShape: Shape,
    val headerFill: Color,
    val headerBorder: Color,
    val pageShape: Shape,
    val ink: Color,
    val soft: Color,
    val accent: Color,
    val mono: Boolean,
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
            mono = false, gutter = 12,
        )
        AppDesign.Noir -> Frame(
            background = Brush.verticalGradient(listOf(Color.Black, Color.Black)),
            headerShape = RectangleShape,
            headerFill = Color.Black,
            headerBorder = Color.White.copy(alpha = 0.22f),
            pageShape = RectangleShape,
            ink = Color.White, soft = Color.White.copy(alpha = 0.55f), accent = Color.White,
            mono = true, gutter = 0,
        )
        AppDesign.Old -> Frame(
            background = Brush.verticalGradient(listOf(cs.surface, cs.surface)),
            headerShape = RectangleShape,
            headerFill = cs.surfaceContainer,
            headerBorder = Color.Transparent,
            pageShape = RectangleShape,
            ink = cs.onSurface, soft = cs.onSurfaceVariant, accent = cs.primary,
            mono = false, gutter = 0,
        )
        else -> Frame( // Bento / Carbon
            background = Brush.verticalGradient(listOf(cs.surface, cs.surface)),
            headerShape = RoundedCornerShape(24.dp),
            headerFill = cs.surfaceContainerHigh,
            headerBorder = Color.Transparent,
            pageShape = RoundedCornerShape(24.dp),
            ink = cs.onSurface, soft = cs.onSurfaceVariant, accent = cs.primary,
            mono = false, gutter = 12,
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

    val title = if (fa) "ورود به حساب موزیلا" else "Sign in to Mozilla"
    val hint = if (fa) "ایمیل را بنویسید. اگر حساب ندارید همین‌جا ساخته می‌شود. کد تأیید به ایمیلتان می‌آید (Spam را هم ببینید). رمز فقط به موزیلا می‌رود."
    else "Type your email. Without an account, one is made right here. The code comes by email (check Spam too). Your password goes to Mozilla only."

    BackHandler {
        val wv = web
        if (wv != null && wv.canGoBack()) wv.goBack() else onDone(false)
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
                        is FoxyLoginEvent.Failed -> { handled = false; busy = false; status = event.message }
                    }
                }
            }.onFailure {
                handled = false; busy = false
                status = it.message ?: (if (fa) "ورود ناموفق بود" else "Sign-in failed")
            }
        }
    }

    Box(Modifier.fillMaxSize().background(f.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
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
                    Box(
                        Modifier.size(36.dp).clip(if (f.mono) RectangleShape else CircleShape)
                            .background(f.accent.copy(alpha = if (f.mono) 1f else 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("🦊", fontSize = 18.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (f.mono) title.uppercase() else title,
                            color = f.ink,
                            fontWeight = if (f.mono) FontWeight.Normal else FontWeight.SemiBold,
                            fontFamily = if (f.mono) FontFamily.Monospace else null,
                            fontSize = if (f.mono) 14.sp else 18.sp,
                            letterSpacing = if (f.mono && !fa) 1.5.sp else 0.sp,
                        )
                        Text(
                            "Carbon",
                            color = f.soft,
                            fontFamily = if (f.mono) FontFamily.Monospace else null,
                            fontSize = 12.sp,
                        )
                    }
                    TextButton(onClick = { onDone(false) }) {
                        Text(if (fa) "بستن" else "Close", color = f.accent,
                            fontFamily = if (f.mono) FontFamily.Monospace else null)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = f.accent)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(status ?: hint, color = f.soft, fontSize = 12.5.sp,
                        fontFamily = if (f.mono) FontFamily.Monospace else null)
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
                    .let { if (f.mono) it.border(1.dp, f.headerBorder, f.pageShape) else it }
            ) {
                AndroidView(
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
                                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                    view?.evaluateJavascript(HOOK_JS, null)
                                }
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    runCatching { CookieManager.getInstance().flush() }
                                    view?.evaluateJavascript(HOOK_JS, null)
                                }
                                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: android.webkit.WebResourceError?) {
                                    if (request?.isForMainFrame != true) return
                                    status = if (fa) "صفحهٔ موزیلا باز نشد. این پنجره را ببندید، در «سرورها» توربو را وصل کنید و دوباره امتحان کنید."
                                    else "Mozilla's page did not open. Close this, connect Turbo in Servers and try again."
                                }
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val uri = request?.url ?: return false
                                    val scheme = uri.scheme?.lowercase().orEmpty()
                                    if (scheme != "https" && scheme != "http") return true
                                    val host = uri.host?.lowercase().orEmpty()
                                    if (host.endsWith("firefox.com") || host.endsWith("mozilla.org")) return false
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    return true
                                }
                            }
                            loadUrl(loginUrl)
                        }
                    },
                )
            }
        }
    }
}
