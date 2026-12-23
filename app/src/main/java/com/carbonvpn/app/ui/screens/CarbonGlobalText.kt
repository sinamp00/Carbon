package com.carbonvpn.app.ui.screens

/**
 * Labels of the Mozilla tools (locations, per-site usage, the filter checker), Shield and
 * the connection alerts, in every language the app ships. Format arguments use `%s` / `%d`.
 */
enum class CarbonGlobalText(private val en: String, private val ru: String, private val fa: String, private val zh: String) {
    LOCATIONS_TITLE("Locations", "Локации", "مکان‌ها", "节点位置"),
    LOCATIONS_DESC(
        "Pick a city, or let Carbon find the fastest one on this network",
        "Выберите город или позвольте Carbon найти самый быстрый в этой сети",
        "یک شهر انتخاب کنید یا بگذارید کربن سریع‌ترین شهرِ این شبکه را پیدا کند",
        "选择城市，或让 Carbon 找出当前网络下最快的城市"
    ),
    FASTEST_HERE("Fastest here", "Самый быстрый здесь", "سریع‌ترین در این شبکه", "此处最快"),
    FASTEST_HERE_DESC(
        "Connects to the quickest open city on this network and moves on if it gets filtered",
        "Подключает к самому быстрому доступному городу и переключается, если его заблокируют",
        "به سریع‌ترین شهرِ بازِ این شبکه وصل می‌شود و اگر فیلتر شد خودکار سراغ بعدی می‌رود",
        "连接当前网络下最快的可用城市，被封锁时自动切换"
    ),
    FINDING_FASTEST("Measuring every city…", "Измеряем все города…", "در حال سنجش همهٔ شهرها…", "正在测量所有城市…"),
    FASTEST_PICKED("Fastest here: %s", "Самый быстрый: %s", "سریع‌ترین: %s", "最快：%s"),
    FASTEST_NONE(
        "No city answered on this network",
        "Ни один город не ответил в этой сети",
        "هیچ شهری روی این شبکه پاسخ نداد",
        "当前网络下没有城市响应"
    ),
    STATUS_OPEN("Open", "Доступен", "باز", "可用"),
    STATUS_FILTERED("Filtered", "Заблокирован", "فیلتر", "被封锁"),
    STATUS_BRIDGE("Via bridge", "Через мост", "با پل", "经桥接"),
    STATUS_UNKNOWN("Not checked", "Не проверен", "بررسی نشده", "未检测"),
    JUST_NOW("just now", "только что", "همین الان", "刚刚"),
    MINUTES_AGO("%d min ago", "%d мин назад", "%d دقیقه پیش", "%d 分钟前"),
    HOURS_AGO("%d h ago", "%d ч назад", "%d ساعت پیش", "%d 小时前"),
    SORT_FASTEST("Fastest first", "Сначала быстрые", "اول سریع‌ترها", "最快优先"),
    SORT_NAME("A–Z", "А–Я", "الفبایی", "按名称"),
    CHECK_ALL("Check all", "Проверить все", "بررسی همه", "全部检测"),
    SELECTED("Selected", "Выбран", "انتخاب‌شده", "已选择"),
    SERVERS_COUNT("%d servers", "Серверов: %d", "%d سرور", "%d 个服务器"),
    SIGN_IN_FIRST(
        "Sign in to Mozilla in Settings first",
        "Сначала войдите в Mozilla в настройках",
        "اول در تنظیمات وارد کربن جهانی شوید",
        "请先在设置中登录 Mozilla"
    ),
    NO_LOCATIONS(
        "No locations yet. Refresh the server list.",
        "Локаций пока нет. Обновите список серверов.",
        "هنوز مکانی نیست. فهرست سرورها را تازه کنید.",
        "暂无节点位置，请刷新服务器列表。"
    ),
    REFRESH_LIST("Refresh list", "Обновить список", "تازه‌سازی فهرست", "刷新列表"),

    USAGE_TITLE("Data by site", "Трафик по сайтам", "مصرف هر سایت", "按网站统计流量"),
    USAGE_DESC(
        "What each site used through Mozilla since %s",
        "Сколько трафика каждый сайт израсходовал через Mozilla с %s",
        "حجمی که هر سایت از %s تا الان از کربن جهانی مصرف کرده",
        "自 %s 起各网站通过 Mozilla 使用的流量"
    ),
    USAGE_EMPTY(
        "Nothing yet. Connect to Mozilla and browse; sites appear here.",
        "Пока пусто. Подключитесь к Mozilla — сайты появятся здесь.",
        "هنوز چیزی نیست. به کربن جهانی وصل شوید و وب‌گردی کنید؛ سایت‌ها اینجا می‌آیند.",
        "暂无数据。连接 Mozilla 并浏览后，网站会显示在这里。"
    ),
    USAGE_DIRECT("Go direct", "Напрямую", "مستقیم شود", "直连"),
    USAGE_IS_DIRECT("Direct", "Напрямую", "مستقیم", "已直连"),
    USAGE_DIRECT_DONE(
        "%s now goes direct. Reconnect to apply.",
        "%s теперь идёт напрямую. Переподключитесь.",
        "%s از این به بعد مستقیم می‌رود. برای اعمال دوباره وصل شوید.",
        "%s 已设为直连，重新连接后生效。"
    ),
    USAGE_RESET("Reset", "Сбросить", "صفر کردن", "重置"),
    USAGE_TOTAL("Total %s", "Всего %s", "مجموع %s", "合计 %s"),

    CHECKER_TITLE("Filtered or sanctioned?", "Блокировка или санкции?", "فیلتر است یا تحریم؟", "被封锁还是被制裁？"),
    CHECKER_DESC(
        "Tests a site from your own line and through the tunnel, and tells which side blocks it",
        "Проверяет сайт напрямую и через туннель и показывает, кто его блокирует",
        "سایت را یک بار از خط خودتان و یک بار از داخل تونل امتحان می‌کند و می‌گوید مشکل از کدام طرف است",
        "分别通过本地线路和隧道测试网站，告诉你是哪一方在封锁"
    ),
    CHECKER_HINT("Site address, e.g. chatgpt.com", "Адрес сайта, например chatgpt.com", "نشانی سایت، مثلاً chatgpt.com", "网站地址，例如 chatgpt.com"),
    CHECKER_RUN("Check", "Проверить", "بررسی", "检测"),
    CHECKER_RUNNING("Checking…", "Проверка…", "در حال بررسی…", "检测中…"),
    CHECKER_BAD_URL("Enter a valid site address", "Введите корректный адрес", "نشانی معتبر وارد کنید", "请输入有效的网址"),
    VERDICT_OPEN("Open", "Доступен", "باز است", "可访问"),
    VERDICT_OPEN_DESC(
        "The site works on your own line. No VPN needed for it.",
        "Сайт работает без VPN.",
        "سایت روی خط خودتان باز است و برایش VPN لازم نیست.",
        "该网站在本地线路即可访问，无需 VPN。"
    ),
    VERDICT_FILTERED("Filtered", "Заблокирован провайдером", "فیلتر است", "被本地封锁"),
    VERDICT_FILTERED_DESC(
        "Your internet provider blocks it. It works through the VPN.",
        "Его блокирует ваш провайдер. Через VPN работает.",
        "اینترنتِ شما آن را مسدود کرده و از داخل VPN باز می‌شود.",
        "你的网络运营商封锁了它，通过 VPN 可以访问。"
    ),
    VERDICT_FILTERED_UNCONFIRMED(
        "Blocked on your line. Connect the VPN and check again to confirm it opens through the tunnel.",
        "Заблокирован на вашей линии. Подключите VPN и проверьте снова.",
        "روی خط شما بسته است. VPN را وصل کنید و دوباره بررسی کنید تا مطمئن شوید از تونل باز می‌شود.",
        "在本地线路被封锁。连接 VPN 后再次检测以确认。"
    ),
    VERDICT_SANCTIONED("Sanctioned", "Санкции", "تحریم است", "被制裁"),
    VERDICT_SANCTIONED_DESC(
        "The site itself refuses visitors from your country. Use the VPN with a server abroad.",
        "Сайт сам не пускает посетителей из вашей страны. Используйте VPN с зарубежным сервером.",
        "خودِ سایت کاربرانِ کشور شما را راه نمی‌دهد. با یک سرور خارجی وصل شوید.",
        "网站本身拒绝来自你所在国家的访问，请使用境外服务器。"
    ),
    VERDICT_DOWN("Down", "Не работает", "از دسترس خارج", "无法访问"),
    VERDICT_DOWN_DESC(
        "The site did not answer on any path. It may be down right now.",
        "Сайт не ответил ни по одному пути. Возможно, он сейчас недоступен.",
        "سایت از هیچ مسیری جواب نداد؛ احتمالاً خودش از کار افتاده.",
        "所有路径都没有响应，网站可能暂时无法访问。"
    ),
    PATH_DIRECT("Your line", "Ваша линия", "خط خودتان", "本地线路"),
    PATH_TUNNEL("Through VPN", "Через VPN", "از داخل VPN", "通过 VPN"),
    PATH_NOT_CONNECTED("VPN is off", "VPN выключен", "VPN خاموش است", "VPN 未连接"),
    RESULT_HTTP("Answered (HTTP %d)", "Ответил (HTTP %d)", "پاسخ داد (HTTP %d)", "已响应 (HTTP %d)"),
    RESULT_GEO("Refused your country (HTTP %d)", "Отказ по стране (HTTP %d)", "کشور شما را رد کرد (HTTP %d)", "拒绝所在国家 (HTTP %d)"),
    RESULT_TIMEOUT("No answer", "Нет ответа", "بی‌پاسخ", "无响应"),
    RESULT_RESET("Connection cut", "Соединение сброшено", "اتصال قطع شد", "连接被重置"),
    RESULT_DNS_HIJACK("Address hijacked (filter page)", "Адрес подменён (страница блокировки)", "نشانی دستکاری شد (صفحهٔ فیلتر)", "地址被劫持（封锁页面）"),
    RESULT_DNS_FAIL("Name not found", "Имя не найдено", "نام پیدا نشد", "域名无法解析"),
    RESULT_TLS("Secure connection failed", "Ошибка защищённого соединения", "اتصال امن برقرار نشد", "安全连接失败"),

    SHIELD_TITLE("Shield", "Щит", "سپر", "护盾"),
    SHIELD_DESC(
        "Blocks ads, trackers and malware sites in every app, using HaGeZi's DNS blocklists",
        "Блокирует рекламу, трекеры и вредоносные сайты во всех приложениях по спискам HaGeZi",
        "تبلیغات، ردیاب‌ها و سایت‌های مخرب را در همهٔ برنامه‌ها با فهرست‌های HaGeZi مسدود می‌کند",
        "使用 HaGeZi DNS 拦截列表，在所有应用中拦截广告、跟踪器和恶意网站"
    ),
    SHIELD_LEVEL("Blocklist", "Список", "فهرست مسدودسازی", "拦截列表"),
    SHIELD_LIGHT("Light", "Лёгкий", "سبک", "轻量"),
    SHIELD_LIGHT_DESC("Basic protection; nothing breaks", "Базовая защита, ничего не ломается", "محافظت پایه؛ چیزی خراب نمی‌شود", "基础防护，不影响使用"),
    SHIELD_NORMAL("Normal", "Обычный", "معمولی", "标准"),
    SHIELD_NORMAL_DESC("All-round protection", "Сбалансированная защита", "محافظت همه‌جانبه", "全面防护"),
    SHIELD_PRO("Pro", "Pro", "حرفه‌ای", "专业"),
    SHIELD_PRO_DESC("Strict; a few sites may break", "Строгий, некоторые сайты могут не работать", "سخت‌گیرانه؛ ممکن است چند سایت درست کار نکنند", "严格，少数网站可能异常"),
    SHIELD_STATUS("Updated %s · %s domains", "Обновлён %s · доменов: %s", "به‌روزرسانی %s · %s دامنه", "更新于 %s · %s 个域名"),
    SHIELD_NOT_DOWNLOADED("Not downloaded yet", "Ещё не загружен", "هنوز دانلود نشده", "尚未下载"),
    SHIELD_DOWNLOADING("Downloading the list…", "Загрузка списка…", "در حال دانلود فهرست…", "正在下载列表…"),
    SHIELD_FAILED(
        "Download failed. Check the internet and try again.",
        "Не удалось загрузить. Проверьте интернет и повторите.",
        "دانلود نشد. اینترنت را بررسی و دوباره امتحان کنید.",
        "下载失败，请检查网络后重试。"
    ),
    SHIELD_UPDATE_NOW("Update now", "Обновить", "به‌روزرسانی", "立即更新"),
    SHIELD_APPLY_HINT(
        "Applies from the next connection. Works with sing-box servers and Mozilla.",
        "Действует со следующего подключения. Работает с серверами sing-box и Mozilla.",
        "از اتصال بعدی اعمال می‌شود. با سرورهای sing-box و کربن جهانی کار می‌کند.",
        "下次连接时生效，适用于 sing-box 服务器和 Mozilla。"
    ),

    ALERT_CHANNEL("Connection alerts", "Оповещения о подключении", "هشدارهای اتصال", "连接提醒"),
    ALERT_FILTERED_TITLE("This server got filtered", "Этот сервер заблокировали", "این سرور فیلتر شد", "此服务器已被封锁"),
    ALERT_FILTERED_TEXT(
        "%s stopped answering on this network.",
        "%s перестал отвечать в этой сети.",
        "%s روی این شبکه دیگر جواب نمی‌دهد.",
        "%s 在当前网络下已无响应。"
    ),
    ALERT_SWITCH("Switch to a working server", "Переключить на рабочий сервер", "رفتن به یک سرور سالم", "切换到可用服务器"),
    ALERT_SWITCHED("Switched to %s", "Переключено на %s", "به %s منتقل شد", "已切换到 %s"),
    ALERT_SWITCHING("Finding a working server…", "Ищем рабочий сервер…", "در حال پیدا کردن سرور سالم…", "正在寻找可用服务器…"),
    ALERT_NO_ALTERNATIVE(
        "No working server answered right now",
        "Сейчас ни один сервер не ответил",
        "فعلاً هیچ سرور سالمی جواب نداد",
        "目前没有可用的服务器响应"
    ),
    GLOBAL_TOOLS("Mozilla tools", "Инструменты Mozilla", "ابزارهای کربن جهانی", "Mozilla 工具");

    fun inLanguage(language: String): String = when (normalizedLanguageCode(language)) {
        "ru" -> ru; "fa" -> fa; "zh" -> zh; else -> en
    }

    fun format(language: String, vararg args: Any?): String =
        runCatching { String.format(java.util.Locale.US, inLanguage(language), *args) }.getOrDefault(inLanguage(language))
}

/** "just now" / "5 min ago" / "3 h ago" for a timestamp, in the app language. */
fun carbonAgo(language: String, atMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val minutes = ((nowMs - atMs).coerceAtLeast(0L) / 60_000L).toInt()
    return when {
        minutes < 1 -> CarbonGlobalText.JUST_NOW.inLanguage(language)
        minutes < 60 -> CarbonGlobalText.MINUTES_AGO.format(language, minutes)
        else -> CarbonGlobalText.HOURS_AGO.format(language, minutes / 60)
    }
}

/** Picks one of four inline translations for short one-off labels. */
fun l4(language: String, en: String, ru: String, fa: String, zh: String): String = when (normalizedLanguageCode(language)) {
    "ru" -> ru; "fa" -> fa; "zh" -> zh; else -> en
}

/** The app language, kept current by the root composable for helpers without a Composable scope. */
object AppLanguage {
    @Volatile var code: String = ""
}

/** Four-language label for call sites that only know whether the app is in Persian. */
fun fa4(isFa: Boolean, en: String, ru: String, fa: String, zh: String): String =
    if (isFa) fa else l4(AppLanguage.code, en, ru, fa, zh)

/** "fa", "ru", "zh" or "en" for a language tag. */
internal fun normalizedLanguageCode(language: String): String =
    language.lowercase().substringBefore('-').substringBefore('_').let { if (it in setOf("fa", "ru", "zh")) it else "en" }
