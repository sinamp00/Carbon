// Carbon website: language switch, engine list and live download links from the latest release.
const REPO = "sinamp00/Carbon";

const T = {
  fa: {
    nav_new: "تازه‌ها", nav_engines: "موتورها", nav_share: "اشتراک VPN", nav_download: "دانلود",
    eyebrow: "نسخهٔ ۳.۰ منتشر شد",
    hero_title: "اینترنت آزاد، رایگان.",
    hero_lead: "کلاینت ضدفیلتر اندروید با ۱۲ موتور اختصاصی، ۳۵ کشور و حالا اشتراک VPN با هات‌اسپات و کابل. بدون حساب کاربری، بدون تبلیغ.",
    cta_download: "دانلود برای اندروید", cta_github: "گیت‌هاب",
    stat_downloads: "دانلود", stat_stars: "ستاره", stat_engines: "موتور", stat_countries: "کشور",
    new_title: "تازه‌های کربن ۳",
    f1_t: "اشتراک VPN", f1_d: "اینترنتِ VPN را با کامپیوتر، گوشی یا تلویزیون از راه هات‌اسپات، کابل USB یا بلوتوث شریک شوید.",
    f2_t: "Carbon Share برای ویندوز", f2_d: "مثل پدانت: کابل را بزنید، یک برنامه را اجرا کنید و همهٔ اینترنت کامپیوتر از کربن رد می‌شود. بدون روت.",
    f3_t: "سایت‌های ایرانی، نیم‌بها", f3_d: "ترافیک سایت‌ها و اپ‌های ایرانی بیرون از VPN می‌رود: نیم‌بها، سریع‌تر و اپ‌های بانکی کار می‌کنند.",
    f4_t: "سنجاق کردن سرورها", f4_d: "سرورهای محبوبتان را بالای فهرست نگه دارید؛ در هر سه نمای فهرست.",
    f5_t: "سرورلس نسخهٔ ۶۸", f5_d: "پروفایل Serverless-for-Iran روی هستهٔ Xray نسخهٔ patterniha؛ سریع‌تر و پایدارتر.",
    f6_t: "رادیانس کشوری", f6_d: "رادیانس آلمان، هلند، سوئد و ایتالیا؛ و جایگزینی خودکار TCP وقتی UDP بسته است.",
    shots_title: "نمای برنامه", s1: "صفحهٔ اصلی", s2: "سرورها", s3: "اشتراک VPN", s4: "تنظیمات",
    engines_title: "موتورها", engines_sub: "برای هر شبکه یک راه: از تونل کامل با تغییر IP تا روش‌های بدون سرور.",
    engines_note: "🔸 یعنی IP عوض نمی‌شود: برای سایت‌های فیلترشده مناسب است، اما اپ‌هایی که IP ایران را مسدود کرده‌اند با آن باز نمی‌شوند.",
    share_title: "اشتراک VPN", share_sub: "در کربن: تنظیمات ← اشتراک VPN. کلید را روشن و VPN را وصل کنید، بعد یکی از این روش‌ها:",
    m1_t: "کامپیوتر ویندوز با کابل", m1_1: "USB tethering را در تنظیمات اندروید روشن کنید.", m1_2: "Carbon Share را دانلود و از حالت فشرده خارج کنید.", m1_3: "روی CarbonShare.cmd دو بار کلیک کنید و Yes را بزنید.", m1_btn: "دانلود Carbon Share",
    m2_t: "دستگاه‌های روی هات‌اسپات", m2_1: "هات‌اسپات گوشی را روشن کنید و دستگاه دیگر را وصل کنید.", m2_2: "در تنظیمات همان وای‌فای، پروکسی را دستی کنید.", m2_3: "آدرس و پورتی را که کربن نشان می‌دهد بنویسید (تلگرام: SOCKS5).",
    m3_t: "گوشی روت‌شده", m3_1: "در KernelSU یا Magisk به Carbon روت بدهید.", m3_2: "هات‌اسپات، کابل یا بلوتوث را روشن کنید.", m3_3: "دستگاه‌ها بدون هیچ تنظیمی از VPN رد می‌شوند.",
    dl_title: "دانلود", dl_sub: "نسخهٔ ۳ روی نسخهٔ ۲ نصب می‌شود و تنظیمات و سرورها می‌مانند.",
    dl_arm64: "پیشنهادی؛ تقریباً همهٔ گوشی‌ها", dl_universal: "همهٔ معماری‌ها", dl_armv7: "گوشی‌های قدیمی ۳۲ بیتی", dl_x86: "شبیه‌ساز و کروم‌بوک",
    released: "منتشر شده", foot: "کربن رایگان و متن‌باز است؛ بدون حساب، بدون تبلیغ.",
    foot_source: "کد منبع", foot_credits: "قدردانی و مجوزها",
  },
  en: {
    nav_new: "What's new", nav_engines: "Engines", nav_share: "Share VPN", nav_download: "Download",
    eyebrow: "Version 3.0 is out",
    hero_title: "A free and open internet.",
    hero_lead: "An anti-censorship VPN for Android with 12 built-in engines, 35 countries, and now VPN sharing over hotspot and USB. No account, no ads.",
    cta_download: "Download for Android", cta_github: "GitHub",
    stat_downloads: "downloads", stat_stars: "stars", stat_engines: "engines", stat_countries: "countries",
    new_title: "What's new in Carbon 3",
    f1_t: "Share the VPN", f1_d: "Share the VPN with a PC, phone or TV over the hotspot, a USB cable or Bluetooth.",
    f2_t: "Carbon Share for Windows", f2_d: "Like PdaNet: plug in the cable, run one program, and all of the PC's internet goes through Carbon. No root.",
    f3_t: "Iranian sites at half price", f3_d: "Traffic to Iranian sites and apps skips the VPN: billed as domestic, faster, and banking apps work.",
    f4_t: "Pin servers", f4_d: "Keep your favourite servers at the top, in every list view.",
    f5_t: "Serverless v68", f5_d: "The Serverless-for-Iran profile on patterniha's Xray fork: faster and steadier.",
    f6_t: "Radiance by country", f6_d: "Radiance in Germany, the Netherlands, Sweden and Italy, plus automatic TCP fallback when UDP is blocked.",
    shots_title: "Screenshots", s1: "Home", s2: "Servers", s3: "Share VPN", s4: "Settings",
    engines_title: "Engines", engines_sub: "A way through on every network: full tunnels that change your IP, or serverless modes.",
    engines_note: "🔸 means your IP does not change: good for filtered sites, but apps that block Iranian IPs will not open with it.",
    share_title: "Share the VPN", share_sub: "In Carbon: Settings → Share VPN. Turn on sharing and connect, then pick a method:",
    m1_t: "Windows PC over USB", m1_1: "Turn on USB tethering in Android's settings.", m1_2: "Download Carbon Share and unzip it.", m1_3: "Double-click CarbonShare.cmd and answer Yes.", m1_btn: "Download Carbon Share",
    m2_t: "Devices on the hotspot", m2_1: "Turn on the hotspot and join it from the other device.", m2_2: "Set that Wi-Fi's proxy to Manual.", m2_3: "Enter the address and port Carbon shows (Telegram: SOCKS5).",
    m3_t: "Rooted phone", m3_1: "Grant Carbon root in KernelSU or Magisk.", m3_2: "Turn on the hotspot, cable or Bluetooth.", m3_3: "Devices go through the VPN with no setup.",
    dl_title: "Download", dl_sub: "Version 3 installs over version 2 and keeps your settings and servers.",
    dl_arm64: "Recommended; nearly every phone", dl_universal: "All architectures", dl_armv7: "Older 32-bit phones", dl_x86: "Emulators and Chromebooks",
    released: "Released", foot: "Carbon is free and open source: no account, no ads.",
    foot_source: "Source code", foot_credits: "Credits & licenses",
  },
};

const ENGINES = [
  ["⚡", "MASQUE Turbo", "مسک توربو", "Cloudflare HTTP/2 tunnel with TLS fragmentation; the all-rounder", "تونل HTTP/2 کلودفلر با تکه‌تکه‌سازی TLS؛ همه‌کاره", true],
  ["🐍", "MASQUE Python", "مسک پایتون", "A different TLS fingerprint for strict carriers", "اثرانگشت TLS متفاوت برای اپراتورهای سخت‌گیر", true],
  ["🔄", "Dual Tunnel", "تونل دولایه", "Two nested tunnels for stability", "دو لایه تونل تو در تو برای پایداری", true],
  ["🌐", "Carbon Gool", "کربن گول", "WireGuard inside MASQUE; good for Instagram and YouTube", "وایرگارد داخل مسک؛ مناسب اینستاگرام و یوتیوب", true],
  ["🛰️", "MASQUE QUIC", "مسک کوییک", "HTTP/3 for home internet; falls back to TCP when UDP is blocked", "HTTP/3 برای اینترنت خانگی؛ اگر UDP بسته باشد روی TCP می‌رود", true],
  ["🛡️", "WireGuard Noise", "وایرگارد نویز", "WireGuard with noise packets; falls back to Gool", "وایرگارد با پکت‌های نویز؛ جایگزین خودکار روی گول", true],
  ["🦅", "Carbon Falcon", "کربن فالکن", "Lantern network, best server picked automatically", "شبکهٔ لنترن با انتخاب خودکار بهترین سرور", true],
  ["💫", "Carbon Radiance", "کربن رادیانس", "Lantern, with Germany, Netherlands, Sweden and Italy servers", "لنترن؛ با سرورهای آلمان، هلند، سوئد و ایتالیا", true],
  ["🌍", "Carbon Global", "کربن گلوبال", "35 countries: Germany, Netherlands, Finland, Japan, USA…", "۳۵ کشور: آلمان، هلند، فنلاند، ژاپن، آمریکا و…", true],
  ["☁️", "Serverless", "سرورلس", "No relay server; Serverless-for-Iran v68", "بدون سرور واسط؛ Serverless-for-Iran نسخهٔ ۶۸", false],
  ["🔀", "SNI Split", "شکاف دامنه", "Gets past SNI inspection without a relay", "عبور از بازرسی SNI بدون سرور واسط", false],
  ["📡", "Smart DNS", "دی‌ان‌اس هوشمند", "Unblocks sanctioned services and lowers game ping", "رفع تحریم سرویس‌ها و کاهش پینگ بازی", false],
];

const ASSETS = {
  arm64: /arm64-v8a.*\.apk$/i, universal: /universal.*\.apk$/i, armv7: /armeabi-v7a.*\.apk$/i,
  x86: /x86_64.*\.apk$/i, share: /carbon-share.*\.zip$/i,
};

// Persian by default (most users are in Iran); a saved choice wins.
let lang = "fa";
try {
  const saved = localStorage.getItem("carbon-lang");
  if (saved === "fa" || saved === "en") lang = saved;
} catch (_) {}

function fmt(n) {
  if (n >= 1e6) return (n / 1e6).toFixed(1) + "M";
  if (n >= 1e3) return (n / 1e3).toFixed(1) + "K";
  return String(n);
}

function renderEngines() {
  const box = document.getElementById("engine-list");
  box.innerHTML = "";
  for (const [em, en, fa, dEn, dFa, changesIp] of ENGINES) {
    const el = document.createElement("div");
    el.className = "engine";
    el.innerHTML = `<span class="em">${em}</span><div><b>${lang === "fa" ? fa : en}</b><span>${lang === "fa" ? dFa : dEn}</span></div>` +
      `<span class="tag">${changesIp ? "✅" : "🔸"}</span>`;
    box.appendChild(el);
  }
}

function apply() {
  const t = T[lang];
  document.documentElement.lang = lang;
  document.documentElement.dir = lang === "fa" ? "rtl" : "ltr";
  document.querySelectorAll("[data-i18n]").forEach((el) => {
    const key = el.getAttribute("data-i18n");
    if (t[key]) el.textContent = t[key];
  });
  document.getElementById("lang").textContent = lang === "fa" ? "EN" : "فا";
  renderEngines();
}

document.getElementById("lang").addEventListener("click", () => {
  lang = lang === "fa" ? "en" : "fa";
  try { localStorage.setItem("carbon-lang", lang); } catch (_) {}
  apply();
});

async function loadRelease() {
  try {
    const [repoRes, relRes] = await Promise.all([
      fetch(`https://api.github.com/repos/${REPO}`),
      fetch(`https://api.github.com/repos/${REPO}/releases?per_page=30`),
    ]);
    if (repoRes.ok) {
      const repo = await repoRes.json();
      document.getElementById("stat-stars").textContent = fmt(repo.stargazers_count || 0);
    }
    if (!relRes.ok) return;
    const releases = await relRes.json();
    let total = 0;
    releases.forEach((r) => (r.assets || []).forEach((a) => (total += a.download_count || 0)));
    document.getElementById("stat-downloads").textContent = fmt(total);
    const latest = releases.find((r) => !r.draft && !r.prerelease);
    if (!latest) return;
    const find = (re) => (latest.assets || []).find((a) => re.test(a.name));
    const links = document.querySelectorAll("#downloads .dl");
    ["arm64", "universal", "armv7", "x86"].forEach((key, i) => {
      const a = find(ASSETS[key]);
      if (!a || !links[i]) return;
      links[i].href = a.browser_download_url;
      const size = document.createElement("small");
      size.textContent = `${(a.size / 1048576).toFixed(1)} MB · ${latest.tag_name}`;
      links[i].appendChild(size);
    });
    const arm = find(ASSETS.arm64);
    if (arm) {
      document.getElementById("cta-apk").href = arm.browser_download_url;
      document.getElementById("cta-meta").textContent = `ARM64 · ${latest.tag_name} · ${(arm.size / 1048576).toFixed(1)} MB`;
    }
    const zip = find(ASSETS.share);
    if (zip) document.getElementById("share-zip").href = zip.browser_download_url;
    const date = new Date(latest.published_at).toLocaleDateString(lang === "fa" ? "fa-IR" : "en-US");
    document.getElementById("release-note").textContent = `${latest.name || latest.tag_name} · ${T[lang].released} ${date}`;
  } catch (_) {
    // Offline or rate-limited: the static links to the releases page still work.
  }
}

apply();
loadRelease();
