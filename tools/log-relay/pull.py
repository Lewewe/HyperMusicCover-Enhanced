"""Downloads reports the relay kept (last 30 days) that are not in OUT_DIR yet.

usage: python pull.py [OUT_DIR]   (default: ./reports)
The read token comes from HMCE_READ_TOKEN, or the file ~/.hmce-relay-token.
"""
import json
import os
import pathlib
import sys
import urllib.parse
import urllib.request

BASE = "https://log.yzc26623.top/reports"


def get(path, token):
    req = urllib.request.Request(BASE + path, headers={"Authorization": f"Bearer {token}", "User-Agent": "hmce-pull"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def main():
    token = os.environ.get("HMCE_READ_TOKEN") or (pathlib.Path.home() / ".hmce-relay-token").read_text().strip()
    out = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "reports")
    out.mkdir(parents=True, exist_ok=True)
    keys = json.loads(get("", token))
    new = [k for k in keys if not (out / k).exists()]
    for k in new:
        (out / k).write_bytes(get("/" + urllib.parse.quote(k), token))
        print(out / k)
    print(f"{len(new)} new, {len(keys)} on the relay")


if __name__ == "__main__":
    main()
