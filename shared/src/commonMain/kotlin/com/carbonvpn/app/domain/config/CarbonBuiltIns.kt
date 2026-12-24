package com.carbonvpn.app.domain.config

/**
 * Carbon's built-in servers: its own engines, always present in the server list. Their ids are
 * fixed ("carbon:<scheme>"), so a selection survives restarts and the list can be refreshed when
 * the app adds or renames one.
 */
object CarbonBuiltIns {
    const val ID_PREFIX = "carbon:"

    /** The group the built-ins live in. It has no address, so it is never fetched or emptied. */
    const val SUBSCRIPTION_ID = "carbon"

    fun subscription(): Subscription = Subscription(id = SUBSCRIPTION_ID, name = "Carbon", url = "", serverCount = 0)

    private data class Entry(
        val scheme: String,
        val name: String,
        val label: String,
        val country: String? = null,
        val peer: String = "",
        val secondaryDns: String = "",
    )

    private val ENTRIES: List<Entry> = listOf(
        // Not an engine of its own: connecting picks the full-VPN server with the best ping.
        Entry(AUTO, "Automatic", "Best ping · picked when you connect"),
        Entry("masque-h2", "Turbo", "MASQUE · HTTP/2"),
        // The one exit abroad that asks for nothing: no account, no setup.
        Entry(PSIPHON, "Psiphon", "Free · IP abroad · no account"),
        Entry("masque-py", "Python", "MASQUE · TLS"),
        Entry("mim-h2", "Dual Tunnel", "MASQUE · nested"),
        Entry("gool-h2", "Gool", "WireGuard over MASQUE"),
        Entry("masque-h3", "QUIC", "MASQUE · HTTP/3"),
        Entry("wireguard", "WireGuard", "WireGuard · Noise"),
        // Falcon ran the very same Lantern start as this one and is gone; the country servers pin an exit.
        Entry("lantern", "Lantern", "Lantern · best country"),
        Entry("lantern-de", "Germany", "Lantern", country = "DE"),
        Entry("lantern-nl", "Netherlands", "Lantern", country = "NL"),
        Entry("lantern-se", "Sweden", "Lantern", country = "SE"),
        Entry("lantern-it", "Italy", "Lantern", country = "IT"),
        Entry("lantern-gb", "United Kingdom", "Lantern", country = "GB"),
        Entry("lantern-us", "United States", "Lantern", country = "US"),
        Entry("lantern-ca", "Canada", "Lantern", country = "CA"),
        Entry("lantern-sg", "Singapore", "Lantern", country = "SG"),
        Entry("lantern-jp", "Japan", "Lantern", country = "JP"),
        Entry("lantern-kr", "South Korea", "Lantern", country = "KR"),
        // One row each; CarbonMethods holds their options and its page picks one.
        Entry("dns", "DNS", "", peer = "https://cloudflare-dns.com/dns-query", secondaryDns = "https://doh.opendns.com/dns-query"),
        Entry("serverless-lead", "Serverless", ""),
        Entry("sni-decoy", "SNI Spoof", "", peer = "chatgpt.com"),
        // Mozilla: Mozilla's servers through the Foxy relay. The peer is "country/city";
        // a blank peer takes the saved choice.
        Entry("foxy", "Mozilla Auto", "Mozilla · fastest city", peer = ""),
        // Last, so it sits right above Mozilla's own cities.
        Entry(MOZILLA_MASQUE, "Mozilla MASQUE", "Mozilla · MASQUE · all ports"),
    )

    /** What the engines' names began with before; saved servers and backups may still have it. */
    private const val OLD_ENGINE = "drnet-"

    fun currentId(id: String): String =
        if (id.startsWith(ID_PREFIX + OLD_ENGINE)) ID_PREFIX + id.removePrefix(ID_PREFIX + OLD_ENGINE) else id

    /** [profile] with today's engine names; everything the user has on it stays. */
    fun current(profile: VpnProfile): VpnProfile {
        val settings = profile.carbonSettings()
        if (settings == null || !settings.protocol.startsWith(OLD_ENGINE) && currentId(profile.id) == profile.id) return profile
        return profile.copy(
            id = currentId(profile.id),
            address = profile.address.removePrefix(OLD_ENGINE),
            source = ProfileSource.Carbon(settings.copy(protocol = settings.protocol.removePrefix(OLD_ENGINE))),
        )
    }

    fun isBuiltIn(profile: VpnProfile): Boolean = profile.id.startsWith(ID_PREFIX)

    const val AUTO = "auto"

    /**
     * Cloudflare's MASQUE tunnel dialled through Mozilla's proxy. Mozilla alone carries five ports;
     * inside this every port and all UDP work, for one more hop. Needs Mozilla over HTTP/3.
     */
    const val MOZILLA_MASQUE = "masque-mozilla"
    /** Psiphon carried inside Turbo: its own servers are blocked on most of Iran's lines. */
    const val PSIPHON = "psiphon-turbo"

    /** Servers that need the Mozilla account: its cities and the tunnel through them. */
    fun needsMozilla(profile: VpnProfile): Boolean =
        profile.carbonSettings()?.protocol.let { it == "foxy" || it == MOZILLA_MASQUE }
    const val AUTO_ID = ID_PREFIX + AUTO

    fun isAuto(profile: VpnProfile): Boolean = profile.carbonSettings()?.protocol == AUTO

    /**
     * Engines that reach blocked sites without a new address: Serverless, SNI Spoof and DNS. Sites still see your own IP.
     */
    fun keepsIp(profile: VpnProfile): Boolean = profile.carbonSettings()?.protocol?.let { p ->
        p.startsWith("serverless") || p.startsWith("sni-decoy") || p == "dns"
    } == true

    /**
     * What Automatic connects to: the best-pinged server among [profiles] that changes the IP
     * (Carbon's engines and Global cities), else Turbo.
     */
    fun pickAuto(profiles: List<VpnProfile>): VpnProfile? =
        profiles.filter { it.isCarbon && !isAuto(it) && !keepsIp(it) && it.carbonSettings()?.protocol != MOZILLA_MASQUE && (it.lastPingMs ?: 0) > 0 }
            .minByOrNull { it.lastPingMs!! }
            ?: profiles.firstOrNull { it.id == ID_PREFIX + "masque-h2" }

    /**
     * The list order: Automatic, then pinned servers, then by ping (fastest first), then the
     * untested ones, and timeouts last; ties keep their order.
     */
    fun listOrder(profiles: List<VpnProfile>): List<VpnProfile> = profiles.withIndex().sortedWith(
        compareBy<IndexedValue<VpnProfile>>(
            { if (isAuto(it.value)) 0 else if (it.value.pinned) 1 else 2 },
            { when { (it.value.lastPingMs ?: 0) > 0 -> 0; it.value.lastPingMs == null -> 1; else -> 2 } },
            { it.value.lastPingMs?.takeIf { ms -> ms > 0 } ?: Int.MAX_VALUE },
            { it.index },
        )
    ).map { it.value }

    /** Ids of Mozilla's servers, which come from Mozilla's list rather than [ENTRIES]. */
    const val FOXY_PREFIX = ID_PREFIX + "foxy-"

    /** One Mozilla city, as Mozilla lists it. */
    data class FoxyCity(
        val countryCode: String,
        val countryName: String,
        val cityCode: String,
        val cityName: String,
        val isAnycast: Boolean = false,
    )

    /** Mozilla's servers, one per city, after the built-ins. */
    fun foxyProfiles(cities: List<FoxyCity>, addedAt: Long): List<VpnProfile> {
        // Treat Mozilla's Anycast catch-all entries (e.g. "CatchAll Anycast" tagged as US) as
        // auto-pick rather than real country exits, since they route to the nearest Fastly PoP.
        fun isAutoPick(c: FoxyCity): Boolean =
            c.countryCode.length != 2 ||
                c.isAnycast ||
                c.countryName.contains("CatchAll", ignoreCase = true) ||
                c.countryName.contains("Anycast", ignoreCase = true)

        // Mozilla names most cities after their country ("Italy"), and real duplicate countries
        // get numbered so each entry stays distinct.
        val perCountry = cities.filterNot(::isAutoPick).groupBy { it.countryCode.lowercase() }
        return cities.mapIndexed { index, c ->
            val cc = c.countryCode.lowercase()
            val autoPick = isAutoPick(c)
            val real = !autoPick
            val base = when {
                c.countryCode.length != 2 -> c.cityName.replace("Recomended", "Recommended").trim().ifBlank { c.countryName }
                autoPick -> "Anycast (Nearest)"
                else -> c.countryName.trim()
            }
            val siblings = if (real) perCountry[cc].orEmpty() else emptyList()
            val name = if (real && siblings.size > 1) "$base ${siblings.indexOf(c) + 1}" else base
            VpnProfile(
                id = FOXY_PREFIX + cc + "-" + c.cityCode.lowercase(),
                name = name,
                protocol = "CARBON",
                address = "foxy",
                port = 0,
                transportLabel = if (real) "Mozilla" else "Mozilla · auto pick",
                source = ProfileSource.Carbon(CarbonEngineProfile("foxy", cc + "/" + c.cityCode, "")),
                addedAt = addedAt - ENTRIES.size - index,
                countryCode = if (real) c.countryCode.uppercase().let { if (it == "UK") "GB" else it } else null,
                subscriptionId = SUBSCRIPTION_ID,
            )
        }
    }

    /** Carbon 3's emoji for each engine. */
    private val EMOJI = mapOf(
        "masque-h2" to "⚡", "masque-py" to "🐍", "mim-h2" to "🔄", "gool-h2" to "🌐",
        "masque-h3" to "🛰️", "wireguard" to "🛡️", "argo" to "🦅", "lantern" to "💫",
        "serverless-lead" to "☁️", "dns" to "📡", "sni-decoy" to "🎭",
        "foxy" to "🦊", MOZILLA_MASQUE to "🎯", AUTO to "✨",
    )

    /** The emoji a server row shows: the country's flag when it has one, else its engine's. */
    fun emojiOf(profile: VpnProfile, withFlag: Boolean = true): String? {
        val country = if (withFlag) ProfileCountry.of(profile) else null
        if (country != null && country.length == 2 && country.all { it in 'A'..'Z' }) {
            return country.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
        }
        return profile.carbonSettings()?.protocol?.let { EMOJI[it] }
    }

    private val COUNTRY_FA = mapOf(
        "AE" to "امارات",
        "AR" to "آرژانتین",
        "AT" to "اتریش",
        "AU" to "استرالیا",
        "BE" to "بلژیک",
        "BG" to "بلغارستان",
        "BR" to "برزیل",
        "CA" to "کانادا",
        "CH" to "سوئیس",
        "CL" to "شیلی",
        "CO" to "کلمبیا",
        "CZ" to "جمهوری چک",
        "DE" to "آلمان",
        "DK" to "دانمارک",
        "ES" to "اسپانیا",
        "FI" to "فنلاند",
        "FR" to "فرانسه",
        "GB" to "بریتانیا",
        "GH" to "غنا",
        "GR" to "یونان",
        "HK" to "هنگ‌کنگ",
        "HU" to "مجارستان",
        "IE" to "ایرلند",
        "IN" to "هند",
        "IT" to "ایتالیا",
        "JP" to "ژاپن",
        "KR" to "کره جنوبی",
        "MX" to "مکزیک",
        "MY" to "مالزی",
        "NL" to "هلند",
        "NO" to "نروژ",
        "NZ" to "نیوزیلند",
        "PE" to "پرو",
        "PH" to "فیلیپین",
        "PL" to "لهستان",
        "PT" to "پرتغال",
        "RO" to "رومانی",
        "SE" to "سوئد",
        "SG" to "سنگاپور",
        "TH" to "تایلند",
        "TR" to "ترکیه",
        "UA" to "اوکراین",
        "UK" to "بریتانیا",
        "US" to "آمریکا",
        "ZA" to "آفریقای جنوبی",
    )

    private val BUILTIN_NAME_FA = mapOf(
        ID_PREFIX + AUTO to "خودکار",
        ID_PREFIX + "masque-h2" to "توربو",
        ID_PREFIX + PSIPHON to "سایفون",
        ID_PREFIX + "masque-py" to "پایتون",
        ID_PREFIX + "mim-h2" to "تونل دوگانه",
        ID_PREFIX + "gool-h2" to "گول",
        ID_PREFIX + "masque-h3" to "کوئیک",
        ID_PREFIX + "wireguard" to "وایرگارد",
        ID_PREFIX + "lantern" to "لنترن",
        ID_PREFIX + "serverless-lead" to "سرورلس",
        ID_PREFIX + "sni-decoy" to "اسپوف SNI",
        ID_PREFIX + "dns" to "DNS",
        ID_PREFIX + "foxy" to "موزیلا خودکار",
        ID_PREFIX + MOZILLA_MASQUE to "مسک موزیلا",
    )

    private val BUILTIN_LABEL_FA = mapOf(
        ID_PREFIX + AUTO to "بهترین پینگ هنگام اتصال",
        ID_PREFIX + "masque-h2" to "MASQUE · HTTP/2",
        ID_PREFIX + PSIPHON to "رایگان · آی‌پی خارج · بدون حساب",
        ID_PREFIX + "masque-py" to "MASQUE · TLS",
        ID_PREFIX + "mim-h2" to "MASQUE · تو در تو",
        ID_PREFIX + "gool-h2" to "وایرگارد روی MASQUE",
        ID_PREFIX + "masque-h3" to "MASQUE · HTTP/3",
        ID_PREFIX + "wireguard" to "WireGuard · Noise",
        ID_PREFIX + "lantern" to "لنترن · بهترین کشور",
        ID_PREFIX + "foxy" to "موزیلا · سریع‌ترین شهر",
        ID_PREFIX + MOZILLA_MASQUE to "موزیلا · مسک · همهٔ پورت‌ها",
    )

    /** Localized display name for built-in Carbon and Mozilla servers; leaves user profiles unchanged. */
    fun displayName(profile: VpnProfile, fa: Boolean): String {
        if (!fa || !isBuiltIn(profile)) return profile.name
        BUILTIN_NAME_FA[profile.id]?.let { return it }
        when (profile.name) {
            "Anycast (Nearest)" -> return "انی‌کست (نزدیک‌ترین)"
            "Recommended" -> return "پیشنهادی"
            "Nearest hub" -> return "نزدیک‌ترین هاب"
        }
        val code = profile.countryCode?.trim()?.uppercase()
        if (code != null) {
            COUNTRY_FA[code]?.let { localized ->
                val suffix = Regex(" (\\d+)$").find(profile.name)?.groupValues?.get(1)
                return if (suffix != null) "$localized $suffix" else localized
            }
        }
        return profile.name
    }

    /** The same for a session, which is known by its server's stored name only. */
    fun displayName(stored: String, profiles: List<VpnProfile>, fa: Boolean): String =
        if (!fa) stored else profiles.firstOrNull { isBuiltIn(it) && it.name == stored }?.let { displayName(it, true) } ?: stored

    /** Localized transport subtitle for built-in Carbon and Mozilla servers. */
    fun displayLabel(profile: VpnProfile, fa: Boolean): String {
        val method = CarbonMethods.kindOf(profile)
        if (method != null) profile.carbonSettings()?.let { return CarbonMethods.label(method, it, fa) }
        if (!fa || !isBuiltIn(profile)) return profile.transportLabel
        BUILTIN_LABEL_FA[profile.id]?.let { return it }
        val raw = profile.transportLabel
        return when {
            raw == "Mozilla" -> "موزیلا"
            raw == "Mozilla · auto pick" -> "موزیلا · انتخاب خودکار"
            raw == "Lantern" -> "لنترن"
            else -> raw
        }
    }

    /** Lantern's engine is made for 64-bit ARM only; other phones must not be offered its servers. */
    @kotlin.concurrent.Volatile var hasLantern: Boolean = true

    /** The server that comes out abroad and asks for nothing: Lantern picks its country, Psiphon where Lantern has no engine. */
    fun freeAbroad(): String = ID_PREFIX + if (hasLantern) "lantern" else PSIPHON

    fun profiles(addedAt: Long): List<VpnProfile> = ENTRIES.filter { hasLantern || !it.scheme.startsWith("lantern") }.mapIndexed { index, entry ->
        VpnProfile(
            id = ID_PREFIX + entry.scheme,
            name = entry.name,
            protocol = "CARBON",
            address = entry.scheme,
            port = 0,
            transportLabel = entry.label,
            source = ProfileSource.Carbon(CarbonEngineProfile(
                if (entry.scheme.startsWith("foxy")) "foxy" else entry.scheme, entry.peer, entry.secondaryDns)),
            // Older "added" times keep the built-ins in their own order below anything imported.
            addedAt = addedAt - index,
            countryCode = entry.country,
            subscriptionId = SUBSCRIPTION_ID,
        ).let { p -> CarbonMethods.kindOf(p)?.let { withMethod(p, it, p.carbonSettings()!!) } ?: p }
    }

    /** [profile], a [CarbonMethods] server, set to [settings]. */
    fun withMethod(profile: VpnProfile, kind: CarbonMethods.Kind, settings: CarbonEngineProfile): VpnProfile =
        profile.copy(source = ProfileSource.Carbon(settings), transportLabel = CarbonMethods.label(kind, settings, fa = false))

    /**
     * [current] with every built-in present and up to date; the user's own servers, and a
     * built-in's ping and traffic counters, are kept.
     */
    fun merge(current: List<VpnProfile>, now: Long): List<VpnProfile> {
        val fresh = profiles(now).associateBy { it.id }
        val byId = current.associateBy { it.id }
        val updated = current.mapNotNull { profile ->
            // The nine fixed Global countries of the first build gave way to Mozilla's full list.
            if (Regex("^carbon:foxy-[a-z]{2}$").matches(profile.id)) return@mapNotNull null
            if (!isBuiltIn(profile) || profile.id.startsWith(FOXY_PREFIX)) return@mapNotNull profile
            val latest = fresh[profile.id] ?: return@mapNotNull null
            // DNS, Serverless and SNI Spoof keep the option chosen on their page.
            val method = CarbonMethods.kindOf(latest)
            val settings = profile.carbonSettings()
            val kept = if (method != null && settings != null) withMethod(latest, method, settings) else latest
            kept.copy(lastPingMs = profile.lastPingMs, pinned = profile.pinned,
                bytesDown = profile.bytesDown, bytesUp = profile.bytesUp)
        }
        // A server new in this version goes where a new install shows it, not below everything else.
        val order = fresh.keys.toList()
        val all = updated.toMutableList()
        fresh.values.filter { it.id !in byId }.forEach { added ->
            val before = order.take(order.indexOf(added.id)).toSet()
            val at = all.indexOfLast { it.id in before }
            all.add(if (at >= 0) at + 1 else all.size, added)
        }
        return all
    }
}
