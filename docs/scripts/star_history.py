#!/usr/bin/env python3
"""Draw the star history (dark and light) in the same hand-drawn style as the download chart.

The README used api.star-history.com, which now answers with a redirect instead of an image,
so the chart is drawn here from GitHub's own stargazer dates. Run from the repository root.
"""
import json
import os
import subprocess
import sys
from datetime import datetime, timezone

sys.path.insert(0, os.path.dirname(__file__))
from download_history import FONT_CSS_PATH, render_xkcd_svg  # noqa: E402

REPO = os.environ.get("REPO", "sinamp00/Carbon")
OUT_DARK = "docs/assets/star-history-dark.svg"
OUT_LIGHT = "docs/assets/star-history-light.svg"


def star_dates():
    out = subprocess.check_output(
        ["gh", "api", "-H", "Accept: application/vnd.github.star+json", "--paginate",
         f"repos/{REPO}/stargazers?per_page=100", "-q", ".[].starred_at"],
        text=True, timeout=60,
    )
    return sorted(datetime.fromisoformat(t.replace("Z", "+00:00")) for t in out.split() if t)


def main():
    with open(FONT_CSS_PATH, encoding="utf-8") as f:
        font_css = f.read().strip()
    dates = star_dates()
    created = json.loads(subprocess.check_output(["gh", "api", f"repos/{REPO}", "-q", "{c: .created_at}"], text=True))["c"]
    pts = [(datetime.fromisoformat(created.replace("Z", "+00:00")), 0)]
    pts += [(d, i + 1) for i, d in enumerate(dates)]
    pts.append((datetime.now(timezone.utc), len(dates)))
    for path, dark in ((OUT_DARK, True), (OUT_LIGHT, False)):
        with open(path, "w", encoding="utf-8") as f:
            f.write(render_xkcd_svg(pts, font_css, dark=dark, label="GitHub Stars", title="Star History"))
    print(f"Rendered {OUT_DARK} & {OUT_LIGHT} ({len(dates)} stars)")


if __name__ == "__main__":
    main()
