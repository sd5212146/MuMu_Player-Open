<a name="chinese"></a>

# MuMuPlayer

面向复古掌机 / 嵌入式 Linux / Android / Android TV、任天堂 Game & Watch、Nintendo Switch 与 ANBERNIC RG Nano 的本地音乐播放器，六端统一版本 **1.0.12**，Android TV 专包 **v1.0.12f-tv**。

H700 / MIYOO 版核心是设备上已有的 `mpv`（JSON IPC 控制播放），界面用 SDL2 + Pillow 自绘，
不依赖任何桌面环境；针对掌机的小屏、手柄、合盖休眠、背光等场景做了专门适配。
Android 版是独立的 Kotlin + Jetpack Compose 工程（Media3 / ExoPlayer），源码在 [`android/`](android/README.md)。
Android TV 版从 Android 版分叉，代码同源，只重构了遥控器（上/下/左/右/确认/返回/菜单）
与三页循环逻辑，适配 Leanback 桌面；源码在 [`AndroidTV/`](AndroidTV/README.md)。
Game & Watch 版（刷 Retro-Go SD 固件的复刻机）是裸机 homebrew：不依赖 mpv 与 Python，
minimp3 解码 + 320×240 自绘 UI，源码在 [`GW/`](GW/README.md)。
Nintendo Switch 版是 libnx 纯 C homebrew：FFmpeg 解码 + FreeType 系统字体渲染 + 触摸屏，
界面与功能 1:1 移植自 H700 掌机版，源码在 [`Switch/`](Switch/)。
ANBERNIC RG Nano 版（全志 V3s，240×240）以 Game & Watch 版为蓝本移植：单个全静态 musl 可执行文件
（`.opk` 约 0.8 MB，不依赖固件库），SDL 1.2 + 系统字体自绘界面、直写 ALSA，完全离线不联网；
源码在 [`RG_NANO/`](RG_NANO/README.md)。

> ### ⚠️ Nintendo Switch 版文件名必须用 拼音 / 英文
> 部分 Switch 的 exFAT 读取层读不了中文 / 日文 / emoji 文件名，这类文件在机器上会直接“看不见”。
> 请把**音频文件名和所在文件夹名**在电脑上改成**纯英文或拼音**（例：`fangdatong-hongdou.mp3`、`Creation/`，空格用 `-` 或 `_`）。
> 播放时显示的中文歌名 / 歌手来自文件内置标签（ID3），改拼音文件名不影响显示。
> （同规则也适用于 MuMuVideo 的 Switch 版：那边直接以文件名显示标题。）
<p align="center">
  <img src="https://img.shields.io/badge/version-1.0.12-2196F3?style=flat-square" alt="version 1.0.12">
  <img src="https://img.shields.io/badge/devices-H700%20%C2%B7%20MIYOO%20%C2%B7%20Android%20%C2%B7%20Android%20TV%20%C2%B7%20G%26W%20%C2%B7%20Switch%20%C2%B7%20RG%20Nano-4CAF50?style=flat-square" alt="seven devices">
  <img src="https://img.shields.io/badge/license-GPL--3.0-orange?style=flat-square" alt="GPL-3.0">
  <img src="https://img.shields.io/github/v/release/sd5212146/MuMu_Player-Open?style=flat-square&label=release" alt="release">
</p>

## 📸 实机截图

### Game & Watch 版（裸机，320×240）

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/gw-library.jpg" alt="G&W 音乐库" width="320"></td>
    <td align="center"><img src="docs/screenshots/gw-player-pink.jpg" alt="G&W 播放页 粉白皮肤" width="320"></td>
    <td align="center"><img src="docs/screenshots/gw-player-dark.jpg" alt="G&W 播放页 深色皮肤" width="320"></td>
  </tr>
  <tr>
    <td align="center">音乐库：收藏夹 / 全部音乐 / 文件夹歌曲数</td>
    <td align="center">播放页（粉白皮肤）：封面 + 歌词 + 进度</td>
    <td align="center">播放页（深色皮肤）：顶栏时间 / 电量</td>
  </tr>
</table>

### Nintendo Switch 版（libnx 纯 C，1280×720）

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/switch-player.jpg" alt="MuMuPlayer Switch 播放页" width="400"></td>
    <td align="center"><img src="docs/screenshots/switch-settings.jpg" alt="MuMuPlayer Switch 设置页" width="400"></td>
  </tr>
  <tr>
    <td align="center">播放页：唱机 + 歌词 + 5 按钮栏</td>
    <td align="center">设置：分组首页（6 组）</td>
  </tr>
</table>

### RG Nano 版（全志 V3s 静态 opk，240×240）

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/rgnano-player.jpg" alt="MuMuPlayer RG Nano 播放页" width="240"></td>
    <td align="center"><img src="docs/screenshots/rgnano-fullscreen.jpg" alt="MuMuPlayer RG Nano 全屏歌词" width="240"></td>
  </tr>
  <tr>
    <td align="center">播放页：封面 + 歌词 + 5 按钮栏（播放模式图标）</td>
    <td align="center">全屏播放：封面直铺 + 描边歌词层</td>
  </tr>
</table>

### H700 / MIYOO 掌机版

<p align="center">
  <img width="320" height="220" alt="掌机实机 1" src="https://github.com/user-attachments/assets/4823078e-94b3-4424-8c27-a9c3c0ed7252" />
  <img width="320" height="220" alt="掌机实机 2" src="https://github.com/user-attachments/assets/c69b892b-6845-4473-bc40-ff54029aff67" />
  <img width="320" height="220" alt="掌机实机 3" src="https://github.com/user-attachments/assets/883e11e7-5d19-482b-99db-976f43a75f4e" />
</p>

### Android TV 版（遥控器，横屏 16:9）

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/tv-player.jpg" alt="TV 播放页" width="480"></td>
    <td align="center"><img src="docs/screenshots/tv-fullscreen.jpg" alt="TV 全屏播放" width="480"></td>
  </tr>
  <tr>
    <td align="center">播放页：封面 + 滚动歌词 + 控制栏</td>
    <td align="center">全屏播放：封面铺满 + 歌词叠加</td>
  </tr>
</table>

## 📥 下载（最新版 v1.0.12）

👉 **[Releases 页面](https://github.com/sd5212146/MuMu_Player-Open/releases/tag/v1.0.12)** —— 点进去在页面底部 **Assets** 里下载对应机型的压缩包

| 你的设备 | 点击下载 | 大小 |
| --- | --- | --- |
| ANBERNIC RG34XX / 34XXSP（即 H700，720×480） | [MuMuPlayer-H700 v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-H700.v1.0.12.zip) | 4 MB |
| MIYOO Flip 355（翻盖，640×480） | [MuMuPlayer-MIYOO v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-MIYOO.v1.0.12.zip) | 2 MB |
| 安卓掌机 / 手机（能自己装 APK 的） | [MuMuPlayer-Android v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-Android.v1.0.12.zip) | 26 MB |
| Android TV 电视（小米 / 当贝 / 索尼 BRAVIA / Shield 等，遥控器操作） | [MuMuPlayer-AndroidTV v1.0.12f-tv.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12f-tv/MuMuPlayer-AndroidTV.v1.0.12f-tv.zip) | 27 MB |
| 任天堂 Game & Watch 复刻机（刷 Retro-Go SD，320×240） | [MuMuPlayer-GW v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-GW.v1.0.12.zip) | 0.08 MB |
| Nintendo Switch（已破机 / hbmenu，1280×720） | [MuMuPlayer-Switch v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-Switch.v1.0.12.zip) | 8 MB |
| ANBERNIC RG Nano（240×240 袖珍金属小机） | [MuMuPlayer-RGNANO v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-RGNANO.v1.0.12.zip) | 0.8 MB |

不确定自己是哪台？能装 APK 的就是安卓；开机后屏幕 720×480、机身是 ANBERNIC 的就是 H700；640×480 的翻盖机就是 MIYOO；240×240 的袖珍金属小机（ANBERNIC RG Nano）就是 RG Nano。

### 三分钟装好（照这个顺序做就行）

**H700（ANBERNIC RG34XX 系列）**

1. 关机取出 TF 卡，用读卡器插到电脑
2. 把 `MuMuPlayer-H700 v1.0.12.zip` **解压到卡的根目录**（得到 `Roms/APPS/mu_music/` 与启动入口 `Roms/APPS/MuMuPlayer.sh`）
3. 卡插回机器开机，在启动器的应用列表里就能看到 MuMuPlayer
4. 音乐放进卡上的 `Music`（或 `music`）目录，进音乐库会自动扫描
5. 设备缺 PySDL2 / Pillow 时首次启动会自己从随包解压装好，不用联网

**MIYOO Flip 355**

1. 把 `MuMuPlayer-MIYOO v1.0.12.zip` **解压到 SD 卡根目录**（得到 `App/MuMuPlayer/`，内含 `launch.sh` / `config.json` / `icon.png`）
2. 启动器（RApp / dmenu）里会出现 MuMuPlayer；没有就按机器现有的“添加应用”方式指向里面的 `launch.sh`
3. 音乐放进 `/mnt/sdcard/music`
4. 依赖设备上已有的 pyui Python 3.10（PIL + PySDL2）与 `/mnt/sdcard/Emu/MPV/mpv`

**安卓（Android 9+）**

1. 解压 `MuMuPlayer-Android v1.0.12.zip`，得到 apk + `Readme.txt` + `Updata.txt` + `LICENSE`
2. 把 apk 传到设备上（TF 卡、数据线、浏览器下载都行），点开安装；提示“未知来源 / 外部来源应用”时允许本次安装
3. 首次打开按提示授予媒体权限（不给就扫不到歌）
4. 音乐放进设备存储的 `Music` 目录；没出现就在 设置 → 数据与关于 → 重新扫描歌曲

**Android TV（Android 9+）**

1. 解压 `MuMuPlayer-AndroidTV v1.0.12f-tv.zip`，得到 `MuMuPlayer-AndroidTV v1.0.12f-tv.apk` + `Readme.txt` + `Updata.txt` + `LICENSE`
2. 将 apk 安装到电视： adb 方式 `adb connect <TV-IP>:5555 && adb install -r app-release.apk`；或将 apk 拷到 U 盘插入电视后从“文件管理”里安装
3. 首次启动在系统“设置 → 应用 → MuMu Player TV → 权限”里授予媒体读取权限
4. TV 桌面出现 "MuMu Player TV"（已注册 LEANBACK_LAUNCHER）；菜单 MENU 切页，BACK 返回，同页 BACK×2 退出
5. 音乐可从局域网 NAS（设置 → NAS 设置）、U 盘、`adb push` 三种方式入库

**Game & Watch（Retro-Go SD 固件）**

1. TF 卡插电脑，把 `MuMuPlayer-GW v1.0.12.zip` **解压到卡根目录**（得到 `homebrews/MuMuPlayer.bin`）
2. 卡插回机器开机 → 自制程序（Homebrews）里会出现 “MuMuPlayer”
3. 音乐放进卡上的 `music` 目录（`.mp3` / `.wav`，同名 `.lrc` 自动当歌词）
4. 与机器原有的 MusicPlayer 是两个独立程序；删掉 `homebrews/MuMuPlayer.bin` 就是卸载

**Nintendo Switch（已破机 / hbmenu）**

1. SD 卡插电脑，把 `MuMuPlayer-Switch v1.0.12.zip` 里的 `switch` 文件夹整个复制到卡根目录（得到 `switch\MuMuPlayer.nro`）
2. 卡插回 Switch，打开「相册」进入 hbmenu，找到 MuMuPlayer 按 A 启动
3. 歌曲放卡上的 `music` 目录（⚠ 部分 Switch 的 exFAT 读不了中文/日文文件名，请改拼音/英文名；播放时显示的歌名来自文件内置标签，不受影响）
4. 支持手柄与触摸屏；删掉 `switch\MuMuPlayer.nro` 就是卸载，不影响系统与游戏

**RG Nano（ANBERNIC RG Nano）**

1. 关机取出 TF 卡插电脑，把 `MuMuPlayer-RGNANO v1.0.12.zip` 里的 `Applications` 文件夹复制到卡根目录（得到 `Applications\MuMuPlayer.opk`）
2. 卡插回机器开机，在应用列表（gmenu2x）里找到 MuMuPlayer 按 A 启动
3. 音乐放进卡上 `Music` 目录（`.mp3` / `.wav`，同名 `.lrc` 自动当歌词，封面读内嵌与同目录图片）
4. 电源键 = 锁屏播放（黑屏继续放，双击 L/R 切歌）、SELECT = 全屏播放、START = 选项菜单；设置里内置按键说明

## 🆕 v1.0.12 更新了什么

- **新增 RG Nano 版**（本次首次公开）：ANBERNIC RG Nano（全志 V3s / 240×240）静态 opk，以 G&W 版为蓝本移植；
  三页骨架、8 套皮肤（默认赛博蓝）、中英双语、音乐库带封面缩略图、全屏播放（无色罩原封面 + 歌词层 + 圆角底框控件）、
  电源键锁屏播放（黑屏继续、`L/R` 双击切歌）、记住最后一首歌与音量（开机直接进播放页）；完全不联网

- **新增 Nintendo Switch 版**（本次首次公开）：libnx 纯 C，FFmpeg 解码 + FreeType 渲染，界面 1:1 移植 H700；
  含触摸屏操作、中英双语、在线歌词 5 源（网易云 / QQ / 酷狗 / 咪咕 / LRCLIB）+ 在线封面（iTunes / 网易云 / Deezer）、
  10 段均衡器、搜索屏上键盘 + 拼音首字母、全屏歌词层
- **新增 Game & Watch 版**（本次首次公开）：音乐库 / 播放 / 设置三页骨架、8 套皮肤、
  内嵌封面与 .lrc 歌词（UTF-8 / GB2312 自动识别）、双击切歌与长按快进、断点续播；
  裸机只有约 724 KiB 可用内存，界面与字库全部自绘
- **G&W 版封面清晰度重做**：整张解码后做区域平均缩放（之前 1/4 采样 + 逐点抽取会糊成马赛克）
- **三端版本号统一为 1.0.12**（MIYOO 不再加 `M` 后缀）；安卓包也改成 zip，随包带 Readme / Updata / LICENSE
- **无封面时三端统一显示同一张唱机图**：掌机上黑胶真的在转（45°/s，暂停停转），唱针随进度从外圈滑到标签外缘、暂停时抬起
- 切歌补上封面动画（旧图淡出 + 新图滑入）；全屏改成沉浸模式（默认带歌词层、封面不再模糊、3.5s 无操作收起控件）
- 长按左/右键可连续快进快退（以前按一下才动一下）
- **修复切歌串歌词**（切到纯音乐还在显示上一首的词）；纯音乐那行“此歌曲为没有填词的纯音乐”不再盖在歌名上
- **MIYOO 机身音量键现在会弹「音量 N%」提示**；三端音量统一映射到 0-100（最大 100、0 就是静音）
- 帧率优化：播放页单帧从 52ms 降到 30ms

更早的更新见 [`Dev/tools/Updata.txt`](Dev/tools/Updata.txt)；Android 版补充说明见 [`android/README.md`](android/README.md)。

<p align="center"><b>中文</b> | <a href="#english">English</a></p>

---

## 功能特性

> 下表是 H700 / MIYOO / Android 三端的完整能力；**Game & Watch 版是裸机实现，功能集更小**（只播 mp3/wav、只用本地歌词），具体差异见下面的「各端功能对照」。

- **全格式播放**：mp3 / flac / ape / wav / ogg / aac / m4a / wma…，固定 48 kHz 输出减少切歌爆音
- **音乐库**：文件夹分组、收藏、排序（曲名 / 艺术家 / 专辑 / 文件名 / 时长）
- **搜索**：屏上键盘输入，标题 / 拼音首字母 / 歌手专辑 / 文件夹名分层命中
- **播放**：顺序 / 循环 / 单曲 / 随机，上一曲 / 下一曲，进度拖动，倍速，睡眠定时，无缝切歌（实验）
- **音效**：10 段均衡器（内置预设 + 自定义逐段 ±12 dB）
- **歌词**：本地 `.lrc` + 在线多源（网易云 / QQ / 酷狗 / 酷我 / 咪咕 / LRCLIB），时间偏移、字体大小、全屏歌词
- **封面**：内嵌 / 文件夹封面 / 在线（iTunes / 网易云 / Deezer），播放页旋转封面 + 模糊背景
- **界面**：多主题、中英双语、按键提示、简化显示、状态栏（电量 / 充电 / 网络）
- **掌机适配**：合盖待机、合盖关背光省电、背光控制、机身音量键、长按退出
- **离线自举**：设备缺 PySDL2 / Pillow 时，首次启动自动从随包 zip 解压安装，无需联网

## 各端功能对照

| 能力 | H700 | MIYOO Flip 355 | Android | Android TV | Game & Watch | Nintendo Switch | RG Nano |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 解码核心 | 设备自带 `mpv` | 设备自带 `mpv` | Media3 / ExoPlayer | Media3 / ExoPlayer | **minimp3（裸机手写）** | **FFmpeg（libnx）** | **minimp3 + 直写 ALSA（静态 musl）** |
| 格式 | mp3 / flac / ape / wav / ogg / aac / m4a / wma… | 同左 | 系统支持的常见格式 | 同 Android | **mp3 / wav** | mp3 / flac / wav / m4a / aac / ogg / opus… | **mp3 / wav** |
| 界面 | SDL2 + Pillow 自绘（720×480） | SDL2 + Pillow（640×480） | Jetpack Compose | Jetpack Compose（横屏 16:9） | 自绘 320×240 + 点阵字库 | 自绘 1280×720 + FreeType 系统字体 | 自绘 240×240（SDL 1.2 + 系统字体） |
| 封面 | 内嵌 / 同目录图片 / 在线获取 | 内嵌 / 同目录图片 / 在线 | 内嵌 / 文件夹 / 在线 | 同 Android | 内嵌 JPEG / PNG | 内嵌 / 同目录 / 在线（iTunes / 网易云 / Deezer） | 内嵌 / 同目录图片（列表也有缩略图） |
| 歌词 | 本地 `.lrc` + 在线多源 | 本地 `.lrc` + 在线 | 本地 + 在线 | 同 Android | **仅本地 `.lrc`** | 本地 `.lrc` + 在线 5 源 | **仅本地 `.lrc`**（UTF-8 / GB2312） |
| 搜索 | 屏上键盘 + 拼音首字母 | ✓ | ✓ | ✓（屏上键盘 + 遥控 D-pad 选字） | ✗（机身按键太少） | ✓ 屏上键盘 + 拼音首字母 | ✗ |
| 均衡器 / 倍速 / 睡眠定时 | ✓ | ✓ | ✓ | ✓ | ✗ | 均衡器 / 睡眠定时（无倍速） | ✗ |
| 收藏 / 排序 / 断点续播 / 记住目录 | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓（另记音量，开机直进播放页） |
| 皮肤 | 多套 | 多套 | 跟随系统 + 多套 | 同 Android | 8 套（默认粉白） | 7 套 | 8 套（默认赛博蓝） |
| 中英双语 | ✓ | ✓ | ✓ | ✓ | ✗ | ✓ | ✓ |
| 触摸屏 | ✗ | ✗ | ✓ | 电视无触屏（仅遥控器） | ✗ | ✓ | ✗ |
| 联网 | 仅取歌词 / 封面时 | 同左 | 同左 | 同左 | **完全不联网** | 仅取歌词 / 封面时 | **完全不联网** |
| 锁屏控件 / 通知栏 / 桌面小组件 | ✗ | ✗ | ✓ | ✗（电视无桌面，widget 已 disabled） | ✗ | ✗ | ✗（机身电源键锁屏播放） |
| 运行环境 | 嵌入式 Linux | 嵌入式 Linux | Android 9+ | **Android TV 9+ (Leanback)** | Retro-Go SD 固件（STM32H7） | **Nintendo Switch（homebrew / libnx）** | **ANBERNIC RG Nano（全志 V3s，静态 opk）** |

## 按键（H700 / MIYOO 掌机版）

| 按键 | 作用 |
| --- | --- |
| `L1` / `R1` | 切换页面：音乐库 / 播放 / 设置 |
| 音乐库 `↑↓` / `←→` | 选择 / 整页翻页（`A` 进入·播放，`B` 返回·退出） |
| 音乐库 `X` | 切换排序方式（曲名 / 艺术家 / 专辑 / 文件名 / 时长） |
| 音乐库 `Y` | 搜索（方向键选字符，`A` 输入，`B` 退格，`X` 清空，`Y`/`START` 看结果） |
| `L2` / `R2` | 上一曲 / 下一曲（默认双击防误触，可在设置里关闭） |
| `START` | 播放 / 暂停 |
| `SELECT` | 全屏播放页（封面层 / 歌词层） |
| `MENU` | 切换播放模式（长按退出程序） |
| `X` / `Y`（播放页） | 收藏 / 切换播放模式 |
| 音量 `+` / `-` | 机身音量键 |
| 设置页 `←→` | 整页翻页；`A` 进入 / 执行，`B` 返回上一层 |

设置主页固定 6 项：**界面设置 / 音效设置 / 功能设置 / 歌词与封面 / 数据与关于 / 退出程序**（末项按 `A` 直接退出）。

### Game & Watch 版按键（机身丝印名）

| 按键 | 音乐库 | 播放页 |
| --- | --- | --- |
| 上 / 下 | 选择 | 音量（长按连续调） |
| 左 / 右 | 翻页 | 单击跳 5 秒、双击切歌、长按快进快退 |
| `A` | 进入 / 播放 | 播放 / 暂停 |
| `B` | 返回（根页再按退出） | 返回音乐库 |
| `PAUSE` / `SET` | 菜单 | 菜单（亮度、音量、上一首 / 下一首、信息、歌词） |
| `TIME` | — | 切换播放模式 |
| `START` | 收藏当前曲 | 收藏当前曲 |
| `SELECT` | 切换页面 | 切换页面（→ 设置） |

> 机器上的丝印与系统枚举名并不完全对应（例如物理 SELECT 在固件里是 `Y`），
> 程序里按实测结果映射；设备上设置页内置一页「按键说明」。

### RG Nano 版按键（机身丝印名）

| 按键 | 音乐库 | 播放页 / 全屏 |
| --- | --- | --- |
| `A` | 进入 / 播放 | 播放 / 暂停 |
| `B` | 返回（根页再按退出） | 全屏 / 信息 / 歌词 → 播放页；播放页 → 音乐库 |
| `X` | 收藏当前项 | 收藏（红心） |
| `Y` | 切换排序（名称↑ / 名称↓ / 大小↓） | 切换播放模式（图标） |
| `L / R` | 单击：切页 · 双击：上一曲 / 下一曲 | 同左（全屏里单击不切页） |
| `SELECT` | 全屏播放当前曲 | 全屏开 / 关 |
| `START` | 选项菜单 | 选项菜单；全屏里切 歌词层 / 封面图 |
| 电源键 | 锁屏 / 亮屏 | 锁屏 / 亮屏（黑屏时 `A` 暂停、`L/R` 双击切歌） |
| 上 / 下 | 选曲 | 音量（长按连续调） |
| 左 / 右 | 翻页 | ±5 秒（长按快进 / 快退） |

> 机身电源键在系统里对应 `MENU`(KEY_Q)，选项菜单因此挪到 `START`(KEY_S)；
> `SELECT` 对应 `FN`(KEY_K)。机器上设置页内置一页「按键说明」。

### Android TV 版按键（遥控器）

| 按键 | 音乐库 | 播放页 | 设置页 |
| --- | --- | --- | --- |
| `↑` / `↓` | 选项目 | 在红心 / 播放模式 / 上一首 / 下一首 / 列表按钮之间切焦点 | 焦点上/下项 |
| `←` | 返回上级目录 | 快退 10 秒（双击上一首） | 焦点左移 / 退出当前子页 |
| `→` | 进入子目录 / 播放文件 | 快进 10 秒（双击下一首） | 焦点右移 |
| `OK` | 播放当前项 | 播放 / 暂停 | 进入二级菜单 / 执行开关 |
| `MENU` | 切 → 播放页 | 切 → 设置页 | 切 → 音乐库（三页循环） |
| `BACK` | 切 → 播放页 | 切 → 音乐库 | 切 → 播放页 |
| `BACK×2` | 同页 2 秒内两次 → 退出应用 | 同左 | 同左 |

> Android TV 强制启用遥控/手柄分发（不再受 "启用游戏手柄" 开关门控）；播放页 `←→` 双击 (500ms) 切歌，`X` / `Y` 手柄侧键保留收藏 / 切模式。

## 仓库结构

```
h700/                H700（ANBERNIC RG34XX-SP，720×480）源码
miyoo/               MIYOO Flip 355（640×480）源码
android/             Android 版（Android 9+，适配 RG Rotate、兼容其他安卓设备）源码，Kotlin + Jetpack Compose
AndroidTV/           Android TV 版（从 android/ 分叉，适配 Leanback 与遥控器 D-pad）源码
GW/                  任天堂 Game & Watch 版（Retro-Go SD 自制程序）源码
Switch/              Nintendo Switch 版（libnx 纯 C homebrew）源码
RG_NANO/             ANBERNIC RG Nano 版（全志 V3s，240×240，静态 musl opk）源码
Dev/
├── tools/           构建/部署/自检脚本、Readme 与更新日志的源文件
├── deps/            随包依赖（sdl2.zip / pillow.tar.gz）
├── release/         发布包 zip
└── _tmp/            临时产物（打包暂存、截图、拉回的日志；不入库）
```

Android 版是独立的 Gradle 工程，项目结构 / 功能 / 按键见 [`android/README.md`](android/README.md)。

单个平台的源码结构（两平台同构，设备差异在 `config.py` / `input.py` / `player.py` 里）：

```
main.py              入口
core/config.py       版本号(VERSION 唯一来源)、路径、默认设置
core/library.py      扫描 / 分组 / 分类
core/player.py       mpv 进程与 JSON IPC 控制
core/tags.py         标签、封面提取
core/eq.py           10 段均衡器
core/batch.py        批量获取歌词 / 封面
core/installer.py    媒体组件(mpv 等)检测与安装
core/deps.py         运行环境自检与随包依赖自举
core/logger.py       日志
core/i18n.py         中英双语表
ui/app.py            界面与按键状态机
ui/graphic.py        SDL2 + Pillow 绘图封装
ui/theme.py          主题
ui/input.py          手柄输入
meta/lyrics.py       歌词获取 / 解析
meta/cover.py        封面获取
```

## 从源码构建 / 调试

脚本在 `Dev/tools/`（Windows PowerShell，设备侧为 bash 脚本）：

| 用途 | H700（SSH） | MIYOO（adb） |
| --- | --- | --- |
| 出发布包 | `make_release.ps1` | `make_release_miyoo.ps1` |
| 校验发布包 | `verify_zip.ps1` | （同脚本，按机型适配） |
| 部署到设备 | `deploy.ps1` | `deploy_miyoo.ps1` |
| 设备自检 | `runsh.ps1 -Script Dev\tools\check_app.sh` | `adbsh.ps1 -Script Dev\tools\check_miyoo.sh` |
| 远程命令 | `rc.ps1` / `put.ps1` / `get.ps1` / `runsh.ps1` | `adbsh.ps1` |

- 出包只依赖本仓库：`Dev/tools/readme-*.txt` 是包内 Readme 的源文件，`Dev/deps/` 的依赖包会一起打进 zip。
- 发 GitHub Release：`Dev\tools\gh_release.ps1`（把 `Dev\release\` 里的各端发布包发到**同一个** release（tag `v<版本>`，现为六个附件），说明自动取 `Updata.txt` / `updata-*.txt` 的当前版本小节，各端版本号不一致会直接报错；已存在则不重建，只同步说明并补缺的附件；`-DryRun` 预览，`-ReplaceAssets` 删旧附件重传）。
- 脚本里的设备地址 / 序列号 / 口令是作者开发机的默认值，**请按自己的设备修改**（`rc.ps1`、`put.ps1`、`get.ps1`、`push_key.ps1` 的 `-Ip` / 口令，`deploy_miyoo.ps1`、`adbsh.ps1` 的序列号）。
- H700 脚本依赖 [Posh-SSH](https://www.powershellgallery.com/packages/Posh-SSH) PowerShell 模块；MIYOO 脚本需要 adb（建议 platform-tools 1.0.41+）。
- 自检脚本会临时改设备上的设置/队列数据并在结束时还原，不改坏用户配置。
- Android 版（`android/`）：用 Android Studio 打开该目录，或命令行 `cd android && ./gradlew assembleDebug`（Windows 用 `gradlew.bat`）；release 签名需自备 `keystore.properties` 与 `.jks`（不入库，字段见 `android/app/build.gradle`）。
- Android TV 版（`AndroidTV/`）：代码同源 Android，只重构 `handleGamepadKey` 与 `libraryKeyHandler`；命令行 `cd AndroidTV && .\gradlew.bat assembleRelease`，出包 `Dev\tools\make_release_androidtv.ps1`（可加 `-SkipBuild` 复用已有 APK），推送 GitHub Release `Dev\tools\gh_release_androidtv.ps1`（独立单端脚本，不影响主 `gh_release.ps1`）。
- Game & Watch 版（`GW/`）：在 WSL 里用 Arm GNU Toolchain 13.3 编译（`Dev/tools/build_music.sh`），出包 `Dev\tools\make_release_gw.ps1 -Version x.y.z`（加 `-Deploy -Card F` 直接拷到 TF 卡）。
- Nintendo Switch 版（`Switch/`）：在 WSL 里用 devkitPro / libnx 编译（`Dev/tools/build_switch.sh`，产物 `Switch/MuMuPlayer.nro`），出包 `Dev\tools\make_release_switch.ps1`（净编译 DEBUG_CMD=0 后打包，打包完自动回到可调试的 debug 版）。
- RG Nano 版（`RG_NANO/`）：在 WSL 里用 FunKey SDK 2.3.0 交叉编译（`Dev/tools/build_funkey.ps1`，全静态 musl，产物 `RG_NANO/dist/MuMuPlayer.opk`），出包 `Dev\tools\make_release_rgnano.ps1`。

## 许可证

本项目（含 `h700/`、`miyoo/`、`android/`、`AndroidTV/`、`GW/`、`Switch/`、`RG_NANO/`）以 **GNU General Public License v3.0（GPL-3.0）** 发布，完整条款见 [`LICENSE`](LICENSE)（版权归 MuMuPlayer 作者所有）。

- ✅ **可以**：自由使用、修改、分发，包括用于个人或商业用途。
- ⚠️ **对外分发本程序或其修改版 / 衍生作品时，必须同样以 GPL-3.0 开源**（附带源码或有效的源码获取途径），保留原作者版权与许可证声明，并说明你改了什么。
- ❌ **不允许**：把本程序或其衍生作品闭源分发（如需闭源授权，请先联系作者另行协商）。
- 本程序按“现状”提供，不附带任何担保。

## 说明

- 歌词 / 封面来自各在线音乐服务，版权归原服务与权利人所有，仅供个人学习与自用。

---

<a name="english"></a>

# 🇬🇧 English

<p align="center"><a href="#chinese">中文</a> | <b>English</b></p>

A local music player for retro handhelds, embedded Linux, Android, Android TV, the Nintendo Game & Watch, the Nintendo Switch and the ANBERNIC RG Nano. Six editions share version **1.0.12**; the Android TV package ships as **v1.0.12f-tv**.

On H700 / MIYOO, playback is driven by the device's existing `mpv` (via its JSON IPC); the UI is drawn from scratch with SDL2 + Pillow and needs no desktop environment. It is purpose-built for handhelds: small screens, gamepad input, lid-close standby and backlight control.
The Android edition is a separate Kotlin + Jetpack Compose project (Media3 / ExoPlayer) under [`android/`](android/README.md).
The Android TV edition forks the Android codebase and refactors only the remote-control flow (D-pad + OK / BACK / MENU) plus a three-page cycle, exposing a Leanback launcher entry; source under [`AndroidTV/`](AndroidTV/README.md).
The Game & Watch edition (a reissued unit flashed with Retro-Go SD) is bare-metal homebrew: no mpv, no Python — minimp3 decoding plus a hand-drawn 320×240 UI, source under [`GW/`](GW/README.md).
The Nintendo Switch edition is libnx pure-C homebrew: FFmpeg decoding + FreeType system-font rendering + touch input, a 1:1 port of the H700 handheld UI, source under [`Switch/`](Switch/).
The ANBERNIC RG Nano edition (Allwinner V3s, 240×240) is ported from the Game & Watch edition: a single fully static musl executable (a ~0.8 MB `.opk`, no firmware libraries required), SDL 1.2 + system font UI with direct ALSA output, completely offline; source under [`RG_NANO/`](RG_NANO/README.md).

> ### ⚠️ Nintendo Switch build: file names must be pinyin / English
> Some Switch consoles have an exFAT layer that cannot read Chinese / Japanese / emoji file names — such files stay invisible on the device.
> Rename **audio files and their folders** on your PC to **plain English or pinyin** (e.g. `fangdatong-hongdou.mp3`; use `-` or `_` instead of spaces).
> The song / artist shown during playback comes from embedded tags (ID3), so renaming does not change the displayed Chinese titles.
> (The same rule applies to the MuMuVideo Switch build, where the file name itself is the displayed title.)
<p align="center">
  <img src="https://img.shields.io/badge/version-1.0.12-2196F3?style=flat-square" alt="version 1.0.12">
  <img src="https://img.shields.io/badge/devices-H700%20%C2%B7%20MIYOO%20%C2%B7%20Android%20%C2%B7%20Android%20TV%20%C2%B7%20G%26W%20%C2%B7%20Switch%20%C2%B7%20RG%20Nano-4CAF50?style=flat-square" alt="seven devices">
  <img src="https://img.shields.io/badge/license-GPL--3.0-orange?style=flat-square" alt="GPL-3.0">
  <img src="https://img.shields.io/github/v/release/sd5212146/MuMu_Player-Open?style=flat-square&label=release" alt="release">
</p>

## 📸 Screenshots

### Game & Watch (bare metal, 320×240)

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/gw-library.jpg" alt="G&W library" width="320"></td>
    <td align="center"><img src="docs/screenshots/gw-player-pink.jpg" alt="G&W player, pink skin" width="320"></td>
    <td align="center"><img src="docs/screenshots/gw-player-dark.jpg" alt="G&W player, dark skin" width="320"></td>
  </tr>
  <tr>
    <td align="center">Library: favourites / all tracks / folder counts</td>
    <td align="center">Player (pink skin): cover, lyrics, progress</td>
    <td align="center">Player (dark skin): top bar clock and battery</td>
  </tr>
</table>

### Nintendo Switch (libnx pure C, 1280×720)

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/switch-player.jpg" alt="MuMuPlayer Switch player" width="400"></td>
    <td align="center"><img src="docs/screenshots/switch-settings.jpg" alt="MuMuPlayer Switch settings" width="400"></td>
  </tr>
  <tr>
    <td align="center">Player: turntable + lyrics + 5-button bar</td>
    <td align="center">Settings: group home (6 groups)</td>
  </tr>
</table>

### RG Nano (Allwinner V3s, static opk, 240×240)

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/rgnano-player.jpg" alt="MuMuPlayer RG Nano player" width="240"></td>
    <td align="center"><img src="docs/screenshots/rgnano-fullscreen.jpg" alt="MuMuPlayer RG Nano fullscreen lyrics" width="240"></td>
  </tr>
  <tr>
    <td align="center">Player: cover + lyrics + 5-button bar (play-mode icon)</td>
    <td align="center">Fullscreen: edge-to-edge cover + outlined lyrics</td>
  </tr>
</table>

### H700 / MIYOO handhelds

<p align="center">
  <img width="320" height="220" alt="handheld shot 1" src="https://github.com/user-attachments/assets/4823078e-94b3-4424-8c27-a9c3c0ed7252" />
  <img width="320" height="220" alt="handheld shot 2" src="https://github.com/user-attachments/assets/c69b892b-6845-4473-bc40-ff54029aff67" />
  <img width="320" height="220" alt="handheld shot 3" src="https://github.com/user-attachments/assets/883e11e7-5d19-482b-99db-976f43a75f4e" />
</p>

### Android TV (remote control, landscape 16:9)

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/tv-player.jpg" alt="TV player page" width="480"></td>
    <td align="center"><img src="docs/screenshots/tv-fullscreen.jpg" alt="TV fullscreen player" width="480"></td>
  </tr>
  <tr>
    <td align="center">Player: cover + scrolling lyrics + control bar</td>
    <td align="center">Fullscreen: edge-to-edge cover + lyrics overlay</td>
  </tr>
</table>

## 📥 Download (latest v1.0.12)

👉 **[Releases page](https://github.com/sd5212146/MuMu_Player-Open/releases/tag/v1.0.12)** — grab the package for your device from the **Assets** list at the bottom

| Your device | Download | Size |
| --- | --- | --- |
| ANBERNIC RG34XX / 34XXSP (a.k.a. H700, 720×480) | [MuMuPlayer-H700 v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-H700.v1.0.12.zip) | 4 MB |
| MIYOO Flip 355 (clamshell, 640×480) | [MuMuPlayer-MIYOO v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-MIYOO.v1.0.12.zip) | 2 MB |
| Android handheld / phone (anything that installs APKs) | [MuMuPlayer-Android v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-Android.v1.0.12.zip) | 26 MB |
| Android TV (Xiaomi / Beijing / Sony BRAVIA / Nvidia Shield etc., remote-driven) | [MuMuPlayer-AndroidTV v1.0.12f-tv.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12f-tv/MuMuPlayer-AndroidTV.v1.0.12f-tv.zip) | 27 MB |
| Nintendo Game & Watch reissue (Retro-Go SD firmware, 320×240) | [MuMuPlayer-GW v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-GW.v1.0.12.zip) | 0.08 MB |
| Nintendo Switch (custom firmware / hbmenu, 1280×720) | [MuMuPlayer-Switch v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-Switch.v1.0.12.zip) | 8 MB |
| ANBERNIC RG Nano (palm-sized metal mini handheld, 240×240) | [MuMuPlayer-RGNANO v1.0.12.zip](https://github.com/sd5212146/MuMu_Player-Open/releases/download/v1.0.12/MuMuPlayer-RGNANO.v1.0.12.zip) | 0.8 MB |

Not sure which one you have? If it installs APKs it is Android; 720×480 with an ANBERNIC shell is H700; a 640×480 clamshell is MIYOO; a 240×240 palm-sized metal mini handheld (ANBERNIC RG Nano) is RG Nano.

### Three-minute setup (follow it in order)

**H700 (ANBERNIC RG34XX family)**

1. Power off, take out the TF card and plug it into a PC
2. Unzip `MuMuPlayer-H700 v1.0.12.zip` to the **root of the card** (you get `Roms/APPS/mu_music/` plus the launcher entry `Roms/APPS/MuMuPlayer.sh`)
3. Put the card back and boot; MuMuPlayer shows up in the launcher's app list
4. Put music into `Music` (or `music`) on the card — the library scans on entry
5. If PySDL2 / Pillow are missing, the first launch installs them offline from the bundled zips

**MIYOO Flip 355**

1. Unzip `MuMuPlayer-MIYOO v1.0.12.zip` to the **root of the SD card** (you get `App/MuMuPlayer/` with `launch.sh` / `config.json` / `icon.png`)
2. MuMuPlayer appears in the launcher (RApp / dmenu); otherwise add an app pointing at that `launch.sh`
3. Put music into `/mnt/sdcard/music`
4. Needs the device's existing pyui Python 3.10 (PIL + PySDL2) and `/mnt/sdcard/Emu/MPV/mpv`

**Android (Android 9+)**

1. Unzip `MuMuPlayer-Android v1.0.12.zip` to get the APK plus `Readme.txt` / `Updata.txt` / `LICENSE`
2. Move the APK to the device (SD card, USB, or download in-browser) and open it; allow “unknown sources” for this install if prompted
3. Grant the media permission on first launch (otherwise nothing gets scanned)
4. Put music into a `Music` folder, or run Settings → Data & About → Rescan songs

**Android TV (Android 9+)**

1. Unzip `MuMuPlayer-AndroidTV v1.0.12f-tv.zip` to get `MuMuPlayer-AndroidTV v1.0.12f-tv.apk` + `Readme.txt` + `Updata.txt` + `LICENSE`
2. Install on the TV: via adb (`adb connect <TV-IP>:5555 && adb install -r app-release.apk`), or copy the APK to a USB stick and open it from the built-in file manager
3. Grant the media permission from “Settings → Apps → MuMu Player TV → Permissions”
4. “MuMu Player TV” appears on the Leanback launcher; use MENU to cycle pages, BACK to go to the previous page, BACK×2 on the same page to quit
5. Music can come from a LAN NAS (Settings → NAS), a USB drive, or `adb push`

**Game & Watch (Retro-Go SD firmware)**

1. Plug the TF card into a PC and unzip `MuMuPlayer-GW v1.0.12.zip` to the **root of the card** (you get `homebrews/MuMuPlayer.bin`)
2. Put the card back and boot — “MuMuPlayer” shows up under Homebrews
3. Put music into the `music` folder (`.mp3` / `.wav`; a matching `.lrc` is picked up as lyrics)
4. It is a separate app from the device's original MusicPlayer; deleting `homebrews/MuMuPlayer.bin` uninstalls it

**Nintendo Switch (custom firmware / hbmenu)**

1. Plug the SD card into a PC and copy the whole `switch` folder from `MuMuPlayer-Switch v1.0.12.zip` to the card root (you get `switch\MuMuPlayer.nro`)
2. Put the card back, open Albums to enter hbmenu, select MuMuPlayer and press A
3. Put music into the `music` folder (⚠ some Switch exFAT stacks can't read CJK file names — rename them to pinyin/English; the displayed song title comes from the file's embedded tags and is unaffected)
4. Gamepad and touch both supported; deleting `switch\MuMuPlayer.nro` uninstalls it without touching the system or games

**RG Nano (ANBERNIC RG Nano)**

1. Power off, take out the TF card and plug it into a PC; copy the `Applications` folder from `MuMuPlayer-RGNANO v1.0.12.zip` to the card root (you get `Applications\MuMuPlayer.opk`)
2. Put the card back and boot; open MuMuPlayer from the app list (gmenu2x) with A
3. Put music into the `Music` folder on the card (`.mp3` / `.wav`; a matching `.lrc` is used as lyrics, covers come from embedded art or sidecar images)
4. Power button = lock-screen playback (screen off, keep playing, double-tap L/R to skip), SELECT = fullscreen, START = options menu; a key guide is built into Settings

## 🆕 What's new in v1.0.12

- **New RG Nano edition** (public for the first time): ANBERNIC RG Nano (Allwinner V3s / 240×240) static opk ported from the G&W edition — three-page shell, 8 skins (cyber blue default), Chinese / English, cover thumbnails in the library, fullscreen playback (no colour mask, raw cover + lyrics layer + rounded control panel), power-button lock-screen playback (screen off, double-tap L/R to skip), remembers the last track and volume (boots straight into the player page); fully offline

- **New Nintendo Switch edition** (public for the first time): libnx pure C, FFmpeg decode + FreeType rendering, a 1:1 port of the H700 UI; touch input, Chinese / English bilingual, 5 online lyrics sources (NetEase / QQ / KuGou / Migu / LRCLIB) + online covers (iTunes / NetEase / Deezer), 10-band EQ, on-screen search keyboard with pinyin initials, full-screen lyrics layer
- **New Game & Watch edition** (public for the first time): Library / Player / Settings shell, 8 skins,
  embedded covers and `.lrc` lyrics (UTF-8 / GB2312 auto-detected), double-tap to change track,
  hold to fast-forward, resume playback; the bare-metal build only has about 724 KiB of usable RAM,
  so the UI and fonts are drawn from scratch
- **Cover rendering rebuilt on G&W**: decode the whole image, then down-scale by area averaging
  (the old 1/4 sampling plus one-pixel-per-cell picking turned art into mush)
- **Version numbers unified to 1.0.12** across the three handheld editions (MIYOO drops the `M` suffix); the Android release is now a zip carrying Readme / Updata / LICENSE
- **One shared turntable artwork** when there is no cover: on the handhelds the vinyl actually spins (45°/s, stops on pause) and the tonearm tracks the progress and lifts on pause
- Slide animation when switching tracks; full screen became an immersive mode (lyrics layer by default, no blur, controls auto-hide after 3.5 s)
- Hold left / right to keep seeking (it used to step once per press)
- **Fixed lyrics bleeding across tracks** (an instrumental could still show the previous song's lyrics); the “this track has no lyrics” placeholder no longer overlaps the title
- **MIYOO hardware volume keys now show a 「Volume N%」 toast**; all editions map volume to 0-100 (100 = max, 0 = mute)
- Performance: player page frame time dropped from 52 ms to 30 ms

Older entries live in [`Dev/tools/Updata.txt`](Dev/tools/Updata.txt); extra Android notes in [`android/README.md`](android/README.md).

## Features

> The list below describes the H700 / MIYOO / Android editions. **The Game & Watch edition is a bare-metal port with a smaller feature set** (mp3/wav only, local lyrics only) — see the comparison table underneath.

- **Format support**: mp3 / flac / ape / wav / ogg / aac / m4a / wma…, fixed 48 kHz output to reduce pops when switching tracks
- **Library**: folder grouping, favorites, sorting (title / artist / album / filename / duration)
- **Search**: on-screen keyboard input; tiered matching across title / pinyin initials / artist & album / folder name
- **Playback**: sequential / loop / single / shuffle, previous / next, seek by dragging, playback speed, sleep timer, gapless playback (experimental)
- **Audio**: 10-band equalizer (built-in presets + custom ±12 dB per band)
- **Lyrics**: local `.lrc` + multiple online sources (NetEase / QQ / Kugou / Kuwo / Migu / LRCLIB), offset, font size, full-screen lyrics
- **Album art**: embedded / folder covers / online (iTunes / NetEase / Deezer); spinning cover and blurred backdrop on the player page
- **UI**: multiple themes, Chinese / English, key hints, simplified display, status bar (battery / charging / network)
- **Handheld integration**: lid-close standby, lid-close backlight blanking, backlight control, hardware volume keys, long-press to quit
- **Offline bootstrap**: if PySDL2 / Pillow are missing, the first launch unpacks and installs them offline from bundled zips

## Feature matrix by edition

| Capability | H700 | MIYOO Flip 355 | Android | Android TV | Game & Watch | Nintendo Switch | RG Nano |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Decoder | device `mpv` | device `mpv` | Media3 / ExoPlayer | Media3 / ExoPlayer | **minimp3, bare metal** | **FFmpeg (libnx)** | **minimp3 + direct ALSA (static musl)** |
| Formats | mp3 / flac / ape / wav / ogg / aac / m4a / wma… | same | common system formats | same as Android | **mp3 / wav** | mp3 / flac / wav / m4a / aac / ogg / opus… | **mp3 / wav** |
| UI | SDL2 + Pillow custom drawing (720×480) | SDL2 + Pillow (640×480) | Jetpack Compose | Jetpack Compose (landscape 16:9) | hand-drawn 320×240 + bitmap fonts | hand-drawn 1280×720 + FreeType system fonts | hand-drawn 240×240 (SDL 1.2 + system font) |
| Album art | embedded / sidecar / online | embedded / sidecar / online | embedded / folder / online | same as Android | embedded JPEG / PNG | embedded / sidecar / online (iTunes / NetEase / Deezer) | embedded / sidecar (thumbnails in the list too) |
| Lyrics | local `.lrc` + several online sources | local `.lrc` + online | local + online | same as Android | **local `.lrc` only** | local `.lrc` + 5 online sources | **local `.lrc` only** (UTF-8 / GB2312) |
| Search | on-screen keyboard + pinyin initials | ✓ | ✓ | ✓ (on-screen keyboard, D-pad picks) | ✗ (too few buttons) | ✓ on-screen keyboard + pinyin | ✗ |
| Equalizer / speed / sleep timer | ✓ | ✓ | ✓ | ✓ | ✗ | EQ / sleep timer (no speed) | ✗ |
| Favourites / sorting / resume / remember folder | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ (plus volume; boots into player page) |
| Skins | several | several | system + several | same as Android | 8 (pink/white default) | 7 | 8 (cyber blue default) |
| Chinese / English | ✓ | ✓ | ✓ | ✓ | ✗ | ✓ | ✓ |
| Touch | ✗ | ✗ | ✓ | no touch (remote only) | ✗ | ✓ | ✗ |
| Network | only for lyrics / covers | same | same | same | **never connects** | only for lyrics / covers | **never connects** |
| Lock-screen controls / notification / widget | ✗ | ✗ | ✓ | ✗ (no launcher widgets on TV; disabled) | ✗ | ✗ | ✗ (power-button lock-screen playback) |
| Runtime | embedded Linux | embedded Linux | Android 9+ | **Android TV 9+ (Leanback)** | Retro-Go SD firmware (STM32H7) | **Nintendo Switch (homebrew / libnx)** | **ANBERNIC RG Nano (Allwinner V3s, static opk)** |

## Controls (H700 / MIYOO handhelds)

| Button | Action |
| --- | --- |
| `L1` / `R1` | Switch page: Library / Player / Settings |
| Library `↑↓` / `←→` | Select / page-by-page turning (`A` enter · play, `B` back · exit) |
| Library `X` | Cycle sort order (title / artist / album / filename / duration) |
| Library `Y` | Search (D-pad picks characters, `A` type, `B` backspace, `X` clear, `Y`/`START` show results) |
| `L2` / `R2` | Previous / next track (double-press to prevent mistaps by default; can be disabled in Settings) |
| `START` | Play / pause |
| `SELECT` | Full-screen player page (cover layer / lyrics layer) |
| `MENU` | Cycle play mode (long-press to quit) |
| `X` / `Y` (player page) | Favorite / cycle play mode |
| Volume `+` / `-` | Hardware volume keys |
| Settings page `←→` | Page turning; `A` enter / execute, `B` go back one level |

The settings home page is fixed to six entries: **Display / Audio / Function / Lyrics & Covers / Data & About / Quit** (press `A` on the last one to quit directly).

### Game & Watch buttons (labels printed on the shell)

| Button | Library | Player |
| --- | --- | --- |
| Up / Down | select | volume (hold to repeat) |
| Left / Right | page | tap = ±5 s, double-tap = previous/next, hold = rewind / fast-forward |
| `A` | enter / play | play / pause |
| `B` | back (quits at the root page) | back to library |
| `PAUSE` / `SET` | menu | menu (brightness, volume, previous / next, info, lyrics) |
| `TIME` | — | cycle play mode |
| `START` | favourite | favourite current track |
| `SELECT` | switch page | switch page (→ Settings) |

> The shell labels do not map one-to-one onto the firmware key names (the physical
> SELECT arrives as `Y`), so the app maps them from measured behaviour; the Settings
> page ships a built-in key guide.

### RG Nano buttons (labels printed on the shell)

| Button | Library | Player / fullscreen |
| --- | --- | --- |
| `A` | enter / play | play / pause |
| `B` | back (quits at the root page) | fullscreen / info / lyrics → player; player → library |
| `X` | favourite current item | favourite (heart) |
| `Y` | cycle sort order (name↑ / name↓ / size↓) | cycle play mode (icon) |
| `L / R` | tap: page · double-tap: previous / next track | same (single tap does nothing in fullscreen) |
| `SELECT` | play current track in fullscreen | fullscreen on / off |
| `START` | options menu | options menu; in fullscreen toggles lyrics / cover layer |
| Power | lock / wake | lock / wake (while locked `A` pauses, double-tap `L/R` skips) |
| Up / Down | select | volume (hold to repeat) |
| Left / Right | page | ±5 s (hold: rewind / fast-forward) |

> The power button arrives as `MENU` (KEY_Q) in the firmware, so the options menu moved to
> `START` (KEY_S); `SELECT` arrives as `FN` (KEY_K). A key guide is built into Settings.

### Android TV remote buttons

| Button | Library | Player | Settings |
| --- | --- | --- | --- |
| `↑` / `↓` | move selection | focus jump between heart / play-mode / previous / next / list buttons | focus up/down item |
| `←` | go up one folder | rewind 10 s (double-press: previous track) | focus left / exit current subpage |
| `→` | enter folder / play file | forward 10 s (double-press: next track) | focus right |
| `OK` | play current item | play / pause | enter sub-menu / toggle switch |
| `MENU` | → Player | → Settings | → Library (three-page cycle) |
| `BACK` | → Player | → Library | → Player |
| `BACK×2` | two presses within 2 s on the same page → quit | same | same |

> Android TV forces remote / gamepad dispatch on (no more `isGamepadEnabled` gate); on the player page `←→` double-press (500 ms) skips tracks, and gamepad `X` / `Y` side keys still toggle favourite / play mode.

## Repository Structure

```
h700/                H700 (ANBERNIC RG34XX-SP, 720×480) source
miyoo/               MIYOO Flip 355 (640×480) source
android/             Android edition (Android 9+, tuned for RG Rotate, works on other Android devices), Kotlin + Jetpack Compose
AndroidTV/           Android TV edition (forked from android/, adapted for Leanback + remote D-pad) source
GW/                  Nintendo Game & Watch edition (Retro-Go SD homebrew) source
Switch/              Nintendo Switch edition (libnx pure-C homebrew) source
RG_NANO/             ANBERNIC RG Nano edition (Allwinner V3s, 240×240, static musl opk) source
Dev/
├── tools/           build / deploy / self-check scripts, Readme & changelog sources
├── deps/            bundled dependencies (sdl2.zip / pillow.tar.gz)
├── release/         release zip packages
└── _tmp/            scratch output (staging, screenshots, pulled logs; not tracked)
```

The Android edition is a standalone Gradle project — see [`android/README.md`](android/README.md) for its structure.

Source layout of one platform (both platforms share the same structure; device differences live in `config.py` / `input.py` / `player.py`):

```
main.py              entry point
core/config.py       version (single source VERSION), paths, default settings
core/library.py      scanning / grouping / classification
core/player.py       mpv process and JSON IPC control
core/tags.py         tag and cover extraction
core/eq.py           10-band equalizer
core/batch.py        batch lyrics / cover fetching
core/installer.py    media component (mpv etc.) detection & installation
core/deps.py         runtime self-check and bundled-dependency bootstrap
core/logger.py       logging
core/i18n.py         Chinese / English string table
ui/app.py            UI and key state machine
ui/graphic.py        SDL2 + Pillow drawing wrapper
ui/theme.py          themes
ui/input.py          gamepad input
meta/lyrics.py       lyrics fetching / parsing
meta/cover.py        cover fetching
```

## Build & Debug from Source

Scripts live in `Dev/tools/` (Windows PowerShell; device-side parts are bash scripts):

| Task | H700 (SSH) | MIYOO (adb) |
| --- | --- | --- |
| Build release | `make_release.ps1` | `make_release_miyoo.ps1` |
| Verify release | `verify_zip.ps1` | (same script, adapted per device) |
| Deploy to device | `deploy.ps1` | `deploy_miyoo.ps1` |
| Device self-check | `runsh.ps1 -Script Dev\tools\check_app.sh` | `adbsh.ps1 -Script Dev\tools\check_miyoo.sh` |
| Remote command | `rc.ps1` / `put.ps1` / `get.ps1` / `runsh.ps1` | `adbsh.ps1` |

- Building depends only on this repository: `Dev/tools/readme-*.txt` are the sources of the in-package Readme, and `Dev/deps/` gets packaged into the zip.
- Publishing a GitHub Release: `Dev\tools\gh_release.ps1` (uploads every edition's package in `Dev\release\` to **one** release tagged `v<version>` — six assets now; notes are taken from the current-version section of `Updata.txt` / `updata-*.txt`, and it refuses to run if the edition version numbers disagree; if a release already exists it is not recreated — notes are synced and missing assets uploaded; `-DryRun` previews, `-ReplaceAssets` deletes the old asset and re-uploads).
- Device address / serial / password in the scripts are defaults for the author's dev machine — **change them to your own device** (`-Ip` / password in `rc.ps1`, `put.ps1`, `get.ps1`, `push_key.ps1`; serial in `deploy_miyoo.ps1`, `adbsh.ps1`).
- H700 scripts require the [Posh-SSH](https://www.powershellgallery.com/packages/Posh-SSH) PowerShell module; MIYOO scripts require adb (platform-tools 1.0.41+ recommended).
- Self-check scripts temporarily modify settings/queue data on the device and restore it afterwards, so user configuration is not left broken.
- Android edition (`android/`): open the folder in Android Studio, or run `cd android && ./gradlew assembleDebug` (`gradlew.bat` on Windows); release signing needs your own `keystore.properties` and `.jks` (not tracked; field names in `android/app/build.gradle`).
- Android TV edition (`AndroidTV/`): code is forked from `android/`, only `handleGamepadKey` and `libraryKeyHandler` are rewritten; build with `cd AndroidTV && .\gradlew.bat assembleRelease`, package with `Dev\tools\make_release_androidtv.ps1` (add `-SkipBuild` to reuse an existing APK), push the GitHub Release with `Dev\tools\gh_release_androidtv.ps1` (standalone single-edition script, doesn't touch the main `gh_release.ps1`).
- Game & Watch edition (`GW/`): build in WSL with the Arm GNU Toolchain 13.3 (`Dev/tools/build_music.sh`), then package with `Dev\tools\make_release_gw.ps1 -Version x.y.z` (add `-Deploy -Card F` to copy straight onto the TF card).
- Nintendo Switch edition (`Switch/`): build in WSL with devkitPro / libnx (`Dev/tools/build_switch.sh`, output `Switch/MuMuPlayer.nro`), package with `Dev\tools\make_release_switch.ps1` (clean DEBUG_CMD=0 release build, then it restores the debug build for on-device testing).
- RG Nano edition (`RG_NANO/`): cross-build in WSL with the FunKey SDK 2.3.0 (`Dev/tools/build_funkey.ps1`, fully static musl, output `RG_NANO/dist/MuMuPlayer.opk`), package with `Dev\tools\make_release_rgnano.ps1`.

## License

This project (`h700/`, `miyoo/`, `android/`, `AndroidTV/`, `GW/`, `Switch/` and `RG_NANO/`) is released under the **GNU General Public License v3.0 (GPL-3.0)** — full text in [`LICENSE`](LICENSE) (copyright belongs to the MuMuPlayer author).

- ✅ **Allowed**: free use, modification and distribution, including personal or commercial use.
- ⚠️ **Any redistribution of this program or a modified / derived version must stay open-source under GPL-3.0** (ship the source or a valid way to obtain it), keep the original copyright and license notices, and state what you changed.
- ❌ **Not allowed**: distributing this program or derived works in closed-source form (for a closed-source license, contact the author first).
- Provided “as is”, without any warranty.

## Notes

- Lyrics / covers come from online music services; copyright belongs to the respective services and rights holders — for personal study and use only.
- Screenshots: see the 展示 section above.
