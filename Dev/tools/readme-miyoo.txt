MuMuPlayer v0.3.15M · 音乐播放器（MIYOO Flip 355）

一、安装
1. 把本压缩包解压到 SD 卡根目录，会得到：
   App/MuMuPlayer/    程序本体（含 launch.sh / config.json / icon.png）
2. 启动器（RApp/dmenu）会读取 App/MuMuPlayer/config.json，在应用菜单里
   出现 “MuMuPlayer”，进入即可。
3. 运行环境依赖设备上已有的 pyui Python 3.10（PIL + PySDL2）与
   /mnt/sdcard/Emu/MPV/mpv；若缺失请到 设置 → 数据与关于 里查看。

二、把音乐放进卡
默认扫描 /mnt/sdcard/music（及 Music）目录，放好后进入音乐库会自动扫描
（或在 设置 → 数据与关于 里手动“重新扫描歌曲”）。

三、按键（手柄）
- L1 / R1        切换页面：音乐库 / 播放 / 设置
- 音乐库 ↑↓      选择   ←→ 翻页   A 进入/播放   B 返回/退出
- 音乐库 X       切换排序方式（曲名/艺术家/专辑/文件名/时长）
- 音乐库 Y       搜索（屏上键盘：方向键选字符，A 输入，B 退格，X 清空，Y/START 看结果）
- L2 / R2        上一曲 / 下一曲（模拟扳机，默认双击防误触）
- START          播放 / 暂停      SELECT  全屏
- 音量           机身音量 +/- 键

四、主要功能
- 全格式播放，固定 48kHz 输出减少切歌杂音
- 10 段均衡器、倍速、无缝切歌、睡眠定时
- 在线歌词 / 封面获取（可关）、收藏、播放模式
- 合盖关背光省电（仅“播放时不休眠”开启时生效），待机仍由系统 keymon 负责
- 设置 → 数据与关于 → 清空缓存；设置 → 数据与关于 → 恢复出厂设置（清数据并释放占用）

五、卸载
删除 SD 卡上的 App/MuMuPlayer/ 目录，以及 Saves/mu_music/（应用数据）即可。

六、许可
本项目以 GNU General Public License v3.0（GPL-3.0）许可发布，完整条款见包内 LICENSE。
你可以自由使用、修改、分发；但对外分发修改版或衍生作品时必须同样以 GPL-3.0 开源。
源码：https://github.com/sd5212146/MuMu_Player-Open
