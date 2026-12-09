package com.lumen.core.config.carbon

import com.lumen.core.config.parser.ParsedNode

data class ProtocolMeta(
    val scheme: String,
    val nameEn: String,
    val nameFa: String,
    val badgeEn: String,
    val badgeFa: String,
    val descEn: String,
    val descFa: String,
    val countryCode: String,
    val server: String,
    val port: Int = 443,
    val extraOutbound: Map<String, Any?> = emptyMap()
)

object CarbonProfiles {

    /** Built-in Lantern servers pinned to one exit country: `drnet-lantern-de` and so on. */
    const val LANTERN_COUNTRY_PREFIX = "drnet-lantern-"

    /**
     * Countries Lantern's free tier hands out often enough to pin. The set changes from one fetch
     * to the next (12 fetches on 2026-12-09: DE 12, SE 11, IT 8, NL 5; GB, CA and US rarely, and
     * those then exited in Germany), so the engine fetches again when the country is missing and
     * falls back to Lantern's own choice after that. Italy's server was IPv6-only on 2026-12-09
     * ("failed=ipv6"), so on networks without IPv6 it falls back; kept at the user's request.
     */
    private val LANTERN_COUNTRIES = listOf(
        Triple("DE", "Germany", "آلمان"),
        Triple("NL", "Netherlands", "هلند"),
        Triple("SE", "Sweden", "سوئد"),
        Triple("IT", "Italy", "ایتالیا")
    )

    /** The exit country a built-in Lantern server is pinned to, or null. */
    fun lanternCountryOf(scheme: String?): String? = scheme?.lowercase()?.trim()
        ?.takeIf { it.startsWith(LANTERN_COUNTRY_PREFIX) }
        ?.removePrefix(LANTERN_COUNTRY_PREFIX)
        ?.takeIf { it.length == 2 && it.all { c -> c in 'a'..'z' } }
        ?.uppercase()

    val PROTOCOLS: List<ProtocolMeta> = listOf(
        ProtocolMeta(
            scheme = "drnet-masque-h2",
            nameEn = "MASQUE Turbo",
            nameFa = "مسک توربو",
            badgeEn = "MASQUE H2",
            badgeFa = "مسک H2",
            descEn = "Primary MASQUE HTTP/2 engine with TLS fragmentation & turbo scanner",
            descFa = "موتور اصلی مسک با تکه‌تکه‌سازی هدر TLS و اسکنر توربو",
            countryCode = "",
            server = "162.159.198.60",
            port = 443,
            extraOutbound = mapOf("scan" to "turbo", "network" to "h2", "fragment" to true)
        ),
        ProtocolMeta(
            scheme = "drnet-masque-py",
            nameEn = "MASQUE Python",
            nameFa = "مسک پایتون",
            badgeEn = "PYTHON",
            badgeFa = "پایتون",
            descEn = "Python TLS fingerprint shaping to bypass deep packet inspection",
            descFa = "شبیه‌سازی اثرانگشت پایتون برای عبور از فیلترینگ هوشمند اپراتورها",
            countryCode = "",
            server = "162.159.198.114",
            port = 443,
            extraOutbound = mapOf("scan" to "turbo", "network" to "h2-py", "fragment" to true)
        ),
        ProtocolMeta(
            scheme = "drnet-mim-h2",
            nameEn = "Dual Tunnel",
            nameFa = "تونل دولایه",
            badgeEn = "DUAL HOP",
            badgeFa = "دولایه",
            descEn = "Two-hop nested Cloudflare MASQUE HTTP/2 tunnel for maximum stability",
            descFa = "دو لایه تونل تو در توی کلودفلر برای پایداری و امنیت دوچندان",
            countryCode = "",
            server = "162.159.198.226",
            port = 443,
            extraOutbound = mapOf("scan" to "turbo", "network" to "mim-h2", "fragment" to true)
        ),
        ProtocolMeta(
            scheme = "drnet-gool-h2",
            nameEn = "Carbon Gool",
            nameFa = "گول کربن",
            badgeEn = "GOOL",
            badgeFa = "گول",
            descEn = "WireGuard encapsulated inside MASQUE HTTP/2; ideal for Instagram & YouTube",
            descFa = "کپسوله‌سازی وایرگارد داخل مسک؛ عالی برای اینستاگرام و یوتیوب",
            countryCode = "",
            server = "162.159.198.143",
            port = 443,
            extraOutbound = mapOf("scan" to "turbo", "gool_peer" to "162.159.192.1:2408")
        ),
        ProtocolMeta(
            scheme = "drnet-lantern",
            nameEn = "Carbon Radiance",
            nameFa = "رادیانس کربن",
            badgeEn = "RADIANCE",
            badgeFa = "رادیانس",
            descEn = "Carbon Radiance engine with domain fronting to VLESS/Reality",
            descFa = "موتور اختصاصی رادیانس کربن با اتصال مستقیم به سرورهای ضد فیلتر",
            countryCode = "",
            server = "104.16.132.229",
            port = 443,
            extraOutbound = mapOf("engine" to "lantern", "region" to "DE")
        ),
    ) + LANTERN_COUNTRIES.map { (code, en, fa) ->
        ProtocolMeta(
            scheme = "$LANTERN_COUNTRY_PREFIX${code.lowercase()}",
            nameEn = "Radiance $en",
            nameFa = "رادیانس $fa",
            badgeEn = "RADIANCE $code",
            badgeFa = "رادیانس $code",
            descEn = "Lantern Radiance engine pinned to an exit in $en",
            descFa = "موتور رادیانس لنترن با خروجی ثابت در $fa",
            countryCode = code,
            server = "104.16.132.229",
            port = 443,
            extraOutbound = mapOf("engine" to "lantern", "region" to code)
        )
    } + listOf(
        ProtocolMeta(
            scheme = "drnet-argo",
            nameEn = "Carbon Falcon",
            nameFa = "فالکن کربن",
            badgeEn = "FALCON",
            badgeFa = "فالکن",
            descEn = "Carbon public bridge & Falcon handshake with smart Radiance fallback",
            descFa = "سیستم پل‌های کربن و فالکن با سوییچ هوشمند پشتیبان",
            countryCode = "",
            server = "172.67.212.164",
            port = 443,
            extraOutbound = mapOf("engine" to "argo")
        ),
        ProtocolMeta(
            scheme = "drnet-serverless-lead",
            nameEn = "Serverless TLS",
            nameFa = "سرورلس گوگل",
            badgeEn = "TLS LEAD",
            badgeFa = "سرورلس",
            descEn = "Direct serverless DPI bypass via TLS Hello fragmentation & Google DoH",
            descFa = "اتصال مستقیم بدون سرور با خرد کردن بسته‌های TLS و دی‌ان‌اس گوگل",
            countryCode = "",
            server = "8.8.8.8",
            port = 443,
            extraOutbound = mapOf("engine" to "serverless", "shape" to "lead")
        ),
        ProtocolMeta(
            scheme = "drnet-serverless-split",
            nameEn = "SNI Split",
            nameFa = "شکاف دامنه",
            badgeEn = "SNI SPLIT",
            badgeFa = "شکاف SNI",
            descEn = "Direct SNI split bypass with AdGuard encrypted DNS",
            descFa = "عبور مستقیم از فیلترینگ با تکنیک برش نام دامنه و دی‌ان‌اس ادگارد",
            countryCode = "",
            server = "94.140.14.14",
            port = 443,
            extraOutbound = mapOf("engine" to "serverless", "shape" to "sni_split")
        ),
        ProtocolMeta(
            scheme = "drnet-masque-h3",
            nameEn = "MASQUE QUIC",
            nameFa = "مسک کوییک",
            badgeEn = "QUIC H3",
            badgeFa = "کوییک H3",
            descEn = "Cloudflare HTTP/3 QUIC MASQUE tunnel for low-latency broadband",
            descFa = "تونل نسل سوم کلودفلر بر پایهٔ کوییک؛ مناسب اینترنت خانگی و فیبر نوری",
            countryCode = "",
            server = "162.159.198.2",
            port = 443,
            extraOutbound = mapOf("scan" to "turbo", "network" to "h3", "fragment" to true)
        ),
        ProtocolMeta(
            scheme = "drnet-wireguard",
            nameEn = "WireGuard Noise",
            nameFa = "وایرگارد نویز",
            badgeEn = "WARP WG",
            badgeFa = "وایرگارد",
            descEn = "WireGuard with GFW noise injection and thorough endpoint scanner",
            descFa = "پروتکل وایرگارد با تزریق پکت‌های نویز ضد فیلتر و اسکنر عمیق",
            countryCode = "",
            server = "162.159.192.1",
            port = 443,
            extraOutbound = mapOf("scan" to "thorough", "noize" to "gfw", "fragment" to true)
        ),
        ProtocolMeta(
            scheme = "drnet-dns",
            nameEn = "Smart DNS",
            nameFa = "دی‌ان‌اس ضدتحریم",
            badgeEn = "DNS",
            badgeFa = "دی‌ان‌اس",
            descEn = "Configurable anti-sanction & low-ping gaming DNS resolver (Shecan, Electro, Radar, 403, Begzar)",
            descFa = "تغییرگر دی‌ان‌اس ضدتحریم و کاهش پینگ بازی با قابلیت ویرایش (شکن، الکترو، رادار، ۴۰۳، بگذر)",
            countryCode = "",
            server = "178.22.122.100",
            port = 53,
            extraOutbound = mapOf("engine" to "dns", "secondary_dns" to "78.157.42.100")
        )
    )

    private val PROTOCOL_MAP = PROTOCOLS.associateBy { it.scheme.lowercase() }

    val LEGACY_SCHEMES = setOf(
        "sina", "gool", "masque-tcp", "masque_tcp", "masque-h3", "sni-spoof",
        "shroudly", "lantern", "psiphon", "mozilla", "direct", "dns"
    )

    fun isDrNetProtocol(schemeOrName: String?): Boolean {
        if (schemeOrName == null) return false
        val lower = schemeOrName.lowercase().trim()
        return lower.startsWith("drnet-") || PROTOCOL_MAP.containsKey(lower) || lower in LEGACY_SCHEMES
    }

    fun findProtocol(schemeOrName: String?): ProtocolMeta? {
        if (schemeOrName == null) return null
        val lower = schemeOrName.lowercase().trim()
        PROTOCOL_MAP[lower]?.let { return it }
        return PROTOCOLS.firstOrNull {
            it.nameFa == schemeOrName || it.nameEn.equals(schemeOrName, ignoreCase = true)
        }
    }

    fun getLocalizedName(schemeOrName: String?, defaultName: String, isFa: Boolean): String {
        val proto = findProtocol(schemeOrName) ?: findProtocol(defaultName)
        return if (proto != null) {
            if (isFa) proto.nameFa else proto.nameEn
        } else {
            defaultName
        }
    }

    fun getLocalizedBadge(schemeOrName: String?, defaultBadge: String, isFa: Boolean): String {
        val proto = findProtocol(schemeOrName) ?: findProtocol(defaultBadge)
        return if (proto != null) {
            if (isFa) proto.badgeFa else proto.badgeEn
        } else {
            defaultBadge
        }
    }

    fun getLocalizedDescription(schemeOrName: String?, defaultDesc: String, isFa: Boolean): String {
        val proto = findProtocol(schemeOrName) ?: findProtocol(defaultDesc)
        return if (proto != null) {
            if (isFa) proto.descFa else proto.descEn
        } else {
            defaultDesc
        }
    }

    fun defaultNodes(isFa: Boolean = true): List<ParsedNode> {
        return PROTOCOLS.map { proto ->
            val name = if (isFa) proto.nameFa else proto.nameEn
            val badge = if (isFa) proto.badgeFa else proto.badgeEn
            val desc = if (isFa) proto.descFa else proto.descEn
            val outbound = linkedMapOf<String, Any?>().apply {
                put("type", proto.scheme)
                put("server", proto.server)
                put("port", proto.port)
                put("display_protocol", badge)
                putAll(proto.extraOutbound)
            }
            ParsedNode(
                name = name,
                scheme = proto.scheme,
                server = proto.server,
                port = proto.port,
                link = "${proto.scheme}://${proto.server}:${proto.port}",
                outbound = outbound,
                description = desc
            )
        }
    }
}
