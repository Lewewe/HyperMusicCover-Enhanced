"""Render current GitHub release APK download totals; standard library only."""
import json
import os
from datetime import datetime, timezone
from html import escape
from pathlib import Path
from urllib.request import Request, urlopen

PROJECTS = (
    ("HMC-E", "HyperMusicCover-Enhanced", "#60a5fa"),
    ("HyperCanvas", "HyperCanvas", "#a78bfa"),
    ("HyperImmersive", "HyperImmersive", "#34d399"),
    ("HyperRear", "HyperRear", "#fb923c"),
)
# Its LSPosed Modules Repository copy: installs through LSPosed download from here.
MIRRORS = {"HyperMusicCover-Enhanced": "Xposed-Modules-Repo/top.yzc26623.HMCEnhanced"}
ROOT = Path(__file__).resolve().parents[1]


def pages(path):
    for page in range(1, 1000):
        headers = {"Accept": "application/vnd.github+json", "User-Agent": "HMC-E-download-chart"}
        if token := os.environ.get("GITHUB_TOKEN"):
            headers["Authorization"] = f"Bearer {token}"
        request = Request(f"https://api.github.com/{path}?per_page=100&page={page}", headers=headers)
        with urlopen(request, timeout=45) as response:
            batch = json.load(response)
        if not isinstance(batch, list):
            raise ValueError(f"Expected a list from {path}")
        yield from batch
        if len(batch) < 100:
            return
    raise RuntimeError(f"Pagination did not finish for {path}")


def apk_total(assets):
    return sum(a["download_count"] for a in assets if a["name"].lower().endswith(".apk"))


def collect():
    totals = []
    for label, repo, color in PROJECTS:
        count = 0
        for source in (f"Lewewe/{repo}", *([MIRRORS[repo]] if repo in MIRRORS else [])):
            for release in pages(f"repos/{source}/releases"):
                if not release["draft"]:
                    # Read assets separately so a release with >100 assets is not truncated.
                    count += apk_total(pages(f"repos/{source}/releases/{release['id']}/assets"))
        totals.append((label, repo, color, count))
    return totals


def render(totals, updated):
    total = sum(row[3] for row in totals)
    maximum = max((row[3] for row in totals), default=1) or 1
    rows = [
        '<svg xmlns="http://www.w3.org/2000/svg" width="860" height="380" viewBox="0 0 860 380" role="img" aria-labelledby="title desc">',
        '<title id="title">HMC-E and extensions — APK downloads</title>',
        f'<desc id="desc">Total {total:,} downloads. ' + escape("; ".join(f"{r[0]}: {r[3]:,}" for r in totals)) + '</desc>',
        '<style>text{font-family:system-ui,-apple-system,Segoe UI,sans-serif;fill:#e5e7eb}.muted{fill:#9ca3af}</style>',
        '<rect width="860" height="380" rx="20" fill="#111827"/>',
        '<text x="30" y="43" font-size="23" font-weight="600">APK downloads</text>',
        f'<text x="830" y="43" text-anchor="end" font-size="23" font-weight="600">{total:,} total</text>',
    ]
    for index, (label, repo, color, count) in enumerate(totals):
        y = 82 + index * 58
        width = 540 * count / maximum
        rows.extend([
            f'<a href="https://github.com/Lewewe/{escape(repo)}/releases">',
            f'<text x="30" y="{y + 22}" font-size="17">{escape(label)}</text>',
            f'<rect x="200" y="{y}" width="540" height="32" rx="8" fill="#1f2937"/>',
            f'<rect x="200" y="{y}" width="{width:.2f}" height="32" rx="8" fill="{color}"/>',
            f'<text x="830" y="{y + 22}" text-anchor="end" font-size="17">{count:,}</text></a>',
        ])
    rows.extend([
        '<text x="30" y="337" class="muted" font-size="13">All published GitHub release APKs, including prereleases and the LSPosed Modules Repository · Not unique users</text>',
        f'<text x="30" y="360" class="muted" font-size="13">Updated {escape(updated)} · Deleted assets and external downloads are not included</text>',
        '</svg>\n',
    ])
    return "\n".join(rows)


def main():
    totals = collect()  # Do not overwrite the last good chart if any request fails.
    updated = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    output = ROOT / "docs/images/downloads.svg"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(render(totals, updated), encoding="utf-8", newline="\n")
    for label, _, _, count in totals:
        print(f"{label}: {count:,}")


if __name__ == "__main__":
    main()
