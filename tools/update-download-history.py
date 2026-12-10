#!/usr/bin/env python3
"""
Updates docs/assets/download-history.json from live GitHub Releases API and
regenerates docs/assets/download-history-dark.svg and download-history-light.svg
matching star-history.com's exact XKCD layout and D3 curveMonotoneX spline.
"""

from __future__ import annotations

import datetime as dt
import json
import math
import re
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS_DIR = ROOT / "docs" / "assets"
JSON_PATH = ASSETS_DIR / "download-history.json"
DARK_SVG_PATH = ASSETS_DIR / "download-history-dark.svg"
LIGHT_SVG_PATH = ASSETS_DIR / "download-history-light.svg"

PLOT_X = 70.0
PLOT_Y = 60.0
PLOT_W = 700.0
PLOT_H = 423.333


def parse_iso(ts: str) -> dt.datetime:
    return dt.datetime.fromisoformat(ts.replace("Z", "+00:00")).astimezone(dt.timezone.utc)


def extract_embedded_font_css() -> str:
    for p in (DARK_SVG_PATH, LIGHT_SVG_PATH):
        if p.exists():
            text = p.read_text(encoding="utf-8")
            m = re.search(r"(<style>@font-face\{[^<]+\}</style>)", text)
            if m:
                return m.group(1)
    raise RuntimeError("Could not extract embedded xkcd @font-face from existing SVG.")


def fetch_live_downloads(repo: str) -> tuple[dt.datetime, int]:
    url = f"https://api.github.com/repos/{repo}/releases?per_page=100"
    req = urllib.request.Request(
        url,
        headers={
            "Accept": "application/vnd.github+json",
            "User-Agent": "carbon-download-history-updater",
        },
    )
    with urllib.request.urlopen(req, timeout=20) as resp:
        releases = json.loads(resp.read().decode("utf-8"))
    total = 0
    for rel in releases:
        for asset in rel.get("assets", []):
            total += int(asset.get("download_count", 0))
    now = dt.datetime.now(dt.timezone.utc).replace(microsecond=0)
    return now, total


def nice_y_axis(max_val: int) -> tuple[int, list[int]]:
    if max_val <= 5:
        top = max(5, max_val)
        return top, list(range(1, top + 1))
    raw_step = max_val / 5.0
    mag = 10 ** math.floor(math.log10(raw_step))
    norm = raw_step / mag
    if norm <= 1.0:
        step = 1 * mag
    elif norm <= 2.0:
        step = 2 * mag
    elif norm <= 2.5:
        step = 25 * (mag // 10) if mag >= 10 else 2
    elif norm <= 5.0:
        step = 5 * mag
    else:
        step = 10 * mag
    step = max(1, int(step))
    top = int(math.ceil(max_val / step) * step)
    if top == max_val:
        top += step
    ticks = list(range(step, top + 1, step))
    return top, ticks


def monotone_x_svg_path(points: list[tuple[float, float]]) -> str:
    """Exact D3 curveMonotoneX (Steffen/Fritsch-Carlson) cubic Bezier path with zero overshoot."""
    n = len(points)
    if n == 0:
        return ""
    if n == 1:
        x0, y0 = points[0]
        return f"M{x0:.3f} {y0:.3f}"
    if n == 2:
        (x0, y0), (x1, y1) = points
        return f"M{x0:.3f} {y0:.3f}L{x1:.3f} {y1:.3f}"

    xs = [p[0] for p in points]
    ys = [p[1] for p in points]
    h = [xs[i + 1] - xs[i] for i in range(n - 1)]
    s = [(ys[i + 1] - ys[i]) / h[i] if h[i] > 1e-9 else 0.0 for i in range(n - 1)]

    m = [0.0] * n
    for i in range(1, n - 1):
        if s[i - 1] * s[i] <= 0.0:
            m[i] = 0.0
        else:
            p_val = (s[i - 1] * h[i] + s[i] * h[i - 1]) / (h[i - 1] + h[i])
            m[i] = (1.0 if s[i] > 0 else -1.0) * min(abs(s[i - 1]), abs(s[i]), 0.5 * abs(p_val))

    # Endpoint slopes (Steffen one-sided, clamped for monotonicity)
    def endpoint_slope(h0: float, h1: float, s0: float, s1: float) -> float:
        p0 = ((2.0 * h0 + h1) * s0 - h0 * s1) / (h0 + h1) if (h0 + h1) > 1e-9 else s0
        if p0 * s0 <= 0.0:
            return 0.0
        if (s0 * s1 <= 0.0) and (abs(p0) > abs(3.0 * s0)):
            return 3.0 * s0
        return p0 if abs(p0) <= abs(3.0 * s0) else 3.0 * s0

    m[0] = endpoint_slope(h[0], h[1], s[0], s[1])
    m[-1] = endpoint_slope(h[-1], h[-2], s[-1], s[-2])

    cmds = [f"M{xs[0]:.3f} {ys[0]:.3f}"]
    for i in range(n - 1):
        dx = h[i] / 3.0
        cx1 = xs[i] + dx
        cy1 = ys[i] + dx * m[i]
        cx2 = xs[i + 1] - dx
        cy2 = ys[i + 1] - dx * m[i + 1]
        cmds.append(f"C{cx1:.3f} {cy1:.3f},{cx2:.3f} {cy2:.3f},{xs[i + 1]:.3f} {ys[i + 1]:.3f}")
    return "".join(cmds)


def choose_date_ticks(t_start: dt.datetime, t_end: dt.datetime) -> list[tuple[float, str]]:
    total_sec = max(1.0, (t_end - t_start).total_seconds())
    span_days = total_sec / 86400.0

    # Match D3 / star-history.com ticks (~4-6 evenly spaced calendar ticks)
    candidates: list[dt.datetime] = []
    cur = dt.datetime(t_start.year, t_start.month, t_start.day, tzinfo=dt.timezone.utc) + dt.timedelta(days=1)

    if span_days <= 45:
        # Weekly Sunday ticks (exact match to D3 d3.utcWeek)
        while cur <= t_end:
            if cur.weekday() == 6:  # Sunday
                candidates.append(cur)
            cur += dt.timedelta(days=1)
        fmt = "%b %d"
    elif span_days <= 120:
        # Bi-weekly Sunday ticks
        sundays = []
        while cur <= t_end:
            if cur.weekday() == 6:
                sundays.append(cur)
            cur += dt.timedelta(days=1)
        candidates = sundays[::2]
        fmt = "%b %d"
    else:
        # Monthly 1st-of-month ticks
        y, mo = t_start.year, t_start.month + 1
        if mo > 12:
            y, mo = y + 1, 1
        while True:
            d = dt.datetime(y, mo, 1, tzinfo=dt.timezone.utc)
            if d > t_end:
                break
            candidates.append(d)
            step_m = 1 if span_days <= 365 else 2
            mo += step_m
            while mo > 12:
                y += 1
                mo -= 12
        fmt = "%b %Y" if span_days > 300 else "%b %d"

    ticks: list[tuple[float, str]] = []
    for c in candidates:
        x = ((c - t_start).total_seconds() / total_sec) * PLOT_W
        if 24.0 <= x <= PLOT_W - 20.0:
            ticks.append((x, c.strftime(fmt)))
    return ticks


def render_svg(
    font_style_tag: str,
    repo: str,
    t_start: dt.datetime,
    t_end: dt.datetime,
    series: list[tuple[dt.datetime, int]],
    dark: bool,
) -> str:
    bg = "#0d1117" if dark else "#fff"
    ink = "#fff" if dark else "#000"
    line_color = "#00f5a0" if dark else "#059669"
    badge_bg = "#161b22" if dark else "#ecfdf5"
    badge_stroke = "#00f5a0" if dark else "#059669"

    max_dl = max(v for _, v in series)
    y_top, y_ticks = nice_y_axis(max_dl)
    total_sec = max(1.0, (t_end - t_start).total_seconds())

    px_points: list[tuple[float, float]] = []
    for t, v in series:
        x = max(0.0, min(PLOT_W, ((t - t_start).total_seconds() / total_sec) * PLOT_W))
        y = PLOT_H - (v / y_top) * PLOT_H
        if px_points and abs(x - px_points[-1][0]) < 0.5:
            px_points[-1] = (x, min(px_points[-1][1], y))
        else:
            px_points.append((x, y))

    curve_d = monotone_x_svg_path(px_points)
    x_ticks = choose_date_ticks(t_start, t_end)

    x_ticks_svg = "".join(
        f'<text y="6" fill="currentColor" class="tick" dy=".71em" '
        f'style="font-family:xkcd;font-size:16px;fill:{ink}" '
        f'transform="translate({x:.3f} {PLOT_H:.3f})">{label}</text>'
        for x, label in x_ticks
    )

    y_ticks_svg_parts = [
        f'<g class="tick"><path stroke="currentColor" d="M0 {PLOT_H + 0.5:.3f}h-1"/>'
        f'<text x="-7" fill="currentColor" dy=".32em" style="font-family:xkcd;font-size:16px;fill:{ink}" '
        f'transform="translate(0 {PLOT_H + 0.5:.3f})"> </text></g>'
    ]
    for val in y_ticks:
        y = PLOT_H - (val / y_top) * (PLOT_H - 0.5)
        y_ticks_svg_parts.append(
            f'<g class="tick"><path stroke="currentColor" d="M0 {y:.3f}h-1"/>'
            f'<text x="-7" fill="currentColor" dy=".32em" style="font-family:xkcd;font-size:16px;fill:{ink}" '
            f'transform="translate(0 {y:.3f})">{val}</text></g>'
        )
    y_ticks_svg = "".join(y_ticks_svg_parts)

    repo_lower = repo.lower()
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 800 533.333" width="800" height="533.333" '
        f'style="stroke-width:3;font-family:xkcd;background:{bg}">'
        f"<defs>{font_style_tag}</defs>"
        f'<filter id="xkcdify" width="100%" height="100%" x="-5" y="-5" filterUnits="userSpaceOnUse">'
        f'<feTurbulence baseFrequency=".05" result="noise" type="fractalNoise"/>'
        f'<feDisplacementMap in="SourceGraphic" in2="noise" scale="5" xChannelSelector="R" yChannelSelector="G"/>'
        f"</filter>"
        f'<g pointer-events="all" transform="translate({PLOT_X:.0f} {PLOT_Y:.0f})">'
        f'<text style="font-family:xkcd;font-size:15px;fill:#666" text-anchor="end" '
        f'transform="translate(696 463.333)">github.com/{repo}</text>'
        f'<g fill="none" class="xaxis" font-family="sans-serif" font-size="10" text-anchor="middle">'
        f'<path stroke="currentColor" d="M.5.5h700" class="domain" filter="url(#xkcdify)" '
        f'style="stroke:{ink}" transform="translate(0 {PLOT_H:.3f})"/>'
        f"{x_ticks_svg}"
        f"</g>"
        f'<g fill="none" class="yaxis" font-family="sans-serif" font-size="10" text-anchor="end">'
        f'<path stroke="currentColor" d="M-1 {PLOT_H + 0.5:.3f}H.5V.5H-1" class="domain" '
        f'filter="url(#xkcdify)" style="stroke:{ink}"/>'
        f"{y_ticks_svg}"
        f"</g>"
        f'<path fill="none" stroke="{line_color}" stroke-width="3" stroke-linecap="round" '
        f'd="{curve_d}" class="xkcd-chart-xyline" filter="url(#xkcdify)"/>'
        f'<rect width="136.102" height="32" fill-opacity=".85" stroke="{ink}" stroke-width="2" '
        f'filter="url(#xkcdify)" rx="5" ry="5" style="fill:{bg}" transform="translate(8 5)"/>'
        f'<g transform="translate(8 5)">'
        f'<rect width="8" height="8" x="7" y="12" filter="url(#xkcdify)" rx="2" ry="2" style="fill:{line_color}"/>'
        f'<text x="21" y="20" style="font-family:xkcd;font-size:15px;fill:{ink}">{repo_lower}</text>'
        f"</g>"
        f"</g>"
        f'<g transform="translate(298 12)">'
        f'<circle cx="11" cy="11" r="10" fill="{badge_bg}" stroke="{badge_stroke}" stroke-width="1.8"/>'
        f'<path d="M11 5.5v8m0 0l-3.2-3.2M11 13.5l3.2-3.2M6.8 16.2h8.4" fill="none" stroke="{badge_stroke}" '
        f'stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>'
        f"</g>"
        f'<text x="413" y="30" style="font-family:xkcd;font-size:20px;font-weight:700;fill:{ink}" '
        f'text-anchor="middle">Download History</text>'
        f'<text x="50%" y="523.333" style="font-family:xkcd;font-size:17px;fill:{ink}" text-anchor="middle">Date</text>'
        f'<text x="-217" y="24" dy=".75em" style="font-family:xkcd;font-size:17px;fill:{ink}" '
        f'text-anchor="end" transform="rotate(-90)">GitHub Downloads</text>'
        f"</svg>"
    )


def main() -> None:
    data = json.loads(JSON_PATH.read_text(encoding="utf-8"))
    repo = data["repo"]
    t_start = parse_iso(data["created_at"])

    now, live_total = fetch_live_downloads(repo)
    pts = data.get("points", [])

    # Update today's entry or append new timestamp
    today_prefix = now.strftime("%Y-%m-%d")
    if pts and pts[-1]["t"].startswith(today_prefix):
        pts[-1]["t"] = now.strftime("%Y-%m-%dT%H:%M:%SZ")
        pts[-1]["downloads"] = max(int(pts[-1]["downloads"]), live_total)
    else:
        prev_max = max((int(p["downloads"]) for p in pts), default=0)
        pts.append({
            "t": now.strftime("%Y-%m-%dT%H:%M:%SZ"),
            "downloads": max(prev_max, live_total),
        })

    data["points"] = pts
    JSON_PATH.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")

    series = [(parse_iso(p["t"]), int(p["downloads"])) for p in pts]
    series.sort(key=lambda item: item[0])
    t_end = max(now, series[-1][0])

    font_style = extract_embedded_font_css()
    DARK_SVG_PATH.write_text(render_svg(font_style, repo, t_start, t_end, series, dark=True), encoding="utf-8")
    LIGHT_SVG_PATH.write_text(render_svg(font_style, repo, t_start, t_end, series, dark=False), encoding="utf-8")
    print(f"Updated {repo} download history -> {live_total} downloads ({len(series)} points)")


if __name__ == "__main__":
    main()
