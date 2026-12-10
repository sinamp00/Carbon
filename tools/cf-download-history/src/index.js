import { FONT_STYLE } from "./font.js";

const REPO = "sinamp00/Carbon";
const CREATED_AT = "2026-11-10T22:47:26Z";
const KV_KEY = "history:v1";
const REFRESH_TTL_MS = 15 * 60 * 1000;

const PLOT_X = 70;
const PLOT_Y = 60;
const PLOT_W = 700;
const PLOT_H = 423.333;

const SEED_POINTS = [
  { t: "2026-11-10T22:47:26Z", downloads: 0 },
  { t: "2026-11-12T18:00:00Z", downloads: 7 },
  { t: "2026-11-15T18:00:00Z", downloads: 34 },
  { t: "2026-11-19T18:00:00Z", downloads: 40 },
  { t: "2026-11-25T12:00:00Z", downloads: 56 },
  { t: "2026-11-30T18:00:00Z", downloads: 69 },
  { t: "2026-12-05T18:00:00Z", downloads: 80 },
  { t: "2026-12-09T22:00:00Z", downloads: 87 },
  { t: "2026-12-10T00:27:15Z", downloads: 98 },
];

function parseIsoMs(ts) {
  return Date.parse(ts);
}

function niceYAxis(maxVal) {
  if (maxVal <= 5) {
    const top = Math.max(5, maxVal);
    return { top, ticks: Array.from({ length: top }, (_, i) => i + 1) };
  }
  const rawStep = maxVal / 5;
  const mag = 10 ** Math.floor(Math.log10(rawStep));
  const norm = rawStep / mag;
  let step;
  if (norm <= 1.0) step = 1 * mag;
  else if (norm <= 2.0) step = 2 * mag;
  else if (norm <= 2.5) step = mag >= 10 ? 25 * Math.floor(mag / 10) : 2;
  else if (norm <= 5.0) step = 5 * mag;
  else step = 10 * mag;
  step = Math.max(1, Math.round(step));
  let top = Math.ceil(maxVal / step) * step;
  if (top === maxVal) top += step;
  const ticks = [];
  for (let v = step; v <= top; v += step) ticks.push(v);
  return { top, ticks };
}

function monotoneXSvgPath(points) {
  const n = points.length;
  if (n === 0) return "";
  if (n === 1) return `M${points[0][0].toFixed(3)} ${points[0][1].toFixed(3)}`;
  if (n === 2) {
    return `M${points[0][0].toFixed(3)} ${points[0][1].toFixed(3)}L${points[1][0].toFixed(3)} ${points[1][1].toFixed(3)}`;
  }

  const xs = points.map((p) => p[0]);
  const ys = points.map((p) => p[1]);
  const h = [];
  const s = [];
  for (let i = 0; i < n - 1; i++) {
    const dx = xs[i + 1] - xs[i];
    h.push(dx);
    s.push(dx > 1e-9 ? (ys[i + 1] - ys[i]) / dx : 0);
  }

  const m = new Array(n).fill(0);
  for (let i = 1; i < n - 1; i++) {
    if (s[i - 1] * s[i] <= 0) {
      m[i] = 0;
    } else {
      const pVal = (s[i - 1] * h[i] + s[i] * h[i - 1]) / (h[i - 1] + h[i]);
      m[i] = (s[i] > 0 ? 1 : -1) * Math.min(Math.abs(s[i - 1]), Math.abs(s[i]), 0.5 * Math.abs(pVal));
    }
  }

  const endpointSlope = (h0, h1, s0, s1) => {
    const p0 = h0 + h1 > 1e-9 ? ((2 * h0 + h1) * s0 - h0 * s1) / (h0 + h1) : s0;
    if (p0 * s0 <= 0) return 0;
    if (s0 * s1 <= 0 && Math.abs(p0) > Math.abs(3 * s0)) return 3 * s0;
    return Math.abs(p0) <= Math.abs(3 * s0) ? p0 : 3 * s0;
  };

  m[0] = endpointSlope(h[0], h[1], s[0], s[1]);
  m[n - 1] = endpointSlope(h[n - 2], h[n - 3], s[n - 2], s[n - 3]);

  const cmds = [`M${xs[0].toFixed(3)} ${ys[0].toFixed(3)}`];
  for (let i = 0; i < n - 1; i++) {
    const dx = h[i] / 3;
    const cx1 = xs[i] + dx;
    const cy1 = ys[i] + dx * m[i];
    const cx2 = xs[i + 1] - dx;
    const cy2 = ys[i + 1] - dx * m[i + 1];
    cmds.push(`C${cx1.toFixed(3)} ${cy1.toFixed(3)},${cx2.toFixed(3)} ${cy2.toFixed(3)},${xs[i + 1].toFixed(3)} ${ys[i + 1].toFixed(3)}`);
  }
  return cmds.join("");
}

const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

function fmtDateLabel(ms, includeYear) {
  const d = new Date(ms);
  const mon = MONTHS[d.getUTCMonth()];
  if (includeYear) return `${mon} ${d.getUTCFullYear()}`;
  const day = String(d.getUTCDate()).padStart(2, "0");
  return `${mon} ${day}`;
}

function chooseDateTicks(tStartMs, tEndMs) {
  const totalMs = Math.max(1, tEndMs - tStartMs);
  const spanDays = totalMs / 86400000;
  const candidates = [];

  const startDate = new Date(tStartMs);
  let curMs = Date.UTC(startDate.getUTCFullYear(), startDate.getUTCMonth(), startDate.getUTCDate()) + 86400000;
  let includeYear = false;

  if (spanDays <= 45) {
    while (curMs <= tEndMs) {
      if (new Date(curMs).getUTCDay() === 0) candidates.push(curMs);
      curMs += 86400000;
    }
  } else if (spanDays <= 120) {
    const sundays = [];
    while (curMs <= tEndMs) {
      if (new Date(curMs).getUTCDay() === 0) sundays.push(curMs);
      curMs += 86400000;
    }
    for (let i = 0; i < sundays.length; i += 2) candidates.push(sundays[i]);
  } else {
    includeYear = spanDays > 300;
    let y = startDate.getUTCFullYear();
    let mo = startDate.getUTCMonth() + 1;
    if (mo > 11) {
      y += 1;
      mo = 0;
    }
    const stepM = spanDays <= 365 ? 1 : 2;
    while (true) {
      const ms = Date.UTC(y, mo, 1);
      if (ms > tEndMs) break;
      candidates.push(ms);
      mo += stepM;
      while (mo > 11) {
        y += 1;
        mo -= 12;
      }
    }
  }

  const ticks = [];
  for (const ms of candidates) {
    const x = ((ms - tStartMs) / totalMs) * PLOT_W;
    if (x >= 24 && x <= PLOT_W - 20) {
      ticks.push([x, fmtDateLabel(ms, includeYear)]);
    }
  }
  return ticks;
}

function renderSvg(points, dark) {
  const bg = dark ? "#0d1117" : "#fff";
  const ink = dark ? "#fff" : "#000";
  const lineColor = dark ? "#00f5a0" : "#059669";
  const badgeBg = dark ? "#161b22" : "#ecfdf5";
  const badgeStroke = lineColor;

  const tStartMs = parseIsoMs(CREATED_AT);
  const nowMs = Date.now();
  const sorted = [...points]
    .map((p) => [parseIsoMs(p.t), Number(p.downloads) || 0])
    .sort((a, b) => a[0] - b[0]);

  const tEndMs = Math.max(nowMs, sorted[sorted.length - 1][0]);
  const maxDl = Math.max(...sorted.map((p) => p[1]), 1);
  const { top: yTop, ticks: yTicks } = niceYAxis(maxDl);
  const totalMs = Math.max(1, tEndMs - tStartMs);

  const pxPoints = [];
  for (const [tMs, val] of sorted) {
    const x = Math.max(0, Math.min(PLOT_W, ((tMs - tStartMs) / totalMs) * PLOT_W));
    const y = PLOT_H - (val / yTop) * PLOT_H;
    if (pxPoints.length > 0 && Math.abs(x - pxPoints[pxPoints.length - 1][0]) < 0.5) {
      pxPoints[pxPoints.length - 1] = [x, Math.min(pxPoints[pxPoints.length - 1][1], y)];
    } else {
      pxPoints.push([x, y]);
    }
  }

  const curveD = monotoneXSvgPath(pxPoints);
  const xTicks = chooseDateTicks(tStartMs, tEndMs);

  const xTicksSvg = xTicks
    .map(
      ([x, label]) =>
        `<text y="6" fill="currentColor" class="tick" dy=".71em" style="font-family:xkcd;font-size:16px;fill:${ink}" transform="translate(${x.toFixed(3)} ${PLOT_H.toFixed(3)})">${label}</text>`
    )
    .join("");

  const yTicksSvgParts = [
    `<g class="tick"><path stroke="currentColor" d="M0 ${(PLOT_H + 0.5).toFixed(3)}h-1"/><text x="-7" fill="currentColor" dy=".32em" style="font-family:xkcd;font-size:16px;fill:${ink}" transform="translate(0 ${(PLOT_H + 0.5).toFixed(3)})"> </text></g>`,
  ];
  for (const val of yTicks) {
    const y = PLOT_H - (val / yTop) * (PLOT_H - 0.5);
    yTicksSvgParts.push(
      `<g class="tick"><path stroke="currentColor" d="M0 ${y.toFixed(3)}h-1"/><text x="-7" fill="currentColor" dy=".32em" style="font-family:xkcd;font-size:16px;fill:${ink}" transform="translate(0 ${y.toFixed(3)})">${val}</text></g>`
    );
  }

  return (
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 800 533.333" width="800" height="533.333" style="stroke-width:3;font-family:xkcd;background:${bg}">` +
    `<defs>${FONT_STYLE}</defs>` +
    `<filter id="xkcdify" width="100%" height="100%" x="-5" y="-5" filterUnits="userSpaceOnUse">` +
    `<feTurbulence baseFrequency=".05" result="noise" type="fractalNoise"/>` +
    `<feDisplacementMap in="SourceGraphic" in2="noise" scale="5" xChannelSelector="R" yChannelSelector="G"/>` +
    `</filter>` +
    `<g pointer-events="all" transform="translate(${PLOT_X} ${PLOT_Y})">` +
    `<text style="font-family:xkcd;font-size:15px;fill:#666" text-anchor="end" transform="translate(696 463.333)">github.com/${REPO}</text>` +
    `<g fill="none" class="xaxis" font-family="sans-serif" font-size="10" text-anchor="middle">` +
    `<path stroke="currentColor" d="M.5.5h700" class="domain" filter="url(#xkcdify)" style="stroke:${ink}" transform="translate(0 ${PLOT_H.toFixed(3)})"/>` +
    xTicksSvg +
    `</g>` +
    `<g fill="none" class="yaxis" font-family="sans-serif" font-size="10" text-anchor="end">` +
    `<path stroke="currentColor" d="M-1 ${(PLOT_H + 0.5).toFixed(3)}H.5V.5H-1" class="domain" filter="url(#xkcdify)" style="stroke:${ink}"/>` +
    yTicksSvgParts.join("") +
    `</g>` +
    `<path fill="none" stroke="${lineColor}" stroke-width="3" stroke-linecap="round" d="${curveD}" class="xkcd-chart-xyline" filter="url(#xkcdify)"/>` +
    `<rect width="136.102" height="32" fill-opacity=".85" stroke="${ink}" stroke-width="2" filter="url(#xkcdify)" rx="5" ry="5" style="fill:${bg}" transform="translate(8 5)"/>` +
    `<g transform="translate(8 5)">` +
    `<rect width="8" height="8" x="7" y="12" filter="url(#xkcdify)" rx="2" ry="2" style="fill:${lineColor}"/>` +
    `<text x="21" y="20" style="font-family:xkcd;font-size:15px;fill:${ink}">${REPO.toLowerCase()}</text>` +
    `</g>` +
    `</g>` +
    `<g transform="translate(298 12)">` +
    `<circle cx="11" cy="11" r="10" fill="${badgeBg}" stroke="${badgeStroke}" stroke-width="1.8"/>` +
    `<path d="M11 5.5v8m0 0l-3.2-3.2M11 13.5l3.2-3.2M6.8 16.2h8.4" fill="none" stroke="${badgeStroke}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>` +
    `</g>` +
    `<text x="413" y="30" style="font-family:xkcd;font-size:20px;font-weight:700;fill:${ink}" text-anchor="middle">Download History</text>` +
    `<text x="50%" y="523.333" style="font-family:xkcd;font-size:17px;fill:${ink}" text-anchor="middle">Date</text>` +
    `<text x="-217" y="24" dy=".75em" style="font-family:xkcd;font-size:17px;fill:${ink}" text-anchor="end" transform="rotate(-90)">GitHub Downloads</text>` +
    `</svg>`
  );
}

async function loadState(env) {
  if (env.STATS_KV) {
    const raw = await env.STATS_KV.get(KV_KEY, "json");
    if (raw && Array.isArray(raw.points) && raw.points.length > 0) {
      return raw;
    }
  }
  return {
    points: SEED_POINTS.map((p) => ({ ...p })),
    etag: "",
    lastCheckedAt: 0,
    totalDownloads: SEED_POINTS[SEED_POINTS.length - 1].downloads,
  };
}

async function syncDownloads(env, force = false) {
  const state = await loadState(env);
  const nowMs = Date.now();
  if (!force && state.lastCheckedAt && nowMs - state.lastCheckedAt < REFRESH_TTL_MS) {
    return state;
  }

  const headers = {
    Accept: "application/vnd.github+json",
    "User-Agent": "carbon-download-history-cf-worker/1.0",
  };
  if (env.GITHUB_TOKEN) {
    headers.Authorization = `Bearer ${env.GITHUB_TOKEN}`;
  }
  if (state.etag && !force) {
    headers["If-None-Match"] = state.etag;
  }

  const resp = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=100`, { headers });
  if (resp.status === 304) {
    state.lastCheckedAt = nowMs;
    if (env.STATS_KV) {
      await env.STATS_KV.put(KV_KEY, JSON.stringify(state));
    }
    return state;
  }
  if (!resp.ok) {
    return state;
  }

  const releases = await resp.json();
  let liveTotal = 0;
  for (const rel of releases) {
    for (const asset of rel.assets || []) {
      liveTotal += Number(asset.download_count) || 0;
    }
  }

  const nowIso = new Date(nowMs).toISOString().replace(/\.\d{3}Z$/, "Z");
  const todayPrefix = nowIso.slice(0, 10);
  const pts = state.points;

  if (pts.length > 0 && pts[pts.length - 1].t.startsWith(todayPrefix)) {
    const prev = Number(pts[pts.length - 1].downloads) || 0;
    if (liveTotal > prev) {
      pts[pts.length - 1] = { t: nowIso, downloads: liveTotal };
    }
  } else {
    const prevMax = pts.reduce((m, p) => Math.max(m, Number(p.downloads) || 0), 0);
    pts.push({ t: nowIso, downloads: Math.max(prevMax, liveTotal) });
  }

  state.etag = resp.headers.get("etag") || state.etag || "";
  state.lastCheckedAt = nowMs;
  state.totalDownloads = Math.max(liveTotal, state.totalDownloads || 0);

  if (env.STATS_KV) {
    await env.STATS_KV.put(KV_KEY, JSON.stringify(state));
  }
  return state;
}

export default {
  async scheduled(_event, env, ctx) {
    ctx.waitUntil(syncDownloads(env, true));
  },

  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const path = url.pathname.toLowerCase();

    let state = await loadState(env);
    const stale = !state.lastCheckedAt || Date.now() - state.lastCheckedAt >= REFRESH_TTL_MS;
    if (!state.lastCheckedAt) {
      state = await syncDownloads(env, false);
    } else if (stale) {
      ctx.waitUntil(syncDownloads(env, false));
    }

    if (path === "/json" || path === "/stats") {
      return new Response(
        JSON.stringify(
          {
            repo: REPO,
            totalDownloads: state.totalDownloads,
            lastCheckedAt: state.lastCheckedAt ? new Date(state.lastCheckedAt).toISOString() : null,
            points: state.points,
          },
          null,
          2
        ),
        {
          headers: {
            "content-type": "application/json; charset=utf-8",
            "cache-control": "public, max-age=300",
          },
        }
      );
    }

    const themeParam = (url.searchParams.get("theme") || "").toLowerCase();
    const isLight = themeParam === "light" || path.includes("light");
    const svg = renderSvg(state.points, !isLight);

    return new Response(svg, {
      headers: {
        "content-type": "image/svg+xml; charset=utf-8",
        "cache-control": "public, max-age=600, s-maxage=600",
        "access-control-allow-origin": "*",
      },
    });
  },
};
