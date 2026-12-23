package com.carbonvpn.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.intl.Locale
import com.carbonvpn.app.domain.ai.AiProblem
import com.carbonvpn.app.domain.ai.AiProvider

/** Words of the assistant's pages, in English or Persian. */
internal class AiText(val fa: Boolean) {
    private fun t(en: String, faText: String) = if (fa) faText else en
    private fun ltr(s: String) = if (fa) "\u2066$s\u2069" else s

    fun name(p: AiProvider) = if (p == AiProvider.CUSTOM) t("Another service", "سرویس دیگر") else ltr(p.label)
    fun model(id: String) = ltr(id)

    val start = t("Paste a key from any AI service to begin", "برای شروع، کلید هر سرویس هوش مصنوعی را بچسبانید")
    val open = t("Open chat", "باز کردن چت")
    val paste = t("Paste key", "چسباندن کلید")
    val pasteAnother = t("Paste a new key", "چسباندن کلید تازه")
    val key = t("Key", "کلید")
    val typeKey = t("Type or edit the key", "نوشتن یا ویرایش کلید")
    val noKey = t("None yet", "هنوز ندارد")
    val saved = t("Saved and encrypted on this phone", "رمزشده روی همین گوشی ذخیره شد")
    val removeKey = t("Remove this key", "حذف این کلید")
    val emptyClipboard = t("Copy your key first, then tap here", "اول کلید را کپی کنید، بعد اینجا بزنید")
    val notKey = t("What you copied does not look like a key", "چیزی که کپی کرده‌اید شبیه کلید نیست")
    fun getKey(p: AiProvider) = t("Get a key from ${p.label}", "گرفتن کلید از ${ltr(p.label)}")
    val service = t("Service", "سرویس")
    val whose = t("Which service is this key from?", "این کلید مال کدام سرویس است؟")
    val whoseWhy = t("Many services use keys that look like this. It is only sent to the one you pick.", "کلید چند سرویس همین شکل است. کلید فقط برای همان سرویسی می‌رود که انتخاب کنید.")
    val hasKey = t("Key saved", "کلید دارد")
    val customWhy = t("Any address that works like OpenAI or Claude, also Ollama and LM Studio at home", "هر نشانی سازگار با OpenAI یا Claude، و Ollama یا LM Studio در خانه")
    val address = t("Address", "نشانی")
    val addressHint = "https://…/v1 , 192.168.1.5:11434"
    val openHttp = t("This address is not encrypted; others on the way can read your key and messages.", "این نشانی رمزشده نیست و دیگران در مسیر می‌توانند کلید و پیام‌ها را بخوانند.")
    val model = t("Model", "مدل")
    val pick = t("Choose a model", "انتخاب مدل")
    val find = t("Search or type a model name", "جست‌وجو یا نوشتن نام مدل")
    fun useTyped(id: String) = t("Use “$id”", "استفاده از «${ltr(id)}»")
    val test = t("Test", "تست")
    val testing = t("Testing…", "در حال تست…")
    val testWhy = t("Asks the model one short question", "یک سؤال کوتاه از مدل می‌پرسد")
    fun works(ms: Long) = t("Works, answered in ${seconds(ms)} s", "کار می‌کند، در ${ltr(seconds(ms))} ثانیه جواب داد")
    private fun seconds(ms: Long) = "${ms / 1000}.${ms % 1000 / 100}"
    val abilities = t("What it may do", "اجازه‌ها")
    val privacy = t("Your privacy", "حریم خصوصی")
    fun privacyWhy(p: AiProvider) = t(
        "Your key and messages go straight to ${name(p)}, not through us. To answer, the assistant may also send it your settings, server names and addresses, and the app's log. Keys and passwords of your servers are never sent.",
        "کلید و پیام‌های شما مستقیم به ${name(p)} می‌رود، نه از راه ما. دستیار برای جواب دادن ممکن است تنظیمات، نام و نشانی سرورها و گزارش برنامه را هم بفرستد. کلید و رمز سرورها هیچ‌وقت فرستاده نمی‌شود.",
    )

    val setup = t("Assistant settings", "تنظیمات دستیار")
    val newChat = t("New chat", "چت تازه")
    val send = t("Send", "فرستادن")
    val stop = t("Stop", "توقف")
    val copy = t("Copy", "کپی")
    val copied = t("Copied", "کپی شد")
    val again = t("Try again", "تلاش دوباره")
    val fixKey = t("Settings", "تنظیمات")
    val thinking = t("Thinking…", "در حال فکر کردن…")
    val hello = t("How can I help?", "چه کمکی از من برمی‌آید؟")

    fun problem(p: AiProblem, vpnOn: Boolean): String = when (p) {
        AiProblem.BadKey -> t("The service did not accept this key. Check that it is complete and from the right service.", "سرویس این کلید را قبول نکرد. ببینید کامل کپی شده و مال همین سرویس است.")
        AiProblem.NoCredit -> t("This account has no credit left. Add credit on the service's site, or pick a free model or another service.", "اعتبار این حساب تمام شده. در سایت سرویس شارژش کنید، یا مدل رایگان یا سرویس دیگری انتخاب کنید.")
        AiProblem.Region -> if (vpnOn) t("The service refuses the country of your current server. Connect to a server in another country.", "سرویس کشورِ سرور فعلی را قبول نمی‌کند. به سروری در کشور دیگر وصل شوید.")
            else t("The service does not answer your country. Connect the VPN to a server abroad and try again.", "سرویس به کشور شما جواب نمی‌دهد. VPN را به سروری در خارج وصل کنید و دوباره بزنید.")
        AiProblem.Busy -> t("The service is busy, or you reached its limit for now. Wait a little, or pick another model.", "سرویس شلوغ است یا به سقف مصرف رسیده‌اید. کمی صبر کنید یا مدل دیگری انتخاب کنید.")
        AiProblem.NoModel -> t("This model or address was not found. Pick another model.", "این مدل یا نشانی پیدا نشد. مدل دیگری انتخاب کنید.")
        AiProblem.TooLong -> t("The chat got too long for this model. Start a new chat.", "چت برای این مدل زیادی طولانی شد. یک چت تازه شروع کنید.")
        AiProblem.Offline -> if (vpnOn) t("The service could not be reached. Try another server.", "به سرویس نرسیدیم. سرور دیگری را امتحان کنید.")
            else t("The service could not be reached. Connect the VPN and try again.", "به سرویس نرسیدیم. VPN را وصل کنید و دوباره بزنید.")
        AiProblem.Refused -> t("The model declined to answer this.", "مدل حاضر نشد به این جواب بدهد.")
        AiProblem.Other -> t("The service gave an error.", "سرویس خطا داد.")
    }

    /** What a tool is doing, in words. */
    fun tool(name: String): String = when (name) {
        "get_settings" -> t("Read the settings", "خواندن تنظیمات")
        "list_servers" -> t("Read the server list", "خواندن لیست سرورها")
        "get_status" -> t("Checked the connection", "بررسی اتصال")
        "read_logs" -> t("Read the log", "خواندن گزارش برنامه")
        "core_report" -> t("Looked inside the core", "بررسی هستهٔ برنامه")
        "list_protocols" -> t("Looked up protocols", "دیدن پروتکل‌ها")
        "app_map" -> t("Looked up the app's pages", "دیدن صفحه‌های برنامه")
        "ping" -> t("Measured ping", "گرفتن پینگ")
        "speed_test" -> t("Tested the speed", "تست سرعت")
        "test_dns" -> t("Tested a DNS", "تست DNS")
        "probe_mtu" -> t("Measured the MTU", "اندازه‌گیری MTU")
        "exit_info" -> t("Checked the exit country", "دیدن کشور خروجی")
        "apply_settings" -> t("Changed settings", "تغییر تنظیمات")
        "set_active_server" -> t("Picked a server", "انتخاب سرور")
        "connect" -> t("Connected the VPN", "وصل کردن VPN")
        "disconnect" -> t("Disconnected the VPN", "قطع کردن VPN")
        "import_config" -> t("Added servers", "افزودن سرور")
        "create_server" -> t("Made a server", "ساختن سرور")
        "delete_server" -> t("Deleted a server", "حذف سرور")
        else -> name
    }

    companion object {
        @Composable
        fun current(): AiText = AiText(Locale.current.language == "fa")
    }
}
