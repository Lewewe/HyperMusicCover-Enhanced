#!/usr/bin/env python3
"""Posts a finished Nightly to the Telegram channel. Run by .github/workflows/nightly.yml.

Without TELEGRAM_BOT_TOKEN it only prints the post, which is also how to check it locally.
One sendMessage, never retried: a timeout can still have posted.
"""
import html
import json
import os
import subprocess
import urllib.request

repo = os.environ["REPO"]
tag = os.environ["TAG"]  # v1.1.9-nightly.160
prev = os.environ.get("PREV_SHA", "")  # head of the last successful Nightly
notes = os.environ.get("NOTES", "").strip()

if not notes:
    span = [f"{prev}..HEAD"] if prev else ["-10"]
    log = subprocess.run(["git", "log", "--no-merges", "--format=%s", *span],
                         capture_output=True, text=True, encoding="utf-8", check=True).stdout
    lines = [line for line in log.splitlines() if not line.startswith("site:")]  # not in the APK
    notes = "\n".join("• " + line for line in lines[:15])
    if len(lines) > 15:
        notes += f"\n• … and {len(lines) - 15} more"

head = (f"<b>A new HMC-E Nightly is out 🌙 / 新的 Nightly 版本来了</b>\n<code>{html.escape(tag[1:])}</code>")
# Telegram refuses more than 4096 characters; cut before escaping so no entity is split.
text = head + "\n\n" + html.escape(notes[:3000], quote=False)
url = f"https://nightly.link/{repo}/actions/runs/{os.environ['RUN_ID']}/HMCEnhanced-{tag}.zip"
payload = {
    "chat_id": "@HyperMusicCoverEnhancedChannel",
    "text": text,
    "parse_mode": "HTML",
    "link_preview_options": {"is_disabled": True},
    "reply_markup": {"inline_keyboard": [[
        {"text": "Download / 下载", "url": url},
        {"text": "GitHub", "url": f"https://github.com/{repo}"},
    ]]},
}

token = os.environ.get("TELEGRAM_BOT_TOKEN")
if not token:
    print("No TELEGRAM_BOT_TOKEN, not sent:\n" + json.dumps(payload, ensure_ascii=False, indent=2))
else:
    req = urllib.request.Request(f"https://api.telegram.org/bot{token}/sendMessage",
                                 json.dumps(payload).encode(), {"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=30) as r:
        print("sent, message", json.load(r)["result"]["message_id"])
