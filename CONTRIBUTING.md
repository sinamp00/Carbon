# Contributing to Carbon

[فارسی پایین همین صفحه است.](#مشارکت-در-کربن)

Every kind of help counts, and most of it needs no code.

## Without code

- **Say what works where.** Filtering differs by operator and city. Open a [discussion](https://github.com/sinamp00/Carbon/discussions) with your operator, network (4G, 5G, Wi-Fi), the server you tried and what happened.
- **Report a bug** in [Issues](https://github.com/sinamp00/Carbon/issues/new/choose). The app's log helps most; it is under Settings. Read it before you post it and take out anything private, such as your own servers.
- **Fix a translation.** The texts are in `shared/src/commonMain/composeResources/values*/strings.xml`: English, Persian, Spanish, Russian and Chinese.

## With code

1. For anything larger than a small fix, open an issue or a discussion first, so that nobody works for nothing.
2. Fork, and make a branch from `main`.
3. Build: JDK 17 and the Android SDK, then

   ```sh
   ./tools/get-cores.sh android     # the ready-made native engines
   ./gradlew :app:assembleRelease
   ```
4. Keep a pull request to one subject. Say what was wrong, what you changed and how you tested it. For anything about connecting, name the operator you tested on.

### Where things are

| Folder | What is in it |
|---|---|
| `app` | the Android app: the VPN service, the engines' controllers, Mozilla, sharing |
| `carbon-engine` | starts the native engines and builds their configurations |
| `shared` | screens, settings and server formats, shared with the desktop app |
| `desktop` | the desktop app |
| `tools` | scripts, and the list of engine builds in `cores.txt` |

### What is not accepted

- Ads, trackers or anything that sends people's data anywhere
- Closed-source code, or engine binaries without a source
- Keys, tokens or other people's private servers

## License

Carbon is [AGPL-3.0](LICENSE), and what you contribute is under the same license. Security problems go through [SECURITY.md](SECURITY.md), not a public issue.

---

<div dir="rtl">

# مشارکت در کربن

هر کمکی ارزش دارد و بیشترش برنامه‌نویسی نمی‌خواهد.

## بدون کدنویسی

- **بگویید چه چیزی کجا کار می‌کند.** فیلترینگ در هر اپراتور و شهر فرق دارد. در [گفتگوها](https://github.com/sinamp00/Carbon/discussions) بنویسید: اپراتور، نوع شبکه، سروری که زدید و نتیجه.
- **مشکل را گزارش کنید،** در [این صفحه](https://github.com/sinamp00/Carbon/issues/new/choose). گزارش برنامه (در تنظیمات) از همه بیشتر کمک می‌کند. قبل از فرستادن آن را بخوانید و چیزهای شخصی، مثل سرورهای خودتان، را پاک کنید.
- **ترجمه را درست کنید.** متن‌ها در پوشهٔ `shared/src/commonMain/composeResources` هستند.

## با کدنویسی

1. برای هر چیزی بزرگ‌تر از یک اصلاح کوچک، اول یک گفتگو باز کنید تا کار کسی هدر نرود.
2. مخزن را فورک کنید و از `main` یک شاخه بسازید.
3. برای ساخت، `JDK 17` و `Android SDK` لازم است؛ دستورها بالای همین صفحه‌اند.
4. هر درخواست فقط یک موضوع داشته باشد. بنویسید چه خراب بود، چه عوض شد و چطور تست کردید. اگر به اتصال مربوط است، اپراتور را هم بگویید.

**پذیرفته نمی‌شود:** تبلیغ و ردیاب، کد بسته، فایل موتور بدون سورس، و کلید یا سرور خصوصی دیگران.

</div>
