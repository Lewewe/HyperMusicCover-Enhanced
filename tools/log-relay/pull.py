"""Downloads reports the relay kept (last 30 days) that are not in OUT_DIR yet,
with their photos and videos in OUT_DIR/media/<report>/.

usage: python pull.py [OUT_DIR]   (default: ./reports)
       python pull.py publish N     shows report N on hmce.yzc26623.top/reports/ (no log, photos, videos or time zone)
       python pull.py unpublish N   takes it down again
       python pull.py clear N       deletes report N's photos and videos from the relay (the local copies stay)
The read token comes from HMCE_READ_TOKEN, or the file ~/.hmce-relay-token.
"""
import json
import os
import pathlib
import sys
import urllib.parse
import urllib.request

BASE = "https://log.yzc26623.top/reports"
MEDIA = BASE.replace("/reports", "/media")


def get(path, token, method="GET", base=BASE):
    req = urllib.request.Request(base + path, method=method, headers={"Authorization": f"Bearer {token}", "User-Agent": "hmce-pull"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def pull_media(out, token):
    files = {}
    for key in json.loads(get("", token, base=MEDIA)):
        _, report, i, part, name = key.split(":", 4)
        p, parts = map(int, part.split("-"))
        files.setdefault((report, i, name, parts), {})[p] = key
    for (report, i, name, parts), keys in files.items():
        path = out / "media" / report.removesuffix(".txt") / f"{i}_{name}"
        if path.exists():
            continue
        if len(keys) < parts:
            print(f"incomplete on the relay, see Telegram: {path}")
            continue
        data = b"".join(get("/" + urllib.parse.quote(keys[p]), token) for p in range(parts))
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        print(path)


def main():
    token = os.environ.get("HMCE_READ_TOKEN") or (pathlib.Path.home() / ".hmce-relay-token").read_text().strip()
    if len(sys.argv) == 3 and sys.argv[1] in ("publish", "unpublish"):
        n = int(sys.argv[2])
        if sys.argv[1] == "unpublish":
            print(get(f"/{n}", token, "DELETE", BASE.replace("/reports", "/public")).decode())
            return
        key = next((k for k in json.loads(get("", token)) if k.startswith(f"hmce_{n}_")), None)
        if not key:
            sys.exit(f"report {n} is not on the relay (kept 30 days)")
        print(get(f"/{urllib.parse.quote(key)}/publish", token, "POST").decode())
        return
    if len(sys.argv) == 3 and sys.argv[1] == "clear":
        print(f"{len(json.loads(get(f'/{int(sys.argv[2])}', token, 'DELETE', MEDIA)))} removed")
        return
    out = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "reports")
    out.mkdir(parents=True, exist_ok=True)
    keys = json.loads(get("", token))
    new = [k for k in keys if not (out / k).exists()]
    for k in new:
        (out / k).write_bytes(get("/" + urllib.parse.quote(k), token))
        print(out / k)
    pull_media(out, token)
    print(f"{len(new)} new, {len(keys)} on the relay")


if __name__ == "__main__":
    main()
