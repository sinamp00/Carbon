package com.lumen.app.foxy

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lumen.ui.screens.LocalStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val WEBCHANNEL_HOOK_JS = """
(function() {
  if (window.__foxyWebChannelInstalled) return;
  window.__foxyWebChannelInstalled = true;
  function forwardWebChannel(event) {
    try {
      var host = (window.location && window.location.hostname || '').toLowerCase();
      if (host !== 'accounts.firefox.com' && !host.endsWith('.firefox.com')) return;
      var detail = event && event.detail;
      var payload = (typeof detail === 'string') ? detail : JSON.stringify(detail);
      if (window.foxyWebChannel && typeof window.foxyWebChannel.postMessage === 'function') {
        window.foxyWebChannel.postMessage(payload, window.location.href);
      }
    } catch (e) {}
  }
  window.addEventListener('WebChannelMessageToChrome', forwardWebChannel);
  document.addEventListener('WebChannelMessageToChrome', forwardWebChannel);
})();
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FoxyBrowserLoginScreen(
    freshSession: Boolean,
    authRepository: FoxyAuthRepository,
    onAuthenticated: suspend () -> Unit,
    onBack: () -> Unit
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val loginUrl = remember { FoxyRemoteConfig.snapshot.endpoints.controlPlane.login }
    val browserUa = remember {
        FoxyRemoteConfig.snapshot.formattedBrowserUa(FoxyRemoteConfig.cachedFirefoxMajor)
    }

    var currentUrl by remember { mutableStateOf(loginUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var isExchanging by remember { mutableStateOf(false) }
    var handledToken by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun replyToWebChannel(webView: WebView?, channelId: String, command: String, messageId: String?, dataJson: String) {
        val wv = webView ?: return
        val reply = JSONObject().apply {
            put("id", channelId)
            put("message", JSONObject().apply {
                put("command", command)
                if (messageId != null) put("messageId", messageId)
                put("data", JSONObject(dataJson))
            })
        }.toString()
        val js = "(function(){var d=$reply;" +
            "window.dispatchEvent(new CustomEvent('WebChannelMessageToContent',{detail:d}));" +
            "document.dispatchEvent(new CustomEvent('WebChannelMessageToContent',{detail:d}));})();"
        wv.post { wv.evaluateJavascript(js, null) }
    }

    BackHandler(enabled = true) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.removeJavascriptInterface("foxyWebChannel")
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Surface(tonalElevation = 2.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.back)
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = currentUrl.removePrefix("https://"),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = s.refresh)
                }
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                if (isExchanging) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = statusBanner ?: s.foxyLoginBrowserHint,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    if (freshSession) {
                        runCatching {
                            CookieManager.getInstance().removeAllCookies(null)
                            CookieManager.getInstance().flush()
                            WebStorage.getInstance().deleteAllData()
                        }
                    }
                    WebView(ctx).apply {
                        webViewRef = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = browserUa
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        val bridge = object {
                            @JavascriptInterface
                            fun postMessage(rawJson: String) {
                                postMessage(rawJson, "https://accounts.firefox.com")
                            }

                            @JavascriptInterface
                            fun postMessage(rawJson: String, originUrl: String) {
                                val host = runCatching { Uri.parse(originUrl).host?.lowercase() }.getOrNull()
                                if (host != "accounts.firefox.com" && host?.endsWith(".firefox.com") != true) {
                                    return
                                }
                                val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return
                                val channelId = root.optString("id", "account_updates")
                                val msg = root.optJSONObject("message") ?: return
                                val command = msg.optString("command")
                                val messageId = msg.optString("messageId").takeIf { it.isNotEmpty() }
                                val data = msg.optJSONObject("data")

                                when (command) {
                                    "fxaccounts:fxa_status" -> {
                                        replyToWebChannel(
                                            this@apply,
                                            channelId,
                                            command,
                                            messageId,
                                            """{"capabilities":{},"signedInUser":null}"""
                                        )
                                    }
                                    "fxaccounts:can_link_account" -> {
                                        replyToWebChannel(
                                            this@apply,
                                            channelId,
                                            command,
                                            messageId,
                                            """{"ok":true}"""
                                        )
                                    }
                                    "fxaccounts:login", "fxaccounts:oauth_login" -> {
                                        replyToWebChannel(
                                            this@apply,
                                            channelId,
                                            command,
                                            messageId,
                                            """{"ok":true}"""
                                        )
                                        val sessionToken = (data?.optString("sessionToken")?.trim()
                                            ?.takeIf { it.isNotEmpty() }
                                            ?: data?.optString("token")?.trim())
                                            ?.takeIf { it.matches(Regex("^[0-9a-fA-F]{64}$")) }
                                        val emailHint = data?.optString("email")?.takeIf { it.isNotBlank() }
                                        if (sessionToken != null) {
                                            scope.launch(Dispatchers.Main.immediate) {
                                                if (handledToken) return@launch
                                                handledToken = true
                                                isExchanging = true
                                                statusBanner = emailHint ?: s.foxySignInFirefox
                                                runCatching {
                                                    authRepository.loginFromSessionToken(sessionToken, emailHint)
                                                        .collect { event ->
                                                            when (event) {
                                                                is FoxyLoginEvent.PendingVerification -> {
                                                                    statusBanner = when (s.localeCode) {
                                                                        "fa" -> "ایمیل یا تایید دومرحله‌ای را بررسی کنید (${event.email ?: ""})"
                                                                        "ru" -> "Проверьте почту или 2FA (${event.email ?: ""})"
                                                                        "zh" -> "请查收邮件或双重验证确认 (${event.email ?: ""})"
                                                                        else -> "Check your email / 2FA to confirm (${event.email ?: ""})"
                                                                    }
                                                                }
                                                                is FoxyLoginEvent.Authenticated -> {
                                                                    statusBanner = "${s.foxySignedIn}: ${event.email ?: ""}"
                                                                    onAuthenticated()
                                                                }
                                                                is FoxyLoginEvent.Failed -> {
                                                                    handledToken = false
                                                                    isExchanging = false
                                                                    statusBanner = event.message
                                                                }
                                                            }
                                                        }
                                                }.onFailure { err ->
                                                    handledToken = false
                                                    isExchanging = false
                                                    statusBanner = err.message ?: when (s.localeCode) {
                                                        "fa" -> "ورود به حساب فایرفاکس ناموفق بود"
                                                        "ru" -> "Не удалось войти в аккаунт Firefox"
                                                        "zh" -> "Firefox 账号登录失败"
                                                        else -> "Firefox login failed"
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        addJavascriptInterface(bridge, "foxyWebChannel")

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                view?.evaluateJavascript(WEBCHANNEL_HOOK_JS, null)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                runCatching { CookieManager.getInstance().flush() }
                                view?.evaluateJavascript(WEBCHANNEL_HOOK_JS, null)
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val uri = request?.url ?: return false
                                val scheme = uri.scheme?.lowercase().orEmpty()
                                if (scheme != "https" && scheme != "http") return true
                                val host = uri.host?.lowercase().orEmpty()
                                if (host == "accounts.firefox.com" ||
                                    host.endsWith(".firefox.com") ||
                                    host == "mozilla.org" ||
                                    host.endsWith(".mozilla.org")
                                ) {
                                    return false
                                }
                                runCatching {
                                    view?.context?.startActivity(
                                        Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                                return true
                            }
                        }
                        loadUrl(loginUrl)
                    }
                }
            )
        }
    }
}
