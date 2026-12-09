// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
// Strings copied from ZedSecure's composeResources (en/fa/ru/zh).
package dev.cluvex.zedsecure.shared.resources

import org.jetbrains.compose.resources.StringResource

object Res {
    object string
}

val Res.string.action_back: StringResource get() = StringResource("action_back")
val Res.string.action_close: StringResource get() = StringResource("action_close")
val Res.string.action_connect: StringResource get() = StringResource("action_connect")
val Res.string.action_disconnect: StringResource get() = StringResource("action_disconnect")
val Res.string.bento_sub_meta: StringResource get() = StringResource("bento_sub_meta")
val Res.string.config_active: StringResource get() = StringResource("config_active")
val Res.string.glass_choose_server: StringResource get() = StringResource("glass_choose_server")
val Res.string.glass_connection: StringResource get() = StringResource("glass_connection")
val Res.string.glass_ip_address: StringResource get() = StringResource("glass_ip_address")
val Res.string.glass_local_proxy: StringResource get() = StringResource("glass_local_proxy")
val Res.string.glass_measuring: StringResource get() = StringResource("glass_measuring")
val Res.string.glass_not_connected_card: StringResource get() = StringResource("glass_not_connected_card")
val Res.string.glass_slide_connect: StringResource get() = StringResource("glass_slide_connect")
val Res.string.glass_slide_disconnect: StringResource get() = StringResource("glass_slide_disconnect")
val Res.string.glass_tap_to_connect: StringResource get() = StringResource("glass_tap_to_connect")
val Res.string.glass_test: StringResource get() = StringResource("glass_test")
val Res.string.glass_testing: StringResource get() = StringResource("glass_testing")
val Res.string.glass_timeout: StringResource get() = StringResource("glass_timeout")
val Res.string.glass_updated_min: StringResource get() = StringResource("glass_updated_min")
val Res.string.glass_updated_now: StringResource get() = StringResource("glass_updated_now")
val Res.string.home_download: StringResource get() = StringResource("home_download")
val Res.string.home_ping: StringResource get() = StringResource("home_ping")
val Res.string.home_upload: StringResource get() = StringResource("home_upload")
val Res.string.info_location: StringResource get() = StringResource("info_location")
val Res.string.map_title: StringResource get() = StringResource("map_title")
val Res.string.nav_logs: StringResource get() = StringResource("nav_logs")
val Res.string.servers_actions: StringResource get() = StringResource("servers_actions")
val Res.string.state_connected: StringResource get() = StringResource("state_connected")
val Res.string.state_connecting: StringResource get() = StringResource("state_connecting")
val Res.string.state_disconnecting: StringResource get() = StringResource("state_disconnecting")
val Res.string.state_error: StringResource get() = StringResource("state_error")
val Res.string.state_idle: StringResource get() = StringResource("state_idle")
val Res.string.state_reconnecting: StringResource get() = StringResource("state_reconnecting")
val Res.string.subs_days_left: StringResource get() = StringResource("subs_days_left")
val Res.string.subs_expired: StringResource get() = StringResource("subs_expired")
val Res.string.subs_expires_today: StringResource get() = StringResource("subs_expires_today")
val Res.string.subs_one_day_left: StringResource get() = StringResource("subs_one_day_left")
val Res.string.subs_quota_exhausted: StringResource get() = StringResource("subs_quota_exhausted")
val Res.string.subs_support: StringResource get() = StringResource("subs_support")
val Res.string.subs_title: StringResource get() = StringResource("subs_title")
val Res.string.subs_update: StringResource get() = StringResource("subs_update")
val Res.string.subs_usage: StringResource get() = StringResource("subs_usage")
val Res.string.subs_usage_unlimited: StringResource get() = StringResource("subs_usage_unlimited")
val Res.string.subs_website: StringResource get() = StringResource("subs_website")
val Res.string.title_speedtest: StringResource get() = StringResource("title_speedtest")

internal val GlassStringTable: Map<String, Map<String, String>> = mapOf(
    "en" to mapOf(
        "action_back" to "Back",
        "action_close" to "Close",
        "action_connect" to "Connect",
        "action_disconnect" to "Disconnect",
        "bento_sub_meta" to "%1\$d servers",
        "config_active" to "Active",
        "glass_choose_server" to "Choose a server",
        "glass_connection" to "Connection",
        "glass_ip_address" to "IP Address",
        "glass_local_proxy" to "Local proxy",
        "glass_measuring" to "Measuring…",
        "glass_not_connected_card" to "Connect to see your exit IP",
        "glass_slide_connect" to "slide to connect",
        "glass_slide_disconnect" to "slide to disconnect",
        "glass_tap_to_connect" to "Tap C to connect",
        "glass_test" to "Test",
        "glass_testing" to "Testing…",
        "glass_timeout" to "Timeout",
        "glass_updated_min" to "Updated %1\$d min ago",
        "glass_updated_now" to "Updated just now",
        "home_download" to "Download",
        "home_ping" to "Ping",
        "home_upload" to "Upload",
        "info_location" to "Location",
        "map_title" to "Map",
        "nav_logs" to "Logs",
        "servers_actions" to "More actions",
        "state_connected" to "Connected",
        "state_connecting" to "Connecting…",
        "state_disconnecting" to "Disconnecting…",
        "state_error" to "Connection failed",
        "state_idle" to "Not connected",
        "state_reconnecting" to "Reconnecting…",
        "subs_days_left" to "%1\$d days left",
        "subs_expired" to "Expired",
        "subs_expires_today" to "Expires today",
        "subs_one_day_left" to "1 day left",
        "subs_quota_exhausted" to "Data used up",
        "subs_support" to "Support",
        "subs_title" to "Subscriptions",
        "subs_update" to "Update",
        "subs_usage" to "%1\$s of %2\$s used",
        "subs_usage_unlimited" to "%1\$s used",
        "subs_website" to "Website",
        "title_speedtest" to "Speed test",
    ),
    "fa" to mapOf(
        "action_back" to "بازگشت",
        "action_close" to "بستن",
        "action_connect" to "اتصال",
        "action_disconnect" to "قطع اتصال",
        "bento_sub_meta" to "%1\$d سرور",
        "config_active" to "فعال",
        "glass_choose_server" to "یک سرور انتخاب کنید",
        "glass_connection" to "اتصال",
        "glass_ip_address" to "آدرس IP",
        "glass_local_proxy" to "پراکسی محلی",
        "glass_measuring" to "در حال اندازه‌گیری…",
        "glass_not_connected_card" to "برای دیدن IP خروجی وصل شوید",
        "glass_slide_connect" to "برای اتصال بکشید",
        "glass_slide_disconnect" to "برای قطع اتصال بکشید",
        "glass_tap_to_connect" to "برای اتصال روی C بزنید",
        "glass_test" to "تست",
        "glass_testing" to "در حال تست…",
        "glass_timeout" to "بی‌پاسخ",
        "glass_updated_min" to "%1\$d دقیقه پیش به‌روز شد",
        "glass_updated_now" to "همین حالا به‌روز شد",
        "home_download" to "دانلود",
        "home_ping" to "پینگ",
        "home_upload" to "آپلود",
        "info_location" to "موقعیت",
        "map_title" to "نقشه",
        "nav_logs" to "لاگ‌ها",
        "servers_actions" to "گزینه‌های بیشتر",
        "state_connected" to "متصل شد",
        "state_connecting" to "در حال اتصال…",
        "state_disconnecting" to "در حال قطع…",
        "state_error" to "اتصال ناموفق بود",
        "state_idle" to "متصل نیستید",
        "state_reconnecting" to "در حال اتصال مجدد…",
        "subs_days_left" to "%1\$d روز مانده",
        "subs_expired" to "منقضی شده",
        "subs_expires_today" to "امروز منقضی می‌شود",
        "subs_one_day_left" to "۱ روز مانده",
        "subs_quota_exhausted" to "حجم تمام شده",
        "subs_support" to "پشتیبانی",
        "subs_title" to "سابسکریپشن‌ها",
        "subs_update" to "به‌روزرسانی",
        "subs_usage" to "%1\$s از %2\$s مصرف شده",
        "subs_usage_unlimited" to "%1\$s مصرف شده",
        "subs_website" to "وب‌سایت",
        "title_speedtest" to "تست سرعت",
    ),
    "ru" to mapOf(
        "action_back" to "Назад",
        "action_close" to "Закрыть",
        "action_connect" to "Подключить",
        "action_disconnect" to "Отключить",
        "bento_sub_meta" to "Серверов: %1\$d",
        "config_active" to "Активна",
        "glass_choose_server" to "Выберите сервер",
        "glass_connection" to "Подключение",
        "glass_ip_address" to "IP-адрес",
        "glass_local_proxy" to "Локальный прокси",
        "glass_measuring" to "Измерение…",
        "glass_not_connected_card" to "Подключитесь, чтобы увидеть IP выхода",
        "glass_slide_connect" to "сдвиньте для подключения",
        "glass_slide_disconnect" to "сдвиньте для отключения",
        "glass_tap_to_connect" to "Нажмите C, чтобы подключиться",
        "glass_test" to "Проверить",
        "glass_testing" to "Проверка…",
        "glass_timeout" to "Нет ответа",
        "glass_updated_min" to "Обновлено %1\$d мин назад",
        "glass_updated_now" to "Обновлено только что",
        "home_download" to "Загрузка",
        "home_ping" to "Пинг",
        "home_upload" to "Отдача",
        "info_location" to "Расположение",
        "map_title" to "Карта",
        "nav_logs" to "Журнал",
        "servers_actions" to "Ещё действия",
        "state_connected" to "Подключено",
        "state_connecting" to "Подключение…",
        "state_disconnecting" to "Отключение…",
        "state_error" to "Ошибка подключения",
        "state_idle" to "Не подключено",
        "state_reconnecting" to "Переподключение…",
        "subs_days_left" to "Осталось дней: %1\$d",
        "subs_expired" to "Истекла",
        "subs_expires_today" to "Истекает сегодня",
        "subs_one_day_left" to "Остался 1 день",
        "subs_quota_exhausted" to "Трафик исчерпан",
        "subs_support" to "Поддержка",
        "subs_title" to "Подписки",
        "subs_update" to "Обновить",
        "subs_usage" to "Использовано %1\$s из %2\$s",
        "subs_usage_unlimited" to "Использовано %1\$s",
        "subs_website" to "Сайт",
        "title_speedtest" to "Тест скорости",
    ),
    "zh" to mapOf(
        "action_back" to "返回",
        "action_close" to "关闭",
        "action_connect" to "连接",
        "action_disconnect" to "断开",
        "bento_sub_meta" to "%1\$d 台服务器",
        "config_active" to "活动",
        "glass_choose_server" to "选择服务器",
        "glass_connection" to "连接",
        "glass_ip_address" to "IP 地址",
        "glass_local_proxy" to "本地代理",
        "glass_measuring" to "正在测量…",
        "glass_not_connected_card" to "连接后可查看出口 IP",
        "glass_slide_connect" to "滑动以连接",
        "glass_slide_disconnect" to "滑动以断开",
        "glass_tap_to_connect" to "轻点 C 连接",
        "glass_test" to "测试",
        "glass_testing" to "正在测试…",
        "glass_timeout" to "超时",
        "glass_updated_min" to "%1\$d 分钟前更新",
        "glass_updated_now" to "刚刚更新",
        "home_download" to "下载",
        "home_ping" to "延迟",
        "home_upload" to "上传",
        "info_location" to "位置",
        "map_title" to "地图",
        "nav_logs" to "日志",
        "servers_actions" to "更多操作",
        "state_connected" to "已连接",
        "state_connecting" to "正在连接…",
        "state_disconnecting" to "正在断开…",
        "state_error" to "连接失败",
        "state_idle" to "未连接",
        "state_reconnecting" to "正在重连…",
        "subs_days_left" to "剩余 %1\$d 天",
        "subs_expired" to "已过期",
        "subs_expires_today" to "今天到期",
        "subs_one_day_left" to "剩余 1 天",
        "subs_quota_exhausted" to "流量已用完",
        "subs_support" to "支持",
        "subs_title" to "订阅",
        "subs_update" to "更新",
        "subs_usage" to "已用 %1\$s / 共 %2\$s",
        "subs_usage_unlimited" to "已用 %1\$s",
        "subs_website" to "网站",
        "title_speedtest" to "测速",
    ),
)
