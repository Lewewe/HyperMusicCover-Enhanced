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
# feature index -> the recording that card plays, the seconds of it to loop and its still. A card without one shows
# its title. A new recording is a new file in public/video and a row here. FLIP is the track-change card.
FLIP = "flip"
MOMENTS = {0: ("lockscreen", 17.0, 20.5, "at-cover"), FLIP: ("lockscreen", 20.3, 24.2, "at-flip"), 1: ("lockscreen", 15.6, 18.4, "at-clock"),
           2: ("lockscreen", 19.0, 21.0, "at-background"), 3: ("lockscreen", 2.0, 7.0, "at-lyrics"), 4: ("lockscreen", 7.0, 10.0, "at-immersive"),
           11: ("outer", 0, 99, "outer"), 12: ("tablet", 0, 99, "tablet")}
ORDER = [0, FLIP, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14]
SIZES = {"lockscreen": (600, 1308), "outer": (600, 692), "tablet": (1100, 776)}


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


def home(lang):
    folder, key, _, _, _, _, video = LANGS[lang]
    t = json.loads((ROOT / "content" / f"{key}.json").read_text(encoding="utf-8"))
    wiki = f"/{folder if lang in WIKI_LANGS else ''}wiki/"
    plain = lambda f: (f[0].split(" ", 1)[1], f[1])  # the app's emoji stay in the app
    flip = ["🔄 " + t["flip"][0].rstrip(":："), t["flip"][1][:1].upper() + t["flip"][1][1:]]
    assert sorted(i for i in ORDER if i != FLIP) == list(range(len(t["features"]))), "ORDER must list every feature"

    cards, captions = "", ""
    for n, i in enumerate(ORDER):
        title, text = plain(flip if i == FLIP else t["features"][i])
        m = MOMENTS.get(i)
        if m:
            w, h = SIZES[m[0]]
            data = f' data-screen="{m[0]}" data-from="{m[1]}" data-to="{m[2]}"'
            face = f'<img src="/video/{m[3]}.jpg" alt="" loading="lazy">'
        else:
            w, h = SIZES["lockscreen"]
            data, face = "", f'<b aria-hidden="true"><span>{title}</span></b>'
        cards += f'\n        <button class="card" style="--r:{w}/{h};--h:{(n * 47 + 250) % 360}"{data} aria-label="{html.escape(title)}" aria-describedby="f{n}">{face}</button>'
        captions += f'\n        <article class="cap" id="f{n}"><h2>{title}</h2><p>{text}</p></article>'
    name = "<wbr>".join(["Hyper", "Music", "Cover-", "Enhanced"])

    discs, notes = "", ""
    for n, (slug, label, text) in enumerate(t["extensions"]):
        href = f"{wiki}{slug}/" if slug in WIKIS else "https://github.com/Lewewe/HyperMask" if slug == "hypermask" else None
        short = re.sub(r"<.*", "", label).strip()
        attr = f' data-href="{href}"' if href else ""
        discs += f'\n        <button class="card disc" style="--r:1/1;--h:{(n * 61 + 140) % 360}"{attr} aria-label="{short}" aria-describedby="e{n}"><img src="/images/extensions/{slug}.png" alt=""><b aria-hidden="true">{short}</b><i aria-hidden="true">{short}</i></button>'
        link = f'<p><a class="btn" href="{href}">{"Wiki" if slug in WIKIS else "GitHub"}</a></p>' if href else ""
        notes += f'\n        <article class="cap" id="e{n}"><h3>{label}</h3><p>{text}</p>{link}</article>'
    ways = "".join(f'\n      <li><a href="{href}">{label}</a></li>' for href, label in [
        ("https://t.me/HyperMusicCoverEnhancedChannel", plain([t["channel"]] * 2)[0]),
        ("https://t.me/HyperMusicCoverEnhanced", plain([t["group"]] * 2)[0]),
        (GH + "/issues", "GitHub Issues"),
        ("https://www.coolapk.com/u/44820168", t["coolapk"])])
    stars = "repos=Lewewe/HyperMusicCover-Enhanced,Lewewe/HyperCanvas,Lewewe/HyperImmersive,Lewewe/HyperRear&amp;type=Date"
    community = " ".join(f'<a href="{href}">{label}</a>' for href, label in [
        ("https://modules.lsposed.org/module/top.yzc26623.HMCEnhanced/", plain([t["repo"]] * 2)[0]),
        ("https://t.me/HyperMusicCoverEnhancedChannel", plain([t["channel"]] * 2)[0]),
        ("https://t.me/HyperMusicCoverEnhanced", plain([t["group"]] * 2)[0]),
        ("https://www.coolapk.com/u/44820168", t["coolapk"])])
    body = f"""{top(lang, "", LANGS)}
<main>
  <section class="wave" id="features" style="--n:{len(ORDER)}" aria-label="{html.escape(t["h_features"])}">
    <div class="stage">
      <div class="cards">{cards}
      </div>
      <header class="cap intro">
        <h1 aria-label="HyperMusicCover-Enhanced">{name}</h1>
        <p class="lead">{t["tagline"]}</p>
        <div class="actions">
          <a class="btn primary" href="{RELEASE}">{t["download"]}</a>
          <a class="btn" href="{GH}">{t["star"]}</a>
        </div>
        <p class="links">{community}</p>
        <p class="note">{t["note"]}</p>
      </header>
      <div class="captions">{captions}
      </div>
      <div class="player">
        <button class="prev">‹</button>
        <input type="range" min="-1" max="{len(ORDER) - 1}" step="0.01" value="-1" aria-label="{html.escape(t["h_features"])}">
        <button class="next">›</button>
      </div>
      <video muted loop playsinline preload="none" aria-label="{html.escape(video)}"></video>
    </div>
  </section>

  <p class="more"><a class="btn" href="{wiki}hmce/">{t["more_wiki"]}</a></p>

  <section id="extensions">
    <h2>{t["h_extensions"]}</h2>
    <p class="lead">{t["ext_intro"]}</p>
    <div class="wave" data-layout="shelf" style="--n:{len(t["extensions"])}">
      <div class="stage">
        <div class="cards">{discs}
        </div>
        <div class="captions">{notes}
        </div>
        <div class="player">
          <button class="prev">‹</button>
          <input type="range" min="0" max="{len(t["extensions"]) - 1}" step="0.01" value="0" aria-label="{html.escape(t["h_extensions"])}">
          <button class="next">›</button>
        </div>
      </div>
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
    <ul class="ways">{ways}
    </ul>
  </section>

  <section id="star-history">
    <h2>{t["h_stars"]}</h2>
    <a href="https://star-history.com/#Lewewe/HyperMusicCover-Enhanced&amp;Lewewe/HyperCanvas&amp;Lewewe/HyperImmersive&amp;Lewewe/HyperRear&amp;Date">
      <img class="chart" alt="{t["h_stars"]}" loading="lazy" src="https://api.star-history.com/svg?{stars}&amp;theme=dark">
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
