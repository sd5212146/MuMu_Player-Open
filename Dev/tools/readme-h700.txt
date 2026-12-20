MuMuPlayer v0.3.15 · 音乐播放器（ANBERNIC RG34xx / H700）

一、安装
1. 把本压缩包解压到 TF 卡根目录，会得到：
   Roms/APPS/mu_music/        程序本体
   Roms/APPS/MuMuPlayer.sh    启动器脚本
   Roms/APPS/Imgs/MuMuPlayer.png  图标
2. 若设备缺少 PySDL2 / Pillow，程序首次启动会自动从随包的
   sdl2.zip / pillow.tar.gz 解压安装，无需联网。
3. 回到启动器菜单，找到 “MuMuPlayer” 进入即可。

二、把音乐放进卡
默认扫描 /mnt/mmc 下的 music / Music 目录，放好后进入音乐库会自动扫描
（或在 设置 → 数据与关于 里手动“重新扫描歌曲”）。

三、按键（游戏手柄）
- L1 / R1        切换页面：音乐库 / 播放 / 设置
- 音乐库 ↑↓      选择   ←→ 翻页   A 进入/播放   B 返回/退出
- 音乐库 X       切换排序方式（曲名/艺术家/专辑/文件名/时长）
- 音乐库 Y       搜索（屏上键盘：方向键选字符，A 输入，B 退格，X 清空，Y/START 看结果）
- L2 / R2        上一曲 / 下一曲（默认双击防误触，可在功能设置关闭）
- START          播放 / 暂停      SELECT  全屏
- 音量           机身音量 +/- 键

四、主要功能
- 全格式播放（mp3/flac/ape/wav/ogg/aac/m4a…），固定 48kHz 输出减少切歌杂音
- 10 段均衡器、倍速、无缝切歌、睡眠定时
- 在线歌词 / 封面获取（可关）、收藏、播放模式（顺序/循环/单曲/随机）
- 合盖待机与熄屏省电（受系统守护进程协调）
- 设置 → 数据与关于 → 清空缓存；设置 → 数据与关于 → 恢复出厂设置（清数据并释放占用）

五、卸载
删除 Roms/APPS 下的 mu_music / MuMuPlayer.sh / Imgs/MuMuPlayer.png 即可。

六、许可
本项目以 GNU General Public License v3.0（GPL-3.0）许可发布，完整条款见包内 LICENSE。
你可以自由使用、修改、分发；但对外分发修改版或衍生作品时必须同样以 GPL-3.0 开源。
源码：https://github.com/sd5212146/MuMu_Player-Open
