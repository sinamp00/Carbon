<div dir="rtl">

<p align="center">
  <img src="docs/assets/icon.png" width="104" alt="Carbon">
</p>

<h1 align="center">Carbon</h1>

<p align="center">فیلترشکن رایگان، برای شبکه‌های سخت‌گیر.</p>

<p align="center">
  <a href="https://github.com/sinamp00/Carbon/releases/latest"><img src="https://img.shields.io/github/v/release/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=release" alt="آخرین نسخه"></a>
  <a href="https://github.com/sinamp00/Carbon/releases"><img src="https://img.shields.io/github/downloads/sinamp00/Carbon/total?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=downloads" alt="downloads"></a>
  <a href="https://github.com/sinamp00/Carbon/stargazers"><img src="https://img.shields.io/github/stars/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=stars" alt="GitHub stars"></a>
  <a href="https://github.com/sinamp00/Carbon/forks"><img src="https://img.shields.io/github/forks/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=forks" alt="GitHub forks"></a>
  <a href="https://t.me/Carbon_git"><img src="https://img.shields.io/badge/Telegram-Carbon__git-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=telegram&logoColor=white" alt="Telegram"></a>
  <img src="https://img.shields.io/badge/Android-7%2B-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=android&logoColor=white" alt="اندروید ۷ به بالا">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D"><img src="https://img.shields.io/badge/Obtainium-auto--update-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="نصب با Obtainium"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="مجوز AGPL-3.0"></a>
</p>

<p align="center"><a href="README.md">English</a> · <b>فارسی</b> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a> · <a href="README.zh.md">中文</a> · <a href="README.es.md">Español</a></p>

## کربن چیست؟

کربن یک فیلترشکن رایگان و متن‌باز برای اندروید است که برای شبکه‌های به‌شدت فیلترشده ساخته شده. سرورها و
چند راه مختلف برای رسیدن به آن‌ها داخل خودش است، پس چیزی برای خریدن یا تنظیم کردن ندارد: نه حساب
کاربری، نه تبلیغ، نه اشتراک. وقتی یک راه بسته شود، راه بعدی از قبل نصب است. سرور خودتان را هم می‌توانید
اضافه کنید.

<p align="center">
  <img src="docs/assets/showcase.png" width="100%" alt="کربن: چند چهرهٔ برنامه">
</p>

<p align="center">
  <img src="docs/assets/demo.webp" width="300" alt="وصل شدن کربن، سرورها و تنظیمات">
</p>

## سرورهای آماده

| سرور | روش اتصال | آی‌پی شما |
|---|---|---|
| خودکار | سرورها را می‌سنجد و سریع‌ترین را انتخاب می‌کند | عوض می‌شود |
| توربو، پایتون، تونل دوگانه، کوئیک | کلادفلر `MASQUE` روی `HTTP/2` یا `HTTP/3` | عوض می‌شود |
| گول، وایرگارد | وایرگارد، تنها یا از داخل `MASQUE` | عوض می‌شود |
| لنترن | بهترین کشور، یا یکی از ده کشور به انتخاب شما | عوض می‌شود |
| موزیلا، مسک موزیلا | شهرهای شبکهٔ موزیلا؛ حساب رایگان فایرفاکس لازم دارد | عوض می‌شود |
| سایفون | شبکهٔ خود سایفون، از داخل توربو؛ بدون حساب | عوض می‌شود |
| سرورلس | بستهٔ اول را تکه می‌کند تا سایت فیلتر مستقیم باز شود | ثابت می‌ماند |
| اسپوف | نام یک سایت مجاز را به فیلتر نشان می‌دهد | ثابت می‌ماند |
| دی‌ان‌اس | دی‌ان‌اس رمزشده یا معمولی به انتخاب شما | ثابت می‌ماند |

خروجی بعضی سرورهای کلادفلر همان کشوری است که از آن وصل می‌شوید. برای آی‌پی خارج، سایفون، گول، لنترن یا
موزیلا را بزنید. کوئیک هم بعد از ورود به حساب موزیلا خروجی خارج می‌دهد.

## امکانات

- **سرور خودتان:** لینک، اشتراک، کد QR، فایل `JSON` هسته‌های Xray و sing-box، فایل `.ovpn`، وایرگارد، `AmneziaWG`، اپن‌کانکت و `SSH`
- **اشتراک VPN** با دستگاه‌های دیگر از هات‌اسپات یا کابل USB، بدون روت: بعد از یک بار فعال‌سازی (اندروید ۱۲ به بالا) روی آن‌ها هیچ تنظیمی لازم نیست
- **دستیار هوش مصنوعی** که مشکل را پیدا و درست می‌کند، با کلید خودتان از هر سرویس هوش مصنوعی
- **برنامه‌های ایرانی** می‌توانند بیرون از تونل بمانند و مسیر هر برنامه جدا تنظیم می‌شود
- تست سرعت، پینگ واقعی از داخل تونل، نوتیفیکیشن زنده، ویجت و نقشهٔ مسیر
- ده چهره (نوآر سیاه و سفید، ۸ بیتی، بلوکی، اسکی، ایکس‌پی، لیکوئید گلس، بنتو، پیکسل و قدیمی) و ۴۸ لوگو، به فارسی، انگلیسی، اسپانیایی، روسی و چینی

## دانلود

فایل APK را از [صفحهٔ انتشارها](https://github.com/sinamp00/Carbon/releases/latest) بگیرید:

| فایل | مناسب برای |
|---|---|
| `arm64-v8a` | تقریباً همهٔ گوشی‌ها |
| `armeabi-v7a` | گوشی‌ها و تی‌وی‌باکس‌های قدیمی |
| `x86_64` | شبیه‌سازها و کروم‌بوک |
| `universal` | همهٔ دستگاه‌ها، با حجم بیشتر |

کد هش فایل‌های هر نسخه در `SHA256SUMS.txt` کنار APKها قرار دارد. برای آپدیت خودکار با **Obtainium** روی [لینک افزودن یک‌کلیکی](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D) بزنید یا فایل [`docs/obtainium.json`](docs/obtainium.json) را وارد کنید.

کربن ۴ روی کربن ۳ نصب می‌شود و سرورها می‌مانند. کد نسخهٔ دسکتاپ در همین مخزن هست، ولی هنوز فایل آماده‌ای
برای دانلود ندارد.

## ساخت از سورس

نسخهٔ ۱۷ `JDK` و `Android SDK` لازم است.

<div dir="ltr">

```sh
./tools/get-cores.sh android     # the ready-made native engines
./gradlew :app:assembleRelease   # one APK per ABI, and a universal one
./gradlew :desktop:run           # the desktop app, from source
```

</div>

فایل [`tools/cores.txt`](tools/cores.txt) می‌گوید دقیقاً از کدام بیلد هسته‌ها استفاده می‌شود.

## حمایت

کربن پول نمی‌گیرد. ستاره دادن به این صفحه، فرستادن برای یک دوست، یا
[گزارش مشکل](https://github.com/sinamp00/Carbon/issues) بزرگ‌ترین کمک است. خبرها در [کانال تلگرام](https://t.me/Carbon_git) می‌آید.

## مشارکت

سؤال و پیشنهاد در [گفتگوها](https://github.com/sinamp00/Carbon/discussions)، گزارش مشکل در
[Issues](https://github.com/sinamp00/Carbon/issues). بقیه‌اش به فارسی در [راهنمای مشارکت](CONTRIBUTING.md) است.

## سپاسگزاری

کربن ۴ نسخهٔ تغییریافتهٔ [ZedSecure](https://github.com/CluvexStudio/ZedSecure) ساختهٔ CluvexStudio است و
بیشتر هسته‌هایش را هم همان‌ها می‌سازند. سرورلس و روش‌های SNI بر پایهٔ کار
[patterniha](https://github.com/patterniha) است. ایده‌های اصلی تونل دی‌ان‌اس از
[SlipNet](https://github.com/anonvector/SlipNet) ساختهٔ anonvector آمده.

همچنین روی این پروژه‌ها بنا شده: [Xray-core](https://github.com/XTLS/Xray-core)، [sing-box](https://github.com/SagerNet/sing-box)، [Lantern](https://github.com/getlantern)، [VayDNS](https://github.com/net2share/vaydns)، [dnstt](https://www.bamsoftware.com/software/dnstt/)، [MasterDnsVPN](https://github.com/masterking32/MasterDnsVPN)، [AmneziaWG](https://github.com/amnezia-vpn/amneziawg-go)، [OpenConnect](https://www.infradead.org/openconnect/)، [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel)، [zeptun](https://github.com/Noisemux/zeptun). مجوز هر کدام در [NOTICE](NOTICE) آمده است.

## مجوز

مجوز کربن [AGPL-3.0](LICENSE) است. بخش‌هایی که مجوز دیگری دارند همان را نگه می‌دارند و فهرستشان در
[NOTICE](NOTICE) است.

</div>
