package com.lumen.ui.screens

import java.text.Normalizer
import java.util.Locale

/**
 * Formats Mozilla VPN (Foxy) server names cleanly in Persian and English without
 * raw country-code prefixes, "city 1" stubs, or duplicate country/city tokens.
 */
object MozillaNodeNaming {
    private val DIACRITICS = Regex("\\p{Mn}+")
    private val STATE_SUFFIX = Regex(",\\s*[A-Za-z]{2,3}$")
    private val COUNTRY_CODE_TOKEN = Regex("^[A-Za-z]{2}$")

    private val FA_COUNTRIES = mapOf(
        "AL" to "آلبانی",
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
        "CY" to "قبرس",
        "CZ" to "چک",
        "DE" to "آلمان",
        "DK" to "دانمارک",
        "EE" to "استونی",
        "ES" to "اسپانیا",
        "FI" to "فنلاند",
        "FR" to "فرانسه",
        "GB" to "انگلستان",
        "UK" to "انگلستان",
        "GR" to "یونان",
        "HK" to "هنگ‌کنگ",
        "HR" to "کرواسی",
        "HU" to "مجارستان",
        "ID" to "اندونزی",
        "IE" to "ایرلند",
        "IL" to "اسرائیل",
        "IN" to "هند",
        "IT" to "ایتالیا",
        "JP" to "ژاپن",
        "KR" to "کره جنوبی",
        "LU" to "لوکزامبورگ",
        "LV" to "لتونی",
        "MD" to "مولداوی",
        "MK" to "مقدونیه",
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
        "RS" to "صربستان",
        "SE" to "سوئد",
        "SG" to "سنگاپور",
        "SI" to "اسلوونی",
        "SK" to "اسلواکی",
        "TH" to "تایلند",
        "TR" to "ترکیه",
        "TW" to "تایوان",
        "UA" to "اوکراین",
        "US" to "آمریکا",
        "ZA" to "آفریقای جنوبی"
    )

    private val EN_COUNTRIES = mapOf(
        "GB" to "United Kingdom",
        "UK" to "United Kingdom",
        "US" to "United States",
        "CZ" to "Czechia",
        "KR" to "South Korea",
        "ZA" to "South Africa",
        "AE" to "UAE"
    )

    // Canonical lowercase normalized English key -> (English display, Persian display)
    private val CITIES: Map<String, Pair<String, String>> = mapOf(
        "adelaide" to ("Adelaide" to "آدلاید"),
        "amsterdam" to ("Amsterdam" to "آمستردام"),
        "ashburn" to ("Ashburn" to "اشبرن"),
        "athens" to ("Athens" to "آتن"),
        "atlanta" to ("Atlanta" to "آتلانتا"),
        "auckland" to ("Auckland" to "اوکلند"),
        "bangkok" to ("Bangkok" to "بانکوک"),
        "barcelona" to ("Barcelona" to "بارسلونا"),
        "belgrade" to ("Belgrade" to "بلگراد"),
        "berlin" to ("Berlin" to "برلین"),
        "bogota" to ("Bogota" to "بوگوتا"),
        "bordeaux" to ("Bordeaux" to "بوردو"),
        "boston" to ("Boston" to "بوستون"),
        "bratislava" to ("Bratislava" to "براتیسلاوا"),
        "brisbane" to ("Brisbane" to "بریزبن"),
        "brussels" to ("Brussels" to "بروکسل"),
        "bucharest" to ("Bucharest" to "بخارست"),
        "budapest" to ("Budapest" to "بوداپست"),
        "buenos aires" to ("Buenos Aires" to "بوئنوس آیرس"),
        "calgary" to ("Calgary" to "کلگری"),
        "chicago" to ("Chicago" to "شیکاگو"),
        "chisinau" to ("Chisinau" to "کیشیناو"),
        "copenhagen" to ("Copenhagen" to "کپنهاگ"),
        "dallas" to ("Dallas" to "دالاس"),
        "denver" to ("Denver" to "دنور"),
        "detroit" to ("Detroit" to "دیترویت"),
        "dublin" to ("Dublin" to "دوبلین"),
        "dusseldorf" to ("Dusseldorf" to "دوسلدورف"),
        "fortaleza" to ("Fortaleza" to "فورتالزا"),
        "frankfurt" to ("Frankfurt" to "فرانکفورت"),
        "glasgow" to ("Glasgow" to "گلاسگو"),
        "gothenburg" to ("Gothenburg" to "گوتنبرگ"),
        "helsinki" to ("Helsinki" to "هلسینکی"),
        "hong kong" to ("Hong Kong" to "هنگ‌کنگ"),
        "houston" to ("Houston" to "هیوستون"),
        "istanbul" to ("Istanbul" to "استانبول"),
        "jakarta" to ("Jakarta" to "جاکارتا"),
        "johannesburg" to ("Johannesburg" to "ژوهانسبورگ"),
        "kuala lumpur" to ("Kuala Lumpur" to "کوالالامپور"),
        "kyiv" to ("Kyiv" to "کی‌یف"),
        "lima" to ("Lima" to "لیما"),
        "lisbon" to ("Lisbon" to "لیسبون"),
        "ljubljana" to ("Ljubljana" to "لیوبلیانا"),
        "london" to ("London" to "لندن"),
        "los angeles" to ("Los Angeles" to "لس‌آنجلس"),
        "louisville" to ("Louisville" to "لویی‌ویل"),
        "luxembourg" to ("Luxembourg" to "لوکزامبورگ"),
        "madrid" to ("Madrid" to "مادرید"),
        "malmo" to ("Malmo" to "مالمو"),
        "manchester" to ("Manchester" to "منچستر"),
        "manila" to ("Manila" to "مانیل"),
        "marseille" to ("Marseille" to "مارسی"),
        "mcallen" to ("McAllen" to "مک‌آلن"),
        "melbourne" to ("Melbourne" to "ملبورن"),
        "mexico city" to ("Mexico City" to "مکزیکوسیتی"),
        "miami" to ("Miami" to "میامی"),
        "milan" to ("Milan" to "میلان"),
        "montreal" to ("Montreal" to "مونترال"),
        "munich" to ("Munich" to "مونیخ"),
        "new york" to ("New York" to "نیویورک"),
        "nicosia" to ("Nicosia" to "نیکوزیا"),
        "osaka" to ("Osaka" to "اوساکا"),
        "oslo" to ("Oslo" to "اسلو"),
        "palermo" to ("Palermo" to "پالرمو"),
        "paris" to ("Paris" to "پاریس"),
        "perth" to ("Perth" to "پرت"),
        "phoenix" to ("Phoenix" to "فینیکس"),
        "prague" to ("Prague" to "پراگ"),
        "queretaro" to ("Queretaro" to "کرتارو"),
        "raleigh" to ("Raleigh" to "رالی"),
        "riga" to ("Riga" to "ریگا"),
        "rio de janeiro" to ("Rio de Janeiro" to "ریودوژانیرو"),
        "rome" to ("Rome" to "رم"),
        "salt lake city" to ("Salt Lake City" to "سالت‌لیک‌سیتی"),
        "san jose" to ("San Jose" to "سن‌خوزه"),
        "santiago" to ("Santiago" to "سانتیاگو"),
        "sao paulo" to ("Sao Paulo" to "سائوپائولو"),
        "seattle" to ("Seattle" to "سیاتل"),
        "secaucus" to ("Secaucus" to "سیکاوکوس"),
        "seoul" to ("Seoul" to "سئول"),
        "singapore" to ("Singapore" to "سنگاپور"),
        "skopje" to ("Skopje" to "اسکوپیه"),
        "sofia" to ("Sofia" to "صوفیه"),
        "stavanger" to ("Stavanger" to "استاوانگر"),
        "stockholm" to ("Stockholm" to "استکهلم"),
        "sydney" to ("Sydney" to "سیدنی"),
        "tallinn" to ("Tallinn" to "تالین"),
        "tbilisi" to ("Tbilisi" to "تفلیس"),
        "tel aviv" to ("Tel Aviv" to "تل‌آویو"),
        "tirana" to ("Tirana" to "تیرانا"),
        "tokyo" to ("Tokyo" to "توکیو"),
        "toronto" to ("Toronto" to "تورنتو"),
        "valencia" to ("Valencia" to "والنسیا"),
        "vancouver" to ("Vancouver" to "ونکوور"),
        "vienna" to ("Vienna" to "وین"),
        "vilnius" to ("Vilnius" to "ویلنیوس"),
        "warsaw" to ("Warsaw" to "ورشو"),
        "washington" to ("Washington" to "واشنگتن"),
        "zagreb" to ("Zagreb" to "زاگرب"),
        "zurich" to ("Zurich" to "زوریخ")
    )

    private val FA_TO_EN_CITY: Map<String, String> = CITIES.values.associate { (en, fa) -> fa to en }

    // Mozilla / Mullvad IATA-style city codes when a name only carried an airport code.
    private val CITY_CODE_TO_KEY = mapOf(
        "ams" to "amsterdam", "arn" to "stockholm", "ath" to "athens", "atl" to "atlanta",
        "ber" to "berlin", "bkk" to "bangkok", "bne" to "brisbane", "bog" to "bogota",
        "bos" to "boston", "bru" to "brussels", "bts" to "bratislava", "bud" to "budapest",
        "bue" to "buenos aires", "chi" to "chicago", "cph" to "copenhagen", "dal" to "dallas",
        "den" to "denver", "dfw" to "dallas", "dub" to "dublin", "dus" to "dusseldorf",
        "fra" to "frankfurt", "got" to "gothenburg", "hel" to "helsinki", "hkg" to "hong kong",
        "iad" to "ashburn", "ist" to "istanbul", "jnb" to "johannesburg", "kul" to "kuala lumpur",
        "lax" to "los angeles", "lim" to "lima", "lis" to "lisbon", "lju" to "ljubljana",
        "lon" to "london", "lux" to "luxembourg", "mad" to "madrid", "man" to "manchester",
        "mel" to "melbourne", "mex" to "mexico city", "mia" to "miami", "mil" to "milan",
        "mma" to "malmo", "mrs" to "marseille", "mtr" to "montreal", "muc" to "munich",
        "nyc" to "new york", "ord" to "chicago", "osa" to "osaka", "osl" to "oslo",
        "par" to "paris", "per" to "perth", "phx" to "phoenix", "pmo" to "palermo",
        "prg" to "prague", "qro" to "queretaro", "rdu" to "raleigh", "rix" to "riga",
        "rom" to "rome", "sao" to "sao paulo", "scl" to "santiago", "sea" to "seattle",
        "sel" to "seoul", "sin" to "singapore", "sjc" to "san jose", "slc" to "salt lake city",
        "sof" to "sofia", "sto" to "stockholm", "svg" to "stavanger", "syd" to "sydney",
        "tia" to "tirana", "tll" to "tallinn", "tlv" to "tel aviv", "tor" to "toronto",
        "tyo" to "tokyo", "van" to "vancouver", "vie" to "vienna", "vlc" to "valencia",
        "vno" to "vilnius", "waw" to "warsaw", "yyc" to "calgary", "yyz" to "toronto",
        "zag" to "zagreb", "zrh" to "zurich"
    )

    fun isMozillaNode(node: NodeUiModel): Boolean =
        node.protocol.equals("foxy", ignoreCase = true) ||
            node.id.startsWith("foxy:") ||
            node.displayProtocol.equals("CARBON", ignoreCase = true) ||
            node.displayProtocol.equals("MOZILLA", ignoreCase = true) ||
            node.displayProtocol.equals("FOXY", ignoreCase = true) ||
            node.name.trim().let {
                it.startsWith("Carbon ·", ignoreCase = true) ||
                    it.startsWith("Mozilla", ignoreCase = true) ||
                    it.startsWith("موزیلا")
            }

    fun format(id: String, rawName: String, countryCode: String, isFa: Boolean): String {
        val trimmed = rawName.trim()
        val idParts = if (id.startsWith("foxy:")) id.removePrefix("foxy:").split(':') else emptyList()
        val cityCode = idParts.getOrNull(1)?.trim()?.lowercase(Locale.US).orEmpty()
        val resolvedCc = countryCode.trim()
            .ifBlank { idParts.firstOrNull().orEmpty() }
            .ifBlank { extractCountryCodeFromTokens(trimmed) }
            .uppercase(Locale.US)
            .let { if (it == "UK") "GB" else it }

        if (id == "foxy:auto" ||
            cityCode == "auto" ||
            trimmed.equals("Carbon · Auto", ignoreCase = true) ||
            trimmed.equals("Mozilla Auto", ignoreCase = true) ||
            trimmed.equals("Mozilla Auto · Best Server", ignoreCase = true) ||
            trimmed.startsWith("موزیلا خودکار") ||
            trimmed.equals("بهترین سرور", ignoreCase = true) ||
            trimmed.equals("Best Server", ignoreCase = true)
        ) {
            return if (isFa) "بهترین سرور" else "Best Server"
        }

        val countryName = countryDisplayName(resolvedCc, isFa)
        return if (countryName.isNotBlank()) countryName else if (isFa) "کربن" else "Carbon"
    }

    fun searchKeywords(node: NodeUiModel): String {
        val fa = format(node.id, node.name, node.countryCode, isFa = true)
        val en = format(node.id, node.name, node.countryCode, isFa = false)
        return "$fa $en carbon کربن ${node.countryCode}"
    }

    private fun countryDisplayName(cc: String, isFa: Boolean): String {
        if (cc.length != 2) return ""
        return if (isFa) {
            FA_COUNTRIES[cc]
                ?: Locale("", cc).getDisplayCountry(Locale("fa"))
                    .takeIf { it.isNotBlank() && !it.equals(cc, ignoreCase = true) }
                ?: EN_COUNTRIES[cc]
                ?: Locale("", cc).getDisplayCountry(Locale.ENGLISH)
        } else {
            EN_COUNTRIES[cc]
                ?: Locale("", cc).getDisplayCountry(Locale.ENGLISH)
                    .takeIf { it.isNotBlank() && !it.equals(cc, ignoreCase = true) }
                ?: cc
        }
    }

    private fun extractCountryCodeFromTokens(rawName: String): String {
        val tokens = rawName.split('·', '|', '/').map { it.trim() }.filter { it.isNotEmpty() }
        return tokens.firstOrNull { COUNTRY_CODE_TOKEN.matches(it) }?.uppercase(Locale.US).orEmpty()
    }

    private fun extractCityToken(rawName: String, cc: String, cityCode: String): String {
        if (rawName.isBlank()) return CITY_CODE_TO_KEY[cityCode].orEmpty()
        val parts = rawName.split('·', '|', '/')
            .map { it.trim() }
            .filter { token ->
                token.isNotEmpty() &&
                    !token.equals("Mozilla", ignoreCase = true) &&
                    !token.equals("Foxy", ignoreCase = true) &&
                    !token.equals("موزیلا", ignoreCase = true) &&
                    !(COUNTRY_CODE_TOKEN.matches(token) && token.equals(cc, ignoreCase = true))
            }
        if (parts.isEmpty()) return CITY_CODE_TO_KEY[cityCode].orEmpty()
        if (parts.size == 1) {
            val single = parts.first()
                .removePrefix("Mozilla ")
                .removePrefix("mozilla ")
                .removePrefix("موزیلا ")
                .trim()
            val enCountry = countryDisplayName(cc, isFa = false)
            val faCountry = countryDisplayName(cc, isFa = true)
            if (single.equals(enCountry, ignoreCase = true) ||
                single.equals(faCountry, ignoreCase = true) ||
                single.equals(cc, ignoreCase = true)
            ) {
                return ""
            }
            return cleanRawCity(single)
        }
        return cleanRawCity(parts.last())
    }

    private fun cleanRawCity(city: String): String =
        city.replace(STATE_SUFFIX, "")
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun resolveCityDisplay(
        rawCity: String,
        cityCode: String,
        cc: String,
        enCountry: String,
        faCountry: String,
        isFa: Boolean
    ): String {
        val trimmed = rawCity.trim()
        if (trimmed.isNotEmpty()) {
            // If name already arrived localized to Persian, check reverse map too so toggling back to EN is exact.
            val mappedFromFa = FA_TO_EN_CITY[trimmed]
            val lookupSeed = mappedFromFa ?: trimmed
            val normKey = normalizeCityKey(lookupSeed)
            val pair = CITIES[normKey] ?: CITY_CODE_TO_KEY[cityCode]?.let { CITIES[it] }
            val candidateEn = pair?.first ?: lookupSeed
            if (isSameAsCountry(candidateEn, trimmed, cc, enCountry, faCountry)) {
                return ""
            }
            return if (isFa) {
                pair?.second ?: trimmed
            } else {
                pair?.first ?: lookupSeed
            }
        }
        val byCode = CITY_CODE_TO_KEY[cityCode]?.let { CITIES[it] } ?: return ""
        if (isSameAsCountry(byCode.first, byCode.second, cc, enCountry, faCountry)) return ""
        return if (isFa) byCode.second else byCode.first
    }

    private fun isSameAsCountry(
        enCity: String,
        rawCity: String,
        cc: String,
        enCountry: String,
        faCountry: String
    ): Boolean =
        enCity.equals(enCountry, ignoreCase = true) ||
            rawCity.equals(enCountry, ignoreCase = true) ||
            rawCity.equals(faCountry, ignoreCase = true) ||
            rawCity.equals(cc, ignoreCase = true) ||
            (cc.isNotEmpty() && Locale("", cc).getDisplayCountry(Locale.ENGLISH).equals(enCity, ignoreCase = true))

    private fun normalizeCityKey(input: String): String =
        Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .lowercase(Locale.US)
            .replace(STATE_SUFFIX, "")
            .replace("'", "")
            .replace("-", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
