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
# The moments of the phone recording the tour stops at: seconds from, to, the backdrop they ask for, feature index
TOUR = [(17.0, 20.5, "cover", 0), (2.0, 10.0, "lyrics", 3), (15.6, 18.4, "clock", 1), (20.3, 24.2, "flip", None)]
BURGER = '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" aria-hidden="true"><path d="M4 6h16M4 12h16M4 18h16"/></svg>'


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


def top(lang, path, alts):
    """The top bar: hamburger, name, language menu, download."""
    folder, _, name, get, *_ = LANGS[lang]
    items = "".join(f'<a href="/{LANGS[c][0]}{path}" lang="{c}"{" aria-current=\"page\"" if c == lang else ""}>{LANGS[c][2]}</a>' for c in alts)
    return f"""<div class="top">
  <button class="round" popovertarget="toc" aria-label="Menu">{BURGER}</button>
  <a class="brand" href="/{folder}"><img src="/images/app-icon.png" alt="" width="30" height="30"><span>HyperMusicCover</span></a>
  <button class="pill lang-btn" popovertarget="lang">🌐 <span>{name}</span></button>
  <nav class="lang-menu" id="lang" popover>{items}</nav>
  <a class="pill get" href="{RELEASE}">{get}</a>
</div>"""


def home(lang):
    folder, key, _, _, every, lines, video = LANGS[lang]
    t = json.loads((ROOT / "content" / f"{key}.json").read_text(encoding="utf-8"))
    wiki = f"/{folder if lang in WIKI_LANGS else ''}wiki/"
    flip = ["🔄 " + t["flip"][0].rstrip(":："), t["flip"][1][:1].upper() + t["flip"][1][1:]]
    steps = "".join(
        f'\n      <article class="step" data-from="{a}" data-to="{b}" data-tint="{tint}"><h2>{(flip if i is None else t["features"][i])[0]}</h2><p>{(flip if i is None else t["features"][i])[1]}</p></article>'
        for a, b, tint, i in TOUR)

    def clip(name, w, h):
        return f'<video data-clip="/video/{name}.mp4" poster="/video/{name}.jpg" width="{w}" height="{h}" muted loop playsinline preload="none" aria-label="{html.escape(video)}"></video>'

    feats = "".join(f'\n      <details class="feat"><summary>{a}</summary><p>{b}</p></details>' for a, b in t["features"])
    exts = ""
    for slug, name, text in t["extensions"]:
        href = f"{wiki}{slug}/" if slug in WIKIS else "https://github.com/Lewewe/HyperMask" if slug == "hypermask" else None
        inner = f'<img src="/images/extensions/{slug}.png" alt="" width="56" height="56"><h3>{name}</h3><p>{text}</p>'
        exts += f'\n      <a class="ext" href="{href}">{inner}</a>' if href else f'\n      <div class="ext">{inner}</div>'
    stars = "repos=Lewewe/HyperMusicCover-Enhanced,Lewewe/HyperCanvas,Lewewe/HyperImmersive,Lewewe/HyperRear&amp;type=Date"
    body = f"""{top(lang, "", LANGS)}
<main>
  <section class="tour">
    <div class="steps">
      <header class="hero" data-from="0" data-to="99" data-tint="cover">
        <h1>HyperMusicCover-<wbr>Enhanced</h1>
        <p class="lead">{t["tagline"]}</p>
        <div class="actions">
          <a class="btn primary" href="{RELEASE}">{t["download"]}</a>
          <a class="btn" href="{GH}">{t["star"]}</a>
          <a class="btn" href="https://modules.lsposed.org/module/top.yzc26623.HMCEnhanced/">{t["repo"]}</a>
        </div>
        <div class="actions small">
          <a class="btn tg" href="https://t.me/HyperMusicCoverEnhancedChannel">{t["channel"]}</a>
          <a class="btn tg" href="https://t.me/HyperMusicCoverEnhanced">{t["group"]}</a>
          <a class="btn" href="https://www.coolapk.com/u/44820168"><img src="/images/coolapk.svg" alt="" width="20" height="20">{t["coolapk"]}</a>
        </div>
        <p class="note">{t["note"]}</p>
      </header>{steps}
    </div>
    <div class="stage"><div class="phone">{clip("lockscreen", 600, 1308)}</div></div>
  </section>

  <section class="screens">
    <h2 class="big">{every}</h2>
    <div class="devices">
      <figure class="flip"><div class="frame">{clip("outer", 600, 692)}</div><figcaption>{lines[1]}</figcaption></figure>
      <figure class="tablet"><div class="frame">{clip("tablet", 1100, 776)}</div><figcaption>{lines[2]}</figcaption></figure>
    </div>
  </section>

  <section id="features">
    <h2 class="big">{t["h_features"]}</h2>
    <div class="feats">{feats}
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
<script src="/changelog.js" defer></script>"""
    write(folder, page(lang, "HyperMusicCover-Enhanced", t["desc"], "", LANGS, "home", body))


def wiki(lang, name):
    folder = LANGS[lang][0]
    path = f"wiki/{name}/"
    old = (PUB / folder / path / "index.html").read_text(encoding="utf-8")
    title = re.search(r"<title>(.*?)</title>", old).group(1)
    desc = re.search(r'<meta name="description" content="(.*?)">', old).group(1)
    hero = re.search(r'<(?:div|header) class="hero">\n(.*?)\n\s*</(?:div|header)>\n(?=</header>|<main)', old, re.S).group(1)
    main = re.search(r'<main class="wiki">.*</footer>', old, re.S).group(0)
    body = f'{top(lang, path, WIKI_LANGS)}\n<header class="hero">\n{hero}\n  </header>\n{main}'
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
