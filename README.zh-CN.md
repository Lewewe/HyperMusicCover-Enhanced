<p align="center"><a href="README.md">English</a> · <strong>简体中文</strong></p>

<div align="center">
  <img src="docs/images/app-icon.png" alt="HyperMusicCover-Enhanced 应用图标" width="128" height="128" />
  <h1>HyperMusicCover-Enhanced</h1>
  <p><strong>全面增强 HyperOS 4 锁屏体验的 LSPosed 模块</strong></p>
  <p>
    <a href="https://github.com/Lewewe/HyperMusicCover-Enhanced/releases"><img alt="下载" src="https://img.shields.io/github/v/release/Lewewe/HyperMusicCover-Enhanced?style=flat-square&amp;label=Download&amp;color=f38caf" /></a>
    <a href="https://t.me/HyperMusicCoverEnhanced"><img alt="官方 Telegram 群组" src="https://img.shields.io/badge/Telegram-Official_group-26A5E4?style=flat-square&amp;logo=telegram" /></a>
    <a href="https://t.me/HyperMusicCoverEnhancedChannel"><img alt="官方 Telegram 频道" src="https://img.shields.io/badge/Telegram-Official_channel-26A5E4?style=flat-square&amp;logo=telegram" /></a>
    <a href="https://www.coolapk.com/u/44820168"><img alt="酷安主页" src="https://img.shields.io/badge/CoolApk-Profile-11B86A?style=flat-square" /></a>
    <a href="LICENSE"><img alt="AGPL-3.0 许可证" src="https://img.shields.io/badge/License-AGPL--3.0-ffaaa3?style=flat-square" /></a>
    <a href="https://github.com/Lewewe/HyperMusicCover-Enhanced">
    <img src="https://img.shields.io/github/stars/Lewewe/HyperMusicCover-Enhanced?style=for-the-badge&logo=github&label=Star&color=yellow" alt="在 GitHub 上 Star">
    </a>
  </p>
</div>

基于 [HyperMusicCover](https://github.com/zyl6932/HyperMusicCover) 的分支开发。截图、小米 17 Pro 实机录屏和使用说明都在 [hmce.yzc26623.top](https://hmce.yzc26623.top)。

<p align="center"><img src="docs/images/previews/poster-zh.webp" width="100%" alt="HyperMusicCover-Enhanced 在主屏、MIX Flip 外屏和平板上的效果" /></p>

## 功能

| | |
| --- | --- |
| 🎨 **大封面** | 大尺寸封面设计，打造美观又现代的音乐播放界面 |
| 🕐 **时钟显示在日期左侧** | 参考 iOS 27，时钟移到日期左侧，把显示空间留到最大 |
| 🌈 **渐变背景** | 在背景模糊层之上叠加网格渐变或普通渐变，进一步提升视觉体验 |
| 🎤 **歌词** | 同步歌词或逐字歌词，不错过歌曲想表达的每一句，还有增强效果 |
| ✨ **小米沉浸歌词** | 灵感来自小米背屏的歌词模式：MiSans 歌词映出身后的色彩，沿用小米自己的动画曲线 |
| (・ω・) **颜文字伙伴** | 听纯音乐时的好伙伴：它会跟着节拍跳动，一直陪着你，开着大封面也在 |
| 📊 **音频可视化** *(Beta)* | 灵感来自 iOS 灵动岛，让你看到音乐真正的节拍，显示位置和颜色都能自定义 |
| 📱 **iPhone-ify** *(A/B)* | 让小米超级岛尽量接近 iOS 灵动岛：围绕摄像头显示，带上它的动画和双岛并存，还可以调整两端圆角和描边 |
| 🧩 **锁屏小组件** *(A/B)* | 参考 iOS 27，电量、闹钟和天气小组件直接放在锁屏上，全屏专辑封面出现时自动让开 |
| 🎛️ **播放器外观** | 专辑封面形状、背景、材质、配色、歌名滚动与居中，锁屏媒体播放器和展开超级岛还有 ColorOS 17 样式可选 |
| 🧊 **液态玻璃** *(实验性)* | 灵感来自 iOS 26，媒体播放器、通知、锁屏胶囊、时钟和控制中心变成液态玻璃 |
| 🔔 **通知与 AOD** | 大封面和歌词不会挡住通知，息屏显示上也能接着看 |
| 💊 **锁屏胶囊** | 媒体播放器可以收成 HyperOS、ColorOS 或 HarmonyOS 风格的胶囊，给通知留出更多空间 |
| 📲 **折叠屏** | 支持小米 MIX Flip 系列，外屏体验也一并改进 |
| 📟 **平板支持** | 横屏时歌词与大封面并排，锁屏胶囊适配横竖屏，让大屏空间得到充分利用 |
| 🫧 **个性化界面** | Monet 主题、自定义背景图片、悬浮导航栏、液态玻璃与设置搜索，还可以在系统设置里添加入口；平板横屏时提供侧边栏，子页面可以在主页面旁边打开 |
| ⬆️ **一键更新** | 通过更新卡片直接更新；有 Root 的话还会自动重启作用域。Nightly 通道能第一时间用上最新修复 |

每次的改动都写在[发布页](https://github.com/Lewewe/HyperMusicCover-Enhanced/releases)。本页跟着 `main` 分支走，这里列出的功能可能要到下一个版本才有。

## 扩展

扩展是 HyperMusicCover-Enhanced 独有的、最令人期待的功能之一。

它们能带来原模块难以实现的体验，流畅又好用。

| | |
| --- | --- |
| <img src="docs/images/extensions/hypercanvas.png" alt="" width="24" height="24" align="center" /> **[HyperCanvas](https://github.com/Lewewe/HyperCanvas)** *(Beta)* | 把 Spotify Canvas 和 Apple Music 动态封面带到锁屏 |
| <img src="docs/images/extensions/hyperimmersive.png" alt="" width="24" height="24" align="center" /> **[HyperImmersive](https://github.com/Lewewe/HyperImmersive)** *(Beta)* | 灵感来自 iOS 待机显示：手机横放充电时显示时钟、小组件和正在播放的音乐。平板上从锁屏媒体播放器打开 |
| <img src="docs/images/extensions/hyperrear.png" alt="" width="24" height="24" align="center" /> **[HyperRear](https://github.com/Lewewe/HyperRear)** *(Beta)* | 为小米 17 Pro 与 18 Pro 系列重新设计的背屏音乐播放器，支持所有音乐应用，歌词和频谱由 HMC-E 提供 |
| <img src="https://raw.githubusercontent.com/puhboo/HyperStanza/HEAD/docs/images/app-icon.png" alt="" width="24" height="24" align="center" /> **[HyperStanza](https://github.com/puhboo/HyperStanza)** *(Alpha)* | 由 puhboo 开发，让锁屏歌词动起来：从柔和的逐字发光，到灵感来自 Folia 的全屏“隐喻”风格 |
| <img src="docs/images/extensions/hypermask.png" alt="" width="24" height="24" align="center" /> **[HyperMask](https://github.com/Lewewe/HyperMask)** *(Alpha)* | 为大封面带来新的切歌动画，五种样式任选 |
| <img src="docs/images/extensions/hyperocean.png" alt="" width="24" height="24" align="center" /> **HyperOcean** *(即将推出)* | OriginOS 风格锁屏，在 HyperOS 上流畅、一致地体验 OriginOS |

## 安装

**要求：** 已 Root 的 HyperOS 4（Android 15+），以及支持现代 Xposed API 的 LSPosed。

1. 从 [Releases](https://github.com/Lewewe/HyperMusicCover-Enhanced/releases) 下载并安装 APK。
2. 在 LSPosed 中启用模块并勾选推荐作用域，然后重启作用域。
3. 打开应用进行设置。

> [!IMPORTANT]
> 从 1.1.8 起，HMC-E 仅提供新包名 `top.yzc26623.HMCEnhanced`。如果还在使用 `com.yzc26623.HyperMusicCoverEnhanced`，请先更新到 [1.1.7](https://github.com/Lewewe/HyperMusicCover-Enhanced/releases/tag/v1.1.7)，再点首页的 **准备好迁移了** 卡片。有 Root 权限时，它会安装新包名版本并迁移设置。

安装扩展：打开 **Extensions** 页，选择想要的扩展，点 **Download**，再按提示操作。

应用支持 English、简体中文、繁體中文、日本語、Русский 和 Tiếng Việt。

## 反馈

目前在小米 17 Pro、小米 MIX Flip 和搭载 HyperOS 4 的平板上测试，其他设备可能会遇到我们没见过的问题。更新消息发在 [Telegram 频道](https://t.me/HyperMusicCoverEnhancedChannel)，有问题可以去 [Telegram 群组](https://t.me/HyperMusicCoverEnhanced) 问。报 bug 可以点击“导出日志”按钮，把设备信息、设置、扩展运行记录及保存的应用崩溃直接发送给开发者，每份报告都有编号。缺什么功能？用“功能建议”告诉开发者，回复会直接出现在应用里。也可以[提交 Issue](https://github.com/Lewewe/HyperMusicCover-Enhanced/issues)，写上设备、HyperOS 版本、模块版本和音乐应用。

## 构建

```sh
git clone --recurse-submodules https://github.com/Lewewe/HyperMusicCover-Enhanced.git
cd HyperMusicCover-Enhanced
./gradlew :app:assembleRelease :hyper-canvas:assembleRelease
```

需要 Android SDK 37。应用和扩展要用同一个签名（`keystore.properties`）：模块只接受签名相同的扩展。

## 致谢

- [Lewewe](https://github.com/Lewewe)：分支开发
- [puhboo](https://github.com/puhboo)：歌词、翻译和 HyperCanvas 渲染器贡献，以及 [HyperStanza](https://github.com/puhboo/HyperStanza)
- [kienvu020404-design](https://github.com/kienvu020404-design)：HyperOS 歌词渐变、ColorOS 17 柔光玻璃与壁纸修复
- [TakeKazeX](https://github.com/TakeKazeX)：锁屏超级岛岛位
- [Leaf-lsgtky](https://github.com/Leaf-lsgtky)：视频壁纸和景深视频壁纸
- [DaguDuiyuan](https://github.com/DaguDuiyuan)：歌词对齐与逐字时间轴
- [CialloUM](https://www.coolapk.com/u/37608778)：方形封面卡片与歌词设置
- [tuankietcom3130-lgtm](https://github.com/tuankietcom3130-lgtm)：越南语翻译
- [AdamKarim07](https://github.com/AdamKarim07)：BiniLyrics 重定向修复
- [zyl6932](https://github.com/zyl6932/HyperMusicCover)：原始 HyperMusicCover 项目
- [juren233 / HyperLyrics-Enhanced](https://github.com/juren233/HyperLyrics-Enhanced)：播放器外观功能基础（[详情](docs/media-card-customization.md)）
- [miuix](https://github.com/compose-miuix-ui/miuix) 及应用内致谢页列出的其他库
- [Material Design Icons](https://github.com/google/material-design-icons)：歌词按钮图标中的音符（Apache-2.0）

支持开发：[Ko-fi](https://ko-fi.com/yzc26623)（国际）· [爱发电](https://afdian.com/a/yzc26623)（中国大陆）· 许可证：[AGPL-3.0](LICENSE)

## 下载量

![HMC-E 及扩展的 APK 下载量](docs/images/downloads.svg)

每天从 GitHub Releases 更新，包含 Beta 和 Alpha 版 APK。统计的是下载次数，并非独立用户数；不包含已删除的文件及其他平台的下载量。

## Star 趋势

<a href="https://star-history.com/#Lewewe/HyperMusicCover-Enhanced&Lewewe/HyperCanvas&Lewewe/HyperImmersive&Lewewe/HyperRear&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=Lewewe/HyperMusicCover-Enhanced,Lewewe/HyperCanvas,Lewewe/HyperImmersive,Lewewe/HyperRear&type=Date&theme=dark" />
    <img alt="Star 趋势" src="https://api.star-history.com/svg?repos=Lewewe/HyperMusicCover-Enhanced,Lewewe/HyperCanvas,Lewewe/HyperImmersive,Lewewe/HyperRear&type=Date" />
  </picture>
</a>
