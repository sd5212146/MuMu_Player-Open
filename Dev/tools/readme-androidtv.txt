MuMuPlayer v1.0.12c-tv · 音乐播放器（Android TV）

一、安装
1. 把本压缩包解压，得到：
   MuMuPlayer-AndroidTV v1.0.12c-tv.apk   TV 版本体
   Readme.txt / Updata.txt / LICENSE      说明、更新日志与许可证
2. 通过 adb / U 盘 / 应用市场把 apk 安装到 Android TV 设备（需要允许"安装未知来源应用"）。
   系统要求 Android 9.0（API 28）及以上；小米电视 / 当贝 / 索尼 BRAVIA / TCL /
   Nvidia Shield / GTV 等主流 Android TV 均可运行。
3. 首次进入会申请读取媒体文件的权限；TV 上一般从"设置 → 应用 → 权限"里授予。
4. 应用会同时注册 LAUNCHER 与 LEANBACK_LAUNCHER：
   - Android TV 桌面出现 "MuMu Player TV" 图标；
   - 手机端也仍可安装运行（作为普通版使用），但操作以遥控器为准。

二、遥控器操作方案（与手机版完全不同）
电视端只用遥控器 D-pad 与 MENU / BACK 两枚键，采用「三页循环 + 双击 BACK 退出」模型：
- MENU：切页循环，音乐库 → 播放页 → 设置页 → 音乐库
- BACK：切至上一页（音乐库↔播放页 / 设置页→播放页）；同一页连按两次退出应用
- OK（DPAD_CENTER / ENTER）：确认 / 播放暂停
- 音乐库：↑↓ 选项目 · → 进入文件夹 · ← 返回上级 · OK 播放当前曲目
- 播放页：↑↓ 在红心/模式/歌词等按钮间切焦点 · ← → 快退/快进 10 秒 ·
         双击 ← → 上一首 / 下一首 · OK 播放/暂停
- 设置页：↑↓←→ 全交给 Compose 默认焦点遍历 · OK 进入二级菜单
（部分外接手柄的 X/Y 键仍保留：X 收藏、Y 切播放模式。）

三、把音乐放进设备
TV 上没有 U 盘插拔的机器，可走以下任一途径：
- 局域网 NAS：设置 → 数据与关于 → NAS 设置，填 HTTP 路径扫描；
- U 盘：插入 USB 口，系统媒体库自动索引到；
- adb push：`adb connect <TV-IP>:5555 && adb push song.flac /sdcard/Music/`。
之后进入音乐库页即可看到文件夹列表。

四、主要功能（与手机版同源）
- 10 段均衡器、倍速播放、无缝切歌
- 在线歌词 / 封面获取（六歌词源、多封面源可勾选）
- 收藏、播放模式（顺序 / 列表循环 / 单曲循环 / 随机）
- 中英双语界面（10 种语言，TV 上默认跟随系统语言）
- 设置页六组：界面/音效/功能/歌词与封面/数据与关于/退出程序
TV 版禁用：锁屏控件、三星 Flex 外屏 widget、手机桌面 widget（TV 无桌面）

五、卸载
在系统「设置 → 应用 → MuMu Player TV」里卸载即可。若开过"把歌词写入同目录 .lrc"，
生成在音乐目录里的 .lrc 文件需要自己删。

六、许可
本项目以 GNU General Public License v3.0（GPL-3.0）许可发布，完整条款见包内 LICENSE。
你可以自由使用、修改、分发；但对外分发修改版或衍生作品时必须同样以 GPL-3.0 开源。
源码：https://github.com/sd5212146/MuMu_Player-Open  （AndroidTV/ 目录）
