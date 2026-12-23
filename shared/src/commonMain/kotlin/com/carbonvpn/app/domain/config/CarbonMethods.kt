package com.carbonvpn.app.domain.config

/**
 * The three servers that open sites without a new address: DNS, Serverless and SNI Spoof. Each is
 * one row in the server list with a page of its own, where one of its [Option]s, or the user's own
 * value, is chosen. The choice is the profile's [CarbonEngineProfile]; its id never changes.
 */
object CarbonMethods {
    enum class Kind(val scheme: String) {
        Dns("dns"),
        Serverless("serverless-lead"),
        Spoof("sni-decoy");

        val id: String get() = CarbonBuiltIns.ID_PREFIX + scheme
        /** Where the user's own DNS or name is kept while another option is chosen. */
        val customKey: String get() = "carbon_method_custom_$scheme"
    }

    enum class Group { Encrypted, Plain, Main }

    data class Option(
        val name: String,
        val nameFa: String,
        /** Short technical part, written left to right in both languages. */
        val tech: String,
        val about: String,
        val aboutFa: String,
        val settings: CarbonEngineProfile,
        val group: Group = Group.Main,
    )

    private const val CLOUDFLARE = "https://cloudflare-dns.com/dns-query"
    private const val OPENDNS = "https://doh.opendns.com/dns-query"
    private fun dns(primary: String, secondary: String) = CarbonEngineProfile(Kind.Dns.scheme, primary, secondary)
    private fun spoof(name: String) = CarbonEngineProfile(Kind.Spoof.scheme, name)

    private val DNS = listOf(
        Option("Cloudflare", "کلادفلر", "cloudflare-dns.com", "Fast, no filtering", "سریع و بدون فیلتر",
            dns(CLOUDFLARE, OPENDNS), Group.Encrypted),
        Option("Cloudflare Security", "کلادفلر امن", "security.cloudflare-dns.com", "Blocks malware sites", "سایت‌های آلوده را می‌بندد",
            dns("https://security.cloudflare-dns.com/dns-query", CLOUDFLARE), Group.Encrypted),
        Option("OpenDNS", "اوپن دی‌ان‌اس", "doh.opendns.com", "Cisco's resolver", "سرویس شرکت سیسکو",
            dns(OPENDNS, CLOUDFLARE), Group.Encrypted),
        Option("Google", "گوگل", "dns.google", "Blocked on some networks", "روی بعضی شبکه‌ها بسته است",
            dns("https://dns.google/dns-query", CLOUDFLARE), Group.Encrypted),
        Option("AdGuard", "ادگارد", "dns.adguard-dns.com", "Blocks ads; closed on some networks", "تبلیغ را می‌بندد؛ روی بعضی شبکه‌ها بسته است",
            dns("https://dns.adguard-dns.com/dns-query", CLOUDFLARE), Group.Encrypted),
        Option("Shecan", "شکن", "178.22.122.100", "Made for sanctioned sites", "برای سایت‌های تحریمی",
            dns("178.22.122.100", "78.157.42.100"), Group.Plain),
        Option("Electro", "الکترو", "78.157.42.100", "Made for games and sanctioned sites", "برای بازی و سایت‌های تحریمی",
            dns("78.157.42.100", "178.22.122.100"), Group.Plain),
        Option("Cloudflare", "کلادفلر", "1.1.1.1", "The same service without encryption", "همان سرویس، بدون رمز",
            dns("1.1.1.1", "8.8.8.8"), Group.Plain),
        Option("Google", "گوگل", "8.8.8.8", "Works almost everywhere", "تقریباً همه‌جا جواب می‌دهد",
            dns("8.8.8.8", "1.1.1.1"), Group.Plain),
    )

    private val SERVERLESS = listOf(
        Option("Fragment A", "تکه‌تکه الف", "TLS", "Cuts the first packet into small pieces", "بستهٔ اول را ریز می‌کند",
            CarbonEngineProfile("serverless-lead")),
        Option("Fragment B", "تکه‌تکه ب", "TLS", "Other piece sizes, for stricter filters", "اندازه‌های دیگر، برای فیلتر سخت‌تر",
            CarbonEngineProfile("serverless-fragb")),
        Option("Out of band", "خارج از باند", "OOB", "Hides a byte the filter trips over", "یک بایت پنهان که فیلتر را گمراه می‌کند",
            CarbonEngineProfile("serverless-oob")),
        Option("SNI split", "تفکیک SNI", "SNI", "Breaks the site's name across packets", "نام سایت را بین چند بسته می‌شکند",
            CarbonEngineProfile("serverless-split")),
    )

    private val SPOOF = listOf(
        Option("ChatGPT", "چت‌جی‌پی‌تی", "chatgpt.com", "", "", spoof("chatgpt.com")),
        Option("Google", "گوگل", "www.google.com", "", "", spoof("www.google.com")),
        Option("Speedtest", "اسپیدتست", "www.speedtest.net", "", "", spoof("www.speedtest.net")),
        Option("Cloudflare", "کلادفلر", "www.cloudflare.com", "", "", spoof("www.cloudflare.com")),
        Option("Microsoft", "مایکروسافت", "www.microsoft.com", "", "", spoof("www.microsoft.com")),
        Option("Digikala", "دیجی‌کالا", "www.digikala.com", "", "", spoof("www.digikala.com")),
    )

    fun options(kind: Kind): List<Option> = when (kind) {
        Kind.Dns -> DNS
        Kind.Serverless -> SERVERLESS
        Kind.Spoof -> SPOOF
    }

    fun kindOf(profile: VpnProfile): Kind? = Kind.entries.firstOrNull { it.id == profile.id }

    fun optionOf(kind: Kind, settings: CarbonEngineProfile): Option? =
        options(kind).firstOrNull { it.settings.protocol == settings.protocol && it.settings.peer == settings.peer }

    /** The engine settings for the user's own [value], or null when it is not a usable one. */
    fun custom(kind: Kind, value: String): CarbonEngineProfile? {
        val v = value.trim()
        return when (kind) {
            Kind.Dns -> when {
                v.startsWith("https://", ignoreCase = true) && isHost(v.substring(8).substringBefore('/').substringBefore(':')) ->
                    dns(if ('/' in v.substring(8)) v else "$v/dns-query", "")
                isIp(v) -> dns(v, "")
                else -> null
            }
            Kind.Spoof -> v.lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/')
                .takeIf { isHost(it) && !isIp(it) }?.let { spoof(it) }
            Kind.Serverless -> null
        }
    }

    private fun isIp(v: String): Boolean =
        v.split('.').let { p -> p.size == 4 && p.all { it.toIntOrNull() in 0..255 } } ||
            (v.count { it == ':' } >= 2 && v.all { it in "0123456789abcdefABCDEF:" })

    private fun isHost(v: String): Boolean =
        v.length <= 253 && '.' in v && v.split('.').all { l -> l.isNotEmpty() && l.length <= 63 && l.all { it.isLetterOrDigit() && it.code < 128 || it == '-' } }

    /** What the server row says under its name: the option in use. */
    fun label(kind: Kind, settings: CarbonEngineProfile, fa: Boolean): String {
        val option = optionOf(kind, settings)
        val tech = ltr(option?.tech ?: settings.peer.removePrefix("https://").substringBefore('/'), fa)
        val name = option?.let { if (fa) it.nameFa else it.name } ?: if (fa) "دلخواه" else "Custom"
        return if (kind == Kind.Serverless) name else "$name · $tech"
    }

    fun ltr(text: String, fa: Boolean): String = if (fa) "\u2066$text\u2069" else text

    /**
     * Older versions listed every option as its own server. The settings of a chosen one, from
     * the [saved] list, so the choice moves to the family's row.
     */
    fun movedFrom(id: String, saved: List<VpnProfile>): Pair<Kind, CarbonEngineProfile>? {
        val scheme = id.removePrefix(CarbonBuiltIns.ID_PREFIX)
        val kind = when {
            Kind.entries.any { it.id == id } -> return null
            scheme.startsWith("serverless-") -> Kind.Serverless
            scheme.startsWith("sni-decoy-") -> Kind.Spoof
            else -> return null
        }
        val old = saved.firstOrNull { it.id == id }?.carbonSettings() ?: return null
        return kind to if (kind == Kind.Spoof) (custom(kind, old.peer) ?: SPOOF.first().settings) else CarbonEngineProfile(old.protocol)
    }
}
