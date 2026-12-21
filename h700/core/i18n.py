#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""中英双语。

设计:中文原文就是 key(`tr("音乐库")`),英文表里没有该条目时直接回退成中文,
所以新增文案不会因漏翻译而显示成空白或 key,老用户也零风险。
语言由设置项 lang_idx 控制(0=中文,1=English),存 settings.json。

⚠ 用法约定(踩过的坑):
  1. 带参数的文案必须整体走 tr,让 key 保持"未格式化"的原样:
        正确: tr("共 %d 首歌曲", n)      -> 先查表再代入
        错误: tr("共 %d 首歌曲" % n)      -> 查表时 key 已变成 "共 148 首歌曲",匹配不上
  2. 常量列表(如 SLEEP_NAMES / OFFSET_NAMES)若在模块加载时就格式化成中文,
     表里必须收录这些成品字符串,否则永远回退成中文。
  3. 本模块放在 core(不放 ui),因为 core.batch / core.installer 也要用它。
"""

LANGS = ["中文", "English"]

# 界面文案翻译表:中文 -> English
EN = {
    # 底部导航 / 页面
    "音乐库": "Library",
    "播放": "Play",
    "设置": "Settings",
    "全部歌曲": "All Songs",
    "红心收藏": "Favorites",
    "未在播放": "Not Playing",
    "扫描音乐中…": "Scanning music…",
    "把歌曲放进 TF 卡 Music 目录后重新扫描":
        "Add music to the Music folder on the SD card, then rescan",

    # 存储卡分组名(library.folder_groups 拼出来的成品)
    "内置存储(整卡)": "Internal (whole card)",
    "TF卡1(整卡)": "TF Card 1 (whole card)",
    "TF卡2/U盘(整卡)": "TF Card 2 / USB (whole card)",
    "内置存储": "Internal",
    "TF卡1": "TF Card 1",
    "TF卡2/U盘": "TF Card 2 / USB",
    "整卡": "card",

    # 按键提示
    "选择": "Select",
    "选分组": "Group",
    "选项": "Item",
    "进入": "Open",
    "确定": "OK",
    "确认": "OK",
    "执行": "Run",
    "修改": "Change",
    "返回": "Back",
    "回分组": "Groups",
    "退出": "Quit",
    "退出设置": "Exit",
    "退出程序": "Quit",
    "翻页": "Page",
    "切页": "Switch",
    "切歌": "Track",
    "播放暂停": "Play/Pause",
    "暂停": "Pause",
    "全屏": "Fullscreen",
    "歌词层": "Lyrics",
    "红心": "Fav",
    "模式": "Mode",
    "长按MENU": "Hold MENU",
    "±10s": "±10s",

    # 歌词
    "正在获取歌词…": "Fetching lyrics…",
    "未找到匹配歌词": "No lyrics found",
    "未开启在线歌词": "Online lyrics off",
    "暂无歌词": "No lyrics",
    "当前是视频文件": "This is a video file",
    "不联网获取 歌词/封面 信息": "no online lyrics / cover fetch",

    # 播放模式
    "顺序播放": "Sequential",
    "文件夹循环": "Repeat folder",
    "单曲循环": "Repeat one",
    "随机播放": "Shuffle",
    "已到列表末尾": "End of list",

    # 提示 / toast
    "再按一次 B 退出程序": "Press B again to quit",
    "再按一次切上一曲": "Press again for previous",
    "音量归零已暂停": "Paused (volume 0)",
    "已恢复播放": "Playback resumed",
    "已从上次位置继续": "Resumed from last position",
    "声卡被占用,无法出声": "Audio device busy, no sound",
    "缺出声组件:设置→一键安装": "Missing media component: Settings → Install",
    "开始联网安装,请勿退出程序": "Installing online, please don't quit",
    "已经在安装了,请稍候": "Already installing, please wait",
    "本机已具备,无需安装": "Already installed, nothing to do",
    "扫描中…": "Scanning…",
    "重新扫描中…": "Rescanning…",
    " · 已挡掉 %d 项异常时长": " · %d odd-length hidden",
    "已同时关闭:%s": "Also turned off: %s",
    "缓存已清空(%d 个文件)": "Cache cleared (%d files)",
    "开始批量获取%s,待处理 %d 首": "Fetching %s for %d songs",
    "没有需要获取的歌曲": "Nothing to fetch",
    "已停止批量获取": "Batch fetch stopped",
    "音量 %d%%": "Volume %d%%",
    "倍速 %s": "Speed %s",
    "已收藏 ♥": "Favorited ♥",
    "取消收藏": "Unfavorited",
    " mpv 启动失败(音频设备被占用?)": " mpv failed to start (audio busy?)",
    "已自动补齐随包依赖,无需手动安装": "Bundled dependencies restored",
    "重启以应用新分辨率": "Restarting to apply new resolution",

    # 设置分组
    "界面设置": "Display",
    "功能设置": "Playback",
    "扫描设置": "Scan",
    "歌词设置": "Lyrics",
    "封面设置": "Cover",
    "数据与关于": "Data & About",
    "音效设置": "Audio FX",
    "关于": "About",
    "%d 项": "%d items",
    "%d 个文件夹": "%d folders",
    "%d 首": "%d songs",
    "当前:%s": "Now: %s",
    "已启用:%s": "On: %s",
    "使用中": "In use",
    "已启用": "On",
    "未发现存储": "No storage",
    "无": "None",
    "当前:": "Now: ",
    "已启用:": "On: ",
    # 分组摘要里的碎片(在线开/提示关/定时 Off/跳过< 2 songs)
    "开": "On",
    "关": "Off",
    "在线": "Online ",
    "提示": "Hints ",
    "简显": "Simple ",
    "定时": "Timer",
    "跳过": "Skip ",
    "多选": "Multi",
    "单选": "Single",
    "安装": "Install",
    "清理": "Clear",
    "扫描": "Scan",
    "开始": "Start",
    "停止": "Stop",
    "查看": "Open",

    # 设置项
    "语言 / Language": "Language",
    "界面文字语言": "UI text language",
    "主题设置": "Theme",
    "屏幕比例": "Screen ratio",
    "按键提示": "Key hints",
    "顶栏状态": "Status bar",
    "左上时间 · 右上电量与网络": "Top-left clock · Top-right battery & network",
    "状态栏": "Status ",
    "简化显示": "Simplified view",
    "均衡器": "Equalizer",
    "均衡器预设": "EQ preset",
    "开启后按预设或自定义曲线调音": "Apply preset or custom curve",
    "选一项即套用该曲线(10 段 ±12 dB)":
        "Pick one to apply the curve (10 bands, ±12 dB)",
    "自定义 10 段": "Custom 10 bands",
    "逐段手动微调": "Fine-tune each band",
    "编辑": "Edit",
    "均衡器 · 自定义": "Equalizer · Custom",
    "±%d dB": "±%d dB",
    "±12 dB": "±12 dB",
    "↑↓ 选频段 · ←→ ±1dB · X 当前归零 · Y 全归零 · A 应用 · B 取消":
        "↑↓ band  ←→ ±1dB  X zero  Y reset-all  A apply  B cancel",
    "倍速播放": "Playback speed",
    "启动后自动播放": "Auto-play on start",
    "上一曲双击确认": "Double-press for previous",
    "扳机双击切歌": "Double-press triggers",
    "开启后需连按两次 L2/R2 才切歌(防误触);关闭后单击直接切":
        "L2/R2 need two presses to switch (anti-misfire); off = single press",
    "再按一次 L2 切上一曲": "Press L2 again for previous",
    "再按一次 R2 切下一曲": "Press R2 again for next",
    "双击切歌": "Track ×2",
    "音量归零暂停": "Pause at zero volume",
    "播放时保持常亮": "Keep screen on",
    "播放时不休眠": "Never sleep while playing",
    "开启:合盖也不待机,继续播放;关闭:合盖就待机":
        "On: keeps playing with the lid closed; Off: lid closes to standby",
    "合盖关背光省电": "Lid-off backlight",
    "仅在“播放时不休眠”开启时生效:合盖只熄屏,开盖自动恢复":
        "Works only when never-sleep is on: lid off blanks the screen, opens restores",
    "低性能省电模式": "Low-power mode",
    "无缝切歌(实验)": "Gapless (experimental)",
    "睡眠定时器": "Sleep timer",
    "一键安装媒体组件": "Install media components",
    "清空缓存": "Clear cache",
    "重新扫描歌曲": "Rescan music",
    "进入音乐库时自动扫描": "Auto-scan in library",
    "跳过歌曲过少的目录": "Skip small folders",
    "扫描视频文件(听视频)": "Scan video files",
    "扫描视频文件": "Video scan",
    "跳过异常时长歌曲": "Skip abnormal duration",
    "扫描位置": "Scan locations",
    "在线歌词": "Online lyrics",
    "启用的歌词源": "Lyrics sources",
    "优先尝试的歌词源": "Preferred lyrics source",
    "歌词字体大小": "Lyric font size",
    "歌词时间偏移": "Lyric offset",
    "写入歌词到文件": "Write .lrc file",
    "批量获取歌词": "Fetch all lyrics",
    "在线封面": "Online covers",
    "启用的封面源": "Cover sources",
    "批量获取封面": "Fetch all covers",
    "使用说明": "How to use",
    "关于应用": "About",

    # 设置项副标题
    "顶部居中显示按键说明": "Show key guide at top",
    "播放页隐藏队列计数等多余信息": "Hide extra info on player",
    "改后自动重启生效": "Restarts to apply",
    "启动应用后自动续播上次的歌曲": "Resume last song on launch",
    "开启后双击才切上一曲;关闭后单击直接切歌":
        "On: press twice for previous; Off: single press",
    "音量降到 0 时自动暂停播放": "Pause when volume hits 0",
    "禁止自动息屏(通过 setterm)": "Block auto screen blank",
    "降低刷新频率、暂停在线获取": "Lower frame rate, no online fetch",
    "切歌时不关音频流,过渡更干净;若变无声请关掉":
        "Keep audio open across tracks; turn off if silent",
    "清除歌词、封面和应用缓存": "Clear lyrics/cover/app cache",
    "打开音乐库时检查并扫描新歌曲": "Check for new songs in library",
    "mp4/mkv 等也扫进来,只放声音且不联网找歌词封面;开启会同时关闭跳过异常时长":
        "Add mp4/mkv as songs (audio only, never online fetch); on also clears skip-abnormal",
    "<15s 或 >12min 不入库也不联网;开启会同时关闭扫描视频":
        "Under 15s / over 12min: not scanned, no online fetch; on also clears video scan",
    "本地无歌词时联网搜索": "Search online if no lyrics",
    "本地无封面时联网获取": "Fetch online if no cover",
    "获取后同时写同目录 .lrc": "Also save .lrc beside song",
    "歌词早/晚于人声时调": "Fix lyrics ahead/behind vocals",
    "检查所有歌曲,为无封面歌曲逐个获取并写入(视频除外)":
        "Find and download missing covers (video excluded)",
    "为无歌词歌曲逐个联网获取": "Download missing lyrics (video excluded)",
    "查看软件功能及操作方法": "Keys and how it works",
    "版本信息、数据源": "Version and data sources",
    "返回启动器(也可长按 SELECT/START)":
        "Back to launcher (or hold MENU)",
    "本机缺少它 → 界面正常但没声音;需先连好 WiFi":
        "Missing → picture but no sound; connect WiFi first",
    "已安装,无需操作": "Installed, nothing to do",
    "共 %d 首歌曲": "%d songs total",
    "<15s 或 >12min 不在线获取": "Skip <15s or >12min when fetching",
    "排第一的源先试,不行再按默认顺序试其余已启用的源":
        "Try this source first, then the rest in order",

    # 候选值:开关数
    "不跳过": "Never",
    "少于 2 首": "< 2 songs",
    "少于 3 首": "< 3 songs",
    "少于 5 首": "< 5 songs",
    "少于 10 首": "< 10 songs",
    # 睡眠定时器(SLEEP_NAMES 在模块加载时就格式化好了,必须收录成品)
    "未启用": "Off",
    "15 分钟": "15 min",
    "30 分钟": "30 min",
    "45 分钟": "45 min",
    "60 分钟": "60 min",
    "90 分钟": "90 min",
    "%d 分钟": "%d min",
    # 歌词偏移(OFFSET_NAMES 同样是成品)
    "不同步": "Off",
    "-3.0 秒": "-3.0s",
    "-2.0 秒": "-2.0s",
    "-1.0 秒": "-1.0s",
    "+1.0 秒": "+1.0s",
    "+2.0 秒": "+2.0s",
    "+3.0 秒": "+3.0s",
    "%+.1f 秒": "%+.1fs",
    # 字号
    "小": "Small",
    "默认": "Default",
    "大": "Large",
    "特大": "X-Large",
    "超大": "XX-Large",
    # 屏幕比例(config.RESOLUTIONS 的成品标签)
    "自动识别": "Auto detect",
    "自动识别(按板型)": "Auto detect",
    "3:2  720×480  RG34xx / RG34xxSP": "3:2  720×480  RG34xx / RG34xxSP",
    "1:1  720×720  RGcubexx / RG30xx / RG40xx":
        "1:1  720×720  RGcubexx / RG30xx / RG40xx",
    "4:3  640×480  RG35xx 系列": "4:3  640×480  RG35xx series",
    "5:3  800×480  宽屏机型": "5:3  800×480  widescreen",
    "16:9  960×540  横屏宽屏": "16:9  960×540  landscape widescreen",
    "16:9  480×270  低分辨率宽屏": "16:9  480×270  low-res widescreen",

    # 歌词源 / 封面源(候选页整条标签 + 摘要里的短名)
    "网易云音乐": "NetEase",
    "QQ音乐": "QQ Music",
    "酷狗音乐": "KuGou",
    "酷我音乐": "KuWo",
    "咪咕音乐": "Migu",
    "LRCLIB": "LRCLIB",
    "网易云": "NetEase",
    "网易云音乐(中文命中率高)": "NetEase (best for Chinese songs)",
    "LRCLIB(英文/纯音乐)": "LRCLIB (English / instrumental)",
    "iTunes(600x600)": "iTunes (600x600)",
    "iTunes": "iTunes",
    "网易云(中文专辑命中好)": "NetEase (good album hits)",
    "Deezer(掌机实测超时,建议关)": "Deezer (times out on device, keep off)",
    "Deezer": "Deezer",

    # 关于页
    "作者": "Author",
    "歌词来源": "Lyrics",
    "封面来源": "Covers",
    "运行环境": "Runtime",
    "曲库": "Library",
    "版本": "Version",
    "网易云/QQ/酷狗/酷我/咪咕/LRCLIB": "NetEase / QQ / KuGou / KuWo / Migu / LRCLIB",
    "iTunes / 网易云 / Deezer": "iTunes / NetEase / Deezer",
    "%d 首 / %d 个文件夹": "%d songs / %d folders",

    # 使用说明页
    "B / A 关闭": "B / A to close",
    "页面切换": "Pages",
    "默认落在播放页": "Opens on the player page",
    "启动": "Launch",
    "播放控制": "Playback",
    "音量": "Volume",
    "歌词与封面": "Lyrics & Covers",
    "盒盖与待机": "Lid & Standby",
    "合盖不待机,继续播放": "Stays on with the lid closed",
    "合盖自动待机,唤醒后可接着听": "Lid closes to standby, resumes after wake-up",
    "关背光 开": "Backlight blanking on",
    "关背光": "Backlight",
    "本机未找到亮度节点,不支持": "Not supported: no brightness node found",
    "合盖只熄屏省电,开盖自动亮": "Closing the lid blanks the backlight only",
    "双击 L2/R2": "Double-press L2/R2",
    "默认防误触;功能设置可改回单击":
        "Anti-misfire by default; single press can be restored in Settings",
    "确定 / 返回": "OK / Back",
    "选择;到底后 ↓ 进入底部选页栏": "Select; at the bottom, Down goes to nav bar",
    "返回 / 进入;播放页为 ±10 秒": "Back / Open; ±10s on player",
    "播放 / 暂停": "Play / Pause",
    "上一曲 / 下一首": "Previous / Next",
    "切换播放模式": "Play mode",
    "全屏 / 退出全屏": "Fullscreen",
    "全屏页切换歌词层": "Switch lyrics layer",
    "音乐库首页连按两次": "Press twice on library root",
    "约 1 秒直接退出": "Hold ~1s to quit",
    "机身音量键": "Device volume keys",
    "连上 WiFi 后播放时自动获取": "Fetched automatically once on Wi-Fi",
    "设置 → 歌词与封面": "Settings → Lyrics & Covers",
    "听视频": "Listen to video",
    "设置→数据与关于:扫描视频文件,只放声音且不联网":
        "Settings → Data & About: scan video files, audio only, never online",
    "异常时长": "Odd length",
    "<15s 或 >12min 不入库也不联网;与扫描视频互斥":
        "Under 15s / over 12min: kept out of the library, no fetch; "
        "exclusive with video scan",
    "↑↓ 翻页  B 关闭": "↑↓ scroll   B close",
    "收藏": "Favorite",
    "音乐库 / 播放 / 设置": "Library / Play / Settings",

    # 状态栏 / 安装器
    "批量获取%s  %d/%d  命中 %d": "Fetching %s  %d/%d  hit %d",
    "批量获取%s %d/%d(命中 %d)": "Fetch %s %d/%d (hit %d)",
    "%s获取完成:共 %d 首,新增 %d": "%s done: %d checked, %d added",
    "已安装完成,重启 App 后就有声音": "Installed. Restart the app for sound",
    "缺少媒体组件:设置→一键安装":
        "Missing media components: Settings \u2192 Install",
    "第 1 步:刷新软件列表(约 10-60 秒)…":
        "Step 1: refreshing package list (10-60s)…",
    "第 2 步:安装 mpv(约 1-3 分钟,别退出)…":
        "Step 2: installing mpv (1-3 min, don't quit)…",
    "刷新不太顺(继续尝试安装):%s": "Refresh hiccup (continuing): %s",
    "安装成功:%s": "Installed: %s",
    "安装失败:%s": "Install failed: %s",
    "安装异常:%r": "Install error: %r",
    "没连上网络:请先在系统设置里连好 WiFi 再试":
        "No network: connect WiFi in system settings first",
    "本机没有 apt,只能手动刷带 mpv 的固件":
        "No apt on this device; flash a firmware with mpv",
    "安装中…": "Installing…",
    "准备中…": "Preparing…",
    "mpv 已就位": "mpv ready",

    # 播放页 / 全屏页
    "全屏 · %s": "Fullscreen · %s",
    "未知歌手": "Unknown artist",
    "封面图": "Cover",
    "B 退出   MENU 切换   ←→ ±10s": "B exit   MENU switch   ←→ ±10s",
    "正在播放": "Now playing",

    # 空态 / 关于页页脚 / 傅底
    "没有找到音乐文件": "No music files found",
    "这个文件夹没有歌曲": "This folder has no songs",
    "感谢使用": "Thanks for using MuMuPlayer",
    "未知错误": "Unknown error",
    "已自动安装 PySDL2": "PySDL2 restored",

    # 说明页的键帽(非纯按键名)
    "长按 MENU": "Hold MENU",
    "不休眠 开": "Never-sleep ON",
    "不休眠 关": "Never-sleep OFF",
    "自动": "Auto",
    "批量": "Batch",

    # 均衡器预设名(PRESET_NAMES 成品串)
    "关闭": "Off",
    "平坦": "Flat",
    "低音增强": "Bass Boost",
    "摇滚": "Rock",
    "流行": "Pop",
    "爵士": "Jazz",
    "古典": "Classical",
    "人声": "Vocal",
    "高音": "Treble",
    "电子": "Electronic",
    "自定义": "Custom",

    # 使用说明里新增的两行
    "设置 → 音效设置": "Settings → Audio FX",
    "顶栏显示时间与电量": "Top bar shows clock / battery",

    # 使用说明新加的分区与行
    "顶栏与状态": "Top bar",
    "按键提示 开": "Hints ON",
    "按键提示 关": "Hints OFF",
    "该行自动显示时间/电量/网络": "That row shows clock/battery/network",
    "顶部居中显示按键说明;关闭后该行显示时间/电量/网络":
        "Key guide at top; when off, shows clock/battery/network",
    "预设": "Preset",
    "进“自定义 10 段”逐段调": "Pick Custom 10 bands to fine-tune",
    "编辑页": "Editor",
    "↑↓ 选段 · ←→ ±1dB · A 应用": "↑↓ band · ←→ ±1dB · A apply",
    "设置 → 音效设置 → 均衡器预设": "Settings → Audio FX → EQ preset",
    "两者同开时只画按键提示": "Hints win when both are on",
    "左上时间、右上电量与网络": "Clock top-left, battery & network top-right",
    "互斥优先": "Priority",

    # 音乐库排序(X 键)
    "曲名": "Title",
    "艺术家": "Artist",
    "专辑": "Album",
    "文件名": "File name",
    "时长": "Duration",
    "排序": "Sort",

    # 音乐库搜索(Y 键 / 屏上键盘)
    "搜索": "Search",
    "输入": "Type",
    "输入关键词…": "Type a keyword…",
    "无匹配歌曲": "No matching songs",
    "退格/退出": "Del/Exit",
    "清空": "Clear",
    "结果": "Results",
    "键盘": "Keyboard",

    # 恢复出厂设置
    "恢复出厂设置": "Factory reset",
    "删除全部应用数据并释放占用": "Delete all app data and release locks",
    "重置": "Reset",
    "再按一次 A 确认恢复出厂(清空数据)":
        "Press A again to confirm factory reset (erases data)",
    "已恢复出厂设置,重启中…": "Factory reset done, restarting…",
}


class I18n:
    lang = 0          # 0=中文 1=English

    @classmethod
    def set_lang(cls, idx):
        try:
            cls.lang = int(idx or 0) % len(LANGS)
        except Exception:
            cls.lang = 0

    @classmethod
    def is_en(cls):
        return cls.lang == 1


def tr(text, *args):
    """中文原文当 key;英文表里没有就回退中文。带参数时用 tr(fmt, *args)。"""
    if I18n.is_en():
        out = EN.get(text, text)
    else:
        out = text
    if args:
        try:
            return out % args
        except Exception:
            return out
    return out
