// Carbon 4 site: Persian/English, the engine list, and release numbers with a fallback.
const REPO = "sinamp00/Carbon";

const T = {
  fa: {
    nav_new: "تازه‌ها", nav_engines: "موتورها", nav_download: "دانلود",
    hero_title: "کلاینت رایگان ضدفیلتر اندروید",
    hero_lead: "طراحی تازهٔ نوآر، موتورهای اختصاصی کربن، سرورهای موزیلا و پینگ واقعی. بدون حساب، بدون تبلیغ، متن‌باز.",
    cta_download: "دانلود کربن ۴", cta_telegram: "کانال تلگرام",
    stat_version: "نسخه", stat_downloads: "دانلود", stat_stars: "ستاره", stat_license: "مجوز",
    shot_home: "خانه", shot_servers: "سرورها", shot_map: "نقشه", shot_settings: "تنظیمات",
    new_title: "تازه‌های کربن ۴",
    engines_title: "موتورها",
    engines_sub: "هر موتور راه دیگری برای عبور از فیلتر است. «آی‌پی خارج» یعنی سایت‌ها شما را در کشور دیگری می‌بینند؛ «آی‌پی ثابت» یعنی فقط فیلتر دور زده می‌شود.",
    share_title: "اشتراک VPN",
    share_body: "دستگاه‌های وصل به هات‌اسپات یا کابل USB از همین VPN استفاده می‌کنند. با روت بدون هیچ تنظیمی؛ بدون روت با پراکسی روی پورت 8899 (HTTP و SOCKS5).",
    download_title: "دانلود",
    download_sub: "کربن ۴ روی کربن ۳ نصب می‌شود؛ لازم نیست اول آن را پاک کنید.",
    t_arm64: "بیشتر گوشی‌های امروزی", t_universal: "همهٔ معماری‌ها در یک فایل", t_v7: "گوشی‌ها و تی‌وی‌باکس‌های قدیمی", t_x64: "شبیه‌سازها و کروم‌بوک",
    foot_free: "کربن رایگان است و همیشه رایگان می‌ماند. اگر به کارتان آمد، در گیت‌هاب به آن ستاره بدهید.",
    released: "منتشرشده در", full: "آی‌پی خارج", light: "آی‌پی ثابت", lang_btn: "EN",
  },
  en: {
    nav_new: "What's new", nav_engines: "Engines", nav_download: "Download",
    hero_title: "Free anti-censorship VPN for Android",
    hero_lead: "The new Noir design, Carbon's own engines, Mozilla servers and real ping. No account, no ads, open source.",
    cta_download: "Get Carbon 4", cta_telegram: "Telegram channel",
    stat_version: "Version", stat_downloads: "Downloads", stat_stars: "Stars", stat_license: "License",
    shot_home: "Home", shot_servers: "Servers", shot_map: "Map", shot_settings: "Settings",
    new_title: "New in Carbon 4",
    engines_title: "Engines",
    engines_sub: "Each engine is a different way past the filter. “New IP” means sites see you in another country; “Same IP” only gets past the filter.",
    share_title: "Share VPN",
    share_body: "Devices on your hotspot or USB cable use this VPN. With root there is nothing to set up; without root, point them at this phone's proxy on port 8899 (HTTP and SOCKS5).",
    download_title: "Download",
    download_sub: "Carbon 4 installs over Carbon 3; no need to remove it first.",
    t_arm64: "Most phones today", t_universal: "Every architecture in one file", t_v7: "Older phones and TV boxes", t_x64: "Emulators and Chromebooks",
    foot_free: "Carbon is free and stays free. If it helps you, give it a star on GitHub.",
    released: "released", full: "New IP", light: "Same IP", lang_btn: "فا",
  },
};

const NEWS = [
  ["Noir", "طراحی نوآر", "سیاه، دقیق و سریع؛ تازه‌ترین طراحی کربن، با شش رنگ و سبک‌های مختلف صفحهٔ اصلی.", "Noir", "Black, precise and quick: Carbon's newest design, with six accents and several home styles."],
  ["Auto", "اتوماتیک", "هنگام اتصال، سرورهایی که آی‌پی را عوض می‌کنند را هم‌زمان پینگ می‌کند و سریع‌ترین را وصل می‌کند.", "Automatic", "On connect it pings the servers that change your IP at once and takes the fastest."],
  ["Moz", "سرورهای موزیلا", "ده‌ها شهر از شبکهٔ موزیلا با ورود امن به حساب فایرفاکس، در همهٔ طراحی‌ها.", "Mozilla servers", "Dozens of cities on Mozilla's network, with a safe Firefox account sign-in, in every design."],
  ["Ping", "پینگ واقعی", "پینگ از داخل تونل و روی اتصال باز اندازه گرفته می‌شود؛ همان تأخیری که حس می‌کنید.", "Real ping", "Measured through the tunnel on an open connection: the delay you actually feel."],
  ["Share", "اشتراک VPN", "هات‌اسپات و کابل USB؛ با روت خودکار، بدون روت با پراکسی 8899.", "Share VPN", "Hotspot and USB cable: automatic with root, a proxy on 8899 without."],
  ["Pin", "سنجاق و مرتب‌سازی", "سرورها را سنجاق کنید؛ فهرست بر اساس پینگ مرتب می‌شود و تایم‌اوت‌ها پایین می‌روند.", "Pins and order", "Pin servers; the list sorts by ping and timeouts sink to the bottom."],
];

const ENGINES = [
  ["⚡", "Turbo", "MASQUE · HTTP/2", true], ["🐍", "Python", "MASQUE · TLS", true],
  ["🔄", "Dual Tunnel", "MASQUE · nested", true], ["🌐", "Gool", "WireGuard over MASQUE", true],
  ["🛰️", "QUIC", "MASQUE · HTTP/3", true], ["🛡️", "WireGuard", "WireGuard · Noise", true],
  ["💫", "Lantern", "Lantern · best country", true], ["🦊", "Mozilla", "Mozilla · 35+ cities", true],
  ["☁️", "Serverless", "fragment A / B · OOB", false], ["🎭", "SNI Decoy", "ChatGPT · Google · Speedtest", false],
  ["🔀", "SNI Split", "Serverless · split SNI", false], ["📡", "Smart DNS", "DNS", false],
];

let lang = (localStorage.getItem("carbon-lang") || (navigator.language || "fa").slice(0, 2)) === "en" ? "en" : "fa";
let release = null;
const FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹";
const num = (s) => (lang === "fa" ? String(s).replace(/\d/g, (d) => FA_DIGITS[d]) : String(s));
const fmt = (n) => (n >= 1000 ? (n / 1000).toFixed(1).replace(/\.0$/, "") + "k" : String(n));

function render() {
  const t = T[lang];
  document.documentElement.lang = lang;
  document.documentElement.dir = lang === "fa" ? "rtl" : "ltr";
  document.title = lang === "fa" ? "Carbon 4 — کلاینت رایگان ضدفیلتر اندروید" : "Carbon 4 — free anti-censorship VPN for Android";
  document.querySelectorAll("[data-i18n]").forEach((el) => { const k = el.dataset.i18n; if (t[k]) el.textContent = t[k]; });
  document.getElementById("lang").textContent = t.lang_btn;

  const news = document.getElementById("news");
  news.innerHTML = "";
  NEWS.forEach(([, fa, faBody, en, enBody], i) => {
    const d = document.createElement("article");
    d.className = "card";
    d.innerHTML = `<span class="no">${num(String(i + 1).padStart(2, "0"))}</span><h3></h3><p></p>`;
    d.querySelector("h3").textContent = lang === "fa" ? fa : en;
    d.querySelector("p").textContent = lang === "fa" ? faBody : enBody;
    news.appendChild(d);
  });

  const list = document.getElementById("engine-list");
  list.innerHTML = "";
  ENGINES.forEach(([e, name, kind, full]) => {
    const li = document.createElement("li");
    li.innerHTML = `<span class="e"></span><div><b></b><span></span></div><i class="tag ${full ? "full" : ""}"></i>`;
    li.querySelector(".e").textContent = e;
    li.querySelector("b").textContent = name;
    li.querySelector("div span").textContent = kind;
    li.querySelector(".tag").textContent = full ? t.full : t.light;
    list.appendChild(li);
  });
  applyRelease();
}

const ASSETS = { arm64: /arm64-v8a.*\.apk$/, universal: /universal.*\.apk$/, v7: /armeabi-v7a.*\.apk$/, x64: /x86_64.*\.apk$/ };

function applyRelease() {
  if (!release) return;
  const { latest, total, stars } = release;
  if (total) document.getElementById("stat-downloads").textContent = num(fmt(total));
  if (stars != null) document.getElementById("stat-stars").textContent = num(fmt(stars));
  if (!latest) return;
  document.getElementById("stat-version").textContent = num(latest.tag_name.replace(/^v/, ""));
  const find = (re) => (latest.assets || []).find((a) => re.test(a.name));
  document.querySelectorAll(".ticket").forEach((el) => {
    const a = find(ASSETS[el.dataset.asset]);
    if (!a) return;
    el.href = a.browser_download_url;
    el.querySelector("small").textContent = `${num((a.size / 1048576).toFixed(1))} MB`;
  });
  const arm = find(ASSETS.arm64);
  if (arm) {
    document.getElementById("cta-apk").href = arm.browser_download_url;
    document.getElementById("cta-meta").textContent = `ARM64 · ${latest.tag_name} · ${(arm.size / 1048576).toFixed(1)} MB`;
  }
  const date = new Date(latest.published_at).toLocaleDateString(lang === "fa" ? "fa-IR" : "en-GB", { year: "numeric", month: "long", day: "numeric" });
  document.getElementById("release-note").textContent = `${latest.name || latest.tag_name} · ${T[lang].released} ${date}`;
}

async function json(url) {
  const r = await fetch(url, { cache: "no-store" });
  if (!r.ok) throw new Error(r.status);
  return r.json();
}

// GitHub's API is often filtered or rate-limited; shields.io carries the same counts.
async function loadRelease() {
  release = { latest: null, total: 0, stars: null };
  try {
    const rels = await json(`https://api.github.com/repos/${REPO}/releases?per_page=50`);
    rels.forEach((r) => (r.assets || []).forEach((a) => (release.total += a.download_count || 0)));
    release.latest = rels.find((r) => !r.draft && !r.prerelease) || null;
  } catch (_) {
    try { release.total = parseInt((await json(`https://img.shields.io/github/downloads/${REPO}/total.json`)).value, 10) || 0; } catch (_) {}
  }
  try { release.stars = (await json(`https://api.github.com/repos/${REPO}`)).stargazers_count; }
  catch (_) {
    try { release.stars = parseInt((await json(`https://img.shields.io/github/stars/${REPO}.json`)).value, 10); } catch (_) {}
  }
  applyRelease();
}

document.getElementById("lang").addEventListener("click", () => {
  lang = lang === "fa" ? "en" : "fa";
  try { localStorage.setItem("carbon-lang", lang); } catch (_) {}
  render();
});

render();
loadRelease();
