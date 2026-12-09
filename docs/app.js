// Carbon website: language switch, the route map, the engine list and live links from the latest release.
const REPO = "sinamp00/Carbon";

const T = {
  fa: {
    nav_new: "تازه‌ها", nav_engines: "موتورها", nav_share: "اشتراک VPN", nav_download: "دانلود",
    hero_title: "اینترنت آزاد، رایگان.",
    hero_lead: "کلاینت ضدفیلتر اندروید با ۱۲ موتور و حدود ۳۵ کشور. هر موتور یک راه است؛ اگر یکی فیلتر شد، راه‌های دیگر باز است. بدون حساب کاربری، بدون تبلیغ.",
    cta_download: "دانلود برای اندروید", cta_all: "نسخه‌های دیگر",
    stat_version: "نسخه", stat_downloads: "دانلود", stat_license: "مجوز",
    map_caption: "نقشهٔ نمادین: راه مستقیم فیلتر است؛ موتورهای کربن از راه‌های دیگر می‌رسند.",
    map_phone: "گوشی شما", map_free: "اینترنت آزاد", map_blocked: "فیلتر", map_direct: "مستقیم",
    map_countries: "۳۵ کشور",
    new_title: "تازه‌های کربن ۳",
    f1_t: "اشتراک VPN",
    f1_d: "اینترنت VPN گوشی را با کامپیوتر، گوشی دیگر یا تلویزیون به اشتراک بگذارید؛ از راه هات‌اسپات، کابل USB یا بلوتوث.",
    f2_t: "Carbon Share برای ویندوز",
    f2_d: "مثل PdaNet: کابل را بزنید، یک برنامه را اجرا کنید و همهٔ اینترنت کامپیوتر از کربن رد می‌شود. بدون روت.",
    f3_t: "سایت‌های ایرانی، نیم‌بها",
    f3_d: "سایت‌ها و اپ‌های ایرانی بیرون از VPN باز می‌شوند: ترافیکشان داخلی و نیم‌بها حساب می‌شود، سریع‌ترند و اپ‌های بانکی هم کار می‌کنند.",
    f4_t: "سنجاق کردن سرورها", f4_d: "سرورهای محبوبتان را بالای فهرست نگه دارید؛ در هر سه نمای فهرست.",
    f5_t: "سرورلس نسخهٔ ۶۸", f5_d: "پروفایل Serverless-for-Iran روی هستهٔ Xray نسخهٔ patterniha؛ سریع‌تر و پایدارتر.",
    f6_t: "رادیانس کشوری", f6_d: "رادیانس با سرورهای آلمان، هلند، سوئد و ایتالیا؛ و اگر UDP بسته باشد، خودکار روی TCP می‌رود.",
    engines_title: "۱۲ موتور، ۱۲ راه",
    engines_sub: "برای هر شبکه یک راه: از تونل کامل که IP را عوض می‌کند تا روش‌های بدون سرور.",
    legend_full: "IP عوض می‌شود",
    legend_light: "IP عوض نمی‌شود: برای سایت‌های فیلترشده خوب است، اما اپ‌هایی که IP ایران را مسدود کرده‌اند با آن باز نمی‌شوند.",
    shots_title: "نمای برنامه", s1: "صفحهٔ اصلی", s2: "سرورها", s3: "اشتراک VPN", s4: "تنظیمات",
    share_title: "اشتراک VPN با دستگاه‌های دیگر",
    share_sub: "در کربن به «تنظیمات ← اشتراک VPN» بروید، کلید را روشن کنید و VPN را وصل کنید. بعد یکی از این سه راه:",
    m1_t: "کامپیوتر ویندوز با کابل",
    m1_1: "در تنظیمات اندروید، «اشتراک‌گذاری اینترنت با USB» را روشن کنید.",
    m1_2: "Carbon Share را دانلود و از حالت فشرده خارج کنید.",
    m1_3: "روی CarbonShare.cmd دو بار کلیک کنید و Yes را بزنید.",
    m1_btn: "دانلود Carbon Share",
    m2_t: "دستگاه‌های روی هات‌اسپات",
    m2_1: "هات‌اسپات گوشی را روشن کنید و دستگاه دیگر را به آن وصل کنید.",
    m2_2: "در تنظیمات همان وای‌فای روی دستگاه دیگر، پروکسی را «دستی» کنید.",
    m2_3: "آدرس و پورتی را که کربن نشان می‌دهد وارد کنید (در تلگرام: SOCKS5).",
    m3_t: "گوشی روت‌شده",
    m3_1: "در KernelSU یا Magisk به کربن دسترسی روت بدهید.",
    m3_2: "هات‌اسپات، کابل یا بلوتوث را روشن کنید.",
    m3_3: "دستگاه‌های وصل‌شده بدون هیچ تنظیمی از VPN رد می‌شوند.",
    dl_title: "دانلود",
    dl_sub: "نسخهٔ ۳ روی نسخهٔ ۲ نصب می‌شود و تنظیمات و سرورهایتان می‌ماند. اگر مطمئن نیستید، ARM64 را بگیرید.",
    dl_arm64: "پیشنهادی؛ تقریباً همهٔ گوشی‌ها", dl_universal: "همهٔ معماری‌ها؛ حجم بیشتر",
    dl_armv7: "گوشی‌های قدیمی ۳۲ بیتی", dl_x86: "شبیه‌ساز و کروم‌بوک", dl_share: "Carbon Share برای اشتراک با کابل",
    released: "منتشر شده در", foot: "کربن رایگان و متن‌باز است؛ بدون حساب، بدون تبلیغ.",
    foot_source: "کد منبع در گیت‌هاب", foot_releases: "همهٔ نسخه‌ها", foot_credits: "قدردانی و مجوزها",
    lang_btn: "EN", lang_label: "English",
  },
  en: {
    nav_new: "What's new", nav_engines: "Engines", nav_share: "Share VPN", nav_download: "Download",
    hero_title: "The open internet, for free.",
    hero_lead: "An anti-censorship VPN for Android with 12 engines and about 35 countries. Each engine is a different route: when one is filtered, the others are still open. No account, no ads.",
    cta_download: "Download for Android", cta_all: "Other builds",
    stat_version: "Version", stat_downloads: "Downloads", stat_license: "License",
    map_caption: "A schematic: the direct route is filtered, Carbon's engines get through on other lines.",
    map_phone: "Your phone", map_free: "Open internet", map_blocked: "Filtered", map_direct: "Direct",
    map_countries: "35 countries",
    new_title: "What's new in Carbon 3",
    f1_t: "Share the VPN",
    f1_d: "Share your phone's VPN with a PC, another phone or a TV over the hotspot, a USB cable or Bluetooth.",
    f2_t: "Carbon Share for Windows",
    f2_d: "Like PdaNet: plug in the cable, run one program, and all of the PC's internet goes through Carbon. No root.",
    f3_t: "Iranian sites at half price",
    f3_d: "Iranian sites and apps skip the VPN: their traffic is billed as domestic at half price, they load faster, and banking apps work.",
    f4_t: "Pin servers", f4_d: "Keep your favourite servers at the top, in all three list views.",
    f5_t: "Serverless v68", f5_d: "The Serverless-for-Iran profile on patterniha's Xray fork: faster and steadier.",
    f6_t: "Radiance by country", f6_d: "Radiance servers in Germany, the Netherlands, Sweden and Italy, with an automatic switch to TCP when UDP is blocked.",
    engines_title: "12 engines, 12 routes",
    engines_sub: "A way through on every network: full tunnels that change your IP, or modes that need no server.",
    legend_full: "Changes your IP",
    legend_light: "Keeps your IP: fine for filtered sites, but apps that block Iranian IPs will not open with it.",
    shots_title: "Screenshots", s1: "Home", s2: "Servers", s3: "Share VPN", s4: "Settings",
    share_title: "Share the VPN with other devices",
    share_sub: "In Carbon, open Settings → Share VPN, turn sharing on and connect. Then pick one of three ways:",
    m1_t: "Windows PC over USB",
    m1_1: "Turn on USB tethering in Android's settings.",
    m1_2: "Download Carbon Share and unzip it.",
    m1_3: "Double-click CarbonShare.cmd and answer Yes.",
    m1_btn: "Download Carbon Share",
    m2_t: "Devices on the hotspot",
    m2_1: "Turn on the phone's hotspot and join it from the other device.",
    m2_2: "On that device, set the Wi-Fi network's proxy to Manual.",
    m2_3: "Enter the address and port Carbon shows (in Telegram: SOCKS5).",
    m3_t: "Rooted phone",
    m3_1: "Grant Carbon root in KernelSU or Magisk.",
    m3_2: "Turn on the hotspot, cable or Bluetooth.",
    m3_3: "Connected devices go through the VPN with no setup.",
    dl_title: "Download",
    dl_sub: "Version 3 installs over version 2 and keeps your settings and servers. Not sure which one? Take ARM64.",
    dl_arm64: "Recommended; nearly every phone", dl_universal: "All architectures; larger download",
    dl_armv7: "Older 32-bit phones", dl_x86: "Emulators and Chromebooks", dl_share: "Carbon Share, for sharing over a cable",
    released: "released", foot: "Carbon is free and open source: no account, no ads.",
    foot_source: "Source code on GitHub", foot_releases: "All releases", foot_credits: "Credits & licenses",
    lang_btn: "فا", lang_label: "فارسی",
  },
};

// [English name, Persian name, English description, Persian description, changes the IP, line colour]
const ENGINES = [
  ["MASQUE Turbo", "مسک توربو", "Cloudflare HTTP/2 tunnel with TLS fragmentation; the all-rounder.", "تونل HTTP/2 کلودفلر با تکه‌تکه‌سازی TLS؛ همه‌کاره.", true, "yellow"],
  ["MASQUE Python", "مسک پایتون", "A different TLS fingerprint for strict carriers.", "اثرانگشت TLS متفاوت برای اپراتورهای سخت‌گیر.", true, "orange"],
  ["Dual Tunnel", "تونل دولایه", "Two nested tunnels for stability.", "دو تونل تودرتو برای پایداری بیشتر.", true, "brown"],
  ["Carbon Gool", "کربن گول", "WireGuard inside MASQUE; good for Instagram and YouTube.", "وایرگارد داخل مسک؛ مناسب اینستاگرام و یوتیوب.", true, "pink"],
  ["MASQUE QUIC", "مسک کوییک", "HTTP/3 for home internet; switches to TCP when UDP is blocked.", "HTTP/3 برای اینترنت خانگی؛ اگر UDP بسته باشد روی TCP می‌رود.", true, "sky"],
  ["WireGuard Noise", "وایرگارد نویز", "WireGuard with noise packets; falls back to Gool.", "وایرگارد با بسته‌های نویز؛ در صورت نیاز خودکار روی گول می‌رود.", true, "teal"],
  ["Carbon Falcon", "کربن فالکن", "The Lantern network, best server picked automatically.", "شبکهٔ لنترن با انتخاب خودکار بهترین سرور.", true, "olive"],
  ["Carbon Radiance", "کربن رادیانس", "Lantern, with servers in Germany, the Netherlands, Sweden and Italy.", "لنترن؛ با سرورهای آلمان، هلند، سوئد و ایتالیا.", true, "green"],
  ["Carbon Global", "کربن گلوبال", "About 35 countries: Germany, the Netherlands, Finland, Japan, the US and more.", "حدود ۳۵ کشور: آلمان، هلند، فنلاند، ژاپن، آمریکا و…", true, "blue"],
  ["Serverless", "سرورلس", "No relay server; Serverless-for-Iran v68.", "بدون سرور واسط؛ Serverless-for-Iran نسخهٔ ۶۸.", false, "purple"],
  ["SNI Split", "شکاف دامنه", "Gets past SNI inspection without a relay.", "عبور از بازرسی SNI بدون سرور واسط.", false, "red"],
  ["Smart DNS", "دی‌ان‌اس هوشمند", "Unblocks sanctioned services and lowers game ping.", "رفع تحریم سرویس‌ها و کاهش پینگ بازی.", false, "slate"],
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

let release = null;

const faDigits = (s) => String(s).replace(/\d/g, (d) => "۰۱۲۳۴۵۶۷۸۹"[d]);
const num = (s) => (lang === "fa" ? faDigits(s) : String(s));

// Escape text and, in Persian, isolate Latin runs so names like "Serverless-for-Iran" keep
// their order and do not break at the hyphen inside right-to-left text.
function rich(text) {
  const esc = String(text).replace(/[&<>"]/g, (ch) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[ch]));
  if (lang !== "fa") return esc;
  return esc.replace(/[A-Za-z][A-Za-z0-9.\-\/+_]*(?:[ ][A-Za-z0-9][A-Za-z0-9.\-\/+_]*)*/g, (m) => `<bdi class="lt">${m}</bdi>`);
}

function fmt(n) {
  if (n >= 1e6) return (n / 1e6).toFixed(1) + "M";
  if (n >= 1e3) return (n / 1e3).toFixed(1) + "K";
  return String(n);
}

/* ---------- Route map ---------- */

// Lines in "flow" space: f runs from the phone (930) to the open internet (70);
// c is the cross position. Lines bundle at both ends and fan out in the middle.
const LANES = [
  { k: -2, color: "yellow", name: "MASQUE", stops: [["WARP", 590], ["Gool", 420]] },
  { k: -1, color: "blue", name: "Global", stops: [["DE", 610], ["JP", 480], ["US", 350]], countries: true },
  { k: 0, color: "red", name: null, blocked: 560 },
  { k: 1, color: "green", name: "Lantern", stops: [["NL", 600], ["SE", 440]] },
  { k: 2, color: "purple", name: "Serverless", stops: [["v68", 470]] },
];

function lanePoints(k) {
  const c0 = 200 + k * 24, c1 = 200 + k * 72, d = Math.abs(c1 - c0);
  const fa = 830, fd = 170;
  return [[930, c0], [fa, c0], [fa - d, c1], [fd + d, c1], [fd, c0], [70, c0]];
}

function renderMap() {
  const box = document.getElementById("map");
  if (!box) return;
  const t = T[lang];
  const wide = box.clientWidth >= 620;
  const rtl = lang === "fa";
  const W = wide ? 1000 : 400;
  const H = wide ? 400 : 550;
  // flow/cross to screen
  const P = wide
    ? (f, c) => [rtl ? f : 1000 - f, c]
    : (f, c) => [rtl ? 400 - c : c, 60 + (930 - f) * 0.5];
  const pts = (arr) => arr.map(([f, c]) => P(f, c).map((v) => v.toFixed(1)).join(",")).join(" ");
  const pathD = (arr) => "M" + arr.map(([f, c]) => P(f, c).map((v) => v.toFixed(1)).join(" ")).join(" L");
  const reduce = window.matchMedia && matchMedia("(prefers-reduced-motion: reduce)").matches;
  const out = [];
  const label = (x, y, text, cls = "", anchor = "middle") =>
    `<text class="m-label ${cls}" x="${x.toFixed(1)}" y="${y.toFixed(1)}" text-anchor="${anchor}">${text}</text>`;

  // casing first so crossings read cleanly
  for (const lane of LANES) out.push(`<polyline class="m-casing" points="${pts(lanePoints(lane.k))}"/>`);
  for (const lane of LANES) {
    const p = lanePoints(lane.k);
    const col = `var(--l-${lane.color})`;
    if (lane.blocked) {
      const cut = lane.blocked;
      const live = p.filter(([f]) => f >= cut).concat([[cut, p[0][1]]]);
      const dead = [[cut, p[0][1]]].concat(p.filter(([f]) => f < cut));
      out.push(`<polyline class="m-line" style="stroke:${col}" points="${pts(live)}"/>`);
      out.push(`<polyline class="m-dead" points="${pts(dead)}"/>`);
    } else {
      out.push(`<polyline class="m-line" style="stroke:${col}" points="${pts(p)}"/>`);
    }
  }
  // stops and labels
  for (const lane of LANES) {
    const p = lanePoints(lane.k);
    const c1 = p[2][1];
    if (lane.blocked) {
      const [x, y] = P(lane.blocked, c1);
      out.push(`<circle class="m-block" cx="${x}" cy="${y}" r="15"/>`);
      out.push(`<path class="m-x" d="M${x - 6} ${y - 6} L${x + 6} ${y + 6} M${x + 6} ${y - 6} L${x - 6} ${y + 6}"/>`);
      if (wide) out.push(label(x, y + 38, t.map_blocked, "", "middle"));
      else out.push(label(x + (rtl ? -24 : 24), y + 5, t.map_blocked, "", rtl ? "end" : "start"));
      continue;
    }
    for (const [name, f] of lane.stops) {
      const [x, y] = P(f, c1);
      out.push(`<circle class="m-stop" cx="${x}" cy="${y}" r="8"/>`);
      if (wide) out.push(label(x, y - 18, name, "small"));
      else out.push(label(x + (rtl ? -15 : 15), y + 5, name, "small", rtl ? "end" : "start"));
    }
    if (wide && lane.name) {
      // line bullet just after the fan-out bend
      const [bx, by] = P(p[2][0] - 48, c1);
      const w = lane.name.length * 8.6 + 22;
      const x0 = bx - w / 2;
      const ink = lane.color === "yellow" ? "#15130a" : "#fff";
      out.push(`<rect x="${x0.toFixed(1)}" y="${by - 12}" width="${w.toFixed(1)}" height="24" rx="12" fill="var(--l-${lane.color})" stroke="var(--paper)" stroke-width="3"/>`);
      out.push(`<text class="m-name" x="${bx.toFixed(1)}" y="${by + 4.5}" text-anchor="middle" fill="${ink}">${lane.name}</text>`);
    }
  }
  // hubs: the phone and the open internet
  const hub = (f, text, sub) => {
    const a = P(f, 200 - 2 * 24 - 4), b = P(f, 200 + 2 * 24 + 4);
    const x = Math.min(a[0], b[0]) - 14, y = Math.min(a[1], b[1]) - 14;
    const w = Math.abs(a[0] - b[0]) + 28, h = Math.abs(a[1] - b[1]) + 28;
    out.push(`<rect class="m-hub" x="${x}" y="${y}" width="${w}" height="${h}" rx="${Math.min(w, h) / 2}"/>`);
    if (wide) out.push(label(x + w / 2, y + h + 32, text, "big"));
    else out.push(label(200, sub ? y + h + 34 : y - 16, text, "big"));
  };
  hub(930, t.map_phone, false);
  hub(70, t.map_free, true);

  // trains on the open lines; the red one stops at the block
  if (!reduce) {
    LANES.forEach((lane, i) => {
      const p = lanePoints(lane.k);
      const path = lane.blocked ? p.filter(([f]) => f >= lane.blocked + 20).concat([[lane.blocked + 20, p[0][1]]]) : p;
      const dur = lane.blocked ? 3.2 : 7 + i * 0.9;
      out.push(`<g><rect class="m-train" x="-13" y="-6" width="26" height="12" rx="6"/>` +
        `<animateMotion dur="${dur}s" begin="0s" repeatCount="indefinite" rotate="auto" path="${pathD(path)}" ${lane.blocked ? 'keyPoints="0;1;1" keyTimes="0;0.6;1" calcMode="linear"' : ""}/></g>`);
    });
  }

  box.innerHTML = `<svg viewBox="-20 ${wide ? -10 : -10} ${W + 40} ${H + 20}" role="img" aria-label="${t.map_caption}">${out.join("")}</svg>` +
    (wide ? "" : `<ul class="map-legend">${LANES.filter((l) => l.name).map((l) => `<li><i style="--c: var(--l-${l.color})"></i>${l.name}</li>`).join("")}<li class="off"><i></i>${t.map_direct}</li></ul>`);
}

/* ---------- Engines ---------- */

function renderEngines() {
  const box = document.getElementById("engine-list");
  box.innerHTML = "";
  for (const [en, fa, dEn, dFa, changesIp, color] of ENGINES) {
    const li = document.createElement("li");
    li.className = "engine";
    li.style.setProperty("--c", `var(--l-${color})`);
    const sub = lang === "fa" ? `<small dir="ltr">${en}</small>` : "";
    li.innerHTML = `<span class="bar" aria-hidden="true"></span>` +
      `<div><b>${lang === "fa" ? fa : en}${sub}</b><p>${rich(lang === "fa" ? dFa : dEn)}</p></div>` +
      `<i class="tick ${changesIp ? "full" : "light"}" title="${changesIp ? T[lang].legend_full : ""}"></i>`;
    box.appendChild(li);
  }
}

/* ---------- Release data ---------- */

function applyRelease() {
  if (!release) return;
  const { latest, total } = release;
  document.getElementById("stat-downloads").textContent = num(fmt(total));
  document.getElementById("stat-version").textContent = num(latest.tag_name.replace(/^v/, ""));
  const find = (re) => (latest.assets || []).find((a) => re.test(a.name));
  const mb = (a) => `${num((a.size / 1048576).toFixed(1))} MB`;
  document.querySelectorAll("#downloads .ticket").forEach((el) => {
    const a = find(ASSETS[el.dataset.asset]);
    if (!a) return;
    el.href = a.browser_download_url;
    el.querySelector("small").textContent = mb(a);
  });
  const arm = find(ASSETS.arm64);
  if (arm) {
    document.getElementById("cta-apk").href = arm.browser_download_url;
    document.getElementById("cta-meta").textContent = `ARM64 · ${latest.tag_name} · ${(arm.size / 1048576).toFixed(1)} MB`;
  }
  const zip = find(ASSETS.share);
  if (zip) document.getElementById("share-zip").href = zip.browser_download_url;
  const date = new Date(latest.published_at).toLocaleDateString(lang === "fa" ? "fa-IR" : "en-GB", { year: "numeric", month: "long", day: "numeric" });
  document.getElementById("release-note").textContent = `${latest.name || latest.tag_name} · ${T[lang].released} ${date}`;
}

async function loadRelease() {
  try {
    const res = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=30`);
    if (!res.ok) return;
    const releases = await res.json();
    let total = 0;
    releases.forEach((r) => (r.assets || []).forEach((a) => (total += a.download_count || 0)));
    const latest = releases.find((r) => !r.draft && !r.prerelease);
    if (!latest) return;
    release = { latest, total };
    applyRelease();
  } catch (_) {
    // Offline or rate-limited: the static links to the releases page still work.
  }
}

/* ---------- Language ---------- */

function apply() {
  const t = T[lang];
  document.documentElement.lang = lang;
  document.documentElement.dir = lang === "fa" ? "rtl" : "ltr";
  document.title = lang === "fa" ? "Carbon — کلاینت رایگان ضدفیلتر اندروید" : "Carbon — free anti-censorship VPN for Android";
  document.querySelectorAll("[data-i18n]").forEach((el) => {
    const key = el.getAttribute("data-i18n");
    if (t[key]) el.innerHTML = rich(t[key]);
  });
  const btn = document.getElementById("lang");
  btn.textContent = t.lang_btn;
  btn.setAttribute("aria-label", t.lang_label);
  btn.lang = lang === "fa" ? "en" : "fa";
  if (!release) document.getElementById("stat-version").textContent = num("3.0.0");
  renderEngines();
  renderMap();
  applyRelease();
}

document.getElementById("lang").addEventListener("click", () => {
  lang = lang === "fa" ? "en" : "fa";
  try { localStorage.setItem("carbon-lang", lang); } catch (_) {}
  apply();
});

let lastWide = null;
if ("ResizeObserver" in window) {
  new ResizeObserver(() => {
    const wide = document.getElementById("map").clientWidth >= 620;
    if (wide !== lastWide) { lastWide = wide; renderMap(); }
  }).observe(document.getElementById("map"));
}

apply();
loadRelease();
