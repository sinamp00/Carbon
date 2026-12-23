package com.carbonvpn.app

import com.carbonvpn.app.foxy.*
import com.carbonvpn.app.ui.carbon.CarbonGlobal.Option
import com.carbonvpn.app.ui.carbon.CarbonGlobal.Option.Kind

/** The Mozilla page's settings, kept in the Mozilla engine's own store. */
object CarbonGlobalOptions {
    /** Persian names for the choices that are words rather than provider names. */
    private val FA_LABELS = mapOf(
        "DUAL_STACK" to "دوگانه (IPv4 و IPv6)",
        "PREFER_IPV4" to "اول IPv4",
        "IPV4_ONLY" to "فقط IPv4",
        "IPV6_ONLY" to "فقط IPv6",
        "AUTOMATIC" to "خودکار (جایگزین هنگام فیلتر / 451)",
        "DIRECT" to "فقط مستقیم (بدون رله)",
        "DIRECT_SYSTEM" to "DNS سیستم / مستقیم",
        "CUSTOM" to "DoH دلخواه",
    )

    private fun faLabel(fa: Boolean, id: String, label: String): String =
        if (fa) FA_LABELS[id] ?: label else label

    /** What went wrong with the Worker, in words a person can act on. */
    private fun bridgeProblem(error: String?, fa: Boolean): String = when {
        error == "key" -> if (fa) "کلید یکی نیست: کد را دوباره کپی و Deploy کنید" else "The key does not match: copy the code again and Deploy"
        error == "spent" -> if (fa) "سهمیهٔ امروز تمام شد؛ فردا دوباره باز می‌شود" else "Today's allowance is used up; it opens again tomorrow"
        error != null && error.startsWith("HTTP 5") -> if (fa) "ورکر خطا داد ($error)؛ کد را دوباره Deploy کنید" else "The Worker failed ($error); Deploy the code again"
        error != null && error.startsWith("HTTP") -> if (fa) "این نشانی ورکر کربن نیست ($error)" else "That address is not Carbon's Worker ($error)"
        else -> if (fa) "به ورکر نمی‌رسد: شاید workers.dev روی این اینترنت بسته است" else "The Worker cannot be reached: workers.dev may be blocked here"
    }

    fun of(
        s: FoxySettingsSnapshot,
        b: FoxyWorkerBridgeState,
        fa: Boolean,
        h3PoolSize: Int = 2,
        udpRelay: Boolean = true,
        skipFrontCore: Boolean = false,
        fastPath: String = "AUTO",
    ): List<Option> = listOf(
        Option("bridge_add", "", Kind.Text, group = "bridge", note = b.links.takeIf { it.isNotEmpty() }
            ?.joinToString(" · ") { it.removePrefix("https://").substringBefore('/') }
            ?: "my-relay.name.workers.dev"),
    ) + (if (b.links.isEmpty()) emptyList() else listOf(
        Option("bridge", b.enabled.toString(), Kind.Toggle, group = "bridge",
            note = when {
                !b.enabled -> if (fa) "خاموش" else "Off"
                b.lastError != null -> bridgeProblem(b.lastError, fa)
                b.always -> if (fa) "روشن" else "On"
                else -> if (fa) "روشن؛ وقتی سرور موزیلا بسته باشد استفاده می‌شود" else "On; used where a Mozilla server is blocked"
            }),
        Option("bridge_always", b.always.toString(), Kind.Toggle, group = "bridge",
            note = if (fa) "حتی وقتی سرور موزیلا مستقیم هم جواب می‌دهد" else "Even where Mozilla's servers answer directly"),
        Option("bridge_check", "", Kind.Action, group = "bridge",
            note = if (fa) "امروز ${b.usedToday} اتصال از ۱۰۰ هزار" else "${b.usedToday} of 100,000 connections used today"),
        Option("bridge_clear", "", Kind.Action, group = "bridge"),
    )    ) + buildList {
        add(Option("http", s.httpVersion.id, Kind.Choice, FoxyHttpVersion.entries.map { it.id to it.label }))
        add(Option("fast_path", fastPath, Kind.Choice, listOf(
            "AUTO" to if (fa) "خودکار (پیشنهادی)" else "Automatic (recommended)",
            "ALWAYS" to if (fa) "همیشه از داخل کلادفلر" else "Always inside Cloudflare",
            "OFF" to if (fa) "همیشه مستقیم" else "Always straight",
        )))
        add(Option("h3_pool", h3PoolSize.toString(), Kind.Choice, listOf("2" to "2", "3" to "3", "4" to "4")))
        add(
            Option(
                "udp_relay", udpRelay.toString(), Kind.Toggle,
                note = if (fa) "برای QUIC و تماس‌ها؛ فقط با HTTP/3. از اتصال بعدی اعمال می‌شود" else "For QUIC and calls; HTTP/3 only. Applies on the next connection"
            )
        )
        add(
            Option(
                "direct_relay",
                skipFrontCore.toString(),
                Kind.Toggle,
                note = if (fa) "عبور مستقیم بدون Xray (فقط برای تست سرعت؛ مسیریابی ایران و DoH غیرفعال می‌شود)" else "Skip Xray routing front (benchmark only; disables Iran bypass and DoH)"
            )
        )
        add(Option("dns", s.dnsProvider.id, Kind.Choice, FoxyDnsProvider.entries.map { it.id to faLabel(fa, it.id, it.label) }))
        if (s.dnsProvider == FoxyDnsProvider.CUSTOM) {
            add(Option("custom_doh", s.customDohUrl, Kind.Text))
        }
        add(Option("ipmode", s.ipMode.id, Kind.Choice, FoxyIpMode.entries.map { it.id to faLabel(fa, it.id, it.label) }))
        add(Option("relayer", s.relayerProvider.id, Kind.Choice, FoxyRelayerProvider.entries.filter { it != FoxyRelayerProvider.CUSTOM }.map { it.id to faLabel(fa, it.id, it.label) }))
        add(Option("edge", s.customEdgeAddress, Kind.Text))
        val upstreamSummary = if (s.upstreamProxyEnabled && s.upstreamProxyHost.isNotBlank()) {
            val auth = if (s.upstreamProxyUsername.isNotBlank()) "${s.upstreamProxyUsername}:***@" else ""
            "${s.upstreamProxyType.id.lowercase()}://$auth${s.upstreamProxyHost}:${s.upstreamProxyPort}"
        } else ""
        add(Option("upstream", upstreamSummary, Kind.Text))
        add(Option("mtu", s.mtu.toString(), Kind.Text))
        add(Option("probe", s.latencyProbeUrl, Kind.Text))
        add(Option("sync", "", Kind.Action))
    }

    fun set(context: android.content.Context, foxy: FoxyManager, id: String, v: String) {
        val store = foxy.settingsStore
        val bridge = foxy.workerBridge
        val fa = java.util.Locale.getDefault().language == "fa"
        fun test() = Thread {
            val links = bridge.state.value.links
            if (links.isEmpty()) toast(context, if (fa) "اول نشانی ورکر را بدهید" else "Give the Worker's address first")
            links.forEach { link ->
                bridge.check(link)
                    .onSuccess { toast(context, if (fa) "رله کار می‌کند · $it میلی‌ثانیه" else "The relay works · $it ms") }
                    .onFailure { toast(context, bridgeProblem(it.message, fa)) }
            }
        }.start()
        fun toast(text: String) = toast(context, text)
        when (id) {
            "bridge" -> bridge.setEnabled(v == "true")
            "bridge_code" -> {
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("Carbon Worker", bridge.workerCode()))
                toast(if (fa) "کد ورکر کپی شد" else "Worker code copied")
            }
            "bridge_always" -> bridge.setAlways(v == "true")
            "bridge_add" -> if (v.isNotBlank()) {
                if (bridge.addLink(v)) test() else toast(if (fa) "این نشانی ورکر نیست. نمونه: my-relay.name.workers.dev" else "Not a Worker's address. It looks like my-relay.name.workers.dev")
            }
            "bridge_clear" -> bridge.state.value.links.forEach { bridge.removeLink(it) }
            "bridge_check" -> test()
            "http" -> store.setHttpVersion(FoxyHttpVersion.fromId(v))
            "fast_path" -> { store.setFastPath(v); foxy.fastPath.modeChanged() }
            "h3_pool" -> v.toIntOrNull()?.let { store.setH3PoolSize(it) }
            "udp_relay" -> store.setUdpRelay(v == "true")
            "direct_relay" -> store.setSkipFrontCore(v == "true")
            "dns" -> store.setDns(FoxyDnsProvider.fromId(v))
            "custom_doh" -> {
                val trimmed = v.trim()
                if (trimmed.isEmpty() || FoxySettingsStore.isValidHttpsUrl(trimmed)) {
                    store.setDns(FoxyDnsProvider.CUSTOM, trimmed)
                } else {
                    toast(if (fa) "نشانی DoH باید با https شروع شود" else "The DoH address must start with https")
                }
            }
            "ipmode" -> FoxyIpMode.entries.firstOrNull { it.id == v }?.let(store::setIpMode)
            "relayer" -> FoxyRelayerProvider.entries.firstOrNull { it.id == v }?.let { store.setRelayer(it) }
            "edge" -> store.setCustomEdgeAddress(v)
            "upstream" -> {
                val raw = v.trim()
                if (raw.isEmpty()) {
                    store.setUpstreamProxy(enabled = false, host = "", username = "", password = "")
                } else {
                    // "socks5://[user:pass@]host:port" or "http://[user:pass@]host:port"
                    val type = if (raw.startsWith("http://", true)) FoxyUpstreamProxyType.HTTP else FoxyUpstreamProxyType.SOCKS5
                    val withoutScheme = raw.substringAfter("://")
                    val hasCreds = '@' in withoutScheme
                    val creds = if (hasCreds) withoutScheme.substringBeforeLast('@') else ""
                    val hostPort = if (hasCreds) withoutScheme.substringAfterLast('@') else withoutScheme
                    val user = if (':' in creds) creds.substringBefore(':') else creds
                    val rawPass = if (':' in creds) creds.substringAfter(':') else ""
                    val pass = if (rawPass == "***") store.current.upstreamProxyPassword else rawPass
                    val host = hostPort.substringBeforeLast(':').trim('[', ']', ' ')
                    val port = hostPort.substringAfterLast(':', "1080").toIntOrNull()?.coerceIn(1, 65535) ?: 1080
                    store.setUpstreamProxy(
                        enabled = host.isNotBlank(),
                        type = type,
                        host = host,
                        port = port,
                        username = user,
                        password = pass,
                    )
                }
            }
            "mtu" -> v.toIntOrNull()?.let { store.setMtu(it.coerceIn(1200, 1500)) }
            "probe" -> if (v.isNotBlank()) store.setLatencyProbeUrl(v)
            "sync" -> foxy.syncRemoteConfig()
        }
    }

    private fun toast(context: android.content.Context, text: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}
