#!/usr/bin/env python3
"""Writes public/**.html: the home page in every language of the app from content/*.json, and the shell around
each wiki page (its <main> and title block are the source and are kept). Run after editing either: python build.py"""
import html, json, pathlib, re

ROOT = pathlib.Path(__file__).parent
PUB = ROOT / "public"
GH = "https://github.com/Lewewe/HyperMusicCover-Enhanced"
RELEASE = GH + "/releases/latest"
WIKI_LANGS = ["en", "zh-CN", "vi"]
WIKIS = ["hmce", "hypercanvas", "hyperimmersive", "hyperrear", "hyperstanza"]
# lang: (folder, content file, name in the picker, top-bar download, "every screen" title, its three lines, video label)
LANGS = {
    "en": ("", "en", "English", "Download", "One module, every screen",
           ["Main screen: cover, lyrics and controls in one place", "MIX Flip outer screen: the full music card, small", "Tablet landscape: big cover beside scrolling lyrics"], "HMC-E recorded on a real device"),
    "zh-CN": ("zh/", "zh", "简体中文", "下载", "一个模块，三种屏幕全照顾",
              ["主屏锁屏：封面、歌词、控制卡片一次到位", "MIX Flip 外屏：小屏也有完整的音乐卡片", "平板横屏：大封面 + 滚动歌词，布局自动适配"], "HMC-E 实机录屏"),
    "zh-TW": ("zh-tw/", "zh-TW", "繁體中文", "下載", "一個模組，三種螢幕全照顧",
              ["主螢幕鎖定畫面：封面、歌詞、控制卡片一次到位", "MIX Flip 外螢幕：小螢幕也有完整的音樂卡片", "平板橫向：大封面配滾動歌詞，版面自動調整"], "HMC-E 實機錄影"),
    "ja": ("ja/", "ja", "日本語", "ダウンロード", "ひとつのモジュールで、すべての画面に",
           ["メイン画面：ジャケット、歌詞、操作をひとまとめに", "MIX Flip の外側画面：小さくても音楽カードはそのまま", "タブレット横向き：大きなジャケットの横を歌詞が流れる"], "実機で録画した HMC-E"),
    "ru": ("ru/", "ru", "Русский", "Скачать", "Один модуль — все экраны",
           ["Основной экран: обложка, текст и управление в одном месте", "Внешний экран MIX Flip: полноценный плеер в миниатюре", "Планшет горизонтально: большая обложка и бегущий текст"], "HMC-E, записано на настоящем устройстве"),
    "vi": ("vi/", "vi", "Tiếng Việt", "Tải về", "Một module, mọi màn hình",
           ["Màn hình chính: ảnh bìa, lời và điều khiển ở một chỗ", "Màn hình ngoài MIX Flip: đủ thẻ phát nhạc trong khung nhỏ", "Máy tính bảng nằm ngang: ảnh bìa lớn cạnh lời đang cuộn"], "HMC-E quay trên máy thật"),
}
# feature index -> which recording the stage shows for it, and for the phone the seconds to loop
MOMENTS = {0: ("lockscreen", 17.0, 20.5), 1: ("lockscreen", 15.6, 18.4), 3: ("lockscreen", 2.0, 10.0),
           5: ("lockscreen", 20.3, 24.2), 11: ("outer", 0, 99), 12: ("tablet", 0, 99)}
ICON = '<svg viewBox="0 0 24 24" width="22" height="22" fill="currentColor" aria-hidden="true"><path d="%s"/></svg>'
PREV, NEXT = ICON % "M6 5h2.4v14H6zM20 5v14l-10-7z", ICON % "M15.6 5H18v14h-2.4zM4 5l10 7-10 7z"


def page(lang, title, desc, path, alts, body_class, body):
    alt = "".join(f'<link rel="alternate" hreflang="{code}" href="/{LANGS[code][0]}{path}">\n' for code in alts if code != lang)
    return f"""<!doctype html>
<html lang="{lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{title}</title>
<meta name="description" content="{desc}">
<link rel="icon" href="/images/app-icon.png">
{alt}<link rel="stylesheet" href="/style.css">
<script src="/ui.js" defer></script>
</head>
<body class="{body_class}">
{body}
</body>
</html>
"""


def player(lang, path, alts):
    """The bar at the bottom, shaped like a media player: where you are, previous / next section, language, download."""
    folder, _, name, get, *_ = LANGS[lang]
    items = "".join(f'<a href="/{LANGS[c][0]}{path}" lang="{c}"{" aria-current=\"page\"" if c == lang else ""}>{LANGS[c][2]}</a>' for c in alts)
    return f"""<div class="player">
  <i class="progress"></i>
  <button class="now" popovertarget="queue"><img src="/images/app-icon.png" alt="" width="40" height="40"><span><b>HyperMusicCover</b><small></small></span></button>
  <div class="keys"><button class="key" data-step="-1">{PREV}</button><button class="key" data-step="1">{NEXT}</button></div>
  <button class="key lang-btn" popovertarget="lang">🌐 <span>{name}</span></button>
  <a class="get" href="{RELEASE}">{get}</a>
</div>
<nav class="sheet" id="lang" popover>{items}</nav>"""


def home(lang):
    folder, key, _, _, every, lines, video = LANGS[lang]
    t = json.loads((ROOT / "content" / f"{key}.json").read_text(encoding="utf-8"))
    wiki = f"/{folder if lang in WIKI_LANGS else ''}wiki/"
    flip = ["🔄 " + t["flip"][0].rstrip(":："), t["flip"][1][:1].upper() + t["flip"][1][1:]]
    def clip(name, w, h):
        return f'<video data-clip="/video/{name}.mp4" poster="/video/{name}.jpg" width="{w}" height="{h}" muted loop playsinline preload="none" aria-label="{html.escape(video)}"></video>'

    feats = [list(f) for f in t["features"]]
    feats.insert(6, ["🔄 " + t["flip"][0].rstrip(":："), t["flip"][1][:1].upper() + t["flip"][1][1:]])
    moments = {(i if i < 6 else i + 1): m for i, m in MOMENTS.items() if i != 5}
    moments[6] = MOMENTS[5]
    tracks = ""
    for i, (a, b) in enumerate(feats):
        m = moments.get(i)
        data = f' data-screen="{m[0]}" data-from="{m[1]}" data-to="{m[2]}"' if m else ""
        tracks += f'\n        <li{data}><h3>{a.split(" ", 1)[1]}</h3><p>{b}</p></li>'
    screens = "".join(f'<figure class="screen {n}" data-screen="{n}">{clip(n, w, h)}<figcaption>{c}</figcaption></figure>'
                      for n, w, h, c in [("lockscreen", 600, 1308, lines[0]), ("outer", 600, 692, lines[1]), ("tablet", 1100, 776, lines[2])])
    exts = ""
    for slug, name, text in t["extensions"]:
        href = f"{wiki}{slug}/" if slug in WIKIS else "https://github.com/Lewewe/HyperMask" if slug == "hypermask" else None
        inner = f'<span class="sleeve {slug}"><i></i><img src="/images/extensions/{slug}.png" alt="" width="112" height="112"></span><h3>{name}</h3><p>{text}</p>'
        exts += f'\n      <a class="ext" href="{href}">{inner}</a>' if href else f'\n      <div class="ext">{inner}</div>'
    stars = "repos=Lewewe/HyperMusicCover-Enhanced,Lewewe/HyperCanvas,Lewewe/HyperImmersive,Lewewe/HyperRear&amp;type=Date"
    body = f"""<main>
  <header class="cover">
    <div class="disc" aria-hidden="true"><img src="/images/app-icon.png" alt=""></div>
    <h1><span>Hyper</span><span>Music</span><span>Cover</span><em>Enhanced</em></h1>
    <p class="lead">{t["tagline"]}</p>
    <div class="actions">
      <a class="btn primary" href="{RELEASE}">{t["download"]}</a>
      <a class="btn" href="{GH}">{t["star"]}</a>
      <a class="btn" href="https://modules.lsposed.org/module/top.yzc26623.HMCEnhanced/">{t["repo"]}</a>
      <a class="btn" href="https://t.me/HyperMusicCoverEnhancedChannel">{t["channel"]}</a>
      <a class="btn" href="https://t.me/HyperMusicCoverEnhanced">{t["group"]}</a>
      <a class="btn" href="https://www.coolapk.com/u/44820168"><img src="/images/coolapk.svg" alt="" width="20" height="20">{t["coolapk"]}</a>
    </div>
    <p class="note">{t["note"]}</p>
  </header>

  <section id="features">
    <h2 class="big">{t["h_features"]}</h2>
    <div class="album">
      <div class="stage">{screens}</div>
      <ol class="tracks">{tracks}
      </ol>
    </div>
    <p class="more"><a href="{wiki}hmce/">{t["more_wiki"]}</a></p>
  </section>

  <section id="extensions">
    <h2 class="big">{t["h_extensions"]}</h2>
    <p class="lead">{t["ext_intro"]}</p>
    <div class="shelf">{exts}
    </div>
    <p>{t["ext_how"]}</p>
  </section>

  <section id="install">
    {t["install"]}
  </section>

  <section id="changelogs">
    <h2>{t["h_changelogs"]}</h2>
    <div id="changelog">{t["changelog_fallback"]}</div>
  </section>

  <section id="feedback">
    {t["feedback"]}
  </section>

  <section id="star-history">
    <h2>{t["h_stars"]}</h2>
    <a href="https://star-history.com/#Lewewe/HyperMusicCover-Enhanced&amp;Lewewe/HyperCanvas&amp;Lewewe/HyperImmersive&amp;Lewewe/HyperRear&amp;Date">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?{stars}&amp;theme=dark">
        <img class="chart" alt="{t["h_stars"]}" loading="lazy" src="https://api.star-history.com/svg?{stars}">
      </picture>
    </a>
  </section>
</main>
<footer><p>{t["footer"]}</p></footer>
{player(lang, "", LANGS)}
<script src="/changelog.js" defer></script>"""
    write(folder, page(lang, "HyperMusicCover-Enhanced", t["desc"], "", LANGS, "home", body))


def wiki(lang, name):
    folder = LANGS[lang][0]
    path = f"wiki/{name}/"
    old = (PUB / folder / path / "index.html").read_text(encoding="utf-8")
    title = re.search(r"<title>(.*?)</title>", old).group(1)
    desc = re.search(r'<meta name="description" content="(.*?)">', old).group(1)
    hero = re.search(r'<(?:div|header) class="hero">\n(.*?)\n\s*</(?:div|header)>\n(?=</header>|<main)', old, re.S).group(1)
    main = re.search(r'<main class="wiki">.*?</footer>', old, re.S).group(0)
    body = f'<header class="hero">\n{hero}\n  </header>\n{main}\n{player(lang, path, WIKI_LANGS)}'
    write(folder + path, page(lang, title, desc, path, WIKI_LANGS, "wiki-page", body))


def write(folder, text):
    (PUB / folder).mkdir(parents=True, exist_ok=True)
    (PUB / folder / "index.html").write_text(text, encoding="utf-8", newline="\n")


if __name__ == "__main__":
    for lang in LANGS:
        home(lang)
    for lang in WIKI_LANGS:
        for name in WIKIS:
            wiki(lang, name)
    print("built", len(LANGS) + len(WIKI_LANGS) * len(WIKIS), "pages")
