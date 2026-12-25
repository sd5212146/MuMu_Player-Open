MuMuPlayer-Switch 音乐播放器 · 说明
================================

这是什么
  任天堂 Switch(libnx 自制程序 / homebrew)上的音乐播放器,
  界面与功能移植自 MuMuPlayer 掌机版(H700),纯 C 实现:
  devkitPro + libnx + FFmpeg 解码 + FreeType 系统字体渲染。

⚠⚠ 重要：文件名必须用 拼音 / 英文（Switch 系统限制）
  部分 Switch 的 exFAT 读取层读不了中文 / 日文 / emoji 文件名：这类文件在机器上会
  直接“看不见”。请把歌曲文件和所在文件夹在电脑上改成纯英文或拼音
  （例：fangdatong-hongdou.mp3、Creation/，空格用 - 或 _）。
  播放时显示的中文歌名 / 歌手来自文件内置标签（ID3），改拼音文件名不影响显示。
  （同规则适用于 MuMuVideo 的 Switch 版：视频直接以文件名显示标题。）

装在哪里
  SD 卡根目录下的 switch\ 里,程序文件名 MuMuPlayer.nro。

怎么装(解压即 SD 卡根目录)
  1. SD 卡插电脑(或通过 USB 连电脑),把压缩包里整个 switch 文件夹
     复制到 SD 卡根目录,允许覆盖:
       - switch\MuMuPlayer.nro   ← 程序本体
       - switch\MuMuPlayer\      ← 数据目录(设置/收藏/缓存/日志,首次运行自动建立)
  2. SD 卡插回 Switch。
  3. 打开「相册」进入 hbmenu(或按住 R 键进入任意游戏再点右上角进 hbmenu,
     这样内存更足),找到 MuMuPlayer 图标,按 A 启动。
  4. 想用电脑无线推送调试版:nxlink 方式——Switch 在 hbmenu 里按 Y 进入
     「等待 nxlink 连接」界面,电脑双击 Push MuMuPlayer.bat 自动推过去并启动。

歌曲放哪里
  SD 卡根目录的 music 文件夹(不区分大小写,支持子文件夹,按文件夹分组显示)。
  另外也会扫 switch\MuMuPlayer\music;还可以在 switch\MuMuPlayer\roots.txt 里
  一行写一个路径补充扫描位置(以 # 开头的行会被忽略)。
  支持格式:mp3 / flac / wav / m4a / aac / ogg / opus 等(以 FFmpeg 解码为准);
  打开设置「扫描视频文件(听视频)」后 mp4/mkv 等也能当音频听。
  ⚠ 重要:部分 Switch 的 exFAT 读取层读不了中文/日文文件名(文件在机器上会看不见),
    请在电脑上把歌曲文件名改成拼音或英文(不影响播放时显示的中文歌名,那来自文件内置标签)。
  封面:优先同目录同级图片(同名 .jpg/.png、folder.jpg/cover.jpg 等),
        其次音频内嵌封面,都没有时联网获取(iTunes / 网易云 / Deezer)。
  歌词:优先同目录同名 .lrc(UTF-8),没有时联网获取(网易云 / QQ / 酷狗 / 咪咕 / LRCLIB),
        纯音乐占位句会自动忽略;可在设置里调字号、时间偏移、写回 .lrc。

按键(Switch 手柄)
  触摸屏:底部三个标签、点歌曲直接播放、播放页那排按钮 + 点进度条跳转、
          设置三层点条目/开关、搜索屏上键盘点字母、列表上下拖动滚动,均可用触屏。
  通用:
    L / R       切页(音乐库 / 播放 / 设置)
    +           播放 / 暂停
    -           全屏 / 退出全屏
    ZL / ZR     上一曲 / 下一曲(默认需连按两次,防误触;设置里可改为单击)
    A           确定 / 进入
    B           返回
    X           收藏红心(音乐库首页里 = 切换排序方式)
    Y           切换播放模式(音乐库首页里 = 搜索)
    ZL+ZR 同按约 1 秒   退出程序(回到 hbmenu)
  音乐库:↑↓ 选择  ←→ 翻页  A 进入 / 播放  B 返回(首页 B×2 也可退出)
  播放页:↑ 上一曲  ↓ 进入底部按钮栏  ←/→ ±10 秒(按住连续快进快退)  A 播放/暂停  B 返回
  全屏页:Y 切换歌词层 / 封面层  B 退出  ↑↓ 切歌  ←→ ±10 秒
          (3.5 秒不按键会自动收起控件,只看歌词/唱机;按任意键唤回)
  设置页:三层菜单(分组主页 → 组内项 → 候选值),←→ 整页翻页,B 回上一层。

设置(共 6 个分组)
  界面设置:语言(中文 / English)、主题(7 套)、按键提示、简化显示
  音效设置:均衡器开关、10 种预设、自定义 10 段(↑↓ 选频段 ←→ ±1dB A 应用 B 取消)
  功能设置:启动后自动播放、上一曲双击确认、扳机双击切歌、睡眠定时器、低性能省电
  歌词与封面:在线歌词/在线封面开关、启用源、优先源、歌词字号、时间偏移、写回 .lrc
  数据与关于:重新扫描、自动扫描、跳过歌曲过少的目录、扫描视频、跳过异常时长、
            扫描位置、清空缓存、恢复出厂设置、使用说明、关于应用
  退出程序  :直接退出回 hbmenu
  顶栏:开「按键提示」时显示按键说明;关闭后该行自动显示时间/电量/WiFi。

存档与设置
  全部在 SD 卡的 switch\MuMuPlayer\ 下:
    settings.txt(设置)、state.txt(播放队列与断点)、favorites.txt(收藏)、
    library.txt(曲库缓存)、cache\(封面与歌词缓存)、log.txt(运行日志)。
  删掉整个 switch\MuMuPlayer\ 文件夹即可恢复初始状态(不影响音乐文件)。

出问题怎么办
  - hbmenu 里看不到 MuMuPlayer:确认文件在 switch\ 根下(不要套子文件夹),
    文件名 MuMuPlayer.nro;SD 卡需为 FAT32 或 exFAT。
  - 启动黑屏/卡死:长按电源键 12 秒强制关机再开;把 switch\MuMuPlayer.nro 删掉
    即可恢复到装之前的样子,不影响 Switch 系统和游戏。
  - 没声音:确认系统音量(拔插手柄时出现的音量条)不是 0;曲库没歌时先在 SD 卡
    根目录建 music 文件夹放几首歌,再在设置里「重新扫描歌曲」。
  - 想反馈问题:把 switch\MuMuPlayer\log.txt 拷出来发给作者。

版本与许可
  版本:v1.0.12(与 MuMuPlayer 其他平台同一基号;本包为 Switch 版临时预览包)
  许可:GPL-3.0(详见包内 LICENSE)。
  本程序使用 libnx(ISC)、FFmpeg、FreeType、libpng、libjpeg-turbo、libcurl、
  mbedTLS 等开源组件,版权归各自作者所有。
