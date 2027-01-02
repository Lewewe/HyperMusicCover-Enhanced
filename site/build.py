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
# The story: (phone layer that lifts, seconds of the recording, feature index or None for the flip text)
STORY = [("art", 17.0, 20.5, 0), ("art", 2.0, 10.0, 3), ("clock", 15.6, 18.4, 1), ("art", 20.3, 24.2, None)]
# The parts of a 600x1308 frame of the recording that come apart: name, x, y, width, height, corner radius
LAYERS = [("screen", 0, 0, 600, 1308, 0), ("clock", 110, 112, 380, 60, 30), ("stage", 25, 226, 550, 550, 36),
          ("player", 23, 845, 554, 280, 36), ("dock", 45, 1190, 510, 70, 35)]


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
    folder, _, name, get, *_ = LANGS[lang]
    items = "".join(f'<a href="/{LANGS[c][0]}{path}" lang="{c}"{" aria-current=\"page\"" if c == lang else ""}>{LANGS[c][2]}</a>' for c in alts)
    wiki = f"/{folder if lang in WIKI_LANGS else ''}wiki/hmce/"
    return f"""<div class="top">
  <a class="brand" href="/{folder}"><img src="/images/app-icon.png" alt="" width="26" height="26"><span>HyperMusicCover</span></a>
  <a class="link" href="{wiki}">Wiki</a>
  <a class="link" href="{GH}">GitHub</a>
  <button class="link lang-btn" popovertarget="lang">{name}</button>
  <a class="get" href="{RELEASE}">{get}</a>
</div>
<nav class="lang-menu" id="lang" popover>{items}</nav>"""


def phone(video):
    """The lock screen as five sheets cut from the same recording; ui.js paints them and pulls them apart."""
    sheets = "".join(
        f'<canvas class="sheet {"art" if n == "stage" else n}" width="{w}" height="{h}" data-cut="{x} {y} {w} {h}" '
        f'style="left:{x / 6:.3f}%;top:{y / 13.08:.3f}%;width:{w / 6:.3f}%;border-radius:{r / w * 100:.2f}% / {r / h * 100:.2f}%"></canvas>'
        for n, x, y, w, h, r in LAYERS)
    return f"""<div class="stage">
      <canvas class="glow" width="30" height="65" data-cut="0 0 600 1308" aria-hidden="true"></canvas>
      <div class="phone" role="img" aria-label="{html.escape(video)}">{sheets}</div>
      <video data-clip="/video/lockscreen.mp4" poster="/video/lockscreen.jpg" muted loop playsinline preload="none"></video>
    </div>"""


def home(lang):
    folder, key, _, _, every, lines, video = LANGS[lang]
    t = json.loads((ROOT / "content" / f"{key}.json").read_text(encoding="utf-8"))
    wiki = f"/{folder if lang in WIKI_LANGS else ''}wiki/"
    flip = ["🔄 " + t["flip"][0].rstrip(":："), t["flip"][1][:1].upper() + t["flip"][1][1:]]
    def clip(name, w, h):
        return f'<video data-clip="/video/{name}.mp4" poster="/video/{name}.jpg" width="{w}" height="{h}" muted loop playsinline preload="none" aria-label="{html.escape(video)}"></video>'

    flip = ["🔄 " + t["flip"][0].rstrip(":："), t["flip"][1][:1].upper() + t["flip"][1][1:]]
    plain = lambda f: (f[0].split(" ", 1)[1], f[1])  # the tracklist emoji are the app's, the site goes without
    steps = ""
    for layer, a, b, i in STORY:
        title, text = plain(flip if i is None else t["features"][i])
        steps += f'\n      <article class="step" data-layer="{layer}" data-from="{a}" data-to="{b}"><h2>{title}</h2><p>{text}</p></article>'
    feats = "".join(f'\n      <div><h3>{a}</h3><p>{b}</p></div>' for i, f in enumerate(t["features"]) if i not in (0, 1, 3) for a, b in [plain(f)])
    exts = ""
    for slug, name, text in t["extensions"]:
        href = f"{wiki}{slug}/" if slug in WIKIS else "https://github.com/Lewewe/HyperMask" if slug == "hypermask" else None
        inner = f'<img src="/images/extensions/{slug}.png" alt="" width="44" height="44"><h3>{name}</h3><p>{text}</p>'
        exts += f'\n      <a class="ext" href="{href}">{inner}</a>' if href else f'\n      <div class="ext">{inner}</div>'
    stars = "repos=Lewewe/HyperMusicCover-Enhanced,Lewewe/HyperCanvas,Lewewe/HyperImmersive,Lewewe/HyperRear&amp;type=Date"
    body = f"""{top(lang, "", LANGS)}
<main>
  <section class="tour">
    <div class="steps">
      <header class="hero step" data-layer="" data-from="0" data-to="99">
        <h1>Hyper<wbr>Music<wbr>Cover-<wbr>Enhanced</h1>
        <p class="lead">{t["tagline"]}</p>
        <div class="actions">
          <a class="btn primary" href="{RELEASE}">{t["download"]}</a>
          <a class="btn" href="{GH}">{t["star"]}</a>
        </div>
        <p class="links"><a href="https://modules.lsposed.org/module/top.yzc26623.HMCEnhanced/">{plain([t["repo"]] * 2)[0]}</a> <a href="https://t.me/HyperMusicCoverEnhancedChannel">{plain([t["channel"]] * 2)[0]}</a> <a href="https://t.me/HyperMusicCoverEnhanced">{plain([t["group"]] * 2)[0]}</a> <a href="https://www.coolapk.com/u/44820168">{t["coolapk"]}</a></p>
        <p class="note">{t["note"]}</p>
      </header>{steps}
    </div>
    {phone(video)}
  </section>

  <section class="screens">
    <h2>{every}</h2>
    <div class="devices">
      <figure class="flip">{clip("outer", 600, 692)}<figcaption>{lines[1]}</figcaption></figure>
      <figure class="tablet">{clip("tablet", 1100, 776)}<figcaption>{lines[2]}</figcaption></figure>
    </div>
  </section>

  <section id="features">
    <h2>{t["h_features"]}</h2>
    <div class="feats">{feats}
    </div>
    <p class="more"><a href="{wiki}hmce/">{t["more_wiki"]}</a></p>
  </section>

  <section id="extensions">
    <h2>{t["h_extensions"]}</h2>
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
    main = re.search(r'<main class="wiki">.*?</footer>', old, re.S).group(0)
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
