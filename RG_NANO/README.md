# MuMuPlayer · RG Nano 版（ANBERNIC RG Nano）

面向 **ANBERNIC RG Nano**（全志 V3s 单核 Cortex-A7 / 64 MB 内存 / 240×240 屏，
Anbernic-OS + gmenu2x）的本地音乐播放器。以 [`GW/`](../GW/README.md) 版为蓝本移植：
**单个全静态 musl 可执行文件**（打成 squashfs `.opk`，约 0.8 MB，固件不用装任何依赖），
SDL 1.2 + 系统自带中文字体（`DroidSansFallback.ttf`）自绘界面，音频直写 ALSA（`/dev/snd` ioctl），
**完全离线运行、不联网**。

## 功能一览

- 三页循环：**音乐库 → 播放 → 设置**（`L / R` 单击切页；双击上一曲 / 下一曲）
- 音乐库：收藏夹 / 全部音乐 / 文件夹分组；列表行带 **26×26 封面缩略图**；
  `X` 收藏、`Y` 切换排序（名称↑ / 名称↓ / 大小↓）
- 播放页：封面（无封面时转动的黑胶唱机）/ 歌词逐行高亮 / 进度条 / 5 按钮栏
  （播放模式**图标**：随机 / 列表循环 / 单曲循环 / 不循环）；`X` 收藏、`Y` 播放模式
- **全屏播放**（`SELECT` 进 / 退）：默认歌词层，无色罩、原封面直铺 + 四向描边文字；
  底部控件带圆角半透明底框，4 秒无操作自动收起；`START` 切换 歌词层 / 封面图
- **电源键锁屏播放**：关背光 + 画面刷黑，音乐继续；锁屏中 `A` 暂停/继续、`L/R` 双击切歌，
  其它任意键亮屏回原界面
- 选项菜单（`START`）：亮度 / 音量滑杆、上一首 / 下一首、信息、歌词、退出到菜单
- **记住最后一首歌与音量**：下次启动直接进播放页载入上次那首（暂停态，开断点续播回到上次进度）
- 8 套皮肤（默认「赛博蓝」，全部文字对比度 ≥ 4.5:1）、中英双语、按键说明页、关于页
- 歌词：同目录 `.lrc`（UTF-8 / GB2312）；封面：内嵌 APIC 优先，其次同目录图片
- 格式：mp3 / wav

## 按键（机身丝印名）

| 按键 | 音乐库 | 播放页 / 全屏 |
| --- | --- | --- |
| `A` | 进入 / 播放 | 播放 / 暂停 |
| `B` | 返回（根页再按退出） | 全屏/信息/歌词 → 播放页；播放页 → 音乐库 |
| `X` | 收藏当前项 | 收藏（红心） |
| `Y` | 切换排序 | 切换播放模式（图标） |
| `L / R` | 单击：切页（上一页）· 双击：上一曲/下一曲 | 同左（全屏里单击不切页） |
| `SELECT` | 全屏播放当前曲 | 全屏开 / 关 |
| `START` | 选项菜单 | 选项菜单；全屏里切 歌词层/封面图 |
| 电源键 | 锁屏 / 亮屏 | 锁屏 / 亮屏（锁屏中 `A` 暂停、`L/R` 双击切歌） |
| 上 / 下 | 选曲 | 音量（长按连续调） |
| 左 / 右 | 翻页 | ±5 秒（长按快进 / 快退） |

> 按键来自 `/etc/fkgpiod.conf`（`MENU→Q` 即物理电源键、`FN→K` 即 SELECT、`START→S`），
> 细节与实测见 `Dev/notes/device-rgnano.md` 第 8.3 节。

## 目录结构

```
Makefile.funkey      交叉编译规则（FunKey SDK 2.3.0, arm-funkey-linux-musleabihf-gcc, 全静态）
opk/                 opk 启动描述(*.desktop) 与 32×32 图标
src/  include/       纯 C 源码（平台层 rgn_platform.c = SDL1.2/字体/ALSA ioctl；
                     UI 层来自 GW 版：main_music.c / music_ui.c / gw_settings.c / gw_shell.c / gw_theme.c …）
```

## 构建 / 出包

```powershell
# 构建（WSL + FunKey SDK 2.3.0；产物 RG_NANO\dist\MuMuPlayer.opk）
powershell -ExecutionPolicy Bypass -File Dev\tools\build_funkey.ps1

# 打发布包（出包 + zip -> Dev\release\MuMuPlayer-RGNANO v1.0.12b.zip）
powershell -ExecutionPolicy Bypass -File Dev\tools\make_release_rgnano.ps1
```

版本号唯一来源：`Makefile.funkey` 的 `MU_VERSION`（各端基号统一，禁用数字 4；单端热修可加小写字母后缀，如 1.0.12a）。

## 安装

把发布包解压到 TF 卡根目录（得到 `Applications/MuMuPlayer.opk`），开机后在 gmenu2x 应用列表里启动。
音乐放卡上 `Music/` 目录；收藏存在 `Music/_Favorites/`；状态与设置存在 `Music/.mumu`。

## 许可

GPL-3.0（与仓库根 `LICENSE` 一致）。静态链接 SDL 1.2（LGPL-2.1）、SDL_ttf（zlib）、
FreeType、libpng、zlib、miniz（MIT）、minimp3（CC0）、tjpgd、lupng 等开源组件，版权归各自作者所有。
