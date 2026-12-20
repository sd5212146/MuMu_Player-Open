# MuMuPlayer

面向复古掌机的开源音乐播放器 —— 目前支持 **ANBERNIC RG34XX-SP（H700）** 与 **MIYOO Flip 355**。

核心是设备上已有的 `mpv`（JSON IPC 控制播放），界面用 SDL2 + Pillow 自绘，
不依赖任何桌面环境；针对掌机的小屏、手柄、合盖休眠、背光等场景做了专门适配。

> 当前版本：H700 `v0.3.15` / MIYOO `v0.3.15M`，更新日志见 [`Dev/tools/Updata.txt`](Dev/tools/Updata.txt)。

---

## 功能特性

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

## 下载与安装

发布包在本仓库 [`Dev/release/`](Dev/release/)：

| 机型 | 发布包 | 安装 |
| --- | --- | --- |
| ANBERNIC RG34XX-SP（H700） | `MuMuPlayer-H700 v<版本>.zip` | 解压到 **TF 卡根目录**，得到 `Roms/APPS/mu_music/`、`Roms/APPS/MuMuPlayer.sh`、`Roms/APPS/Imgs/MuMuPlayer.png`，回到启动器菜单进入 “MuMuPlayer” |
| MIYOO Flip 355 | `MuMuPlayer-MIYOO v<版本>M.zip` | 解压到 **SD 卡根目录**，得到 `App/MuMuPlayer/`（含 `launch.sh` / `config.json` / `icon.png`），启动器（RApp/dmenu）里出现 “MuMuPlayer” |

- 每个包里都带 `Readme.txt`（安装 / 按键 / 功能）与 `Updata.txt`（更新日志）。
- 也可以在 [GitHub Releases](https://github.com/sd5212146/MuMu_Player-Open/releases) 页直接下载（每个版本两个 release：`vX.Y.Z` 给 H700，`vX.Y.ZM` 给 MIYOO）。
- 音乐放到默认扫描目录（H700：`/mnt/mmc` 下 `music` / `Music`；MIYOO：`/mnt/sdcard/music`），进音乐库会自动扫描。
- MIYOO 版依赖设备上的 pyui Python 3.10（PIL + PySDL2）与 `/mnt/sdcard/Emu/MPV/mpv`。

## 按键（手柄）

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

## 仓库结构

```
h700/                H700（ANBERNIC RG34XX-SP，720×480）源码
miyoo/               MIYOO Flip 355（640×480）源码
Dev/
├── tools/           构建/部署/自检脚本、Readme 与更新日志的源文件
├── deps/            随包依赖（sdl2.zip / pillow.tar.gz）
├── release/         发布包 zip
└── _tmp/            临时产物（打包暂存、截图、拉回的日志；不入库）
```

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
- 发 GitHub Release：`Dev\tools\gh_release.ps1`（把 `Dev\release\` 两个 zip 发到 Releases 页，说明自动取 `Updata.txt` 当前版本小节；已存在则不重建，只同步说明并补缺的附件；`-DryRun` 预览，`-ReplaceAssets` 删旧附件重传）。
- 脚本里的设备地址 / 序列号 / 口令是作者开发机的默认值，**请按自己的设备修改**（`rc.ps1`、`put.ps1`、`get.ps1`、`push_key.ps1` 的 `-Ip` / 口令，`deploy_miyoo.ps1`、`adbsh.ps1` 的序列号）。
- H700 脚本依赖 [Posh-SSH](https://www.powershellgallery.com/packages/Posh-SSH) PowerShell 模块；MIYOO 脚本需要 adb（建议 platform-tools 1.0.41+）。
- 自检脚本会临时改设备上的设置/队列数据并在结束时还原，不改坏用户配置。

## 许可证

本项目以 **GNU General Public License v3.0（GPL-3.0）** 发布，完整条款见 [`LICENSE`](LICENSE)（版权归 MuMuPlayer 作者所有）。

- ✅ **可以**：自由使用、修改、分发，包括用于个人或商业用途。
- ⚠️ **对外分发本程序或其修改版 / 衍生作品时，必须同样以 GPL-3.0 开源**（附带源码或有效的源码获取途径），保留原作者版权与许可证声明，并说明你改了什么。
- ❌ **不允许**：把本程序或其衍生作品闭源分发（如需闭源授权，请先联系作者另行协商）。
- 本程序按“现状”提供，不附带任何担保。

## 说明

- 歌词 / 封面来自各在线音乐服务，版权归原服务与权利人所有，仅供个人学习与自用。
## 展示
<img width="686" height="518" alt="image" src="https://github.com/user-attachments/assets/4823078e-94b3-4424-8c27-a9c3c0ed7252" />

<img width="968" height="475" alt="image" src="https://github.com/user-attachments/assets/c69b892b-6845-4473-bc40-ff54029aff67" />

<img width="704" height="434" alt="image" src="https://github.com/user-attachments/assets/883e11e7-5d19-482b-99db-976f43a75f4e" />



