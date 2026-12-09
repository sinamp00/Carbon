package com.lumen.ui.screens

/** Shared labels for recently added controls, following the app's selected language. */
enum class InterfaceText(private val en: String, private val ru: String, private val fa: String, private val zh: String) {
    DOCK_SIZE("Dock size", "Размер дока", "اندازه نوار پیمایش", "导航栏大小"),
    SMALL("Small", "Маленький", "کوچک", "小"),
    DEFAULT("Default", "Обычный", "پیش‌فرض", "默认"),
    LARGE("Large", "Большой", "بزرگ", "大"),
    HYBRID("Hybrid", "Гибридный", "ترکیبی", "混合"),
    PROTECTED("Protected", "Закрытый", "محافظت‌شده", "受保护"),
    WAIT_IMPORT("Wait for the import to finish", "Дождитесь завершения импорта", "منتظر پایان وارد کردن بمانید", "请等待导入完成"),
    RESET_FAILED("Reset failed", "Не удалось завершить сброс", "بازنشانی ناموفق بود", "重置失败"),
    HEADER_KEY("Header protection key", "Ключ защиты заголовка", "کلید حفاظت سربرگ", "头部保护密钥"),
    PADDING("Additional padding", "Дополнительное заполнение", "داده پوششی اضافی", "额外填充"),
    REKEY_AFTER("Rekey interval", "Интервал смены ключа", "فاصله تعویض کلید", "密钥更换间隔"),
    REKEY_TIMEOUT("Rekey timeout", "Тайм-аут смены ключа", "مهلت تعویض کلید", "密钥更换超时"),
    REJECT_AFTER("Key lifetime", "Срок действия ключа", "مدت اعتبار کلید", "密钥有效期"),
    KEEPALIVE_TIMEOUT("Keepalive timeout", "Тайм-аут поддержания связи", "مهلت حفظ اتصال", "保活超时"),
    HANDSHAKE_ATTEMPTS("Handshake attempts", "Попытки рукопожатия", "تعداد تلاش دست‌دهی", "握手尝试次数"),
    SETUP_HINT("Appearance, region and connection", "Оформление, регион и подключение", "ظاهر، منطقه و اتصال", "外观、地区和连接"),
    PROTECTED_PROFILES("Protected profiles", "Закрытые профили", "پروفایل‌های محافظت‌شده", "受保护配置"),
    RECIPIENT_HINT("Receive profiles encrypted for your device", "Получайте профили, зашифрованные для вашего устройства", "دریافت پروفایل‌های رمزگذاری‌شده برای دستگاه شما", "接收为此设备加密的配置"),
    REMOTES("Additional servers (host and port per line)", "Дополнительные серверы (адрес и порт в строке)", "سرورهای بیشتر (نشانی و پورت در هر خط)", "其他服务器（每行地址和端口）"),
    ENCRYPTION("Encryption", "Шифрование", "رمزنگاری", "加密"),
    CIPHER("Cipher", "Шифр", "الگوریتم رمزنگاری", "加密算法"),
    DIGEST("Authentication digest", "Хеш аутентификации", "هش احراز هویت", "认证摘要"),
    CREDENTIALS("Credentials", "Данные входа", "اطلاعات ورود", "登录凭据"),
    CERTIFICATES("Certificates", "Сертификаты", "گواهی‌ها", "证书"),
    CA("CA certificate", "Сертификат CA", "گواهی CA", "CA 证书"),
    CLIENT_CERT("Client certificate", "Сертификат клиента", "گواهی کاربر", "客户端证书"),
    TLS_CRYPT("tls-crypt key", "Ключ tls-crypt", "کلید tls-crypt", "tls-crypt 密钥"),
    TLS_AUTH("tls-auth key", "Ключ tls-auth", "کلید tls-auth", "tls-auth 密钥"),
    KEY_DIRECTION("Key direction", "Направление ключа", "جهت کلید", "密钥方向"),
    TLS_SUITES("TLS cipher suites", "Наборы шифров TLS", "مجموعه رمزهای TLS", "TLS 密码套件"),
    X509_NAME("Certificate name", "Имя сертификата", "نام گواهی", "证书名称"),
    X509_MODE("Certificate name verification", "Проверка имени сертификата", "بررسی نام گواهی", "证书名称验证"),
    X509_EXACT("Exact name", "Точное имя", "نام دقیق", "精确名称"),
    X509_PREFIX("Name prefix", "Префикс имени", "پیشوند نام", "名称前缀"),
    X509_SUFFIX("Name suffix", "Суффикс имени", "پسوند نام", "名称后缀"),
    RECONNECT("Reconnect, s", "Повтор, с", "اتصال مجدد، ثانیه", "重连，秒"),
    PING_INTERVAL("Ping, s", "Пинг, с", "پینگ، ثانیه", "探测，秒"),
    PING_RESTART("Ping restart, s", "Перезапуск, с", "راه‌اندازی مجدد، ثانیه", "重启，秒"),
    DNS_SERVERS("DNS servers (one per line)", "DNS-серверы (по одному в строке)", "سرورهای DNS (هر کدام در یک خط)", "DNS 服务器（每行一个）"),
    DRACULA("Dark violet tones", "Тёмные фиолетовые тона", "رنگ‌های بنفش تیره", "深紫色调"),
    CATPPUCCIN("Soft pastel accents", "Мягкие пастельные акценты", "رنگ‌های پاستلی ملایم", "柔和粉彩强调色"),
    NORD("Cool arctic blue", "Холодный арктический синий", "آبی سرد قطبی", "冷调极地蓝"),
    GITHUB("Graphite and blue accents", "Графит и синие акценты", "گرافیتی با تأکید آبی", "石墨灰与蓝色强调色"),
    GRUVBOX("Warm retro contrast", "Тёплый ретро-контраст", "کنتراست گرم و کلاسیک", "暖调复古对比"),
    TOKYO("Neon night accents", "Ночные неоновые акценты", "رنگ‌های درخشان شب", "夜间霓虹强调色"),
    MONOKAI("Classic dark contrast", "Классический тёмный контраст", "کنتراست تیره کلاسیک", "经典深色对比"),
    MATERIAL("Calm deep tones", "Спокойные глубокие тона", "رنگ‌های عمیق و آرام", "沉静深色调"),
    SOLARIZED("Deep cyan tones", "Глубокие бирюзовые тона", "رنگ‌های فیروزه‌ای عمیق", "深青色调"),
    BARCELONA_DESC("Blaugrana cobalt and garnet", "Сине-гранатовые тона", "ترکیب آبی و اناری بلوگرانا", "红蓝军团深蓝与酒红"),
    GTA_VI_DESC("Leonida sunset, cobalt and plum", "Неоновый закат Леониды", "غروب نئونی و بنفش لئونیدا", "罪恶都市霓虹晚霞与深紫"),
    OFFICIAL_WEBSITE("Official Website", "Официальный сайт", "وب‌سایت رسمی کربن", "官方网站"),
    TOUR_STEP("Step %1\$d of %2\$d", "Шаг %1\$d из %2\$d", "گام %1\$d از %2\$d", "第 %1\$d 步 / 共 %2\$d 步"),
    EASY_CONNECTED_BADGE("Connected", "Подключено", "متصل و امن", "已连接"),
    EASY_CONNECTING_BADGE("Connecting", "Подключение", "در حال اتصال", "正在连接"),
    EASY_ERROR_BADGE("Attention", "Ошибка", "ناموفق", "连接异常"),
    EASY_OFF_BADGE("Off", "Отключено", "خاموش", "未连接"),
    EASY_CONNECTED_HEAD("You Are Connected", "Вы подключены", "اتصال شما برقرار است", "您已安全连接"),
    EASY_CONNECTING_HEAD("Just a moment…", "Подождите немного…", "چند لحظه صبر کنید…", "请稍候…"),
    EASY_ERROR_HEAD("Couldn’t Connect", "Не удалось подключиться", "اتصال برقرار نشد", "未能连接"),
    EASY_OFF_HEAD("Ready to Connect", "Готово к подключению", "آماده برای اتصال امن", "准备连接"),
    EASY_CONNECTED_GUIDE("Everything is ready. You can browse freely.", "Всё готово. Можно свободно пользоваться интернетом.", "اکنون می‌توانید با خیال راحت از برنامه‌ها و اینترنت استفاده کنید.", "一切就绪，您可以安心自由上网。"),
    EASY_CONNECTING_GUIDE("Finding the clearest path for your line.", "Подбираем самый быстрый и надёжный маршрут.", "در حال پیدا کردن سریع‌ترین و امن‌ترین مسیر برای شما.", "正在为您寻找最快最稳定的线路。"),
    EASY_ERROR_GUIDE("Tap below to retry or pick another server.", "Нажмите кнопку ниже или выберите другой сервер.", "دوباره دکمهٔ پایین را بزنید یا سرور دیگری برگزینید.", "点击下方按钮重试或切换其他服务器。"),
    EASY_OFF_GUIDE("Tap the big button below to turn on safe internet.", "Нажмите большую кнопку ниже, чтобы включить защиту.", "برای روشن کردن اینترنتِ آزاد، دکمهٔ بزرگ پایین را لمس کنید.", "点击下方大按钮开启安全网络。"),
    EASY_TURN_OFF("Turn Off", "Отключить", "خاموش کردن", "断开"),
    EASY_TRY_AGAIN("Try Again", "Повторить", "تلاش دوباره", "重试"),
    EASY_TURN_ON("Turn On", "Включить", "روشن کردن", "开启连接"),
    EASY_PINGING("Checking line quality…", "Проверка качества линии…", "در حال بررسی کیفیت خط…", "正在检测线路质量…"),
    EASY_PING_FAST("Fast & Ready · %d ms", "Быстро · %d мс", "عالی و سریع · %d ms", "极速可用 · %d ms"),
    EASY_PING_FAIR("Fair · %d ms", "Стабильно · %d мс", "معمولی · %d ms", "一般 · %d ms"),
    EASY_PING_FAIL("No reply — switch server", "Нет ответа — смените сервер", "پاسخ نداد — سرور را عوض کنید", "无响应 — 请更换服务器"),
    EASY_PING_IDLE("Tap to check if line is fast", "Нажмите, чтобы проверить скорость", "برای اطمینان از سرعت لمس کنید", "点击检测线路速度"),
    EASY_RETEST("Retest", "Повторить", "تست مجدد", "重测"),
    EASY_CHECK("Check", "Проверить", "بررسی", "检测"),
    AD_BLOCK("Ad blocker", "Блокировка рекламы", "مسدودکننده تبلیغات", "广告拦截"),
    AD_BLOCK_DESC("Block ad and tracker servers in all apps while connected. In-video YouTube ads come from YouTube's own servers and can't be blocked this way",
        "Блокирует рекламные и трекерные серверы во всех приложениях при подключении. Рекламу внутри видео YouTube так не заблокировать",
        "هنگام اتصال، سرورهای تبلیغات و ردیاب را در همه برنامه‌ها مسدود می‌کند. تبلیغات داخل ویدیوی یوتیوب از سرورهای خود یوتیوب می‌آید و این‌طوری بسته نمی‌شود",
        "连接时在所有应用中拦截广告和追踪服务器。YouTube 视频内广告来自 YouTube 自身服务器，无法这样拦截"),
    LIQUID_GLASS("Liquid Glass", "Жидкое стекло", "شیشه مایع", "液态玻璃"),
    LIQUID_GLASS_DESC("Translucent glass surfaces with light and colour moving behind them",
        "Полупрозрачные стеклянные панели с переливами света и цвета",
        "سطوح شیشه‌ای نیمه‌شفاف با نور و رنگ متحرک پشتشان",
        "半透明玻璃表面，背后有流动的光与色彩"),
    ICON_SUNSET("Sunset", "Закат", "غروب", "日落"),
    ICON_AURORA("Aurora", "Аврора", "شفق", "极光"),
    ICON_OCEAN("Ocean", "Океан", "اقیانوس", "海洋"),
    ICON_GOLD("Gold", "Золото", "طلایی", "金色"),
    ICON_NEON("Neon", "Неон", "نئون", "霓虹"),
    ICON_RAINBOW("Rainbow", "Радуга", "رنگین‌کمان", "彩虹"),
    THEME_AURORA("Aurora", "Аврора", "شفق قطبی", "极光"),
    THEME_AURORA_DESC("Northern-lights teal and violet", "Бирюза и фиолет северного сияния", "سبزآبی و بنفش شفق قطبی", "北极光青绿与紫"),
    THEME_SAKURA("Sakura", "Сакура", "شکوفه گیلاس", "樱花"),
    THEME_SAKURA_DESC("Cherry-blossom pink at night", "Ночная розовая сакура", "صورتی شکوفه‌های گیلاس در شب", "夜色樱花粉"),
    THEME_OCEAN("Deep Ocean", "Глубокий океан", "اقیانوس", "深海"),
    THEME_OCEAN_DESC("Deep blue with coral highlights", "Глубокий синий с коралловым", "آبی عمیق با رگه‌های مرجانی", "深蓝配珊瑚色"),
    THEME_PERSIAN("Persian", "Персия", "فیروزه‌ای ایرانی", "波斯"),
    THEME_PERSIAN_DESC("Turquoise tiles, lapis and gold", "Бирюза, лазурит и золото", "کاشی فیروزه‌ای، لاجورد و طلا", "绿松石、青金石与金");

    fun inLanguage(language: String): String = when (normalizedLanguageCode(language)) {
        "ru" -> ru; "fa" -> fa; "zh" -> zh; else -> en
    }
}

fun NodeUiModel.localizedName(strings: LumenStrings): String {
    val trimmed = name.trim()
    val isFa = strings.localeCode == "fa"
    if (MozillaNodeNaming.isMozillaNode(this)) {
        return MozillaNodeNaming.format(id = id, rawName = name, countryCode = countryCode, isFa = isFa)
    }
    if (isFa) {
        return when (trimmed) {
            "MASQUE Turbo" -> "مسک توربو"
            "MASQUE Python" -> "مسک پایتون"
            "Dual Tunnel" -> "تونل دولایه"
            "Gool WARP", "Carbon Gool", "گول وارپ" -> "گول کربن"
            "Lantern Radiance", "Lantern Edge", "Carbon Radiance", "لنترن رادیانس", "لنترن آلمان" -> "رادیانس کربن"
            "Argo Falcon", "Carbon Falcon", "آرگو فالکن" -> "فالکن کربن"
            "Serverless TLS" -> "سرورلس گوگل"
            "SNI Split" -> "شکاف دامنه"
            "MASQUE QUIC" -> "مسک کوئیک"
            "Smart DNS" -> "دی‌ان‌اس ضدتحریم"
            "Radiance Edge" -> "رادیانس کربن"
            "WARP MASQUE · HTTP/2" -> "کلودفلر ضد فیلتر (TCP · پیشنهادی)"
            "WARP MASQUE" -> "کلودفلر نسل جدید (MASQUE · UDP)"
            "WARP AWG · SIP" -> "کلودفلر استتار تماس (AWG · SIP)"
            "WARP AWG · QUIC" -> "کلودفلر استتار وب (AWG · QUIC)"
            "WARP AWG · QUIC lite" -> "کلودفلر استتار سبک (AWG · QUIC Lite)"
            else -> name
        }
    } else {
        return when (trimmed) {
            "مسک توربو" -> "MASQUE Turbo"
            "مسک پایتون" -> "MASQUE Python"
            "تونل دولایه" -> "Dual Tunnel"
            "گول وارپ", "گول کربن", "Gool WARP" -> "Carbon Gool"
            "لنترن رادیانس", "لنترن آلمان", "رادیانس کربن", "Lantern Radiance", "Lantern Edge" -> "Carbon Radiance"
            "آرگو فالکن", "فالکن کربن", "Argo Falcon" -> "Carbon Falcon"
            "سرورلس گوگل" -> "Serverless TLS"
            "شکاف دامنه" -> "SNI Split"
            "مسک کوئیک" -> "MASQUE QUIC"
            "دی‌ان‌اس ضدتحریم" -> "Smart DNS"
            "رادیانس فرانکفورت", "Radiance Edge" -> "Carbon Radiance"
            "کلودفلر ضد فیلتر (TCP · پیشنهادی)" -> "WARP MASQUE · HTTP/2"
            "کلودفلر نسل جدید (MASQUE · UDP)" -> "WARP MASQUE"
            "کلودفلر استتار تماس (AWG · SIP)" -> "WARP AWG · SIP"
            "کلودفلر استتار وب (AWG · QUIC)" -> "WARP AWG · QUIC"
            "کلودفلر استتار سبک (AWG · QUIC Lite)" -> "WARP AWG · QUIC lite"
            else -> name
        }
    }
}

fun NodeUiModel.localizedProtocol(strings: LumenStrings): String {
    if (isProtected) return InterfaceText.PROTECTED.inLanguage(strings.localeCode)
    val raw = displayProtocol.trim()
    val isFa = strings.localeCode == "fa"
    if (!isFa) {
        return when (raw) {
            "مسک H2" -> "MASQUE H2"
            "پایتون" -> "PYTHON"
            "دولایه" -> "DUAL HOP"
            "گول" -> "GOOL"
            "لنترن", "LANTERN", "رادیانس" -> "RADIANCE"
            "آرگو", "ARGO", "فالکن" -> "FALCON"
            "گوگل" -> "GOOGLE"
            "شکاف" -> "SNI"
            "کوئیک" -> "QUIC"
            "دی‌ان‌اس" -> "DNS"
            "FOXY", "MOZILLA", "موزیلا", "پروتکل موزیلا", "کربن", "CARBON" -> "Carbon"
            else -> raw
        }
    }
    return when (raw) {
        "MASQUE H2" -> "مسک H2"
        "PYTHON" -> "پایتون"
        "DUAL HOP" -> "دولایه"
        "GOOL" -> "گول"
        "LANTERN", "لنترن", "RADIANCE" -> "رادیانس"
        "ARGO", "آرگو", "FALCON" -> "فالکن"
        "GOOGLE" -> "گوگل"
        "SNI" -> "شکاف"
        "QUIC" -> "کوئیک"
        "DNS" -> "دی‌ان‌اس"
        else -> {
            val upper = raw.uppercase()
            when {
                upper == "MASQUE / H2" || (upper.startsWith("MASQUE") && (upper.contains("H2") || name.contains("HTTP/2", true))) ->
                    "تونل امن کلودفلر · TCP (HTTP/2)"
                upper.startsWith("MASQUE") ->
                    "تونل امن کلودفلر · UDP (MASQUE)"
                upper.startsWith("AMNEZIAWG") || upper.startsWith("AWG") ->
                    "وایرگارد ضد فیلتر (AmneziaWG)"
                upper.startsWith("WIREGUARD") || upper == "WG" ->
                    "پروتکل وایرگارد (WireGuard)"
                upper == "AUTO" ->
                    "انتخاب هوشمند سریع‌ترین سرور"
                upper.startsWith("HYSTERIA2") || upper.startsWith("HY2") ->
                    "پروتکل هیستریا 2 (پرسرعت UDP)"
                upper.startsWith("HYSTERIA") ->
                    "پروتکل هیستریا (Hysteria)"
                upper.startsWith("TUIC") ->
                    "پروتکل TUIC (مبتنی بر QUIC)"
                upper.startsWith("SHADOWSOCKS") || upper == "SS" ->
                    "پروتکل شدوساکس (Shadowsocks)"
                upper.startsWith("TROJAN") -> {
                    val suffix = formatFaTransportSuffix(upper.substringAfter("TROJAN", ""))
                    if (suffix.isEmpty()) "پروتکل تروجان (Trojan)" else "تروجان · $suffix"
                }
                upper.startsWith("VLESS") -> {
                    val suffix = formatFaTransportSuffix(upper.substringAfter("VLESS", ""))
                    if (suffix.isEmpty()) "پروتکل VLESS" else "پروتکل VLESS · $suffix"
                }
                upper.startsWith("VMESS") -> {
                    val suffix = formatFaTransportSuffix(upper.substringAfter("VMESS", ""))
                    if (suffix.isEmpty()) "پروتکل VMess" else "پروتکل VMess · $suffix"
                }
                upper.startsWith("OPENVPN") -> "پروتکل اوپن‌وی‌پی‌ان (OpenVPN)"
                upper.startsWith("SSH") -> "تونل امن SSH"
                upper.startsWith("ANYTLS") -> "پروتکل AnyTLS"
                upper.startsWith("NAIVE") -> "پروتکل NaiveProxy"
                upper.startsWith("SOCKS") -> "پروکسی ساکس (SOCKS5)"
                upper.startsWith("HTTP") -> "پروکسی وب (HTTP)"
                upper == "FOXY" || upper == "MOZILLA" || upper == "CARBON" || raw == "موزیلا" || raw == "پروتکل موزیلا" || raw == "کربن" -> "کربن"
                else -> raw
            }
        }
    }
}

private fun formatFaTransportSuffix(rest: String): String {
    val parts = rest.split('/').map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return ""
    return parts.map { token ->
        when (token.uppercase()) {
            "REALITY" -> "ریالیتی"
            "WS", "WEBSOCKET" -> "وب‌سوکت"
            "HTTPUPGRADE" -> "ارتقای HTTP"
            "SPLITHTTP", "XHTTP" -> "XHTTP"
            "GRPC" -> "gRPC"
            "TCP" -> "TCP"
            "TLS" -> "TLS"
            "QUIC" -> "QUIC"
            "H2", "HTTP2" -> "HTTP/2"
            else -> token
        }
    }.joinToString(" · ")
}
