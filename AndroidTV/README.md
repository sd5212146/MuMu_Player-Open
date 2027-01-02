# MuMu Player - Android 音乐播放器 / Android Music Player

![Version](https://img.shields.io/badge/version-1.0.12c--tv-blue)
![Platform](https://img.shields.io/badge/platform-Android%20TV%20(API%2028%2B)--red)

> **本目录为 Android TV 专包分支**。代码与 [`../android`](../android) 同源，仅重构了操作逻辑以适配电视遥控器（上/下/左/右/确认/返回/菜单），其余功能与手机版完全一致。

---

## 🎯 Android TV 遥控器操作方案

电视端仅依赖遥控器 D-pad 与 MENU/BACK 两枚功能键，采用 **三页循环 + 双击退出** 的模型（参考 GW/H700 版本）：

### 全局按键

| 按键 | 功能 |
|------|------|
| **MENU** | 三页循环切页：音乐库 → 播放页 → 设置页 → 音乐库 |
| **BACK** | 切至上一个逻辑页（见下表）；同一页上双击 BACK 退出应用 |
| **OK / DPAD_CENTER** | 确认（与 BUTTON_A 同义） |

### 音乐库页

| 按键 | 功能 |
|------|------|
| ↑ / ↓ | 上/下一项（文件夹或歌曲），自动保持游标可见 |
| → | 进入当前选中项（根层→下钻文件夹；歌曲层→同确认） |
| ← | 返回上一级（歌曲层→根层；搜索栏开启→关搜索） |
| OK | 确认：根层进入文件夹 / 歌曲层播放 |
| X（可选手柄） | 循环切换排序 |
| Y（可选手柄） | 开启搜索栏 |
| MENU | 切至播放页 |
| BACK | 切至播放页（同根层 BACK×2 退出） |

### 播放页

| 按键 | 功能 |
|------|------|
| ↑ / ↓ | 在红心、播放模式、歌词开关、上一首/下一首、播放/暂停 等按钮间切换焦点 |
| ← | 快退 10 秒；**双击←** 上一首 |
| → | 快进 10 秒；**双击→** 下一首 |
| OK | 播放 / 暂停 |
| X（可选手柄） | 收藏当前曲目 |
| Y（可选手柄） | 切换播放模式 |
| MENU | 切至设置页 |
| BACK | 切至音乐库（同页 BACK×2 退出） |

### 设置页

| 按键 | 功能 |
|------|------|
| ↑ / ↓ / ← / → | 完全交由 Jetpack Compose 默认焦点遍历，在六个主项与子项间移动 |
| OK | 进入二级菜单 / 切换开关 / 确定选项 |
| MENU | 切回音乐库 |
| BACK | 切至播放页（同页 BACK×2 退出） |

---

## 🔨 TV 构建

```powershell
# Windows PowerShell
cd e:\Program\MuMuPlayer-Open\AndroidTV
.\gradlew.bat assembleRelease

# 产物：
# app\build\outputs\apk\release\app-release.apk
```

安装：

```powershell
adb connect <TV-IP>:5555
adb install -r app\build\outputs\apk\release\app-release.apk
```

---

## 🏷️ TV 适配亮点

- `AndroidManifest.xml`：
  - 新增 `<uses-feature android:name="android.software.leanback" android:required="true" />` 与 `<uses-feature android:name="android.hardware.touchscreen" android:required="false" />`
  - `MainActivity` 同时注册 `LAUNCHER` 与 `LEANBACK_LAUNCHER`，保留手机兼容
  - 新增 `android:banner`；手机专有的 `LockScreenControlActivity`、4 个 Flex/Compact/Full widget 均设 `android:enabled="false"`
  - `screenOrientation=landscape`，强制横屏
- `themes.xml`：新增 `Theme.MuMuPlayer.Tv`，黑底避免 OLED 电视烧屏
- `MainActivity.dispatchKeyEvent` 重写为 TV 路由（不再受 `isGamepadEnabled` 开关门控）
- `LibraryScreen.libraryKeyHandler` 重写：↑↓选项目、→进入、←返回上级、OK确认，不再以←→翻页
- 其他 UI/业务逻辑与手机版完全一致

---

## 📌 已知限制

- TV 上无触摸屏，需要拖动的交互（进度条拖动、封面大小滑块、上滑全屏手势）不可用；已用 ←→/双击←→ 提供进度控制
- 未适配 `androidx.tv:tv-material`（TextView/TvScaffold），采用 Material3 原生焦点；如需更强的 10 英尺体验，可后续引入 `tv-material`
- 默认以横屏 16:9 展示，未在代码中预为方形/竖屏 TV 调整

---

以下为与手机版共用的完整项目文档：

---

<p align="center">
  <b>中文</b> | <a href="#english">English</a>
</p>

---

<a name="chinese"></a>

# 🇨🇳 中文

## 📖 项目简介

**MuMu Player** 是一款 Android 本地音乐播放器（Android 9+），针对 **Anbernic RG Rotate** 独特的 3.5 英寸 720×720 旋转方形屏幕做了专门适配，提供横竖屏自适应切换的沉浸式听歌体验；同时也兼容其他安卓设备（手机、平板、安卓掌机均可运行）。

## 📸 展示

<p align="center">
  <img width="300" height="300" alt="4" src="https://github.com/user-attachments/assets/a0175339-dc2b-48c5-b7d5-e294856162f8" />
  <br>
  <img width="300" height="300" alt="5" src="https://github.com/user-attachments/assets/f7cbe33a-38d2-4a32-a41f-3f8c9926e2d8" />
  <br>
  <img width="307" height="633" alt="3" src="https://github.com/user-attachments/assets/50966c2e-085c-4ee4-93d9-8870bca23964" />
  <br>
  <img width="310" height="640" alt="2" src="https://github.com/user-attachments/assets/4f1f8265-6028-49ed-872a-b60681d4c58a" />
  <br>
  <img width="300" height="300" alt="1" src="https://github.com/user-attachments/assets/2ee42321-fb33-4b6a-b583-6e1ef8849762" />
</p>

---

## 📱 关于 RG Rotate

**Anbernic RG Rotate** 是一款独特的旋转屏安卓掌机，于 2026 年 5 月发布：

| 参数 | 规格 |
|------|------|
| 屏幕 | 3.5 英寸 IPS LCD，720×720 方形触摸屏，1670 万色 |
| 处理器 | 紫光展锐 T618（8 核，2×A75@2.0GHz + 6×A55@2.0GHz） |
| GPU | Mali G52 @850MHz |
| 内存/存储 | 3GB LPDDR4X RAM + 32GB eMMC ROM |
| 系统 | Android 12 |
| 电池 | 2000mAh，5V/2A Type-C 充电 |
| 网络 | Wi-Fi 5（802.11ac）、蓝牙 5.0 |
| 扩展 | microSD 卡槽（最大 2TB） |
| 重量 | ≈167g（极夜黑）/ ≈197g（激光银） |
| 尺寸 | 80×80×21.6mm |
| 特色 | 合金转轴，90° 横竖屏旋转，六轴陀螺仪，可替换高肩键 |

---

## ✨ 功能特性 / Features

### 🎵 播放功能 / Playback
- **格式支持**：MP3、FLAC、APE、WAV、OGG、AAC、WMA、M4A 等常见音频格式
- **歌单管理**：浏览所有歌曲、按文件夹分组、搜索歌曲
- **收藏夹**：红心收藏歌曲，支持收藏列表管理
- **播放模式**：顺序播放、文件夹循环、单曲循环、随机播放
- **倍速播放**：0.5× ~ 2.0× 可调播放速度
- **进度控制**：拖动进度条跳转、上一首/下一首

### 🎨 屏幕适配 / Screen Adaptation
- **方形屏优化**：为 RG Rotate 720×720 正方形屏幕量身定制
- **横竖屏切换**：跟随 RG Rotate 转轴旋转自动切换横竖布局
- **自适应模式**：开启后封面自动填满屏幕，关闭后可通过滑块调节封面占比（15%~85%）
- **封面大小可调**：关闭自适应后，可通过滑块调节封面在屏幕中的占比（15%~85%）
- **智能比例匹配**：根据设备真实分辨率自动匹配最优封面大小
- **启动动画**：启动时显示音符脉动动画加载页

### 🖼️ 专辑与歌词 / Album Art & Lyrics
- **专辑封面**：优先显示本地封面（侧边.jpg/内嵌），支持网络获取
- **封面来源**：iTunes、Deezer、MusicBrainz、网易云、QQ、酷狗（来源可分别启用/禁用）
- **批量获取**：扫描无封面歌曲，逐个网络获取并写入
- **黑胶动画**：无封面时显示旋转黑胶唱片动画，播放时持续旋转
- **在线歌词**：自动获取歌词（LRCLIB → 咪咕 → QQ → 网易云 → 酷我 → 酷狗，多源自动切换）
- **歌词写入**：可开启将歌词写入伴生 .lrc 文件
- **内嵌歌词**：支持加载 ID3 USLT / FLAC 内嵌歌词
- **歌词缓存**：已获取的歌词本地缓存，离线可用
- **歌词偏移**：歌词不同步时可手动调整偏移量并保存
- **字体大小**：5 档歌词字体大小可调（小/默认/大/特大/超大）

### 🎛️ 主题系统 / Themes
- **预设主题**：经典白、复古橙、赛博蓝、森林绿、中国红、Walkman 经典、Walkman 黑金
- **自定义主题**：自由配置背景色、文字色、主题色、强调色、按钮色、次要色
- **金属质感**：Walkman 系列主题带有精细的金属拉丝纹理效果（径向光斑 + 斜向高光带 + 边缘暗角）

### 🔒 锁屏与通知 / Lock Screen & Notification
- **锁屏控制**：锁屏时显示播放控制界面（时钟、歌名、封面、进度条、切歌按钮、拖动跳转）
- **通知栏控件**：通知栏显示专辑封面、歌名、播放控制按钮（支持 Android 13+）
- **全屏锁屏按钮**：全屏播放时右侧显示屏幕锁定按钮，防止误触
- **音量归零暂停**：系统音量降到 0 时自动暂停播放

### 🎮 其他特色 / Additional Features
- **游戏手柄**：按键方案与 H700 系列统一：L1/R1 切页、L2/R2 切歌、START 暂停/播放、SELECT 全屏、X 收藏/排序、Y 模式/搜索、MENU 歌词层/模式（长按退出）、方向键 + A/B 导航（适配 RG Rotate 肩键）
- **NAS 播放**：支持 HTTP 协议扫描和播放 NAS 上的音乐
- **均衡器**：内置均衡器界面，支持多种预设（摇滚、爵士、古典等）+ 自定义频段调节
- **歌词/封面管理**：管理歌词写入、内嵌歌词加载、封面来源等
- **自动扫描**：进入音乐库时自动检查新歌
- **跳过目录**：可设置跳过歌曲数量过少的目录
- **手动扫描路径**：指定要扫描的文件夹（可多选）
- **文件夹浏览**：按文件夹分组浏览歌曲
- **歌曲搜索**：按歌名/歌手/专辑搜索
- **隐藏文件夹**：可标记隐藏文件夹，扫描时跳过
- **清空缓存**：一键清除应用缓存数据

---

## 🎮 使用方法 / Usage Guide

### 首次使用 / First Use

1. **安装应用** → 将 APK 安装到安卓设备上（RG Rotate 或其他 Android 9+ 设备）
2. **授予权限** → 首次启动时允许"文件管理"权限，用于扫描音乐文件
3. **启动画面** → 应用启动时显示音符动画加载页
4. **扫描歌曲** → 应用会自动扫描设备上的音频文件，也可在设置中手动指定扫描路径
5. **开始播放** → 点击任意歌曲即可开始播放

### 主界面 / Main Interface

```
┌──────────────────────────────┐
│  [菜单]  歌曲列表/文件夹   [搜索]│
├──────────────────────────────┤
│  🎵 歌曲1                    │
│  🎵 歌曲2                    │
│  🎵 歌曲3          ← 点击播放 │
│  ...                        │
├──────────────────────────────┤
│  [底部导航栏]                 │
│  歌曲  文件夹  设置           │
└──────────────────────────────┘
```

- **底部导航栏**：切换"所有歌曲"、"文件夹浏览"、"设置"三个页面
- **点击歌曲**：开始播放并进入播放页面

### 播放页面 / Now Playing

#### 正常模式（横屏） / Landscape Mode

```
┌──────────────────────────────┐
│  ┌──────────┐  歌名(居中)     │
│  │          │  歌手           │
│  │ 专辑封面  │                │
│  │          │  歌词滚动       │
│  │          │                │
│  └──────────┘                │
│  ────━━━━━━━━━━━━━━━━━━────  │
│  0:00                    3:30 │
│  [↺] [◀◀] [▶/⏸] [▶▶] [♡] │
│          [⛶ 全屏]            │
└──────────────────────────────┘
```

- **左侧**：专辑封面（点击进入全屏模式）
- **右侧顶部**：歌名（居中）+ 歌手
- **右侧中部**：歌词滚动显示（当前唱到行在第一行）
- **右侧底部**：进度条 + 时间显示
- **底部控制栏**：播放模式、上一首、播放/暂停、下一首、收藏
- **全屏按钮**：右上角 ⛶ 图标进入全屏

#### 竖屏模式 / Portrait Mode

旋转 RG Rotate 屏幕 90° 后，在设置中开启竖屏模式或开启自动识别方向即可：

```
┌──────────────┐
│ (N/N) 歌名   │
│       歌手   │
│              │
│   ┌──────┐   │
│   │ 封面  │   │
│   │ 方形  │   │
│   └──────┘   │
│ 歌词(2行)    │
│ ─────━━━━── │
│ [↺][◀◀][▶][▶▶][♡]│
└──────────────┘
```

- **顶部**：左上角 (N/N) 歌曲序号，居中歌名+歌手
- **中部**：全宽方形封面
- **下部**：2 行歌词 + 进度条 + 播放控件

#### 全屏模式 / Fullscreen Mode

- **进入**：在播放页面点击专辑封面，或上滑手势（>150px）
- **退出**：下滑手势，或点击顶部 X 按钮
- **切换歌词**：上下滑动在全屏封面和歌词模式间切换
- **锁屏**：右侧中间锁形按钮锁定/解锁屏幕（可在设置中显示/隐藏）
- **均衡器**：在设置中选择"均衡器"进入内置均衡器界面

### 设置页面 / Settings

### 界面设置
| 功能 | 说明 |
|------|------|
| 语言 | 切换界面语言（中文/English/日本語） |
| 播放器主题 | 选择或自定义 Walkman 风格主题（经典白/复古橙/赛博蓝/森林绿/中国红/Walkman经典/Walkman黑金） |
| 自定义主题 | 自由配置主色、辅色、背景色、文字色、强调色、按钮色 |
| 屏幕比例 | 自适应模式/手动调节封面大小 |
| 封面大小占比 | 关闭自适应后，通过滑块调节封面占屏幕比例 |
| 显示锁屏按钮 | 全屏播放时右侧显示锁屏按钮 |
| 竖屏模式 | 强制竖屏布局 |
| 自动识别方向 | 自动检测屏幕方向切换横竖布局 |
| 简化显示 | 精简播放页显示内容 |

### 功能设置
| 功能 | 说明 |
|------|------|
| 锁屏控制 | 开启后锁屏时显示播放控制界面 |
| 通知栏控件 | 开启后通知栏显示播放控制（Android 13 兼容） |
| 音量归零暂停 | 系统音量降到 0 时自动暂停播放 |
| 游戏手柄 | 开启后支持手柄按键操作（方案与 H700 系列统一，见「手柄操作」） |
| 均衡器 | 打开内置均衡器（预设 + 自定义频段） |
| 启动后自动播放 | 应用启动时自动继续上次播放 |
| 清空缓存 | 一键清除应用缓存数据 |

### 扫描设置
| 功能 | 说明 |
|------|------|
| 扫描音乐 | 手动触发重新扫描 |
| 指定扫描路径 | 设置要扫描的文件夹（可多选） |
| 自动扫描 | 进入音乐库时自动检查新歌曲 |
| 跳过歌曲过少目录 | 设置跳过歌曲数量少于指定值的目录 |
| NAS 设置 | 配置 HTTP 网络共享的 NAS 路径 |

### 歌词与封面
| 功能 | 说明 |
|------|------|
| 歌词来源管理 | 设置在线歌词获取优先级（来源可分别启用/禁用） |
| 封面来源管理 | 勾选启用的封面获取源 |
| 歌词/封面管理 | 管理歌词写入、内嵌歌词加载、封面缓存 |
| 批量获取封面 | 扫描无封面歌曲并逐个从网络获取写入 |
| 歌词字体大小 | 5 档可调（小/默认/大/特大/超大） |

---

## 🔧 高级技巧 / Tips

### 手柄操作 / Gamepad Controls

| 按键 | 功能 |
|------|------|
| L1 / R1 | 切换页面（音乐库 / 播放 / 设置） |
| L2 / R2 | 上一首 / 下一首（连按两次确认） |
| START | 暂停/播放（L1 + R1 同按 = 暂停/播放） |
| SELECT | 全屏播放（再按一次退出） |
| X | 红心收藏（音乐库内 = 切换排序） |
| Y | 切换播放模式（音乐库内 = 搜索） |
| MENU | 切换播放模式（全屏 = 歌词层），长按退出程序 |
| 方向键 ↑↓ | 音乐库：选择；播放页：音量加/减；全屏：上一首/下一首 |
| 方向键 ←→ | 音乐库：整页翻页；播放/全屏：快退/快进 10 秒 |
| A | 确认 / 播放页暂停播放 |
| B | 返回（音乐库根目录连按两次退出程序） |

### 通知栏 / Notification

在设置中开启"通知栏控件"后，通知栏会显示专辑封面、歌名和控制按钮：
- **折叠状态**：显示 3 个按钮（上一首、播放/暂停、下一首）
- **展开状态**：显示完整 5 个按钮（播放模式、上一首、播放/暂停、下一首、收藏）

---

## 🔨 开发 / Development

```bash
# 克隆项目 / Clone
git clone https://github.com/sd5212146/MuMu_Player-Open.git

# 使用 Gradle 构建 / Build with Gradle
cd MuMu_Player-Open/android
./gradlew assembleDebug

# 构建产物位于 / Build output at
# app/build/outputs/apk/debug/app-debug.apk
```

### 技术栈 / Tech Stack

| 类别 | 技术 |
|------|------|
| 语言 / Language | Kotlin |
| UI 框架 / UI Framework | Jetpack Compose + Material3 |
| 播放器 / Player | ExoPlayer (AndroidX Media3) |
| 图片加载 / Image Loading | Coil (Kotlin coroutines) |
| 数据存储 / Storage | DataStore Preferences + SharedPreferences |
| 架构 / Architecture | ViewModel + StateFlow |
| 最低 SDK / Min SDK | Android 9 (API 28) |
| 目标 SDK / Target SDK | Android 15 (API 35) |

### 项目结构 / Project Structure

```
app/src/main/java/com/example/mumuplayer/
├── data/
│   ├── localization/      # 多语言字符串管理（中/英/日）
│   ├── lyrics/           # 歌词 & 封面获取/缓存/写入
│   ├── model/            # 数据模型（Song, Lyrics, PlayMode 等）
│   ├── repository/       # 数据仓库（设置、收藏、主题、状态管理等）
│   └── scanner/          # 音乐文件扫描器
├── player/
│   ├── MusicService.kt   # 后台音乐播放服务
│   ├── PlayerController.kt # ExoPlayer 单例管理
│   ├── LockScreenControlActivity.kt # 锁屏控制界面
│   ├── EqualizerController.kt # 均衡器控制器
│   └── GamepadHelper.kt  # 游戏手柄支持
├── ui/
│   ├── navigation/       # 导航
│   ├── screens/          # 页面
│   │   ├── NowPlayingScreen.kt  # 播放页面
│   │   ├── SettingsScreen.kt    # 设置页面
│   │   ├── LibraryScreen.kt     # 音乐库页面
│   │   ├── EqualizerScreen.kt   # 均衡器页面
│   │   ├── SplashScreen.kt      # 启动加载页
│   │   └── components/          # UI 组件（歌词、控件、文件夹列表等）
│   ├── theme/            # 主题系统
│   └── viewmodel/        # ViewModel 层
├── MainActivity.kt       # 主 Activity
└── MuMuPlayerApplication.kt
```

---

## 📄 许可 / License

本项目以 **GNU General Public License v3.0（GPL-3.0）** 发布，完整条款见仓库根目录 [`LICENSE`](../LICENSE)（版权归 MuMuPlayer 作者所有）。

- ✅ **可以**：自由使用、修改、分发，包括用于个人或商业用途。
- ⚠️ **对外分发本程序或其修改版 / 衍生作品时，必须同样以 GPL-3.0 开源**（附带源码或有效的源码获取途径），保留原作者版权与许可证声明，并说明你改了什么。
- ❌ **不允许**：把本程序或其衍生作品闭源分发（如需闭源授权，请先联系作者另行协商）。
- 本程序按“现状”提供，不附带任何担保。

---

<a name="english"></a>

# 🇬🇧 English

## 📖 About

**MuMu Player** is a local music player for Android (Android 9+), with dedicated tuning for the **Anbernic RG Rotate**, a unique swivel-screen retro gaming handheld with a 3.5-inch 720×720 square display. It fully utilizes the rotating hinge design, switching automatically between landscape and portrait layouts, and also runs on other Android devices (phones, tablets and Android handhelds). Screenshots: see the 展示 section above.

---

## 📱 About RG Rotate

Released in May 2026, the **Anbernic RG Rotate** is a swivel-screen Android handheld:

| Spec | Detail |
|------|--------|
| Display | 3.5" IPS LCD, 720×720 square touchscreen |
| SoC | Unisoc T618 (2×A75@2.0GHz + 6×A55@2.0GHz) |
| GPU | Mali G52 @850MHz |
| RAM/Storage | 3GB LPDDR4X + 32GB eMMC |
| OS | Android 12 |
| Battery | 2000mAh, 5V/2A Type-C |
| Connectivity | Wi-Fi 5, Bluetooth 5.0 |
| Expansion | microSD up to 2TB |
| Weight | ≈167g (Black) / ≈197g (Silver) |
| Dimensions | 80×80×21.6mm |
| Features | Swivel hinge, 90° rotation, 6-axis gyroscope |

---

## ✨ Features

### 🎵 Playback
- Supports MP3, FLAC, APE, WAV, OGG, AAC, WMA, M4A and more
- Playlist management, folder grouping, search
- Favorites (heart) system
- Play modes: sequential, folder repeat, repeat one, shuffle
- Playback speed: 0.5× ~ 2.0×
- Seek bar with drag support

### 🎨 Screen Adaptation
- Optimized for 720×720 square display
- Auto-detect screen rotation via gyroscope
- **Adaptive Mode**: fills the screen automatically when enabled; manual adjustment available when disabled
- **Adjustable album art size**: use slider to set cover size (15%~85%) when adaptive is off
- **Smart ratio matching**: automatically selects optimal cover size based on real screen resolution
- **Splash screen**: animated music note loading page on startup

### 🖼️ Album Art & Lyrics
- Local album art (sidecar .jpg or embedded), online fallback
- Cover sources: iTunes, Deezer, MusicBrainz, NetEase, QQ, Kugou (per-source enable/disable)
- Batch scan for coverless songs and fetch from network
- Spinning vinyl animation when no album art
- Online lyrics from LRCLIB, Migu, QQ, NetEase, Kuwo, Kugou (auto-fallback)
- Write lyrics to sidecar .lrc file (optional)
- Support embedded lyrics (ID3 USLT / FLAC)
- Lyrics caching for offline use
- Lyrics offset adjustment (saveable)
- 5-level font size scaling

### 🎛️ Themes
- 7 preset Walkman-style themes: Classic White, Retro Orange, Cyber Blue, Forest Green, China Red, Walkman Classic, Walkman Black Gold
- Custom color configuration (primary, secondary, background, text, accent, button, sub-color)
- Metallic texture effects on Walkman series themes (radial highlight + sheen + vignette)

### 🔒 Lock Screen & Notification
- Full lock screen playback controls with tap-to-seek
- Notification bar controls (Android 13+ compatible)
- Screen lock button in fullscreen mode
- **Pause on volume zero**: auto-pause when system volume reaches 0

### 🎮 Additional
- Gamepad: same key layout as the H700 series — L1/R1 switch page, L2/R2 change track (double press to confirm), START play/pause, SELECT fullscreen, X favorite (library = sort), Y play mode (library = search), MENU lyrics/mode (hold = exit), D-pad + A/B navigation
- NAS (HTTP) network music scanning and playback
- **Built-in equalizer** with presets (Rock, Jazz, Classic, etc.) + custom band adjustment
- Lyrics/cover management (write lyrics, embedded lyrics, cover sources)
- Auto-scan on library entry
- Skip low-song-count directories
- Manual scan path selection
- Lyrics/cover cache management

---

## 🎮 Usage Guide

### First Time
1. Install the APK on your Android device (RG Rotate or any Android 9+ device)
2. Grant file permission when prompted
3. **Splash screen**: animated music note loading page
4. Music scanning starts automatically
5. Tap any song to play

### Main Interface
- **Bottom navigation**: Songs / Folders / Settings
- **Tap a song** to start playing

### Now Playing

**Landscape Mode** (default):
- Left: Album art (tap for fullscreen)
- Right top: Song title (centered) + artist
- Right middle: Scrolling lyrics
- Bottom: Progress bar + play controls

**Portrait Mode**: Enable in Settings, then rotate RG Rotate 90°
- Top: Centered title + artist with N/N counter
- Center: Full-width square album art
- Bottom: 2-line lyrics + controls

**Fullscreen Mode**: Tap album art or swipe up
- Swipe down to exit
- Swipe up/down to toggle between cover and lyrics

---

## 🔨 Development

```bash
git clone https://github.com/sd5212146/MuMu_Player-Open.git
cd MuMu_Player-Open/android
./gradlew assembleDebug
```

### Tech Stack
- **Language**: Kotlin
- **UI**: Jetpack Compose + Material3
- **Player**: ExoPlayer (AndroidX Media3)
- **Images**: Coil
- **Storage**: DataStore Preferences + SharedPreferences
- **Architecture**: ViewModel + StateFlow
- **Min SDK**: Android 9 (API 28)
- **Target SDK**: Android 15 (API 35)

---

## 📄 License

Released under the **GNU General Public License v3.0 (GPL-3.0)** — full text in the repository root [`LICENSE`](../LICENSE) (copyright belongs to the MuMuPlayer author).

- ✅ **Allowed**: free use, modification and distribution, including personal or commercial use.
- ⚠️ **Any redistribution of this program or a modified / derived version must stay open-source under GPL-3.0** (ship the source or a valid way to obtain it), keep the original copyright and license notices, and state what you changed.
- ❌ **Not allowed**: distributing this program or derived works in closed-source form (for a closed-source license, contact the author first).
- Provided “as is”, without any warranty.
