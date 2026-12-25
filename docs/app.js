// Carbon 4 site: Persian/English, the engine list, and release numbers with a fallback.
const REPO = "sinamp00/Carbon";

const T = {
  fa: {
    nav_designs: "طراحی‌ها", nav_logos: "لوگوها",
    designs_title: "یک برنامه، ده چهره",
    designs_sub: "هر طراحی همهٔ برنامه را عوض می‌کند: صفحهٔ اصلی، نقشه، دکمه‌ها و پیام‌ها. یکی را بزنید و ببینید.",
    logos_title: "لوگوی دلخواه خودتان",
    logos_sub: "سه‌بعدی، میم، فوتبالی و ترندهای روز. آیکن کربن روی گوشی را هر وقت خواستید عوض کنید.",
    map_blocks: "نقشهٔ بلوکی", map_xp: "اطلس ایکس‌پی", map_arcade: "نقشهٔ ۸ بیتی",
    more: "نمایش همه", less: "نمایش کمتر",
    nav_new: "تازه‌ها", nav_engines: "موتورها", nav_download: "دانلود",
    hero_title: "کلاینت رایگان ضدفیلتر اندروید",
    hero_lead: "ده طراحی، موتورهای اختصاصی کربن، سرورهای موزیلا و پینگ واقعی. بدون حساب، بدون تبلیغ، متن‌باز.",
    cta_download: "دانلود کربن ۴", cta_telegram: "کانال تلگرام", cta_obtainium: "نصب و آپدیت خودکار با اوبتینیوم", obtainium_note: "با اوبتینیوم نصب کنید تا آپدیت‌ها خودکار برسند.",
    stat_version: "نسخه", stat_downloads: "دانلود", stat_stars: "ستاره", stat_license: "مجوز",
    shot_home: "خانه", shot_servers: "سرورها", shot_map: "نقشه", shot_settings: "تنظیمات",
    new_title: "تازه‌های کربن ۴",
    engines_title: "موتورها",
    engines_sub: "هر موتور راه دیگری برای عبور از فیلتر است. «آی‌پی خارج» یعنی سایت‌ها شما را در کشور دیگری می‌بینند؛ «آی‌پی ثابت» یعنی فقط فیلتر دور زده می‌شود.",
    share_title: "اشتراک VPN",
    share_body: "دستگاه‌های وصل به هات‌اسپات یا کابل USB از همین VPN استفاده می‌کنند. با روت بدون هیچ تنظیمی؛ بدون روت با پراکسی روی پورت 8899 (HTTP و SOCKS5).",
    download_title: "دانلود",
    download_sub: "روی نسخهٔ قبلی نصب می‌شود؛ لازم نیست اول آن را پاک کنید.",
    t_arm64: "بیشتر گوشی‌های امروزی", t_universal: "همهٔ معماری‌ها در یک فایل", t_v7: "گوشی‌ها و تی‌وی‌باکس‌های قدیمی", t_x64: "شبیه‌سازها و کروم‌بوک",
    foot_free: "کربن رایگان است و همیشه رایگان می‌ماند. اگر به کارتان آمد، در گیت‌هاب به آن ستاره بدهید.",
    released: "منتشرشده در", full: "آی‌پی خارج", light: "آی‌پی ثابت", lang_btn: "EN",
  },
  en: {
    nav_designs: "Designs", nav_logos: "Logos",
    designs_title: "One app, ten faces",
    designs_sub: "Each design changes the whole app: home, map, buttons and messages. Tap one to see it.",
    logos_title: "Pick your own logo",
    logos_sub: "3D materials, memes, football and what is trending. Change Carbon's icon on your phone whenever you like.",
    map_blocks: "Blocks map", map_xp: "XP atlas", map_arcade: "8-bit map",
    more: "Show all", less: "Show fewer",
    nav_new: "What's new", nav_engines: "Engines", nav_download: "Download",
    hero_title: "Free anti-censorship VPN for Android",
    hero_lead: "Ten designs, Carbon's own engines, Mozilla servers and real ping. No account, no ads, open source.",
    cta_download: "Get Carbon 4", cta_telegram: "Telegram channel", cta_obtainium: "Install & auto-update with Obtainium", obtainium_note: "Install with Obtainium so updates arrive automatically.",
    stat_version: "Version", stat_downloads: "Downloads", stat_stars: "Stars", stat_license: "License",
    shot_home: "Home", shot_servers: "Servers", shot_map: "Map", shot_settings: "Settings",
    new_title: "New in Carbon 4",
    engines_title: "Engines",
    engines_sub: "Each engine is a different way past the filter. “New IP” means sites see you in another country; “Same IP” only gets past the filter.",
    share_title: "Share VPN",
    share_body: "Devices on your hotspot or USB cable use this VPN. With root there is nothing to set up; without root, point them at this phone's proxy on port 8899 (HTTP and SOCKS5).",
    download_title: "Download",
    download_sub: "It installs over the older version; no need to remove that first.",
    t_arm64: "Most phones today", t_universal: "Every architecture in one file", t_v7: "Older phones and TV boxes", t_x64: "Emulators and Chromebooks",
    foot_free: "Carbon is free and stays free. If it helps you, give it a star on GitHub.",
    released: "released", full: "New IP", light: "Same IP", lang_btn: "فا",
  },
};

// id, Persian and English name, Persian and English line, page tint
const LOOKS = [
  ["noir", "نوآر", "Noir", "سیاه، دقیق و سریع؛ پرچم کشور خروجی در نقطه‌ها و نام شهر روی تابلوی فرودگاه.", "Black, precise and quick: the exit's flag in dots, the city on an airport board.", "#f2f2ef"],
  ["noir-light", "نوآر سفید", "Noir, white", "همان نوآر برای روز؛ خودش با تم گوشی سیاه یا سفید می‌شود.", "The same Noir for daytime. It turns with your phone's theme.", "#ffffff"],
  ["arcade", "۸ بیتی", "8-bit", "زیر دیوار تونل بزنید و آن طرف پرچم را بالا ببرید.", "Dig under the wall and raise the flag on the other side.", "#ffec27"],
  ["blocks", "بلوکی", "Blocks", "جزیره‌ای در هوا با یک دروازه؛ وقتی وصل شوید روشن می‌شود و روز می‌آید.", "An island in the air with a gate that lights up, and brings the day, when you connect.", "#6cc349"],
  ["ascii", "اسکی", "ASCII", "دنیا از حروف، مثل یک ترمینال قدیمی.", "The world made of letters, as on an old terminal.", "#5cf27e"],
  ["xp", "ایکس‌پی", "XP", "تپهٔ سبز، دکمهٔ شروع و پنجرهٔ وضعیت اتصال، همان‌طور که یادتان هست.", "The green hill, the Start button and the status window, just as you remember.", "#3b8cff"],
  ["glass", "لیکوئید گلس", "Liquid Glass", "شیشه‌ای و شفاف، روی پس‌زمینه‌ای که از پشت دکمه‌ها دیده می‌شود.", "Clear glass over a backdrop you can see through the buttons.", "#7ab8ff"],
  ["bento", "بنتو", "Bento", "همه‌چیز در کاشی‌های رنگی، با چند چیدمان برای صفحهٔ اصلی.", "Everything in coloured tiles, with several home layouts.", "#c7f24e"],
  ["pixel", "پیکسل", "Pixel", "شکل‌های نرم اندروید با رنگ‌های خود گوشی.", "Android's soft shapes in your phone's own colours.", "#d0bcff"],
  ["old", "قدیمی", "Classic", "ساده و سبک، برای کسانی که فقط یک دکمه می‌خواهند.", "Plain and light, for those who only want one button.", "#a8c7fa"],
];

const LOGOS = [["gold","طلا","Gold"],["lava","گدازه","Lava"],["ice","یخ","Ice"],["lightning","صاعقه","Lightning"],["fiber","فیبر کربن","Carbon fibre"],["fur","خز صورتی","Pink fur"],["balloon","بادکنک فویلی","Foil balloon"],["donut","دونات","Donut"],["honey","عسل","Honey"],["water","آب","Water"],["amethyst","آمتیست","Amethyst"],["wool","بافتنی","Knitted"],["bananacat","گربهٔ موزی","Banana cat"],["hamster","همستر غمگین","Sad hamster"],["goose","غاز چاقوکش","Goose with a knife"],["toastcat","گربه‌تست","Toast cat"],["bonk","بونک","Bonk"],["penguin","پنگوئن تنها","Lonely penguin"],["shark","کوسهٔ کتونی‌پوش","Shark in sneakers"],["sideeye","نگاه مشکوک","Side-eye"],["lasercat","گربهٔ لیزری","Laser cat"],["goat","بز جیغ‌زن","Screaming goat"],["hippo","بچه اسب آبی","Baby hippo"],["moai","موآی","Moai"],["skeleton","هنوز منتظرم","Still waiting"],["unicycle","قورباغهٔ تک‌چرخ","Here he comes"],["melting","حالم خوبه","I am fine"],["brain","مغز کهکشانی","Big brain"],["raccoon","مچش رو گرفتیم","Caught"],["seal","فوک خندان","Laughing seal"],["pistachio","شکلات دبی","Pistachio chocolate"],["matcha","ماچا","Iced matcha"],["racer","ماشین مسابقه","Race car"],["coquette","پاپیون صورتی","Pink bow"],["butterfly","پروانه‌ای","Butterflies"],["cyber","سایبرپانک","Cyberpunk"],["vice","غروب ساحل","Sunset"],["drift","دریفت","Drift"],["flamingo","فلامینگو","Flamingo"],["cash","پول","Cash"],["gator","تمساح","Gator"],["palmneon","نخل نئونی","Night palm"],["blaugrana","آبی‌اناری","Blue and garnet"],["royal","سفید سلطنتی","Royal white"],["reds","قرمزها","Reds"],["blues","آبی‌ها","Blues"],["trophy","قهرمان","Champions"],["leather","توپ فوتبال","Football"]];
const LOGOS_FIRST = ["bananacat", "goose", "gold", "vice", "shark", "blaugrana", "lasercat", "flamingo", "skeleton", "lava", "pistachio", "hamster", "drift", "butterfly", "trophy", "donut", "moai", "ice"];

const NEWS = [
  ["ورود با حساب گوگل", "بعد از ورود به موزیلا «برگشت به کربن» را بزنید و سرورها می‌آیند.", "Sign in with Google", "Sign in to Mozilla, tap Back to Carbon and the servers appear."],
  ["بدون حساب هم وصل می‌شود", "نصب کنید و دکمه را بزنید؛ کربن خودش سرور رایگان را انتخاب می‌کند.", "Works without an account", "Install it and press the button: Carbon picks a free server by itself."],
  ["سرورهای موزیلا", "ده‌ها شهر با HTTP/3 و مسیر سریع خودکار روی اینترنتی که موزیلا را کند می‌کند.", "Mozilla servers", "Dozens of cities over HTTP/3, with a faster road where the network slows them down."],
  ["اشتراک VPN بدون روت", "هات‌اسپات و USB؛ بعد از یک بار فعال‌سازی، دستگاه‌های دیگر هیچ تنظیمی لازم ندارند.", "Share it without root", "Hotspot and USB: after a one-time setup other devices need nothing."],
  ["ویجت‌ها", "چهار ویجت: نقشه، پرچم، نمودار سرعت و سرورها، در شکل همان طراحی.", "Widgets", "Four of them: map, flag, speed graph and servers, in the look you chose."],
  ["پینگ واقعی", "از داخل تونل و روی اتصال باز اندازه گرفته می‌شود؛ همان تأخیری که حس می‌کنید.", "Real ping", "Measured through the tunnel on an open connection: the delay you actually feel."],
];

const ENGINES = [
  ["⚡", "Turbo", "MASQUE · HTTP/2", true], ["🐍", "Python", "MASQUE · TLS", true],
  ["🔄", "Dual Tunnel", "MASQUE · nested", true], ["🌐", "Gool", "WireGuard over MASQUE", true],
  ["🛰️", "QUIC", "MASQUE · HTTP/3", true], ["🛡️", "WireGuard", "WireGuard · Noise", true],
  ["💫", "Lantern", "Lantern · 10 countries", true], ["🦊", "Mozilla", "Mozilla · 35+ cities", true],
  ["🎮", "Mozilla MASQUE", "Mozilla · all ports", true], ["🆓", "Psiphon", "Psiphon · no account", true],
  ["☁️", "Serverless", "fragment A / B · OOB", false], ["🎭", "SNI Spoof", "ChatGPT · Google · Speedtest", false],
  ["📡", "DNS", "Encrypted DNS", false],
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
  NEWS.forEach(([fa, faBody, en, enBody], i) => {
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
  renderLooks();
  renderLogos();
  applyRelease();
}

let look = "noir";
function renderLooks() {
  const box = document.getElementById("looks");
  box.innerHTML = "";
  LOOKS.forEach(([id, fa, en]) => {
    const b = document.createElement("button");
    b.type = "button"; b.className = "look"; b.dataset.id = id; b.setAttribute("role", "tab");
    b.innerHTML = `<img src="assets/looks/${id}-home.webp" alt="" loading="lazy" width="540" height="1130" /><span></span>`;
    b.querySelector("span").textContent = lang === "fa" ? fa : en;
    b.onclick = () => { look = id; showLook(); };
    box.appendChild(b);
  });
  showLook();
}
function showLook() {
  const [id, fa, en, faText, enText, tint] = LOOKS.find((l) => l[0] === look);
  document.querySelectorAll(".look").forEach((b) => b.setAttribute("aria-selected", String(b.dataset.id === id)));
  const home = document.getElementById("look-home"), map = document.getElementById("look-settings");
  home.src = `assets/looks/${id}-home.webp`; map.src = `assets/looks/${id}-settings.webp`;
  home.alt = `${en}: home`; map.alt = `${en}: settings`;
  document.getElementById("look-name").textContent = lang === "fa" ? fa : en;
  document.getElementById("look-text").textContent = lang === "fa" ? faText : enText;
  const s = document.getElementById("designs"); s.dataset.look = id; s.style.setProperty("--tint", tint);
}

let allLogos = false;
function renderLogos() {
  const grid = document.getElementById("logo-grid");
  const first = LOGOS_FIRST.map((id) => LOGOS.find((l) => l[0] === id)).filter(Boolean);
  const list = allLogos ? first.concat(LOGOS.filter((l) => !LOGOS_FIRST.includes(l[0]))) : first;
  grid.innerHTML = list.map(([id]) => `<figure><img src="assets/logos/${id}.webp" alt="" width="192" height="192" loading="lazy" /><figcaption></figcaption></figure>`).join("");
  grid.querySelectorAll("figcaption").forEach((el, i) => { el.textContent = list[i][lang === "fa" ? 1 : 2]; });
  const more = document.getElementById("logos-more");
  more.textContent = allLogos ? T[lang].less : `${T[lang].more} (${num(LOGOS.length)})`;
  more.onclick = () => { allLogos = !allLogos; renderLogos(); };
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
    el.hidden = !a;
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
