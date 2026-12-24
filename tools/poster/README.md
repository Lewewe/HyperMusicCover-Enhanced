# Feature poster

One config makes a CoolApk poster: a PNG always, plus an MP4 (H.264, yuv420p, no audio) when any media is a video.

```powershell
powershell -File tools\poster\render.ps1 path\to\config.json
```

Needs Edge or Chrome (headless), `ffmpeg` and `ffprobe` on PATH. Takes about 20 s with three videos.

Latin text uses Google Sans (OFL, license in `fonts/OFL.txt`); Chinese falls back to Microsoft YaHei. The font file is not committed, so fetch it once:

```powershell
curl.exe -sSLo "tools\poster\fonts\GoogleSans[GRAD,opsz,wght].ttf" "https://raw.githubusercontent.com/google/fonts/main/ofl/googlesans/GoogleSans%5BGRAD%2Copsz%2Cwght%5D.ttf"
```

## Config

```json
{
  "badge": "重磅",
  "title": ["一个模块", "三种屏幕全照顾"],
  "accent": "linear-gradient(100deg, #FF8A7A, #E8559B)",
  "bullets": ["主屏锁屏：……", "MIX Flip 外屏：……"],
  "devices": [
    { "type": "outer",  "media": "src/outer.mp4" },
    { "type": "phone",  "media": "src/main.mp4" },
    { "type": "tablet", "media": "src/tablet.mp4" }
  ],
  "still": 5,
  "out": "out/multi-device"
}
```

| Field | Meaning |
|---|---|
| `badge` | Small outlined pill above the title. Empty or missing hides it. |
| `tagline` | Optional. Grey line under the app name; default is the Chinese tagline from README.zh-CN. |
| `title` | Title lines. With two or more, the last line takes the accent. |
| `accent` | Optional. Any CSS color or gradient; default is the app icon gradient. Used by the badge, the last title line and the dots. |
| `bullets` | Lines with a colored dot. 3-4 fit. |
| `footer` | Optional. Small grey line at the bottom; default is the latest git tag (e.g. `v1.1.8`). |
| `devices` | Left to right. `type` is `phone`, `outer` (MIX Flip outer screen), `tablet`, or `card` (no bezel, for a crop of just the part to look at). `media` is a video or image (png/jpg/webp); the screen takes the media's aspect ratio, so use the raw screen recording or screenshot. |
| `size` | Optional `[w, h]`. Default: 2560x1440 (16:9) when the screens side by side are wide (sum of media width/height over 1.5, e.g. phone + tablet), else 1500x2000 portrait. Wider than tall puts the title on one line and the bullets in a row. |
| `theme` | Optional background: `dark` (default: near black, light text, screens stand out most), `light` (white) or `mist` (soft pink-to-blue tint). |
| `webp` | Optional width in px. Also writes an animated WebP from the MP4, 15 fps, full colour (no GIF banding); the GitHub README preview uses this. |
| `gif` | Optional width in px (e.g. `960`). Also writes a GIF from the MP4, 15 fps; Smaller palette, so soft glows band; prefer `webp`. |
| `loop` | Optional `true`. Runs to the longest clip, holds the shorter ones on their last frame, and crossfades the end into the start, so the MP4 and GIF loop without a jump. Without it, shorter clips restart until the longest ends. |
| `name`, `icon` | Optional. Replace the app name and icon at the top left, e.g. for an extension. `icon` is a path relative to the config. |
| `hero` | Optional image shown large in place of the devices. With `devices: []` the result is a still banner (PNG only). |
| `layout`, `devices[].label` | Optional `"layout": "showcase"`: brand and a short title on top, big devices in a row, each with its `label` below; no bullets. |
| `extension` | Optional `{ "name", "icon", "tagline" }`: a second brand row under the first. |
| `still` | Optional. Second of each video used for the PNG (default 3). |
| `out` | Output path without extension. Relative paths in the config resolve against the config file. |

Without `loop`, videos shorter than the longest one restart until it ends.

## GitHub README preview

`github/en.json` and `github/zh.json` make the looping animated WebPs at the top of `README.md` and `README.zh-CN.md`. The version line is the latest git tag, so after tagging a release run:

```powershell
powershell -File tools\poster\github\update.ps1
```

then commit `docs/images/previews/poster-{en,zh,bi}.webp`. `bi.json` is the bilingual one used by the Xposed-Modules-Repo README; a `\n` inside `tagline` or a bullet starts a second line. The three clips go in `tools/poster/github/src/` (`outer.mp4`, `main.mp4`, `tablet.mp4`); they and `github/out/` are not committed.

## Layout

With a tablet plus one or two other devices, the tablet sits at the back on the top right, the tallest other device stands in front of its left edge and the next one in front of its bottom right corner. Other sets of devices go in a bottom-aligned row. On a wide canvas the text is a left column and the devices take the right side; the title shrinks to fit its column.

## How it works

`poster.html` reads the config from the URL hash and draws layers in headless Edge: `bg` (text), `mask` (white screen shapes) and one transparent `frame` per device (bezel, metal ring, shadow). `render.ps1` reads the screen rects from the page, then ffmpeg goes back to front: each media is scaled into its rect, clipped to the rounded screen by the mask, and covered by its own frame, so a front device's bezel and shadow sit on top of the screens behind it.

Bezels and corners come from real devices (`TYPES` in `poster.html`): screen corner radius from `dumpsys display`, bezel from official body size minus screen size. The MIX Flip outer display reports no corner radius, so that one is an estimate.
