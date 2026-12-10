#!/usr/bin/env python3
"""
Live updater for Carbon's GitHub Release Download History XKCD chart.

Modes:
  1) Local directory mode (default):
       python tools/update-download-history.py [--dir docs/assets]
  2) Serverless / scheduled background remote sync (no git checkout needed, zero console window):
       pythonw tools/update-download-history.py --remote [--force]

In --remote mode, fetches live download counts from GitHub Releases API, compares against
download-history.json on branch `stats`, and whenever downloads change or a new UTC day begins,
atomically commits fresh dark + light XKCD SVGs to `refs/heads/stats` via GitHub's Git Data API.
"""

from __future__ import annotations

import argparse
import base64
import datetime as dt
import json
import math
import os
import re
import shutil
import subprocess
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_ASSETS_DIR = ROOT / "docs" / "assets"
DEFAULT_REPO = "sinamp00/Carbon"
DEFAULT_BRANCH = "stats"

PLOT_X = 70.0
PLOT_Y = 60.0
PLOT_W = 700.0
PLOT_H = 423.333

NO_WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0)


def parse_iso(ts: str) -> dt.datetime:
    return dt.datetime.fromisoformat(ts.replace("Z", "+00:00")).astimezone(dt.timezone.utc)


def find_gh_binary() -> str:
    found = shutil.which("gh")
    if found:
        return found
    win_default = Path(r"C:\Program Files\GitHub CLI\gh.exe")
    if win_default.exists():
        return str(win_default)
    raise RuntimeError("GitHub CLI (gh) not found.")


def gh_api(gh_bin: str, method: str, endpoint: str, payload: dict | None = None) -> dict | list:
    cmd = [gh_bin, "api", "-X", method, endpoint]
    inp = None
    if payload is not None:
        cmd.extend(["--input", "-"])
        inp = json.dumps(payload).encode("utf-8")
    res = subprocess.run(cmd, input=inp, capture_output=True, creationflags=NO_WINDOW)
    if res.returncode != 0:
        err = res.stderr.decode("utf-8", "replace").strip()
        raise RuntimeError(f"gh api {method} {endpoint} failed: {err}")
    out = res.stdout.decode("utf-8").strip()
    return json.loads(out) if out else {}


def extract_embedded_font_css(search_dirs: list[Path], remote_svg_text: str = "") -> str:
    for d in search_dirs:
        for name in ("download-history-dark.svg", "download-history-light.svg"):
            p = d / name
            if p.exists():
                text = p.read_text(encoding="utf-8")
                m = re.search(r"(<style>@font-face\{[^<]+\}</style>)", text)
                if m:
                    return m.group(1)
    if remote_svg_text:
        m = re.search(r"(<style>@font-face\{[^<]+\}</style>)", remote_svg_text)
        if m:
            return m.group(1)
    raise RuntimeError("Could not extract embedded xkcd @font-face from existing SVG.")


def fetch_live_downloads(repo: str, gh_bin: str | None = None) -> tuple[dt.datetime, int]:
    now = dt.datetime.now(dt.timezone.utc).replace(microsecond=0)
    if gh_bin:
        releases = gh_api(gh_bin, "GET", f"repos/{repo}/releases?per_page=100")
    else:
        url = f"https://api.github.com/repos/{repo}/releases?per_page=100"
        headers = {
            "Accept": "application/vnd.github+json",
            "User-Agent": "carbon-download-history-updater",
        }
        token = os.environ.get("GITHUB_TOKEN", "").strip()
        if token:
            headers["Authorization"] = f"Bearer {token}"
        req = urllib.request.Request(url, headers=headers)
        with urllib.request.urlopen(req, timeout=20) as resp:
            releases = json.loads(resp.read().decode("utf-8"))

    total = 0
    for rel in releases:
        for asset in rel.get("assets", []):
            total += int(asset.get("download_count", 0))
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

    candidates: list[dt.datetime] = []
    cur = dt.datetime(t_start.year, t_start.month, t_start.day, tzinfo=dt.timezone.utc) + dt.timedelta(days=1)

    if span_days <= 45:
        while cur <= t_end:
            if cur.weekday() == 6:
                candidates.append(cur)
            cur += dt.timedelta(days=1)
        fmt = "%b %d"
    elif span_days <= 120:
        sundays = []
        while cur <= t_end:
            if cur.weekday() == 6:
                sundays.append(cur)
            cur += dt.timedelta(days=1)
        candidates = sundays[::2]
        fmt = "%b %d"
    else:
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


def update_points(data: dict, now: dt.datetime, live_total: int) -> tuple[bool, list[tuple[dt.datetime, int]]]:
    pts = data.get("points", [])
    today_prefix = now.strftime("%Y-%m-%d")
    changed = False

    if pts and pts[-1]["t"].startswith(today_prefix):
        prev_dl = int(pts[-1]["downloads"])
        if live_total > prev_dl:
            pts[-1]["t"] = now.strftime("%Y-%m-%dT%H:%M:%SZ")
            pts[-1]["downloads"] = live_total
            changed = True
    else:
        prev_max = max((int(p["downloads"]) for p in pts), default=0)
        pts.append({
            "t": now.strftime("%Y-%m-%dT%H:%M:%SZ"),
            "downloads": max(prev_max, live_total),
        })
        changed = True

    data["points"] = pts
    series = sorted(((parse_iso(p["t"]), int(p["downloads"])) for p in pts), key=lambda x: x[0])
    return changed, series


def sync_remote(repo: str, branch: str, force: bool = False) -> None:
    gh_bin = find_gh_binary()
    now, live_total = fetch_live_downloads(repo, gh_bin=gh_bin)

    ref_obj = gh_api(gh_bin, "GET", f"repos/{repo}/git/ref/heads/{branch}")
    head_sha = ref_obj["object"]["sha"]
    commit_obj = gh_api(gh_bin, "GET", f"repos/{repo}/git/commits/{head_sha}")
    base_tree_sha = commit_obj["tree"]["sha"]

    json_file = gh_api(gh_bin, "GET", f"repos/{repo}/contents/download-history.json?ref={branch}")
    raw_json = base64.b64decode(json_file["content"]).decode("utf-8")
    data = json.loads(raw_json)

    changed, series = update_points(data, now, live_total)
    if not changed and not force:
        return

    remote_svg_text = ""
    if not (DEFAULT_ASSETS_DIR / "download-history-dark.svg").exists():
        svg_file = gh_api(gh_bin, "GET", f"repos/{repo}/contents/download-history-dark.svg?ref={branch}")
        remote_svg_text = base64.b64decode(svg_file["content"]).decode("utf-8")

    font_style = extract_embedded_font_css([DEFAULT_ASSETS_DIR], remote_svg_text=remote_svg_text)
    t_start = parse_iso(data["created_at"])
    t_end = max(now, series[-1][0])

    dark_svg = render_svg(font_style, repo, t_start, t_end, series, dark=True)
    light_svg = render_svg(font_style, repo, t_start, t_end, series, dark=False)
    new_json = json.dumps(data, indent=2) + "\n"

    new_tree = gh_api(gh_bin, "POST", f"repos/{repo}/git/trees", {
        "base_tree": base_tree_sha,
        "tree": [
            {"path": "download-history.json", "mode": "100644", "type": "blob", "content": new_json},
            {"path": "download-history-dark.svg", "mode": "100644", "type": "blob", "content": dark_svg},
            {"path": "download-history-light.svg", "mode": "100644", "type": "blob", "content": light_svg},
        ],
    })
    new_commit = gh_api(gh_bin, "POST", f"repos/{repo}/git/commits", {
        "message": f"chore(stats): update download history ({live_total} downloads)",
        "tree": new_tree["sha"],
        "parents": [head_sha],
    })
    gh_api(gh_bin, "PATCH", f"repos/{repo}/git/refs/heads/{branch}", {
        "sha": new_commit["sha"],
        "force": True,
    })
    print(f"Synced remote {repo}@{branch} -> {live_total} downloads")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--dir", type=Path, default=DEFAULT_ASSETS_DIR, help="Target directory for JSON and SVGs")
    parser.add_argument("--remote", action="store_true", help="Sync directly to GitHub stats branch via gh API")
    parser.add_argument("--repo", default=DEFAULT_REPO)
    parser.add_argument("--branch", default=DEFAULT_BRANCH)
    parser.add_argument("--force", action="store_true", help="Force regenerate and push even if count unchanged")
    args = parser.parse_args()

    if args.remote:
        sync_remote(args.repo, args.branch, force=args.force)
        return

    out_dir: Path = args.dir.resolve()
    out_dir.mkdir(parents=True, exist_ok=True)
    json_path = out_dir / "download-history.json"
    if not json_path.exists() and (DEFAULT_ASSETS_DIR / "download-history.json").exists():
        json_path.write_text((DEFAULT_ASSETS_DIR / "download-history.json").read_text(encoding="utf-8"), encoding="utf-8")

    data = json.loads(json_path.read_text(encoding="utf-8"))
    repo = data["repo"]
    t_start = parse_iso(data["created_at"])

    now, live_total = fetch_live_downloads(repo)
    _, series = update_points(data, now, live_total)
    json_path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    t_end = max(now, series[-1][0])

    font_style = extract_embedded_font_css([out_dir, DEFAULT_ASSETS_DIR])
    (out_dir / "download-history-dark.svg").write_text(
        render_svg(font_style, repo, t_start, t_end, series, dark=True), encoding="utf-8"
    )
    (out_dir / "download-history-light.svg").write_text(
        render_svg(font_style, repo, t_start, t_end, series, dark=False), encoding="utf-8"
    )
    print(f"Updated {repo} download history in {out_dir} -> {live_total} downloads ({len(series)} points)")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        if "--remote" in sys.argv:
            sys.exit(0)
        raise
