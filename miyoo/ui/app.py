#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""应用主体:三页结构 + 渲染 + 按键。

页面 1:1 对齐参考项目 YYplayer(Android Compose):
  - 底部导航 3 个图标 音乐库/播放/设置   <- MainActivity.navItems
  - 音乐库: 文件夹列表 -> 文件夹内歌曲   <- LibraryScreen / FolderRow / SongItem
  - 播放页: 左封面 + 右信息与歌词 + 细进度条 + 时间行 + 按钮栏
                                          <- NowPlayingScreen.NormalMode
  - 设置页: 分组标题 + 开关/循环/动作行   <- SettingsScreen
配色来自 theme.py(复刻 PlayerTheme.PRESETS,默认为浅色"经典白")。"""
import os
import json
import sys
import time
import math
import queue
import threading

from PIL import Image

from core import config
from core import logger
from core import library as lib
from core import batch
from core import installer
from core import eq as eqmod
from meta import lyrics as lyr
from meta import cover as cvr
from ui import theme
from ui import graphic
from core.i18n import tr, LANGS, I18n

# ---- 页面(对齐原项目底部导航) ----
PAGE_LIBRARY = 0
PAGE_PLAYER = 1
PAGE_SETTINGS = 2
PAGE_ICONS = ["library", "note", "sliders"]
# 候选对比图里标"当前"的下标
# (queue=0 / library=1 / disc=2 / grid=3 / stack=4 / folder=5 / note=6)
NAV_LIB_ICON_IDX = 1
PAGE_LABELS = ["音乐库", "播放", "设置"]

# ---- 音乐库层级 ----
LEVEL_ROOT = 0     # 文件夹列表
LEVEL_FOLDER = 1   # 文件夹内歌曲

SCREEN_SPLASH = "splash"
SCREEN_FULL = "full"

# MIYOO Flip 355 防休眠机制:
# keymon 每几秒检测 /tmp/stay_awake 是否存在,存在则跳过合盖待机。
# 比 ANBERNIC 的 pwr_new.sh 简单得多——touch/rm 即可。
PWR_LOCK = "/tmp/stay_awake"
# 盒盖霍尔:hall-mh248 驱动节点(keymon 也是读它决定是否待机)。
# 设备实测(12-18):开盖 hallvalue=1 → 与 ANBERNIC hallkey 同极性(0=合盖)。
# 不写死:首次读到当作"开盖"基线,之后 ≠ 基线即合盖 ——批次极性不同时也能 work。
HALL_NODE = "/sys/devices/platform/hall-mh248/hallvalue"


def _find_backlight():
    """扫 /sys/class/backlight/*/brightness 取第一个可读的。
    MIYOO 上是 …/backlight/backlight/brightness,ANBERNIC 上是
    …/pwm-backlight/brightness —— 名字随机型不同,不写死。"""
    import glob as _glob
    for p in sorted(_glob.glob("/sys/class/backlight/*/brightness")):
        try:
            with open(p) as f:
                f.read()
            return p
        except OSError:
            continue
    return ""


def _find_disp_dev():
    """全志显示驱动节点(RG34xxSP 这类无标准背光接口的机型用):
      0x102 设背光档位(args[1]=0~255)、0x103 读当前档位(返回码即值,0~200)。
    参数必须传指针,ctypes 还要把 argtypes 写成 c_void_p(否则可变参数
    会把 64 位指针截断 → EFAULT)。MIYOO 上没这个节点,返回空。
    ⚠ 不要用 0x104/0x105:实测 0x105 靠翻转 PWM polarity “关屏”,
      开回来不恢复极性 → 亮度跳档、系统按键方向反,只能重启恢复。"""
    return "/dev/disp" if os.path.exists("/dev/disp") else ""


# 背光(RK3566 PWM,0~255,scale=non-linear)。合盖熄屏 = 把它写 0,不动系统待机。
BL_NODE = _find_backlight()
# 无标准背光节点时的备选通道(H700 走那条,MIYOO 用不到)
DISP_DEV = "" if BL_NODE else _find_disp_dev()
# 熄屏实现方式:file=写亮度节点,disp=/dev/disp 0x102,空=本机不支持
BL_KIND = "file" if BL_NODE else ("disp" if DISP_DEV else "")
DISP_IOC_SET_LEVEL, DISP_IOC_GET_LEVEL = 0x102, 0x103
DISP_LEVEL_MAX, DISP_TOLERANCE = 255, 2
# 熄屏时的原亮度落在该文件:实例被 kill / 掉电也能在下次启动恢复背光
BL_SAVED = "/tmp/mu_bl_saved"
# MIYOO 无厂商待机脚本,直接写 /sys/power/state
PWR_SCRIPT = "/sys/power/state"
# 合盖待机是否由本程序主动触发。MIYOO 上交给 keymon(它自己轮 hallvalue
# 与 stay_awake),我们只删/建 /tmp/stay_awake —— 两边都写
# /sys/power/state 会抢触发。因此该路径保持关闭(与已发布版行为一致)。
LID_STANDBY = False
# 合盖后稳定时间
LID_HOLD = 1.5
# L2/R2 双击判定窗口(秒)
TRIG_DBL_WINDOW = 1.0

# 顶栏状态栏数据源
BAT_PATH = "/sys/class/power_supply/battery/capacity"
BAT_STATUS = "/sys/class/power_supply/battery/status"
# ⚠ 插拔检测以 ac/online 与 usb/online 为准(即插即变,1=插电)。
#   rk817 的 battery/status 在满电拔充电器后会滞留 "Full" 一段时间,
#   只看 status 会“拔了还显示充电中”(与视频版同步的修复)。
AC_ONLINE = "/sys/class/power_supply/ac/online"
USB_ONLINE = "/sys/class/power_supply/usb/online"
NET_IFACE_STATE = "/sys/class/net/wlan0/operstate"
NET_ROUTE_TABLE = "/proc/net/route"
_BAT_TTL = 20.0     # 秒,电量百分比缓存(系统节点不会跳变,20s 足够)
_BATST_TTL = 2.0    # 秒,充电状态单独轮询 —— 与容量共用一个时间戳时,
                    # 插上充电器后闪电要等到下一次容量刷新才出来(最长 20s)。
                    # 与 H700 版同步的修正;读一次 sysfs 只花 ~1ms,不算开销。
_NET_TTL = 10.0     # 秒,路由表探测缓存

# ---- 布局尺寸(720x480) ----
TOPBAR_H = 44
NAV_H = 52          # 底部选页栏(用户反馈 40 太扁)
HINT_H = 28         # 顶部状态条/按键提示条高度(原 20 装不下放大的时间/电量/网络)
ROW_H = 56          # 文件夹行
SONG_ROW_H = 52     # 歌曲行
SET_ROW_H = 58
SET_HEAD_H = 34
SET_GAP = 6
OPT_ROW_H = 52
GROUP_ROW_H = 50      # 分组主页行高(要能让 6 个分组一屏装完)

LYRIC_SIZES = [18, 21, 24, 28, 34]
# 播放页右侧歌词区顶部要让给歌名 + 歌手两行的高度(两行中心在 +15 / +43,
# 下缘约 +51)。纯文本歌词是从区顶逐行往下铺的,不留这截就会和标题叠在一起。
LYRIC_HEAD = 56
# 切歌后推迟多久才做联网获取封面/歌词与元数据回填(避开起播瞬间的 CPU 尖峰)
KICK_DELAY = 3.0
# 播放停滞看门狗的判定窗口(与 H700 版同步)
STALL_LIMIT = 4.0
# 起播淡入时长(秒):盖掉声卡重新 hw_params 后的残余瞬态
FADE_IN = 0.35
LYRIC_SIZE_NAMES = ["小", "默认", "大", "特大", "超大"]
SPEEDS = [0.5, 0.75, 1.0, 1.25, 1.5, 2.0]
SPEED_NAMES = ["%.2gx" % s for s in SPEEDS]
# 无封面唱片图:盘直径占图边长的比例(gen_vinyl.py 里 R = S*0.462)
VINYL_FILL = 0.924
# 切歌封面动画时长(秒,安卓端是 tween(600))
# 掌机一帧要 30ms,0.6s 只能画 13 帧看着很卡,缩到 0.45s
SLIDE_S = 0.45
# 唱臂超采样倍数:斜线直接画在帧上锯齿很明显
ARM_SS = 3
# 唱臂图层的角度缓存量化步长(度)。唱臂整首歌才扫 20°,每帧重建要 20ms+。
ARM_STEP = 2.0
# 黑胶转速与旋转量化步长(度)。实测定过:240px 图 rotate 一次要 ~27ms(bicubic),
# 步长太小会把 CPU 吃光,太大就是一顿一顿 —— 4°/45°·s⁻¹ 约等于每秒 11 次更新。
VINYL_SPEED = 45.0
VINYL_STEP = 3.0
# 唱机面板上的归一化布局(必须与 Dev/tools/gen_deck.py 里的常量一致)
DECK_DISK_C = (0.500, 0.500)   # 转盘中心(居中,偏心看着不正)
DECK_DISK_R = 0.420            # 唱片半径
DECK_PIVOT = (0.900, 0.130)    # 唱臂枢轴(往角上让开,不压盘边)
DECK_ARM = 0.460               # 臂长(与枢轴配合把扫角拉到 ~28°)
DECK_RHO = (0.95, 0.36)        # 针尖落点半径范围(内端贴标签外缘,扫角 ~31.5°)
DECK_LIFT = 20.0               # 暂停时唱臂抬起角度
# 唱针严格按进度走(20 分钟的歌就 20 分钟走完),不做封顶。
# 长按左/键连续快进快退:起手延迟与连发间隔(秒)。单按一下动一下根点太慢。
SEEK_HOLD_DELAY = 0.45
SEEK_REPEAT = 0.18
# 全屏播放多久无操作后收起所有控件(秒)
CHROME_HIDE = 3.5
# 音乐库排序方式(X 键循环切换)
SORT_KEYS = ["title", "artist", "album", "file", "duration"]
SORT_NAMES = ["曲名", "艺术家", "专辑", "文件名", "时长"]
# 搜索屏上键盘(Y 键进入):4 行 x 10 列,字母/数字/常用符号;空格在第 4 行
KEY_ROWS = ["ABCDEFGHIJ",
            "KLMNOPQRST",
            "UVWXYZ0123",
            "456789 .-_"]

# ---- 搜索分层匹配:拼音首字母(GB2312 区位法,无外部依赖) ----
_PINYIN_BOUNDS = [
    (0xB0A1, "A"), (0xB0C5, "B"), (0xB2C1, "C"), (0xB4EE, "D"),
    (0xB6EA, "E"), (0xB7A2, "F"), (0xB8C1, "G"), (0xB9FE, "H"),
    (0xBBF7, "J"), (0xBFA6, "K"), (0xC0AC, "L"), (0xC2E8, "M"),
    (0xC4C3, "N"), (0xC5B6, "O"), (0xC5BE, "P"), (0xC6DA, "Q"),
    (0xC8BB, "R"), (0xC8F6, "S"), (0xCBFA, "T"), (0xCDDA, "W"),
    (0xCEF4, "X"), (0xD1B9, "Y"), (0xD4D1, "Z"),
]
_INITIAL_CACHE = {}


def _pinyin_initial(ch):
    """单个汉字 → 拼音首字母(小写)。用 GB2312 一级字区位边界近似,
    非该范围或编码失败返回 ''。"""
    try:
        b = ch.encode("gbk")
    except (UnicodeEncodeError, LookupError):
        return ""
    if len(b) != 2:
        return ""
    code = (b[0] << 8) | b[1]
    if code < 0xB0A1 or code >= 0xD7FA:
        return ""
    letter = ""
    for bound, l in _PINYIN_BOUNDS:
        if code >= bound:
            letter = l
        else:
            break
    return letter.lower()


def _initials(text):
    """字符串的“首字母串”:英文按单词首字母 + 数字,中文按每字拼音首字母。
    结果小写,带缓存。"""
    cached = _INITIAL_CACHE.get(text)
    if cached is not None:
        return cached
    res = []
    new_word = True
    for ch in text:
        o = ord(ch)
        if 0x4E00 <= o <= 0x9FFF:
            fl = _pinyin_initial(ch)
            if fl:
                res.append(fl)
            new_word = True
        elif ch.isascii() and ch.isalnum():
            if ch.isalpha():
                if new_word:
                    res.append(ch.lower())
                    new_word = False
            else:
                res.append(ch)
                new_word = True
        else:
            new_word = True
    out = "".join(res)
    if len(_INITIAL_CACHE) < 5000:
        _INITIAL_CACHE[text] = out
    return out
MIN_SONGS = [1, 2, 3, 5, 10]
MIN_SONGS_NAMES = ["不跳过", "少于 2 首", "少于 3 首", "少于 5 首", "少于 10 首"]
OFFSETS = [-3.0, -2.0, -1.0, 0.0, 1.0, 2.0, 3.0]
OFFSET_NAMES = ["%+.1f 秒" % o if o else "不同步" for o in OFFSETS]
SLEEP_MIN = [0, 15, 30, 45, 60, 90]
SLEEP_NAMES = ["未启用"] + ["%d 分钟" % m for m in SLEEP_MIN[1:]]
# 歌词源:直接用 meta/lyrics.py 的注册表(对齐原项目六个源)
LYRIC_FIRSTS = lyr.SOURCES
LYRIC_FIRST_NAMES = [n for _k, n in lyr.SOURCES]
LYRIC_FIRST_KEYS = [k for k, _n in lyr.SOURCES]


def fmt_time(sec):
    sec = int(max(0, sec))
    return "%d:%02d" % (sec // 60, sec % 60)


def tname(t):
    """主题名按语言取(英文表里有 name_en 就用它)。"""
    if I18n.is_en() and t.get("name_en"):
        return t["name_en"]
    return t["name"]


def _amixer_block_value(lines, start):
    """取 lines[start](控制头行)所属那一段的 `: values=N`。
    要跨过 ENUMERATED 控制的那串 `; Item #n '...'` 才行 ——
    `Playback Path` 有 11 个候选,值在第 14 行(设备实测)。"""
    for s in lines[start + 1:]:
        st = s.strip()
        if st.startswith("numid="):
            break
        if st.startswith(": values="):
            try:
                return int(st[len(": values="):].split(",")[0])
            except ValueError:
                return None
    return None


# 耳机检测脚在设备树里的位置。这台机器的插入上报**不走内核 jack/extcon 框架**
# (实测插拔时 extcon 恒为 0、input 层一个事件都没有),而是厂商程序
# (MainUI / keymon)自己轮询这根 GPIO 再改混音器。
HP_DET_PINS = "/sys/firmware/devicetree/base/pinctrl/headphone/hp-det/rockchip,pins"


def _find_hp_det_node():
    """找耳机检测脚的 sysfs 读数节点,找不到返回 None。
    `rockchip,pins` 是大端 u32 数组:[0]=bank、[1]=pin、[2]=function、[3]=配置节点 phandle;
    本 SoC 每组 gpio 的 base = bank*32 → 脚号 = bank*32 + pin。
    本机实测字节 `00000004 00000016 00000000 00000109` → bank=4、pin=22 → **gpio150**。
    (坑:第二项是裸的 22,不是 `(pin<<8)|func`;为防不同固件写法不一,两种都试)
    只读已经 export 好的节点(厂商程序开机就导出了),不去自己 export ——
    免得给系统留个副作用。实测:**0 = 耳机插着,1 = 拔出**。"""
    try:
        with open(HP_DET_PINS, "rb") as f:
            raw = f.read()
        if len(raw) < 8:
            return None
        base = int.from_bytes(raw[0:4], "big") * 32
        second = int.from_bytes(raw[4:8], "big")
        for cand in (second, second >> 8):
            node = "/sys/class/gpio/gpio%d/value" % (base + cand)
            if cand and os.path.exists(node):
                return node
    except OSError:
        pass
    return None


def _hp_det_in(node):
    """读检测脚判耳机在不在:True=插着 False=没插 None=读不到。
    注意极性(设备实测):电平 0 才代表插着。"""
    try:
        with open(node) as f:
            v = f.read().strip()
    except OSError:
        return None
    if v == "0":
        return True
    if v == "1":
        return False
    return None


# keymon 音量表的顶(实测 ALSA 控制本身 0-100,但 keymon 只写到 95)。
SYSVOL_CEIL = 95
# App 层(mpv)能给的音量上限,>100 那部分是增益,与 H700 同一口径。
VOL_APP_MAX = 130


def vol_percent(v, ceil=None):
    """把底层音量映射成给用户看的 0-100。
    用户只关心“现在多大一格”:最小 0 = 静音,最大一律显示 100,
    中间那几档本来听不出差别 —— 底下是系统 ALSA 0-95 还是 mpv 0-130
    都不必暴露出来,所以调用方要把自己的量程交给它。"""
    c = SYSVOL_CEIL if ceil is None else ceil
    return max(0, min(100, int(round(v * 100.0 / c))))


class App:
    def __init__(self, use_player=True):
        self.ui = graphic.get_ui()
        self.use_player = use_player and not config.OFFSCREEN
        self.settings = self._load_settings()
        I18n.set_lang(self.settings.get("lang_idx", 0))
        theme.apply(self.ui, self.settings.get("theme", 0))

        self.input = None
        if self.use_player:
            try:
                from ui import input as _input
                self.input = _input.InputManager(enabled=True)
            except Exception as e:
                print("[app] input init failed:", e)

        self.library = lib.Library()
        self.playlist = lib.Playlist()
        self.favs = self.library.load_favorites()

        # 状态
        self.screen = SCREEN_SPLASH
        # 启动落在播放页(用户要求)。state.json 里也存了 page,但那是退出时的
        # 现场,不拿来恢复 —— 不然上次留在设置页,下次一开就停在设置页。
        self.page = PAGE_PLAYER
        self.level = LEVEL_ROOT
        self.root_sel = 0
        self.song_sel = 0
        self.set_sel = 0
        self._set_off = 0
        # 焦点区域: list / ctrl(播放页控件栏) / nav(底部选页栏)
        # 用 list 而不是 _default_focus() 的 ctrl:这样刚启动时按一次 B 就能
        # 去音乐库选歌(ctrl 下第一下 B 只是从控件栏回到内容区);两种焦点下
        # A 都是播放/暂停,↓ 进控件栏,能力不丢。
        self.focus = "list"
        self.nav_sel = self.page     # 底部导航光标与当前页对齐
        self.ctrl_sel = 2
        self.panel = None         # 非空时显示弹层(使用说明 / 关于应用)
        self.guide_sel = 0        # 说明页当前选中的分区
        self.full_lyrics = False  # 全屏页的歌词层开关
        self._boot_t = 0.0
        self._blur_cache = None
        self.batch = batch.BatchFetcher()
        self.installer = installer.Installer()
        self._restart = False       # 改分辨率后置真,重启进程生效
        # 设置页层级:0=分组主页 1=组内设置项 2=某项的候选值列表
        self.set_tab = 0
        self.set_level = 0
        self.row_sel = 0
        self.opt_sel = 0
        if not config.OFFSCREEN:
            threading.Thread(target=self._thumb_loop, daemon=True).start()
        self.root_scroll = 0
        self.song_scroll = 0
        self.set_scroll = 0
        self.folder = None            # (name, key, [Song,...])
        self.song_lyrics = None
        self.song_cover = None
        self.lyric_state = "idle"    # idle/pending/found/none/off
        self._lyric_retry = False
        self._lyric_t = 0.0
        self._thumb_cache = {}       # 列表缩略图缓存 {(path,size): PIL|None}
        self._thumb_q = queue.Queue()
        self._thumb_lock = threading.Lock()
        self._f_pos = 0.0            # mpv 状态帧缓存(减少 IPC 往返)
        self._f_dur = 0.0
        self._f_t = 0.0
        self._last_pos = 0.0         # 播放停滞看门狗
        self._stall_t = 0.0
        self._stall_stage = 0
        self._ao_tries = 0           # 声卡被占时的重试计数
        self._ao_checked = False
        self._loaded_at = 0.0        # 上次加载曲目的时刻(防连环切歌)
        self._loaded = False         # 是否真的请求过播放(没请求就不能"重试加载")
        self._probe = None           # mpv 一次往返取回的属性快照
        self._probe_t = 0.0
        self._kick_at = 0.0          # 切歌后延迟做联网/元数据动作
        self._resume_pos = 0.0       # 断点续播位置(仅用于恢复的那首)
        self._resume_path = None     # 该位置属于哪首(防止用户选歌也被拉到中间)
        self._state_t = 0.0          # 定期保存播放状态
        self._exit_at = 0.0          # 音乐库首页连按两次退出的首次时刻
        self._fade_to = None         # 起播淡入的目标音量
        self._fade_t = 0.0
        self._vol_t = 0.0            # 音量看门狗上次核对时刻
        # 机身音量键在 MIYOO 上走的是系统 ALSA(见 _volume_key),这里缓存读数
        self._sysvol = None          # 上次读到的系统主音量
        self._sysvol_t = 0.0
        self._sysvol_pending = 0.0   # 按键后延迟读系统音量的时刻
        # 0 档电流声的对策状态(见 _fix_zero_output):通路 + 静音接管
        self._syspath = None         # 上次读到的 Playback Path(0=OFF 2=喇叭 3=耳机)
        self._last_path = 0          # 最后一次看到的"非 OFF"通路,恢复时写回它
        self._zero_fix = False       # 正在用"通路保持 + mpv 静音"代替系统的关通路
        self._path_t = 0.0           # 定期核对通路的时刻
        # 耳机检测脚(gpio150,0=插着):有它就不用猜 0 档该恢复成哪一路
        self._hpdet_node = _find_hp_det_node()
        self.cover_angle = 0
        self._slide_t = 0.0          # 切歌封面动画起始时刻(0 = 无动画)
        self._slide_dir = 1          # 1=下一曲(从右滑入) -1=上一曲(从左滑入)
        self._slide_old = None       # 动画期间的旧封面
        self._slide_go = 0           # 下次 _play_current 是否播动画(0 不播 / ±1 方向)
        self._arm_lift = 0.0         # 唱臂抬起程度:0=落在盘上 1=抬起(暂停时)
        self._rep_t = {}             # 长按左/键连续调进度:上次触发的时刻
        self._chrome_t = 0.0         # 全屏:最后一次按键时刻(控件自动收起用)
        self._chrome_hidden = False  # 全屏:控件是否已收起
        self.sim_pos = 0.0
        self.status_msg = ""
        self.status_until = 0.0
        self.scanning = False
        self._last_meta_path = None
        self._ev_total = 0
        self._hb_t = 0.0
        self._hb_log_t = 0.0     # 把 /tmp 心跳摘要镜像到正式日志的节奏
        self._pwr_chk = 0.0          # 闩锁自检节流
        self._lid_prev = None        # 上次读到的霍尔状态(None=还没读到)
        self._lid_down = 0.0         # 本次合盖的起始时刻(0=没在计时)
        self._pwr_warned = False     # 待机能力缺失只提示一次
        # 合盖熄屏(背光)专用状态,与待机那条路径的游标分开,互不干扰
        self._lid_seen = None        # 熄屏用的霍尔稳定值(True=合上)
        self._lid_t = 0.0            # 该状态持续的起始时刻
        self._hall_open = None       # 开盖基线(首次读到的值)
        self._bl_off = False         # 当前是否已被我们熄掉背光
        self._bl_saved = None        # 熄屏前的亮度
        self._trig_at = {}           # L2/R2 双击切歌的上一次按下时刻
        self._saved_state = {}
        self._no_input = bool(self.use_player and
                              (self.input is None or not self.input.device_path))
        # 顶栏状态栏缓存(避免每帧开 sysfs)
        self._bat_pct = None
        self._bat_chg = False
        self._bat_t = 0.0
        self._batst_t = 0.0
        self._net_up = None
        self._net_t = 0.0
        # 均衡器编辑页游标与备份(进入 level 3 时保存,按 B 取消时回滚)
        self.eq_band_sel = 4
        self._eq_backup = None
        # 音乐库搜索(屏上键盘)状态
        self.searching = False
        self.search_view = "kbd"     # kbd=键盘 / list=结果
        self.squery = ""
        self.sk_row = 0
        self.sk_col = 0
        self.search_results = []
        self.sres_sel = 0
        self.sres_scroll = 0
        # 恢复出厂二次确认
        self._reset_armed = False
        self._reset_at = 0.0

        self.player = None
        if self.use_player:
            from core.player import MpvPlayer
            self.player = MpvPlayer(config.MPV_SOCKET, self.settings.get("volume", 70))
            if not self.player.start(gapless=bool(self.settings.get("gapless", False))):
                self._toast("mpv 启动失败(音频设备被占用?)")
            else:
                # 把上次保存的均衡器曲线装回滤镜链(mpv 不记得 af)
                self._apply_eq()
                self._apply_zero_mute()

        self._restore_state()

    # ---------- 设置 / 状态持久化 ----------
    def _load_settings(self):
        try:
            with open(config.SETTINGS_FILE, "r", encoding="utf-8") as f:
                return json.load(f)
        except Exception:
            return {}

    def _save_settings(self):
        try:
            with open(config.SETTINGS_FILE, "w", encoding="utf-8") as f:
                json.dump(self.settings, f, ensure_ascii=False)
        except Exception:
            pass

    def _restore_state(self):
        try:
            with open(config.STATE_FILE, "r", encoding="utf-8") as f:
                self._saved_state = json.load(f)
        except Exception:
            self._saved_state = {}
        self.playlist.mode = self._saved_state.get("mode", lib.NORMAL)
        self.settings.setdefault("speed_idx", 2)
        self.settings.setdefault("hints", False)
        # 扫描视频与跳过异常时长互斥(旧版 settings.json 里可能两个都 true):
        # 冲突时保留“扫描视频”,这是用户要的默认行为(能扫到 mp4 来听)。
        self.settings.setdefault("scan_video", True)
        self.settings.setdefault("skip_abnormal", False)
        if self.settings["scan_video"] and self.settings["skip_abnormal"]:
            self.settings["skip_abnormal"] = False
            logger.log("旧设置冲突:扫描视频与跳过异常时长同开 → 保留扫描视频")
        # 均衡器:默认关,增益全 0,预设下标 0 = “关闭”。
        self.settings.setdefault("eq_enabled", False)
        self.settings.setdefault("eq_preset_idx", 0)
        g = self.settings.get("eq_gains")
        if not isinstance(g, list) or len(g) != eqmod.N_BANDS:
            self.settings["eq_gains"] = [0] * eqmod.N_BANDS
        else:
            self.settings["eq_gains"] = eqmod.normalize(g)

    def _save_state(self):
        """保存整个播放队列 + 当前索引(对齐原项目 PlayerStateManager
        把 playlist_ids 整体存 SharedPreferences 的做法)。
        只存单首会导致下次启动后队列变成 1 首,上下曲都切不了。"""
        cur = self.playlist.current()
        paths = [s.path for s in self.playlist.items]
        st = {"mode": self.playlist.mode, "page": self.page,
              "path": cur.path if cur else None, "pos": self._position(),
              "queue": paths, "qidx": self.playlist.index}
        try:
            with open(config.STATE_FILE, "w", encoding="utf-8") as f:
                json.dump(st, f, ensure_ascii=False)
        except Exception:
            pass

    def _toast(self, msg, dur=2.0):
        self.status_msg = tr(msg)
        self.status_until = time.time() + dur

    # ---------- 播放控制 ----------
    def _position(self):
        if self.player and self.player.alive():
            if time.time() - self._f_t < 0.4:
                return self._f_pos
            v = self.player.position()
            # 未起播时 mpv 空载返回 0,不能用它抹掉上次的断点位置;
            # 刚请求过带断点的 loadfile 时 seek 还没落地,那段时间的 0 也不是
            # 真位置(见 _accept_pos)。
            if self._accept_pos(v, time.time()):
                self._f_pos = v
            self._f_t = time.time()
            return self._f_pos
        return self.sim_pos

    def _accept_pos(self, v, now):
        """mpv 报回的位置要不要采信。两种 0 都不是真实位置:
          ① 根本没请求过播放(空载,mpv 回 0);
          ② 刚 loadfile 且请求了续播位置,要等 file-loaded 后才 seek,
             这 2.5s 窗口里报的 0 会把进度条闪回开头。
        以前 _tick() 里无条件用查询结果覆盖 _f_pos,就是“启动后进度条在 0”
        的真因(v0.1.8 只修了 _position() 这一边)。"""
        if v:
            return True
        return self._loaded and (now - self._loaded_at) >= 2.5

    def _duration(self):
        cur = self.playlist.current()
        if self.player and self.player.alive():
            if time.time() - self._f_t < 0.4 and self._f_dur:
                return self._f_dur
            d = self.player.duration()
            if d:
                self._f_dur = d
                return d
            if self._f_dur:
                return self._f_dur
        return cur.duration if cur else 0.0

    def play_song(self, song, songs=None, index=0):
        if songs is not None:
            self.playlist.set_list(songs, index)
        else:
            self.playlist.items = [song]
            self.playlist.index = 0
        self._slide_go = 1
        self._play_current()

    def _play_current(self, play=True):
        """装载并起播当前一首。play=False 用于“待机前是暂停”的唤醒重载:
        文件重新装好、位置对好、保持暂停,按播放键就能直接出声。"""
        cur = self.playlist.current()
        if not cur:
            return
        # 只有“就是上次恢复的那一首”才接着断点放;用户主动选歌必须从头开始。
        # (上一轮去掉了路径校验,导致在音乐库点歌也从中间开始播)
        if self._resume_pos > 3.0 and cur.path == self._resume_path:
            start = self._resume_pos
        else:
            start = 0.0
        self._resume_pos = 0.0
        self._resume_path = None
        logger.log("play: %s | %s | idx=%d/%d 起播位置 %.1fs" % (
            cur.title, cur.path, self.playlist.index + 1,
            len(self.playlist.items), start))
        # 切歌封面动画(对齐安卓 600ms):旧图淡出 + 新图按方向滑入。
        # _slide_go 由 next/prev/点歌 置位;唤醒重载、断点恢复不置位→不播。
        if self._slide_go:
            self._slide_old = self.song_cover
            self._slide_dir = 1 if self._slide_go > 0 else -1
            self._slide_t = time.time()
            self._slide_go = 0
        else:
            self._slide_t = 0.0
            self._slide_old = None
        self.song_cover = cvr.load_local(cur.path)
        self.song_lyrics = lyr.load_local(cur.path)
        # 占位句(“此歌曲为没有填词的纯音乐”)不算命中:回到 idle 显示“暂无歌词”。
        # 但 song_lyrics 仍是个真对象(`__bool__` 看 lines),`_kick_online` 就
        # 不会每听一次纯音乐又重新联网一次。
        self.lyric_state = "found" if (self.song_lyrics and
                                       self.song_lyrics.usable()) else "idle"
        self._lyric_retry = False
        self._last_meta_path = cur.path
        self._loaded_at = time.time()
        self._last_pos = 0.0
        self._stall_t = time.time()
        self._stall_stage = 0
        self._ao_tries = 0
        self._ao_checked = False
        self._loaded = True
        self._probe = None
        self._probe_t = 0.0
        self._f_pos = start          # 续播时进度条直接落在断点,不闪回 0
        self._f_dur = 0.0
        self._f_t = 0.0
        self._blur_cache = None
        if self.player and self.player.alive():
            target = int(self.settings.get("volume", 70))
            # 起播瞬间先压到 0,再在 FADE_IN 秒内爬回目标音量。
            # 即使采样率已经钉在 48k,hw_params 仍会重跑一次,开头几十毫秒
            # 可能还有残余瞬态,淡入把它听不见。
            if play and target > 0:
                self.player.set_volume(0, remember=False)
                self._fade_to = target
                self._fade_t = time.time()
            else:
                self._fade_to = None
                # 暂停态加载也要把音量钉回设置值(上一次淡入被打断时
                # mpv 会停在半程音量,用户体感就是“声音莫名变小”)
                self.player.set_volume(target)
            self.player.load(cur.path, play=play, start_at=start)
            if not play:
                # mpv 的 loadfile 默认起播,要显式按回去
                self.player.set_pause(True)
            # 丢掉上一首残留的事件(尤其是 loadfile replace 自己触发的
            # end-file reason=stop),不然下一帧会被当成"本首播完"
            self.player.pending_events = []
            self._apply_speed()
        else:
            self.sim_pos = start
        # 封面/标签/联网获取推到起播稳定之后再做:切歌瞬间正是最吃 CPU 的
        # 时候,挤在一起会让 mpv 音频线程饿死(表现为前几秒刺啦声)。
        self._kick_at = time.time() + KICK_DELAY
        self._save_state()

    def _apply_speed(self):
        if self.player and self.player.alive():
            self.player.set_speed(SPEEDS[self.settings.get("speed_idx", 2)])

    def _scan_video_on(self):
        """是否把视频文件也扫进曲库(听视频)。与“跳过异常时长”互斥,见 _apply_row。"""
        return bool(self.settings.get("scan_video", True))

    def _dur_abnormal(self, dur):
        """开了“跳过异常时长”且该时长落在区间外。
        时长未知(0)时不跳 —— 不然刚起播拿不到 duration 会把正常歌也拦下。
        批量获取走 core/batch.py,判据与这里同一个(config.ABNORMAL_*)。"""
        if not self._skip_abnormal_on():
            return False
        d = float(dur or 0)
        return bool(d) and (d < config.ABNORMAL_MIN or d > config.ABNORMAL_MAX)

    def _no_online(self, cur):
        """该不该完全不联网取歌词/封面。返回原因文字(空串 = 可以联网):
        视频文件一律不联网 —— 文件名多是动漫/影片标题,拿它去搜纯属白跑流量;
        异常时长要看“跳过异常时长歌曲”开关。批量获取走 core/batch.py 同一规则。"""
        if not cur:
            return "无当前曲目"
        if lib.is_video(cur.path):
            return "视频文件"
        if self._dur_abnormal(cur.duration):
            return "异常时长 %ds" % int(cur.duration or 0)
        return ""

    def _scan_now(self, target=None):
        """按当前设置做一次扫描:先同步两个开关,再扫。"""
        return self._sync_scan_flags(target).scan()

    def _skip_abnormal_on(self):
        """异常时长的文件不入库也不联网(<15s 或 >12min)。"""
        return bool(self.settings.get("skip_abnormal", False))

    def _sync_scan_flags(self, target=None):
        """把两个扫描开关写进 Library 实例(scan / list_dir 共用)。"""
        obj = target or self.library
        obj.with_video = self._scan_video_on()
        obj.skip_abnormal = self._skip_abnormal_on()
        return obj

    def _kick_online(self):
        cur = self.playlist.current()
        if not cur:
            return
        if self.settings.get("low_perf", False):
            return          # 低性能模式不做单曲在线获取(批量获取不受影响)
        if self.player and self.player.alive():
            try:
                md = self.player.metadata()
                if md.get("title"):
                    cur.title = md["title"]
                if md.get("artist"):
                    cur.artist = md["artist"]
                if md.get("album"):
                    cur.album = md["album"]
                d = self.player.duration()
                if d:
                    cur.duration = d
                cur.has_meta = True
                self.library.update_meta(cur)
            except Exception:
                pass
        why = self._no_online(cur)
        if why:
            # 以前只有批量获取会看这些条件,播放时照旧联网 —— 就是“不生效”的真相
            logger.log("%s → 跳过在线获取 %s" % (why, cur.title))
            return
        if self.song_cover is None and self.settings.get("online_cover", True):
            cvr.fetch_online(cur.path, cur.title, cur.artist, cur.album,
                             cb=lambda img: self._on_cover(img, cur.path),
                             settings=self.settings)
        if (not self.song_lyrics) and self.settings.get("online_lyrics", True):
            self._fetch_lyrics(cur, "play")

    def _fetch_lyrics(self, cur, reason=""):
        """发起一次后台歌词获取,并记录状态供界面提示。"""
        why = self._no_online(cur)
        if why:
            self.lyric_state = "none"
            logger.log("跳过歌词获取(%s) %s" % (why, cur.title))
            return
        self.lyric_state = "pending"
        self._lyric_t = time.time()
        logger.log("获取歌词(%s) %s / %s" % (reason, cur.title, cur.artist or "-"))
        lyr.fetch_online(cur.path, cur.title, cur.artist, cur.album,
                         cur.duration, cb=lambda ly: self._on_lyrics(ly, cur.path),
                         settings=self.settings)

    def _on_cover(self, img, path):
        cur = self.playlist.current()
        if img and cur and cur.path == path:
            self.song_cover = img

    def _on_lyrics(self, ly, path=None):
        """后台回调。结果必须还是当前这一首才认 —— 上一首的请求可能晚到
        (纯音乐没有本地歌词,必定发请求),不校验就会把上一首的词挂在当前
        歌上,实拍就是「切到纯音乐还在唱上一首的词」。和 _on_cover 同一判据。"""
        cur = self.playlist.current()
        if path and (not cur or cur.path != path):
            logger.log("丢弃过期歌词结果: %s" % os.path.basename(path))
            return
        if ly and ly.lines:
            self.song_lyrics = ly
            self.lyric_state = "found" if ly.usable() else "idle"
            if ly.usable():
                logger.log("歌词命中: %s(%d 行)" % (getattr(ly, "query", ""), len(ly.lines)))
            else:
                logger.log("歌词是纯音乐占位句,按无歌词显示: %s" % getattr(ly, "query", ""))
        else:
            self.lyric_state = "none"
            logger.log("歌词未命中")

    def toggle_play(self):
        if not self.playlist.current():
            songs = self._song_list()
            if songs:
                self.play_song(songs[0], songs, 0)
                self.page = PAGE_PLAYER
            return
        if self.player and self.player.alive():
            # 从 state.json 恢复后 mpv 还是空的(没开自动播放时),
            # 这时对空播放器切 pause 是没有任何反应的 —— 必须先把它起播。
            if not self._loaded or self.player.idle():
                self._play_current()
                return
            self.player.toggle()

    def next_track(self, auto=False):
        if self.playlist.current():
            self._save_state()
        if auto and self.playlist.mode == lib.REPEAT_ONE:
            self._seek(0)
            return
        if self.playlist.next(wrap=not auto):
            self._slide_go = 1
            self._play_current()
        else:
            self._toast("已到列表末尾")
            if self.player and self.player.alive():
                self.player.pause()

    def prev_track(self, direct=False):
        """direct=True:L2 双击门控已经确认过第二下,直接切歌,
        不再叠加"上一曲双击确认",否则两个双击逻辑会串成四次按键。"""
        if not direct:
            if self.settings.get("prev_double", False):
                # 对齐原项目 previousDoubleTap:单击只从头播放,双击才切上一曲
                now = time.time()
                first = (now - getattr(self, "_prev_at", 0.0)) > 1.2
                self._prev_at = now
                self._seek(0)
                if first:
                    self._toast("再按一次切上一曲", 1.2)
                    return
            else:
                if self._position() > 3:
                    self._seek(0)
                    return
        if self.playlist.prev():
            self._slide_go = -1
            self._play_current()

    def _ltrig(self, name):
        """L2/R2 切歌入口。"扳机双击切歌"(默认开)时第一下只提示,窗口内
        第二下才真切 —— MIYOO 的 L2/R2 是模拟扳机(ABS_Z/ABS_RZ 阈值判按下),
        握持、塞包里都容易压到,单击直接切歌很容易"没碰它就跳了"。
        关掉该设置则回到单击切歌。"""
        if name not in ("L2", "R2"):
            return
        if not self.settings.get("trig_double", True):
            self.prev_track() if name == "L2" else self.next_track()
            return
        now = time.time()
        if now - self._trig_at.get(name, 0.0) > TRIG_DBL_WINDOW:
            self._trig_at[name] = now
            # 整句当 key(不拼接),否则英文表永远查不到
            self._toast(tr("再按一次 L2 切上一曲") if name == "L2"
                        else tr("再按一次 R2 切下一曲"), 1.0)
            return
        self._trig_at[name] = 0.0
        self.prev_track(direct=True) if name == "L2" else self.next_track()

    def _mark_seek(self, pos=None):
        """任何 seek / 位置重置都从这里过:重排停滞看门狗的基线。
        ⚠ 必需。单曲循环的自动切歌走的是 `_seek(0)`(不经过 `_play_current`
        的重置),用户手动后退、点歌词跳转、上一曲也一样 —— 位置一回到前面,
        `_last_pos` 还停在旧位置,看门狗永远追不上,就会每 4s 升一级去
        “治疗”一首正常播放的歌:原地 seek 造成一次缓冲停顿,第三级整曲重载
        就是用户听到的“放歌突然自动停了 2 秒”(设备日志实证:
        停滞行的 pos 每步正好 +4.0s,说明歌一直在实时推进)。
        与 H700 版同步。"""
        now = time.time()
        self._last_pos = float(pos) if pos is not None else 0.0
        self._stall_t = now
        self._stall_stage = 0

    def _seek(self, sec):
        sec = float(max(0, sec))
        if self.player and self.player.alive():
            if not self._loaded or self.player.idle():
                # 没装载文件时 seek 是空操作,改成"从该位置起播"
                self._resume_pos = sec
                cur = self.playlist.current()
                self._resume_path = cur.path if cur else None
                self._play_current()
                return
            self.player.seek_to(sec)
            self._mark_seek(sec)
        else:
            self.sim_pos = sec
            self._mark_seek(sec)

    def seek_rel(self, delta):
        if self.player and self.player.alive():
            if not self._loaded or self.player.idle():
                cur = self.playlist.current()
                if not cur:
                    return
                self._resume_pos = max(0.0, self._position() + delta)
                self._resume_path = cur.path
                self._play_current()
                return
            self.player.seek_rel(delta)
        else:
            self.sim_pos = max(0, self.sim_pos + delta)

    def change_volume(self, delta):
        v = max(0, min(VOL_APP_MAX, self.settings.get("volume", 70) + delta))
        self.settings["volume"] = v
        self._fade_to = None          # 用户手动改音量,淡入让位
        # 先更新基线(mpv 已死时也要记),否则 mpv 重启会用旧音量
        if self.player:
            self.player.set_volume(v)
        if self.player and self.player.alive():
            if v == 0 and self.settings.get("vol_zero_pause", False):
                self.player.pause()
                self._toast("音量归零已暂停", 1.2)
                self._save_settings()      # 归零暂停这条路也要落盘
                return
        # 用 tr(fmt, arg) 而不是先拼串:英文表里的 key 是 `音量 %d%%`,
        # 拼好再丢给 tr() 就永远查不到了;数字同样归一化到 0-100。
        self._toast(tr("音量 %d%%", vol_percent(v, VOL_APP_MAX)), 1.2)
        self._save_settings()

    # ---- 机身音量键(MIYOO 与 H700 不同) ----
    SPK_CTRL_NAME = "SPK Volume"
    PATH_CTRL_NAME = "Playback Path"
    SYSVOL_DELAY = 0.25          # 等 keymon 把新值写进 ALSA 再读
    SYSVOL_TTL = 1.5             # 系统音量读数缓存时长
    PATH_POLL_T = 2.0            # 定期核对输出通路的间隔(低性能模式翻倍)
    PATH_OFF = 0                 # Playback Path 的 OFF(实测本机候选表第 0 项)
    PATH_SPEAKER = 2             # SPK
    PATH_HEADPHONE = 3           # HP

    def _volume_key(self, delta):
        """机身音量 +/−。
        MIYOO 实测:114/115 落在 event0(gpio-keys-polled),系统 keymon 同时读它
        并 `amixer cset numid=5` 改 ALSA 'SPK Volume' —— 声音已经在变了。我们再动
        mpv 音量就是两层一起跳、且提示数字与听感不符,所以这里**只跟随不叠加**:
        延迟读一次系统主音量并弹提示。"""
        self._sysvol = None           # 作废缓存,下一次读到的是新值
        self._sysvol_pending = time.time() + self.SYSVOL_DELAY
        # 注:这里**不能**抢在按键瞬间先写一次通路 —— keymon 几乎同时也会写,
        # 两次“关→开”切换就是用户听到的那两声刺啦。只留 0.25s 后的例行核对。

    def _read_mixer(self, force=False):
        """一次 `amixer contents` 同时读回系统音量与输出通路。
        合成一个调用是因为两者每次都要看(0 档判断需要 volume+path 两个数),
        跑一次 ~10ms。成功 True(结果在 _sysvol/_syspath),失败 False。"""
        now = time.time()
        if not force and self._sysvol is not None \
                and now - self._sysvol_t < self.SYSVOL_TTL:
            return True
        try:
            import subprocess
            out = subprocess.run(["amixer", "contents"], capture_output=True,
                                 text=True, timeout=3).stdout
        except Exception as e:
            logger.error("读 ALSA 状态失败", e)
            return False
        lines = out.splitlines()
        vol = path = None
        for i, ln in enumerate(lines):
            if not ln.startswith("numid="):
                continue
            if self.SPK_CTRL_NAME in ln or ln.startswith("numid=5,"):
                vol = _amixer_block_value(lines, i)
            elif self.PATH_CTRL_NAME in ln or ln.startswith("numid=2,"):
                path = _amixer_block_value(lines, i)
            if vol is not None and path is not None:
                break
        if vol is None:
            return False
        self._sysvol = max(0, min(100, vol))
        self._sysvol_t = now
        if path is not None:
            self._syspath = path
        return True

    def _sys_volume(self):
        """读 ALSA 主音量(0-100)。拿不到就返回 None,不编一个假数字。
        `amixer contents` 里一个控制长这样(实测本机 numid=5 就是它):
            numid=5,iface=MIXER,name='SPK Volume'
              ; type=INTEGER,access=rw------,values=1,min=0,max=100,step=0
              : values=95
        先按名字找,找不到再退回 numid=5。读数顺带把通路一起拿(见 _read_mixer)。"""
        return self._sysvol if self._read_mixer() else None

    def _amixer_set(self, name, value):
        """写 ALSA 控制(本机 root 可直接写)。按控制名写,不写死 numid
        (换固件编号可能变);越界值会被 amixer 静默截断到最大项,所以调用方
        必须只传已知合法的档位。"""
        try:
            import subprocess
            r = subprocess.run(["amixer", "cset", "name='%s'" % name, str(value)],
                               capture_output=True, text=True, timeout=3)
            return r.returncode == 0
        except Exception as e:
            logger.error("写 ALSA 控制失败", e)
            return False

    def _zero_target_path(self):
        """0 档该把通路恢复成哪一路。
        优先读耳机检测脚(本机 gpio150,插着=0)—— 比"上次通路"硬,因为它不受
        keymon 什么时候写的 OFF 影响;脚读不到才沿用最后一次非 OFF 的通路,
        连这个也没有(开机就是 0 档)就退成喇叭 —— 写错路的代价只是听一下音量键,比噪声轻。"""
        in_hp = _hp_det_in(self._hpdet_node) if self._hpdet_node else None
        if in_hp:
            return self.PATH_HEADPHONE, "检测脚=插着"
        if in_hp is False:
            return self.PATH_SPEAKER, "检测脚=拔出"
        return (self._last_path or self.PATH_SPEAKER), "沿用上次通路"

    def _fix_zero_output(self, vol):
        """0 档电流声的对策(只在插耳机时接管)。
        设备实测(6 组 A/B):机身音量按到 0 时 keymon 不是把增益压到 0,而是
        `amixer cset numid=2 0` 把 Playback Path 整个切成 OFF;通道一断,耳机那根线
        就浮空,喇叭开关/耳机开关都断掉照样响 —— 而播放器静音、停止推数据都治不了,
        只有"通路保持开着"才干净(所以必须靠静音来保证 0 档听不见)。
        但"开着通路"在外放侧有副作用(0 增益并不静音),所以插没插耳机由
        检测脚(_zero_target_path 里读)决定:没插 → 不接管,并交回系统的 OFF。"""
        if not self.use_player:
            return
        if vol is None or self._syspath is None:
            return
        if vol > 0:
            if self._syspath != self.PATH_OFF:
                self._last_path = self._syspath
            if self._zero_fix:
                self._zero_fix = False
                if self.player and self.player.alive():
                    self.player.set_mute(False)
                logger.log("离开 0 档 → 解除静音")
            return
        # 到这一步是 0 档。先看耳机在不在:**外放原本就是好的**(0 档真静音、无噪声),
        # 只有接耳机时“关通道”才会浮空出电流声 —— 所以没插耳机就不该接管,
        # 还要把之前接管留下的“通路开着”交回系统原本的 OFF(用户反馈的
        # “从 4% 按到 0% 音量往上跳”就是接管到外放路上漏出来的)。
        in_hp = _hp_det_in(self._hpdet_node) if self._hpdet_node else None
        if in_hp is False:
            if self._syspath != self.PATH_OFF:
                self._amixer_set(self.PATH_CTRL_NAME, self.PATH_OFF)
            if self._zero_fix:
                self._zero_fix = False
                if self.player and self.player.alive():
                    self.player.set_mute(False)
                logger.log("0 档且没插耳机 → 交回系统原本的静音")
            return
        # 0 档:通路必须开着,否则耳机出电流声。
        # 顺序重要:**先静音、再开通路**。反过来会漏出一小下声音 ——
        # 实测“通路开着 + SPK Volume=0”并不等于静音(用户反馈的
        # “从 4% 按到 0% 音量往上跳一下”就是这个漏出来的)。
        if not self._zero_fix:
            if self.player and self.player.alive() and not self.player.set_mute(True):
                logger.log("0 档:静音没写进去,本轮不动通路(否则会漏音)")
                return
            self._zero_fix = True
            logger.log("0 档 → 播放器静音 + 通路保持(消电流声)")
        if self._syspath == self.PATH_OFF:
            target, why = self._zero_target_path()
            if not self._amixer_set(self.PATH_CTRL_NAME, target):
                return
            logger.log("0 档:通路被系统关成 OFF 会出电流声 → 恢复为 %d(%s)" % (target, why))
        else:
            self._last_path = self._syspath

    def _apply_zero_mute(self):
        """mpv 是新进程时(启动/待机重启)把静音状态补回去。"""
        if self._zero_fix and self.player and self.player.alive():
            self.player.set_mute(True)

    def _watch_output(self, now):
        """定期核对输出通路。
        机身音量键只是 keymon 的一条路径:在启动器里改音量、待机前后被重置、
        或 App 错过按键时,0 档照样会出现,所以不能只在按键后读。"""
        if not self.use_player:
            return
        gap = self.PATH_POLL_T * (2 if self.settings.get("low_perf", False) else 1)
        if now - self._path_t < gap:
            return
        self._path_t = now
        if self._read_mixer(force=True):
            self._fix_zero_output(self._sysvol)

    def _watch_sys_volume(self, now):
        """按键后延迟一点再读系统音量,给 keymon 留出写 ALSA 的时间。
        显示走 `vol_percent()` —— keymon 的音量阶梯只写到 95,归一化后
        用户看到的就是 0(静音)到 100(最大),不需要知道底下是 ALSA 0-95。"""
        if not self._sysvol_pending or now < self._sysvol_pending:
            return
        self._sysvol_pending = 0.0
        v = self._sys_volume()
        if v is None:
            logger.log("系统音量读不到,本轮不弹提示")
            return
        self._toast(tr("音量 %d%%", vol_percent(v)), 1.2)
        # 同一批读数顺手把 0 档的通路/静音管好(不等下一个轮询周期)
        self._fix_zero_output(v)
        # “音量降到 0 自动暂停”这条设置对系统音量同样适用
        if v == 0 and self.settings.get("vol_zero_pause", False) \
                and self.player and self.player.alive():
            self.player.pause()
            self._toast("音量归零已暂停", 1.2)

    def cycle_mode(self):
        m = self.playlist.cycle_mode()
        self._toast(tr("播放模式:") + tr(lib.MODE_LABELS[m]), 1.5)
        self._save_state()

    def toggle_fav(self):
        cur = self.playlist.current()
        if not cur:
            return
        if cur.path in self.favs:
            self.favs.discard(cur.path)
            self._toast("取消收藏")
        else:
            self.favs.add(cur.path)
            self._toast("已收藏 ♥")
        self.library.save_favorites(self.favs)

    def _cycle_speed(self):
        i = (self.settings.get("speed_idx", 2) + 1) % len(SPEEDS)
        self.settings["speed_idx"] = i
        self._apply_speed()
        self._save_settings()
        self._toast("倍速 %s" % SPEED_NAMES[i], 1.5)

    # ---------- 音乐库数据 ----------
    def _groups(self):
        return self.library.folder_groups(
            favs=self.favs,
            min_songs=MIN_SONGS[self.settings.get("min_songs_idx", 0)],
            sort_key=self._sort_key())

    def _song_list(self):
        """当前列表页正在展示的歌曲。"""
        if self.page == PAGE_LIBRARY and self.level == LEVEL_FOLDER and self.folder:
            return self.folder[2]
        return self.library.songs

    def _current_song_index(self, songs):
        cur = self.playlist.current()
        if not cur:
            return 0
        for i, s in enumerate(songs):
            if s.path == cur.path:
                return i
        return 0

    # ---------- 排序 / 搜索 ----------
    def _sort_key(self):
        """当前排序方式对应的 key 函数(library 分组与本地列表共用)。"""
        idx = self.settings.get("sort_idx", 0) % len(SORT_KEYS)
        key = SORT_KEYS[idx]
        if key == "duration":
            return lambda s: (s.duration or 0.0)
        if key == "file":
            return lambda s: os.path.basename(s.path).lower()
        return lambda s: ((getattr(s, key, "") or "").lower())

    def _cycle_sort(self):
        """X 键:循环切换音乐库排序方式,并让当前文件夹列表按新序重排。"""
        idx = (self.settings.get("sort_idx", 0) + 1) % len(SORT_NAMES)
        self.settings["sort_idx"] = idx
        self._save_settings()
        if self.folder:
            cur = self.playlist.current()
            keep = cur.path if cur else None
            name, key, songs = self.folder
            songs = sorted(songs, key=self._sort_key())
            self.folder = (name, key, songs)
            if keep:
                for i, s in enumerate(songs):
                    if s.path == keep:
                        self.song_sel = i
                        break
        self._toast(tr("排序") + ": " + tr(SORT_NAMES[idx]), 1.5)
        logger.log("音乐库排序 -> %s" % SORT_NAMES[idx])

    def _enter_search(self):
        self.searching = True
        self.search_view = "kbd"
        self.squery = ""
        self.sk_row = 0
        self.sk_col = 0
        self.search_results = []
        self.sres_sel = 0
        self.sres_scroll = 0
        logger.log("进入音乐库搜索")

    def _exit_search(self):
        self.searching = False
        self.search_view = "kbd"
        self.squery = ""
        self.search_results = []

    def _match_tier(self, song, q):
        """返回匹配层级(越小越优先),不匹配返回 None。
        0 标题/文件名 · 1 首字母/首拼 · 2 歌手/专辑 · 3 其他(文件夹名)。"""
        title = (song.title or "").lower()
        fn = os.path.basename(song.path).lower()
        if q in title or q in fn:
            return 0
        if q in _initials(song.title or "") or q in _initials(os.path.basename(song.path)):
            return 1
        artist = (song.artist or "").lower()
        album = (song.album or "").lower()
        if (q in artist or q in album or
                q in _initials(song.artist or "") or q in _initials(song.album or "")):
            return 2
        if q in (song.folder_name or "").lower():
            return 3
        return None

    def _search(self):
        """分层搜索:标题/文件名 > 首字母/首拼 > 歌手/专辑 > 其他;
        同层内“从头匹配”优先,再按当前排序方式。"""
        q = self.squery.strip().lower()
        if not q:
            return []
        pairs = []
        for s in self.library.songs:
            tier = self._match_tier(s, q)
            if tier is None:
                continue
            title = (s.title or "").lower()
            fn = os.path.basename(s.path).lower()
            prefix = 0 if (title.startswith(q) or fn.startswith(q)
                           or _initials(s.title or "").startswith(q)) else 1
            pairs.append((tier, prefix, s))
        sk = self._sort_key()
        pairs.sort(key=lambda p: sk(p[2]))          # 次级:当前排序(稳定)
        pairs.sort(key=lambda p: (p[0], p[1]))       # 主级:层级 + 前缀
        return [p[2] for p in pairs]

    def _refresh_results(self):
        self.search_results = self._search()
        self.sres_sel = 0
        self.sres_scroll = 0
        self.search_view = "kbd"

    def _handle_search(self, events):
        for e in events:
            if e == "MENU":
                self._exit_search()
                return
            if self.search_view == "list":
                self._handle_search_list(e)
            else:
                self._handle_search_kbd(e)

    def _handle_search_kbd(self, e):
        rows = KEY_ROWS
        if e == "UP":
            self.sk_row = (self.sk_row - 1) % len(rows)
            self.sk_col = min(self.sk_col, len(rows[self.sk_row]) - 1)
        elif e == "DOWN":
            self.sk_row = (self.sk_row + 1) % len(rows)
            self.sk_col = min(self.sk_col, len(rows[self.sk_row]) - 1)
        elif e == "LEFT":
            self.sk_col = max(0, self.sk_col - 1)
        elif e == "RIGHT":
            self.sk_col = min(len(rows[self.sk_row]) - 1, self.sk_col + 1)
        elif e == "A":
            if len(self.squery) < 24:
                self.squery += rows[self.sk_row][self.sk_col]
                self._refresh_results()
        elif e == "B":
            if self.squery:
                self.squery = self.squery[:-1]
                self._refresh_results()
            else:
                self._exit_search()
        elif e == "X":
            self.squery = ""
            self._refresh_results()
        elif e in ("Y", "START"):
            if self.squery:
                self.search_view = "list"
                self.sres_sel = 0
                self.sres_scroll = 0

    def _handle_search_list(self, e):
        rows = self.search_results
        n = len(rows)
        page = self._page_rows(SONG_ROW_H)
        if e == "UP":
            self.sres_sel = max(0, self.sres_sel - 1)
        elif e == "DOWN":
            self.sres_sel = min(max(0, n - 1), self.sres_sel + 1)
        elif e == "LEFT":
            self.sres_sel = max(0, self.sres_sel - page)
        elif e == "RIGHT":
            self.sres_sel = min(max(0, n - 1), self.sres_sel + page)
        elif e == "A":
            if 0 <= self.sres_sel < n:
                self.play_song(rows[self.sres_sel], rows, self.sres_sel)
                self._exit_search()
                self.page = PAGE_PLAYER
        elif e in ("B", "Y", "START"):
            self.search_view = "kbd"

    # ---------- 主循环 ----------
    def run(self):
        try:
            os.remove("/tmp/mu_heartbeat.log")
        except OSError:
            pass
        self.screen = SCREEN_SPLASH
        t0 = time.time()
        while time.time() - t0 < 1.6:
            evs = self.input.drain() if self.input else []
            if evs:
                break
            self.render()
            time.sleep(0.05)
        self.screen = ""
        if not self.library.loaded:
            self._toast("扫描音乐中…", 6)
            self._scan_now()
        self._last_scan = time.time()
        logger.log("曲库就绪:%d 首 / %d 个文件夹" % (
            len(self.library.songs), len(self.library.folders)))
        self._resume_playlist()
        self._recover_backlight()
        self._apply_screen_blank()
        if self.installer.missing():
            # 缺 mpv 不阻断界面,但必须告诉用户去哪儿一键装
            logger.log("未检测到 mpv,播放会无声")
            self._toast("缺少媒体组件:设置→一键安装", 6)
        if self.settings.get("auto_play", False) and self.playlist.current():
            self._play_current()
            self.page = PAGE_PLAYER
            self.focus = "ctrl"
        last = time.time()
        boot = time.time()
        self._boot_t = boot
        while True:
            now = time.time()
            frame_t0 = now
            dt = now - last
            last = now
            self._tick(dt)
            events = self.input.drain() if self.input else []
            self._ev_total += len(events)
            try:
                self._handle(events)
            except Exception as e:
                logger.error("按键处理 %s" % (events,), e)
            try:
                # 合盖熄屏期间没人看画面,跳过绘制省电(异常计数照常清零)
                if not self._bl_off:
                    self.render()
                self._render_err = 0
            except Exception as e:
                # 绘图异常不能直接弄死进程(会连带把屏幕留在最后一帧),
                # 但必须记下来,连续 10 次则主动退出交回启动器。
                self._render_err = getattr(self, "_render_err", 0) + 1
                logger.error("渲染异常(%d/10)" % self._render_err, e)
                if self._render_err >= 10:
                    logger.log("连续渲染失败,主动退出")
                    self._should_exit = True
            if now - self._hb_t >= 1.0:
                self._hb_t = now
                try:
                    with open("/tmp/mu_heartbeat.log", "a") as hf:
                        hf.write("t=%.0f page=%d lvl=%d ev=%d dev=%s mpv=%s "
                                 "pos=%.1f dur=%.1f idx=%d/%d loaded=%d stall=%d\n" % (
                                     now - boot, self.page, self.level,
                                     self._ev_total,
                                     (self.input.device_path if self.input else None),
                                     (self.player.alive() if self.player else None),
                                     self._f_pos, self._f_dur,
                                     self.playlist.index + 1,
                                     len(self.playlist.items),
                                     int(bool(self._loaded)), self._stall_stage))
                        hf.flush()
                except Exception:
                    pass
            if now - self._hb_log_t >= 20.0:
                # 每 20s 把同一份摘要镜像进正式日志(与 H700 版同步)。
                # ⚠ 不能挂 `now - self._hb_t >= 1.0`:上面刚把它设成 now,
                # 恒为 False,第一版就是这么静默失效的。
                self._hb_log_t = now
                logger.log("HB pos=%.1f dur=%.1f idx=%d/%d mode=%d "
                           "loaded=%d stall=%d mpv=%s" % (
                               self._f_pos, self._f_dur,
                               self.playlist.index + 1, len(self.playlist.items),
                               self.playlist.mode, int(bool(self._loaded)),
                               self._stall_stage,
                               (self.player.alive() if self.player else None)))
            # 安全网:拿不到按键设备就尽快退出,避免全屏界面看起来像死机
            if self._no_input and (now - boot) > 8:
                logger.log("未拿到按键设备,安全退出")
                break
            if self._should_exit:
                break
            if self._restart:
                logger.log("重启以应用新分辨率")
                self._cleanup()
                try:
                    os.execv(sys.executable, [sys.executable] + sys.argv)
                except Exception as e:
                    logger.error("重启失败", e)
                    self._should_exit = True
                break
            # 帧预算:播放页渲染本身就要 50ms 上下,以前是“渲染完再固定 sleep 50ms”,
            # 帧周期变成 102ms → 实际只有 ~10fps,切歌动画与唱片旋转看着就是一顿一顿。
            # 改成“目标周期 - 本帧已耗时”,帧率贴着设备能力跑。
            budget = 0.12 if self.settings.get("low_perf", False) else 0.038
            left = budget - (time.time() - frame_t0)
            if left > 0:
                time.sleep(left)
        self._cleanup()

    _should_exit = False

    def _resume_playlist(self):
        """启动时按 state.json 恢复到上次的播放队列、索引与位置(不出声)。"""
        st = self._saved_state
        paths = st.get("queue") or []
        songs = [self.library.get(p) for p in paths]
        songs = [s for s in songs if s]
        if not songs:
            song = self.library.get(st.get("path"))
            if not song:
                return
            # 旧版本只存了单首:用所属文件夹把队列补齐
            songs = self.library.songs_in_folder(song.folder_path) or [song]
            if song not in songs:
                songs = [song] + songs
            idx = songs.index(song)
        else:
            idx = int(st.get("qidx") or 0)
            cur = st.get("path")
            if cur:
                for i, s in enumerate(songs):
                    if s.path == cur:
                        idx = i
                        break
        self.playlist.set_list(songs, max(0, min(idx, len(songs) - 1)))
        self._resume_pos = float(st.get("pos", 0) or 0)
        # 断点只属于 state 里记的那首(注意这里是路径字符串,不是 Song)
        self._resume_path = st.get("path")
        self.sim_pos = self._resume_pos
        self._f_pos = self._resume_pos   # 未起播时进度条也先显示上次的位置
        cur = self.playlist.current()
        if cur:
            self.song_cover = cvr.load_local(cur.path)
            self.song_lyrics = lyr.load_local(cur.path)
            self._last_meta_path = cur.path
        logger.log("队列恢复:%d 首 / 第 %d 首" % (len(songs), self.playlist.index + 1))

    def _relink_playlist(self):
        """后台重扫后 self.library 被整体替换,队列里拿的还是旧 Song 对象;
        按路径换成新对象,不让标签/时长停在快照上。"""
        if not self.playlist.items:
            return
        items = [self.library.get(s.path) or s for s in self.playlist.items]
        self.playlist.items = items

    def _repeat_seek(self, now):
        """长按左/右键连续快进快退。input.py 只在内核 repeat(value=2) 上发一次
        按下事件,`*_HOLD` 也只发一次 → 20 分钟的歌得按一百多下。
        只在播放页生效:音乐库的左右键是翻页,不能抢。"""
        inp = self.input
        if not inp or self.page != PAGE_PLAYER or self.screen:
            return
        for name, delta in (("LEFT", -10.0), ("RIGHT", 10.0)):
            if not inp.is_down(name):
                continue
            t0 = inp.down_at.get(name)
            if t0 is None or now - t0 < SEEK_HOLD_DELAY:
                continue
            if now - self._rep_t.get(name, 0.0) >= SEEK_REPEAT:
                self._rep_t[name] = now
                self.seek_rel(delta)

    def _tick(self, dt):
        now = time.time()
        # 睡眠定时器
        slp = SLEEP_MIN[self.settings.get("sleep_idx", 0)] if "sleep_idx" in self.settings else 0
        if slp and self._boot_t and (now - self._boot_t) > slp * 60:
            logger.log("睡眠定时到,退出")
            self._should_exit = True
        self._watch_power(now)
        self._repeat_seek(now)
        # 全屏无操作几秒后收起所有控件(纯看封面/歌词)
        if self.screen == SCREEN_FULL and not self._chrome_hidden \
                and now - self._chrome_t > CHROME_HIDE:
            self._chrome_hidden = True
        if self.player and self.player.alive():
            # 一次 IPC 往返取齐 time-pos/duration/pause/idle-active,比四个
            # 单独查询便宜,且能区分"查询超时"与"真的停在 0"。
            if now - self._probe_t >= 0.25:
                self._probe_t = now
                self._probe = self.player.probe()
            st = self._probe or {}
            paused = bool(st.get("pause"))
            pos = st.get("time-pos")
            dur = st.get("duration")
            if isinstance(pos, (int, float)) and self._accept_pos(pos, now):
                self._f_pos, self._f_t = float(pos), now
            if isinstance(dur, (int, float)) and dur:
                self._f_dur = float(dur)
            if not paused:
                # 刚加载的曲目给 2.5s 缓冲:mpv 的 duration/time-pos 尚未刷新时
                # 会误判为"已播完",导致一连串自动切歌
                self.player.drain_events()
                if now - self._loaded_at >= 2.5:
                    finished, why = self.player.is_finished(self._f_pos, self._f_dur)
                    self.player.pending_events = []
                    if finished and self.playlist.current():
                        logger.log("自动切歌(%s) pos=%.1f dur=%.1f idx=%d/%d" % (
                            why, self._f_pos, self._f_dur, self.playlist.index + 1,
                            len(self.playlist.items)))
                        self.next_track(auto=True)
                else:
                    self.player.pending_events = []
                self.cover_angle = (self.cover_angle + dt * VINYL_SPEED) % 360
            # 唱臂抬起/放下:播放=放下(0) 暂停=抬起(1),约 0.25s 过渡
            _tgt = 1.0 if paused else 0.0
            _stp = dt * 4.0
            if self._arm_lift < _tgt:
                self._arm_lift = min(_tgt, self._arm_lift + _stp)
            elif self._arm_lift > _tgt:
                self._arm_lift = max(_tgt, self._arm_lift - _stp)
            self._watch_stall(st, paused, now)
        self._watch_audio_ready(now)
        # 起播淡入:音量从 0 爬回目标值
        if self._fade_to is not None:
            k = (now - self._fade_t) / FADE_IN
            if self.player and self.player.alive():
                if k >= 1.0:
                    self.player.set_volume(int(self._fade_to))
                else:
                    self.player.set_volume(int(self._fade_to * k), remember=False)
            if k >= 1.0:
                self._fade_to = None
        self._watch_volume(now)
        self._watch_sys_volume(now)
        self._watch_output(now)
        # 切歌后推迟的联网/元数据动作(避开起播瞬间的 CPU 尖峰)
        if self._kick_at and now >= self._kick_at:
            self._kick_at = 0.0
            try:
                self._kick_online()
            except Exception as e:
                logger.error("元数据回填失败", e)
        # 定期保存队列与进度(对齐原项目每 2s 保存一次):
        # 崩溃/直接断电后下次也能回到同一首的相同位置。
        if self._loaded and self.playlist.current() and now - self._state_t > 10:
            self._state_t = now
            self._save_state()
        if not self.use_player:
            self.sim_pos += dt
        # 歌词获取超时保护
        if self.lyric_state == "pending" and now - self._lyric_t > 20:
            self.lyric_state = "none"
            logger.log("歌词获取超时")
        # 拿到真实时长后补试一次(时长能显著提升匹配率,刚播放时为 0)
        cur = self.playlist.current()
        if (cur and self.lyric_state == "none" and not self._lyric_retry
                and cur.duration and cur.duration > 1.0
                and self.settings.get("online_lyrics", True)
                and not self._no_online(cur)
                and not self.settings.get("low_perf", False)):
            self._lyric_retry = True
            self._fetch_lyrics(cur, "时长已知 %ds" % int(cur.duration))

    def _watch_audio_ready(self, now):
        """声卡被其它进程(如系统前端 dmenu)占用时,mpv 会
        "audio output initialization failed" 并立即结束该曲。
        判据必须是"mpv 手里已经没有文件了"(idle-active)而不是
        duration 取不到 —— 后者在 IPC 偶发超时时也会发,以前就是
        被这一点误判,在正常播放中途把曲子重新 loadfile,听起来就是
        刺啦一声 + 突然从头开始。"""
        cur = self.playlist.current()
        if not (self._loaded and cur and self.player and self.player.alive()):
            return
        if self._ao_checked or now - self._loaded_at < 4.0:
            return
        st = self._probe or {}
        if st.get("duration") or (st.get("time-pos") or 0) > 0:
            self._ao_checked = True          # 已经在正常走带
            return
        if not self.player.idle():
            # 文件还装载着(可能只是刚开始缓冲),不算声卡失败
            self._ao_checked = True
            return
        if self._ao_tries < 3:
            self._ao_tries += 1
            logger.log("无声卡输出(mp3 流已退出) → 第 %d 次重试" % self._ao_tries)
            self.player.load(cur.path, play=True)
            self._loaded_at = now
            self._probe = None
            self._probe_t = 0.0
        else:
            self._ao_checked = True
            self._toast("声卡被占用,无法出声", 3.5)
            logger.log("音频输出初始化失败,已放弃重试")

    def _alsa_state(self):
        """停滞升级时顺手看一眼声卡状态(与 H700 版同步)。只在升级时读一次。"""
        try:
            with open("/proc/asound/card0/pcm0p/sub0/status") as f:
                txt = f.read()
            for k in ("XRUN", "RUNNING", "DRAINING", "PREPARED", "SETUP",
                      "OPEN", "CLOSED"):
                if k in txt:
                    return k
            return "?"
        except Exception:
            return "n/a"

    def _watch_volume(self, now):
        """音量看门狗。用户反馈“音量自己变低”且难复现,
        而代码里能改音量的只有淡入与音量键两处,所以要么是被外部
        进程/系统改了,要么是某条异常路径把 mpv 留在了半程音量上。
        非淡入期每 2s 核对一次 mpv 实际音量与设置值,不一致就记日志
        并纠正 —— 日志就是下次排查的证据链。IPC 只读一个属性,0.4s 超时。"""
        if self._fade_to is not None or not self.use_player:
            return
        if not self._loaded or not (self.player and self.player.alive()):
            return
        if now - self._vol_t < 2.0:
            return
        self._vol_t = now
        want = int(self.settings.get("volume", 70))
        try:
            got = self.player.get_volume()
        except Exception as e:
            logger.error("音量核对失败", e)
            return
        if got != want:
            logger.log("音量偏差 %d != 设置 %d → 已纠正" % (got, want))
            self.player.set_volume(want)

    def _watch_stall(self, st, paused, now):
        """播放停滞看门狗。
        全志 audiocodec 上 mpv 会出现 "PCM 已停但 pause=False" 的假死,
        表现就是用户看到的"突然暂停"。位置不推进则逐级恢复。
        只有拿到有效快照才计时;拿不到就当作 IPC 抖动,不升级。"""
        if not self._loaded or not st or "pause" not in st:
            # 快照不完整(IPC 抖动)时不计时,否则会误判停滞把用户暂停的歌又放开
            return
        pos = st.get("time-pos")
        if paused or not isinstance(pos, (int, float)) \
                or now - self._loaded_at < 3.0:
            # 刚切歌的缓冲期内不判定(mp3 首帧解码需要时间)
            self._stall_t = now
            self._stall_stage = 0
            if isinstance(pos, (int, float)) and pos:
                self._last_pos = pos
            return
        if pos < self._last_pos - 1.0:
            # 位置倒退 = 循环/重载/用户后退,不是停滞。必须重排基线,
            # 否则会去“治疗”一首正常播放的歌(与 H700 版同步)。
            self._last_pos = pos
            self._stall_t = now
            self._stall_stage = 0
            return
        if pos > self._last_pos + 0.25:
            self._last_pos = pos
            self._stall_t = now
            self._stall_stage = 0
            return
        if now - self._stall_t < STALL_LIMIT:
            return
        cur = self.playlist.current()
        if not cur:
            return
        self._stall_t = now
        self._stall_stage += 1
        # 分级恢复。全志声卡那种“PCM 已停但 pause=False”的假死,日志证明
        # 只有 seek 能推动时间轴(unpause 根无效),所以第一级就直接 seek。
        if self._stall_stage == 1:
            if pos > 2.0:
                logger.log("播放停滞(pos=%.1f,alsa=%s,idle=%s) → seek 原位重建音频流" % (
                    pos, self._alsa_state(), st.get("idle-active")))
                self.player.seek_to(pos)
            else:
                logger.log("播放停滞(pos=%.1f,alsa=%s) → 重新置为播放" % (
                    pos, self._alsa_state()))
                self.player.set_pause(False)
        elif self._stall_stage == 2:
            logger.log("播放停滞未解(pos=%.1f,alsa=%s) → 解除暂停并回退 seek" % (
                pos, self._alsa_state()))
            self.player.set_pause(False)
            if pos > 2.5:
                self.player.seek_to(max(0.0, pos - 0.5))
        else:
            logger.log("播放停滞 → 重新加载本曲 pos=%.1f" % pos)
            self.player.load(cur.path, play=True, start_at=pos)
            self._stall_stage = 0
            self._loaded_at = now
            self._last_pos = pos
            self._probe = None
            self._probe_t = 0.0
            self._toast("已恢复播放", 1.5)

    def _cleanup(self):
        logger.log("cleanup: 保存状态并释放 mpv")
        self._save_state()
        self._save_settings()
        try:
            self._blank_off()              # 不要把背光留在熄屏态
        except Exception:
            pass
        try:
            self._apply_sleep_block(False)      # 不要把抑制锁留在系统里
        except Exception:
            pass
        if self.player:
            self.player.kill()
        if self.input:
            self.input.stop()
        self.ui.quit()

    # ---------- 按键分发 ----------
    def _switch_page(self, direction):
        self.page = (self.page + direction) % 3
        self.screen = ""
        self.focus = "ctrl" if self.page == PAGE_PLAYER else "list"
        if self.page == PAGE_SETTINGS:
            self.set_level = 0        # 进设置页总是从分组主页开始
        logger.log("page -> %s" % PAGE_LABELS[self.page])
        self._maybe_autoscan()
        self._save_state()

    def _scan_async(self):
        """后台重扫:避免 148 首的目录遍历+标签解析阻塞画面。"""
        if self.scanning:
            return
        self.scanning = True

        def worker():
            try:
                new = lib.Library()
                self._scan_now(new)
                self.library = new          # 整体替换,引用赋值是原子的
                self._relink_playlist()
                logger.log("后台扫描完成:%d 首 / %d 个文件夹" % (
                    len(new.songs), len(new.folders)))
            except Exception as e:
                logger.error("后台扫描失败", e)
            finally:
                self.scanning = False

        threading.Thread(target=worker, daemon=True).start()

    def _maybe_autoscan(self):
        """对应原项目 autoScanOnEnter:回到音乐库时按需重扫(最快 5 分钟一次)。"""
        if self.page != PAGE_LIBRARY or not self.settings.get("auto_scan", True):
            return
        now = time.time()
        if getattr(self, "_last_scan", 0) and now - self._last_scan < 300:
            return
        self._last_scan = now
        before = len(self.library.songs)
        self._scan_async()
        if before:
            logger.log("触发后台重扫(原 %d 首)" % before)

    def _enter_nav(self):
        self.focus = "nav"
        self.nav_sel = self.page

    def _default_focus(self):
        return "ctrl" if self.page == PAGE_PLAYER else "list"

    CTRL_SLOTS = ["mode", "prev", "play", "next", "heart"]

    def _handle_nav(self, events):
        """底部选页栏获得焦点时:←/→ 选页,A 进入,↑ 返回列表。"""
        for e in events:
            if e in ("LEFT",):
                self.nav_sel = (self.nav_sel - 1) % 3
            elif e in ("RIGHT",):
                self.nav_sel = (self.nav_sel + 1) % 3
            elif e == "UP":
                self.focus = self._default_focus()
            elif e == "DOWN":
                self.nav_sel = (self.nav_sel + 1) % 3
            elif e in ("A", "SELECT"):
                self.page = self.nav_sel
                self.screen = ""
                self.focus = self._default_focus()
                if self.nav_sel == PAGE_SETTINGS:
                    self.set_level = 0
                self._maybe_autoscan()
                self._save_state()
            elif e in ("B", "START", "MENU"):
                self.focus = self._default_focus()

    def _handle_ctrl(self, events):
        """播放页控件栏获得焦点时:←/→ 选按钮,A 执行,↑ 回内容区,↓ 到选页栏。"""
        n = len(self.CTRL_SLOTS)
        for e in events:
            if e == "LEFT":
                self.ctrl_sel = (self.ctrl_sel - 1) % n
            elif e == "RIGHT":
                self.ctrl_sel = (self.ctrl_sel + 1) % n
            elif e == "UP":
                self.focus = "list"
            elif e == "DOWN":
                self._enter_nav()
            elif e in ("A", "SELECT"):
                self._activate_ctrl(self.CTRL_SLOTS[self.ctrl_sel])
            elif e == "B":
                self.focus = "list"

    def _activate_ctrl(self, kind):
        if kind == "mode":
            self.cycle_mode()
        elif kind == "prev":
            self.prev_track()
        elif kind == "play":
            self.toggle_play()
        elif kind == "next":
            self.next_track()
        elif kind == "heart":
            self.toggle_fav()

    def _handle(self, events):
        if not events:
            return
        for e in events:
            logger.key(e)
        # 长按 MENU = 退出程序(SELECT/START 已占用为全屏/暂停)
        if "MENU_HOLD" in events:
            logger.log("长按 MENU 退出")
            self._should_exit = True
            return
        if "L1" in events and "R1" in events:      # 同按 = 播放/暂停
            self.toggle_play()
            return
        if "VOL_UP" in events:
            self._volume_key(5)
        if "VOL_DOWN" in events:
            self._volume_key(-5)
        if self.screen == SCREEN_SPLASH:
            return
        # 全屏沉浸模式:控件收起后,任意按键只负责把它们唤回来,不执行功能。
        # 有按键就把计时归零,否则几秒后又会收起。
        if self.screen == SCREEN_FULL and events:
            self._chrome_t = time.time()
            if self._chrome_hidden:
                self._chrome_hidden = False
                return
        # 音乐库搜索是模态全屏:进入后所有按键交给搜索处理(音量键已在上面处理)
        if self.searching:
            self._handle_search(events)
            return
        # 均衡器逐段编辑页(level 3)独占按键 —— 否则 X/Y 会先被全局
        # 处理成红心/模式,到不了 _handle_eq_editor。音量键已在上面处理。
        if self.page == PAGE_SETTINGS and self.set_level == 3:
            self._handle_eq_editor(events)
            return
        # ---- 全局按键(用户定义,所有页面一致) ----
        # L1/R1 切页 · L2/R2 切歌 · X 红心 · Y 播放模式 · START 暂停 · SELECT 全屏
        rest = list(events)
        if "START" in rest:
            self.toggle_play()
            rest.remove("START")
        if "X" in rest:
            # 音乐库:X 改为切换排序方式(收藏仍可在播放页 X / 控件栏心形)
            if self.page == PAGE_LIBRARY and self.screen != SCREEN_FULL:
                self._cycle_sort()
            else:
                self.toggle_fav()
            rest.remove("X")
        if "Y" in rest:
            # 音乐库:Y 改为进入搜索(播放模式仍可用 MENU 或播放页 Y)
            if self.page == PAGE_LIBRARY and self.screen != SCREEN_FULL:
                self._enter_search()
            else:
                self.cycle_mode()
            rest.remove("Y")
        if "L2" in rest:
            self._ltrig("L2")
            rest.remove("L2")
        if "R2" in rest:
            self._ltrig("R2")
            rest.remove("R2")
        if "SELECT" in rest:
            if self.screen == SCREEN_FULL:
                self.screen = ""
                self.full_lyrics = False
                self.focus = "ctrl"
            elif self.playlist.current():
                self.page = PAGE_PLAYER
                self.screen = SCREEN_FULL
                # 全屏默认就带歌词层(以前进来只有封面,要再按 MENU 才有词)
                self.full_lyrics = True
                self._chrome_t = time.time()
                self._chrome_hidden = False
                logger.log("SELECT -> 全屏")
            rest.remove("SELECT")
        if "L1" in rest:
            self._switch_page(-1)
            return
        if "R1" in rest:
            self._switch_page(1)
            return
        if self.screen == SCREEN_FULL:
            self._handle_full(rest)
            return
        # 弹层(使用说明 / 关于应用)
        if self.panel:
            guide = self.panel.get("kind") == "guide"
            for e in rest:
                if guide and e == "UP":
                    self.guide_sel = max(0, self.guide_sel - 1)
                elif guide and e in ("DOWN", "A"):
                    n = len(self.panel.get("sections") or [])
                    self.guide_sel = min(max(0, n - 1), self.guide_sel + 1)
                elif e in ("B", "MENU"):
                    self.panel = None
                    self.guide_sel = 0
                    break
            return
        if self.focus == "nav":
            self._handle_nav(rest)
            return
        if self.focus == "ctrl":
            self._handle_ctrl(rest)
            return
        if self.page == PAGE_LIBRARY:
            self._handle_library(rest)
        elif self.page == PAGE_PLAYER:
            self._handle_player(rest)
        elif self.page == PAGE_SETTINGS:
            self._handle_settings(rest)

    def _handle_full(self, events):
        """全屏页:MENU 切换封面层/歌词层,←→ 快进退,↑↓ 切歌,B/A 退出或暂停。"""
        for e in events:
            if e == "B":
                self.screen = ""
                self.full_lyrics = False
                self.focus = "ctrl"
            elif e == "A":
                self.toggle_play()
            elif e == "MENU":
                self.full_lyrics = not self.full_lyrics
            elif e == "UP":
                self.prev_track()
            elif e == "DOWN":
                self.next_track()
            elif e == "LEFT":
                self.seek_rel(-10)
            elif e == "RIGHT":
                self.seek_rel(10)

    def _hint_h(self):
        return HINT_H if self.settings.get("hints", False) else 0

    def _hint_off(self):
        """顶部预留高度。按键提示开启时画按键说明,关闭时自动画状态栏
        (时间/电量/网络) —— 两者共用同一条 HINT_H=20px,所以恒占位。"""
        return HINT_H

    # ---- 顶栏状态栏数据源 ----
    def _read_battery(self):
        """顶栏电量 + 充电标志。容量按 `_BAT_TTL` 缓存,但 status 必须
        单独按 `_BATST_TTL` 轮询 —— 两者共用一个时间戳时,插拔充电器
        最长要 20s 才在顶栏反映出来。返回电量 int 或 None。"""
        now = time.time()
        need_pct = self._bat_pct is None or now - self._bat_t >= _BAT_TTL
        need_st = now - self._batst_t >= _BATST_TTL
        if not need_pct and not need_st:
            return self._bat_pct
        if need_pct:
            try:
                with open(BAT_PATH, "r") as f:
                    self._bat_pct = max(0, min(100, int(f.read().strip())))
            except Exception:
                self._bat_pct = None
            self._bat_t = now
        if need_st:
            self._bat_chg = self._read_charging()
            self._batst_t = now
        return self._bat_pct

    @staticmethod
    def _read_charging():
        """是否在充电。以 ac/online / usb/online 为准(即插即变):
        任一为 1 → 充电;两个 online 节点能读到且都为 0 → 未充电。
        ⚠ online 能读到时不能再回退 battery/status —— 满电拔充电器后
        rk817 的 status 会滞留 "Full" 一段时间,回退会把拔了电误报成
        还在充电。只有 online 都缺失/读不到时才回退 status。同样
        不能写 `"chargin" in st`(Discharging 含 chargin,会误报)。"""
        online_seen = False
        for node in (AC_ONLINE, USB_ONLINE):
            try:
                with open(node, "r") as f:
                    v = f.read().strip()
            except OSError:
                continue
            online_seen = True
            if v == "1":
                return True
        if online_seen:
            return False
        try:
            with open(BAT_STATUS, "r") as f:
                st = f.read().strip().lower()
            return st in ("charging", "full")
        except OSError:
            return False

    def _read_net(self):
        """看 /proc/net/route 里是否有默认路由(比 operstate 靠谱,接了 SSID
        但没分到 IP 的情况不会误报)。缓存 _NET_TTL 秒。"""
        now = time.time()
        if self._net_up is not None and now - self._net_t < _NET_TTL:
            return self._net_up
        ok = False
        try:
            with open(NET_ROUTE_TABLE, "r") as f:
                for line in f.readlines()[1:]:
                    cols = line.split()
                    # 列: Iface Destination Gateway Flags RefCnt Use Metric ...
                    # Destination == 00000000 即默认路由
                    if len(cols) >= 2 and cols[1] == "00000000":
                        ok = True
                        break
        except Exception:
            # 退一步:wlan0 operstate
            try:
                with open(NET_IFACE_STATE, "r") as f:
                    ok = f.read().strip() == "up"
            except Exception:
                ok = False
        self._net_up = ok
        self._net_t = now
        return ok

    def _render_top_strip(self):
        """顶部 20px 的统一入口:优先按键提示,否则自动画顶栏状态栏。
        (用户要求:关掉按键提示后那一行就该看到时间/电量/网络)"""
        if self.settings.get("hints", False):
            self._render_hints()
            return
        self._render_status_bar()

    def _render_status_bar(self):
        """左上时间、右上网络柱+百分比+电池。与 _render_hints 互斥,弹层时也不画。
        用户反馈:时间/网络/电池都要大一点;网络柱 5 段、从左到右由矮到高。"""
        if self.panel:
            return
        ui = self.ui
        w = ui.screen_width
        col = ui.tint(ui.fg, 0.75)
        cy = HINT_H // 2 + 1
        # 左:时间 HH:MM
        ui.text((14, cy), time.strftime("%H:%M"), size=18, color=col, anchor="lm")
        # 右:从右往左依次是 电池、百分比、网络柱
        rx = w - 14
        pct = self._read_battery()
        bw, bh = 28, 15
        bx = rx - bw
        by = cy - bh // 2
        ui.rect_r([bx, by, bx + bw, by + bh], 3, outline=col, width=2)
        # 正极小凸起
        ui.rect([bx + bw + 2, cy - 3, bx + bw + 5, cy + 3], fill=col)
        if pct is not None:
            inner_w = bw - 6
            fill_w = max(2, int(inner_w * pct / 100))
            if self._bat_chg:
                fill_col = ui.accent
            elif pct <= 15:
                fill_col = "#e57373"
            else:
                fill_col = col
            ui.rect([bx + 3, by + 3, bx + 3 + fill_w, by + bh - 3], fill=fill_col)
            lbl = "%d%%" % pct
            lw = ui.measure(lbl, 17)
            ui.text((bx - 7, cy), lbl, size=17, color=col, anchor="rm")
            rx = bx - 7 - lw - 12
        else:
            rx = bx - 12
        # 网络:5 根信号柱,底对齐,从左到右由矮到高;未连时全部淡色
        net = self._read_net()
        n = 5
        base = by + bh
        bar_w, gap = 4, 3
        step = bar_w + gap
        total_w = n * step - gap
        left = rx - total_w
        max_h = bh + 3
        for i in range(n):
            hh = max(3, int(round(max_h * (i + 1) / float(n))))
            bxx = left + i * step
            c = col if net else ui.tint(ui.fg, 0.22)
            ui.rect([bxx, base - hh, bxx + bar_w, base], fill=c)

    def _apply_eq(self):
        """把当前 settings 中的 eq_enabled/eq_gains 装到 mpv 的 af 链上。
        mpv 不在线则忽略(下次 _play_current 起播后会再来)。"""
        if not (self.player and self.player.alive()):
            return
        gains = self.settings.get("eq_gains", [0] * eqmod.N_BANDS)
        enabled = bool(self.settings.get("eq_enabled", False))
        chain = eqmod.build_chain(gains, 48000, enabled)
        try:
            ok = self.player.apply_equalizer(chain)
        except Exception as e:
            logger.log("EQ 下发异常:%r" % e)
            return
        if not ok:
            logger.log("EQ 下发失败(mpv 拒绝 set_property af)")
            return
        if enabled and any(int(v) != 0 for v in gains):
            logger.log("EQ 已应用:%s" % ",".join(str(int(v)) for v in gains))

    def _chrome_top(self):
        return self._hint_off() + TOPBAR_H

    def _page_rows(self, row_h=ROW_H):
        h = self.ui.screen_height
        return max(3, int(h - self._chrome_top() - NAV_H - 14) // row_h)

    def _handle_library(self, events):
        if self.level == LEVEL_ROOT:
            items = self._groups()
            n = len(items)
            page = self._page_rows(ROW_H)
            for e in events:
                if e == "UP":
                    self.root_sel = max(0, self.root_sel - 1)
                elif e == "DOWN":
                    if self.root_sel >= n - 1:
                        self._enter_nav()
                    else:
                        self.root_sel += 1
                elif e == "LEFT":
                    self.root_sel = max(0, self.root_sel - page)
                elif e == "RIGHT":
                    self.root_sel = min(max(0, n - 1), self.root_sel + page)
                elif e == "A":
                    if 0 <= self.root_sel < n:
                        self.folder = items[self.root_sel]
                        self.level = LEVEL_FOLDER
                        self.song_sel = self._current_song_index(self.folder[2])
                elif e == "B":
                    self._exit_request()
                elif e == "START":
                    self.page = PAGE_PLAYER
                elif e == "MENU":
                    self.cycle_mode()
            return

        songs = self.folder[2] if self.folder else []
        n = len(songs)
        rows = self._page_rows(SONG_ROW_H)
        for e in events:
            if e == "UP":
                self.song_sel = max(0, self.song_sel - 1)
            elif e == "DOWN":
                if self.song_sel >= n - 1:
                    self._enter_nav()
                else:
                    self.song_sel += 1
            elif e == "LEFT":
                self.song_sel = max(0, self.song_sel - rows)
            elif e == "RIGHT":
                self.song_sel = min(max(0, n - 1), self.song_sel + rows)
            elif e == "A":
                if 0 <= self.song_sel < n:
                    self.play_song(songs[self.song_sel], songs, self.song_sel)
                    self.page = PAGE_PLAYER
            elif e == "B":
                self.level = LEVEL_ROOT
            elif e == "START":
                self.page = PAGE_PLAYER
            elif e == "MENU":
                self.cycle_mode()

    def _exit_request(self):
        """音乐库首页退出要连按两次:那里没有"上一层",单键直接退
        很容易被当成返回误触。跟"上一曲双击确认"一个路子。"""
        now = time.time()
        if getattr(self, "_exit_at", 0.0) and now - self._exit_at <= 2.0:
            self._exit_at = 0.0
            self._should_exit = True
            return
        self._exit_at = now
        self._toast("再按一次 B 退出程序", 2.0)

    def _handle_player(self, events):
        for e in events:
            if e == "B":
                self.page = PAGE_LIBRARY
                self.focus = "list"
            elif e == "A":
                self.toggle_play()
            elif e == "UP":
                self.prev_track()
            elif e == "DOWN":
                self.focus = "ctrl"          # 下键进入底部控件栏
            elif e == "LEFT":
                self.seek_rel(-10)
            elif e == "RIGHT":
                self.seek_rel(10)
            elif e == "START":
                self.screen = SCREEN_FULL
            elif e == "MENU":
                self.cycle_mode()
            elif e == "L2":
                self.toggle_fav()
            elif e == "R2":
                self._cycle_speed()

    def _handle_settings(self, events):
        """设置页按键(重做):
        左/右 = 整页快速翻页,不再顺手改具体参数(容易误操作);
        A = 执行/进入下一层,B = 返回上一层。
        层级:0 分组主页 → 1 组内项 → 2 候选值 → 3 均衡器逐段编辑。"""
        if self.set_level == 3:
            self._handle_eq_editor(events)
            return
        if self.set_level == 2:
            self._handle_set_options(events)
            return
        if self.set_level == 0:
            groups = self._setting_groups()
            n = len(groups)
            if not n:
                return
            page = self._list_page(GROUP_ROW_H + SET_GAP, nav_top=False)
            for e in events:
                if e == "UP":
                    self.set_sel = max(0, self.set_sel - 1)
                elif e == "DOWN":
                    if self.set_sel >= n - 1:
                        self._enter_nav()
                    else:
                        self.set_sel += 1
                elif e == "LEFT":
                    self.set_sel = max(0, self.set_sel - page)
                elif e == "RIGHT":
                    self.set_sel = min(n - 1, self.set_sel + page)
                elif e == "A":
                    g = groups[max(0, min(self.set_sel, n - 1))]
                    if g.get("kind") == "action":
                        # 主页末项“退出程序”:直接执行,不往下钻
                        self._apply_row(g)
                        return
                    self.set_tab = max(0, min(self.set_sel, n - 1))
                    self.set_level = 1
                    self.row_sel = 0
                    logger.log("设置 -> %s" % g["label"])
                elif e in ("B", "LEFT_HOLD"):
                    # 用户要求:退出设置后落在播放页,而不是音乐库
                    self.page = PAGE_PLAYER
                    self.screen = ""
                    self.focus = "ctrl"
                    self.set_level = 0
                    logger.log("退出设置 -> 播放页")
                    self._save_state()
                elif e == "START":
                    self.page = PAGE_PLAYER
            return
        rows = self._settings_rows()
        n = len(rows)
        if not n:
            self.set_level = 0
            return
        page = self._list_page(SET_ROW_H + SET_GAP)
        for e in events:
            if e == "UP":
                self.row_sel = max(0, self.row_sel - 1)
            elif e == "DOWN":
                # 分组的项列表里不跳到底部导航(用户报的同类 bug:嵌套菜单
                # 按上下会把外层焦点带走);滚到底就停住,B 才是出路
                self.row_sel = min(n - 1, self.row_sel + 1)
            elif e == "LEFT":
                self.row_sel = max(0, self.row_sel - page)
            elif e == "RIGHT":
                self.row_sel = min(n - 1, self.row_sel + page)
            elif e == "A":
                self._apply_row(rows[min(self.row_sel, n - 1)])
            elif e == "B":
                self.set_level = 0
                self.set_sel = max(0, min(self.set_tab, len(self._setting_groups()) - 1))
            elif e == "START":
                self.page = PAGE_PLAYER

    def _handle_set_options(self, events):
        rows = self._settings_rows()
        if not rows:
            self.set_level = 0
            return
        r = rows[min(self.row_sel, len(rows) - 1)]
        n = self._opt_count(r)
        if not n:
            self.set_level = 1
            return
        page = self._list_page(OPT_ROW_H + SET_GAP)
        multi = r["kind"] == "flags"
        for e in events:
            if e == "UP":
                self.opt_sel = max(0, self.opt_sel - 1)
            elif e == "DOWN":
                self.opt_sel = min(n - 1, self.opt_sel + 1)
            elif e == "LEFT":
                self.opt_sel = max(0, self.opt_sel - page)
            elif e == "RIGHT":
                self.opt_sel = min(n - 1, self.opt_sel + page)
            elif e == "A":
                self._opt_apply(r)
                if not multi:
                    self.set_level = 1     # 单选选定即返回多选需要赖在页上
            elif e == "B":
                self.set_level = 1

    def _handle_eq_editor(self, events):
        """设置页 level 3 = 10 段增益逐段编辑。
        ↑↓ 选频段 · ←→ ±1 dB · L1/R1 仍会切页(不干预)
        X 当前段归零 · Y 全部归零 · A 应用并回上一级 · B 取消回滚"""
        gains = eqmod.normalize(self.settings.get("eq_gains") or
                                [0] * eqmod.N_BANDS)
        sel = max(0, min(eqmod.N_BANDS - 1, self.eq_band_sel))
        dirty = False
        for e in events:
            if e == "UP":
                sel = max(0, sel - 1)
            elif e == "DOWN":
                sel = min(eqmod.N_BANDS - 1, sel + 1)
            elif e == "LEFT":
                v = eqmod.clamp(gains[sel] - 1)
                if v != gains[sel]:
                    gains[sel] = v; dirty = True
            elif e == "RIGHT":
                v = eqmod.clamp(gains[sel] + 1)
                if v != gains[sel]:
                    gains[sel] = v; dirty = True
            elif e == "X":
                if gains[sel] != 0:
                    gains[sel] = 0; dirty = True
            elif e == "Y":
                if any(gains):
                    gains = [0] * eqmod.N_BANDS; dirty = True
            elif e == "A":
                self.settings["eq_gains"] = gains
                self.settings["eq_enabled"] = any(v != 0 for v in gains)
                m = eqmod.match_preset(gains)
                self.settings["eq_preset_idx"] = (
                    m if m is not None else eqmod.CUSTOM_IDX)
                self._eq_backup = None
                self._apply_eq()
                self._save_settings()
                logger.log("均衡器保存:%s" % ",".join(str(int(v)) for v in gains))
                self.set_level = 1
                return
            elif e == "B":
                # 取消:回滚到进入编辑页前的增益(不写盘也不下发 mpv)
                if self._eq_backup is not None:
                    self.settings["eq_gains"] = eqmod.normalize(self._eq_backup)
                self._eq_backup = None
                self.set_level = 1
                return
        self.eq_band_sel = sel
        if dirty:
            # 实时写进 settings 但不落盘也不下发,以便回页时看到新曲线;
            # 真正应用靠 A。B 会回滚到 _eq_backup。
            self.settings["eq_gains"] = gains

    @staticmethod
    def _list_view(n, sel, page):
        """分页式滚动:一屏就是一页,翻页不会半行外露。"""
        start = (max(0, sel) // max(1, page)) * max(1, page)
        return start, min(n, start + max(1, page))

    def _apply_screen_blank(self):
        """“播放时不休眠”开关。

        两件事一起做:
          1. setterm 控屏幕自动息屏
          2. 上/下两道“别待机”闸门(见 _apply_sleep_block)
        开启:合盖也继续播放;关闭:由 _watch_power 读到合盖后主动请厂商待机。
        (启动器 dmenu.bin 在 App 前台时是退出的,没人替我们检测盒盖)"""
        on = bool(self.settings.get("keep_screen_on", True))
        if not on:
            self._blank_off()          # 不再常亮 → 背光先还给用户,待机交给 keymon
        args = "-blank 0 -powerdown 0" if on else "-blank 10 -powerdown 20"
        try:
            import subprocess
            subprocess.Popen("setterm %s > /dev/tty0 2>/dev/null" % args,
                             shell=True,
                             stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        except Exception:
            pass
        self._apply_sleep_block(on)

    def _apply_sleep_block(self, block):
        """MIYOO 防休眠: 只需 touch/rm /tmp/stay_awake。
        keymon 检测该文件存在就跳过 `echo mem > /sys/power/state`。
        Buildroot 无 systemd,不需要 inhibit 锁。"""
        if block:
            self._pwr_take()
            return True
        self._pwr_drop()
        return False

    def _pwr_take(self):
        """MIYOO: touch /tmp/stay_awake 即可防休眠。幂等。"""
        want = str(os.getpid())
        try:
            with open(PWR_LOCK) as f:
                cur = f.read().strip()
            if cur == want:
                return False
        except OSError:
            pass
        try:
            with open(PWR_LOCK, "w") as f:
                f.write(want)
            logger.log("已创建 %s(防休眠)" % PWR_LOCK)
            return True
        except OSError as e:
            logger.log("写 %s 失败:%r" % (PWR_LOCK, e))
            return False

    def _pwr_drop(self):
        """MIYOO: rm /tmp/stay_awake 让 keymon 可以正常待机。"""
        try:
            os.remove(PWR_LOCK)
            logger.log("已删除 %s,合盖可待机" % PWR_LOCK)
        except OSError:
            pass

    def _hall_closed(self):
        """读霍尔节点。返回 True=合上 / False=打开 / None=读不到。
        不假设极性:首次读到当作"开盖"基线(App 启动时必定开盖,否则
        没人看得到界面),之后值偏离基线就算合盖。"""
        try:
            with open(HALL_NODE) as f:
                v = f.read().strip()
        except OSError:
            return None
        if v not in ("0", "1"):
            return None
        if self._hall_open is None:
            self._hall_open = v
            logger.log("霍尔基线(开盖)=%s @ %s" % (v, HALL_NODE))
        return v != self._hall_open

    # ---------- 合盖熄屏(常亮模式下的背光省电) ----------
    def _read_bl(self):
        if not BL_NODE:
            return None
        try:
            with open(BL_NODE) as f:
                return int(f.read().strip())
        except Exception:
            return None

    def _write_bl(self, v):
        if not BL_NODE:
            return False
        try:
            with open(BL_NODE, "w") as f:
                f.write(str(int(v)))
            return True
        except Exception as e:
            logger.error("写背光 %s=%s 失败" % (BL_NODE, v), e)
            return False

    def _disp_call(self, num, level=0):
        """给 /dev/disp 发一条亮度 ioctl。返回 (是否成功, 返回码)。
        缓冲区给足 64 个 unsigned long(给小了会越界读 → EPERM/EFAULT)。"""
        if not DISP_DEV:
            return False, None
        try:
            import ctypes
            fd = os.open(DISP_DEV, os.O_RDWR)
            try:
                libc = ctypes.CDLL("libc.so.6", use_errno=True)
                libc.ioctl.restype = ctypes.c_int
                libc.ioctl.argtypes = [ctypes.c_int, ctypes.c_ulong,
                                       ctypes.c_void_p]
                buf = (ctypes.c_ulong * 64)()
                buf[0], buf[1] = 0, level       # args[0]=通道,args[1]=档位
                rc = libc.ioctl(fd, num, ctypes.addressof(buf))
                return rc >= 0, rc
            finally:
                os.close(fd)
        except Exception as e:
            logger.error("disp ioctl 0x%x 失败" % num, e)
            return False, None

    def _disp_get_level(self):
        """读当前背光档位(驱动内部 0~200 标度)。读不到返回 None。"""
        ok, rc = self._disp_call(DISP_IOC_GET_LEVEL)
        return rc if ok else None

    def _disp_set_level(self, level):
        ok, _rc = self._disp_call(DISP_IOC_SET_LEVEL, int(level))
        return ok

    def _disp_restore_to(self, target):
        """把档位恢复到 target(0~200 标度)。SET/GET 不同标度且经过
        亮度曲线,不能直接写回 —— 二分搜索,最多 8 次逼到 ±DISP_TOLERANCE。"""
        lo, hi = 0, DISP_LEVEL_MAX
        for _ in range(8):
            mid = (lo + hi) // 2
            if not self._disp_set_level(mid):
                return False
            cur = self._disp_get_level()
            if cur is None:
                return False
            if abs(cur - target) <= DISP_TOLERANCE:
                return True
            if cur < target:
                lo = mid + 1
            else:
                hi = mid - 1
            if lo > hi:
                break
        return True

    def _blank_on(self):
        """只切背光,不碰 /tmp/stay_awake 也不碰 /sys/power/state ——
        系统继续跑,声音不中断,只是屏黑省电。"""
        if self._bl_off:
            return
        if BL_KIND == "disp":
            lvl = self._disp_get_level()
            if lvl is None:
                if not self._pwr_warned:
                    self._pwr_warned = True
                    logger.log("%s 读不到背光档位,合盖熄屏不生效" % DISP_DEV)
                return
            if not self._disp_set_level(0):
                if not self._pwr_warned:
                    self._pwr_warned = True
                    logger.log("%s 设背光档位失败,合盖熄屏不生效" % DISP_DEV)
                return
            self._bl_off = True
            self._bl_saved = lvl
            try:
                with open(BL_SAVED, "w") as f:
                    f.write("disp:%d" % lvl)
            except OSError:
                pass
            logger.log("合盖 → 背光档位压到 0(存档 %d),不待机继续播放" % lvl)
            return
        cur = self._read_bl()
        if cur is None:
            if not self._pwr_warned:
                self._pwr_warned = True
                logger.log("读不到 %s,合盖熄屏不生效" % BL_NODE)
            return
        if cur <= 0:
            return              # 已经是黑的:别把 0 当成用户亮度存下来
        if not self._write_bl(0):
            return
        self._bl_off = True
        self._bl_saved = cur
        try:
            with open(BL_SAVED, "w") as f:
                f.write(str(cur))
        except OSError:
            pass
        logger.log("合盖 → 关背光(原亮度 %d),不待机继续播放" % cur)

    def _blank_off(self):
        """开盖 / 关掉开关 / 退出应用:把背光还回去。"""
        if not self._bl_off:
            return
        self._bl_off = False
        v = self._bl_saved
        self._bl_saved = None
        if BL_KIND == "disp":
            # 二分搜索把档位逼回原值(SET/GET 不同标度,不能直接写回)
            if v is not None and self._disp_restore_to(v):
                logger.log("开盖 → 背光档位还原到 %d" % v)
        elif v:
            self._write_bl(v)
            logger.log("开盖 → 背光恢复 %d" % v)
        try:
            os.remove(BL_SAVED)
        except OSError:
            pass

    def _recover_backlight(self):
        """上个实例可能死在熄屏态(kill / 掉电),启动时先把它救回来,
        否则回到启动器也是黑屏,看着像机器坏了。"""
        try:
            with open(BL_SAVED) as f:
                tag = f.read().strip()
        except OSError:
            return
        try:
            os.remove(BL_SAVED)
        except OSError:
            pass
        if not tag:
            return
        if tag.startswith("disp:"):
            if BL_KIND != "disp":
                return
            try:
                want = int(tag.split(":", 1)[1])
            except ValueError:
                return
            if self._disp_restore_to(want):
                logger.log("恢复上个实例遗留的背光档位 %d" % want)
            return
        try:
            v = int(tag)
        except ValueError:
            return
        if v and self._read_bl() == 0:
            self._write_bl(v)
            logger.log("恢复上个实例遗留的背光 %d" % v)

    def _watch_lid_backlight(self, now):
        """常亮模式下的合盖熄屏:边沿触发 + 稳定 LID_HOLD 秒才动手,
        避免翻盖过程中霍尔在阈值边沿抖动导致闪黑。"""
        if not self.settings.get("lid_blanking", True):
            self._blank_off()
            self._lid_seen = None
            self._lid_t = 0.0
            return
        closed = self._hall_closed()
        if closed is None:
            return
        if closed != self._lid_seen:      # 状态变了:重新开始计时
            self._lid_seen = closed
            self._lid_t = now
            return
        if now - self._lid_t < LID_HOLD:
            return
        if closed:
            self._blank_on()
        else:
            self._blank_off()

    def _watch_power(self, now):
        """待机相关的周期检查。

        开启“播放时不休眠”：保证闩锁始终在(pwr_new.sh 的
        delay_to_del 可能顺手把它 rm 掉),另外按霍尔做合盖熄屏(只关
        背光、不待机,见 _watch_lid_backlight);
        关闭：边沿触发 —— 只在“开→合”且稳定 LID_HOLD 秒后才待机。
        唤醒后如果盒盖还合着不会立刻再睡(否则电源键掀开看一眼又被按回去),
        要等一次“打开”才重新布防。"""
        if self.settings.get("keep_screen_on", True):
            if now - self._pwr_chk >= 1.0:
                self._pwr_chk = now
                if not os.path.exists(PWR_LOCK):
                    self._pwr_take()
                self._watch_lid_backlight(now)
            self._lid_prev = None
            self._lid_down = 0.0
            return
        if not LID_STANDBY:
            # 待机由 keymon 做(见上面 LID_STANDBY 注释),本程序不自己写
            # /sys/power/state,以免与它抢触发。
            return
        closed = self._hall_closed()
        if closed is None:
            if not self._pwr_warned:
                self._pwr_warned = True
                logger.log("读不到 %s,本机不做合盖待机" % HALL_NODE)
            return
        if self._lid_prev is None:               # 首次读到:只记基线
            self._lid_prev = closed
            return
        if closed and not self._lid_prev:
            self._lid_down = now                 # 开→合,开始计时
        elif not closed:
            self._lid_down = 0.0                 # 合→开,撤销计时
        self._lid_prev = closed
        if self._lid_down and now - self._lid_down >= LID_HOLD:
            self._lid_down = 0.0
            self._request_standby()
            self._lid_prev = self._hall_closed()  # 唤醒后按真实状态重新起算

    def _request_standby(self):
        """MIYOO: 删除 stay_awake 后直接写 /sys/power/state 触发待机。
        这个调用会阻塞直到唤醒。"""
        # 用 probe 快照判暂停
        playing = bool(self._loaded and not (self._probe or {}).get("pause"))
        logger.log("合盖 → 请求待机(待机前播放中=%d)" % int(playing))
        try:
            self._save_state()
        except Exception:
            pass
        try:
            if self.player and self.player.alive():
                self.player.set_pause(True)
                time.sleep(0.05)
        except Exception as e:
            logger.error("待机前暂停失败", e)
        try:
            self.render()
        except Exception:
            pass
        t0 = time.time()
        try:
            # 先释放 stay_awake,再触发待机
            self._pwr_drop()
            with open("/sys/power/state", "w") as f:
                f.write("mem")
        except Exception as e:
            logger.error("触发待机失败", e)
        self._after_standby(time.time() - t0, playing)
        # 唤醒后如果设置要求不休眠,重新 touch
        if self.settings.get("keep_screen_on", True):
            self._pwr_take()

    # 唤醒后需要整体后移的时刻字段:计时用的是 wall clock,睡着那一段要从
    # 每个期限里补回去,否则看门狗会把“睡了半小时”当成播放停滞/超时。
    _SHIFT_T = ("_boot_t", "_loaded_at", "_stall_t", "_kick_at",
                "_lyric_t", "_state_t", "_fade_t", "_f_t", "_hb_t",
                "_sysvol_pending", "_sysvol_t", "_path_t",
                "_hb_log_t",
                "_last_scan", "status_until")

    def _after_standby(self, slept, playing):
        logger.log("已唤醒(睡了 %.0fs)" % slept)
        for attr in self._SHIFT_T:
            v = getattr(self, attr, None)
            if isinstance(v, (int, float)) and v:
                setattr(self, attr, v + slept)
        self._probe = None
        self._probe_t = 0.0
        self._stall_stage = 0
        cur = self.playlist.current()
        if not (self._loaded and cur):
            return                      # 待机前就没装载曲目:没什么可恢复的
        # 唤醒后光 set_pause(False) 救不回来:声卡随 suspend 掉过一次,
        # mpv 手里那条流的 AO 已经死了(设备实测位置永远停在 276.2s、
        # 按播放也没声,直到按下一曲重新 loadfile 才出声)。
        # 所以唤醒 = 原位重载本曲,走与手动切歌同一条验证过的路。
        if self.player is not None and not self.player.alive():
            logger.log("唤醒:mpv 进程已不在 → 重启 mpv")
            try:
                self.player.start(gapless=bool(self.settings.get("gapless", False)))
                # 重启出来的 mpv 用的是 player.volume 基线,顺手钉回设置值
                self.player.set_volume(int(self.settings.get("volume", 70)))
                self._apply_zero_mute()
                self._apply_eq()
            except Exception as e:
                logger.error("重启 mpv 失败", e)
        pos = self._f_pos or 0.0
        self._resume_pos = pos
        self._resume_path = cur.path
        self._play_current(play=playing)
        if playing:
            logger.log("唤醒续播:%s @ %.1fs" % (cur.title, pos))
        else:
            # 待机前是暂停:唤醒后别偷偷出声,重载入后直接停在断点
            self._toast("已从上次位置继续", 2)

    def _clear_cache(self):
        n = 0
        for d in (config.ART_CACHE_DIR, config.LYR_CACHE_DIR, config.COVER_ONLINE_DIR):
            try:
                for fn in os.listdir(d):
                    try:
                        os.remove(os.path.join(d, fn))
                        n += 1
                    except OSError:
                        pass
            except OSError:
                pass
        self._toast("缓存已清空(%d 个文件)" % n, 2)

    def _factory_reset(self):
        """恢复出厂:删除运行时数据(Saves/mu_music 下全部)+ 释放占用,
        回到首次运行态。不动 App 本体。二次确认防误触。"""
        now = time.time()
        if not self._reset_armed or now - self._reset_at > 3.0:
            self._reset_armed = True
            self._reset_at = now
            self._toast(tr("再按一次 A 确认恢复出厂(清空数据)"), 3.0)
            return
        self._reset_armed = False
        logger.log("恢复出厂设置:清除运行时数据并释放占用")
        # 1) 释放占用:停 mpv、还原背光、删防休眠锁与临时文件
        try:
            if self.player:
                self.player.kill()
        except Exception:
            pass
        try:
            self._blank_off()
        except Exception:
            pass
        for p in (PWR_LOCK, BL_SAVED, config.MPV_SOCKET, config.DUMP_FILE):
            try:
                os.remove(p)
            except OSError:
                pass
        # 2) 删除运行时文件
        for f in (config.SETTINGS_FILE, config.STATE_FILE,
                  config.FAV_FILE, config.DB_FILE):
            try:
                os.remove(f)
            except OSError:
                pass
        import shutil as _sh
        for d in (config.CACHE_DIR, config.LOG_DIR):
            try:
                _sh.rmtree(d, ignore_errors=True)
            except Exception:
                pass
        # 3) 复位内存态并重建目录
        self.settings = {}
        self.favs = set()
        self.playlist = lib.Playlist()
        self.folder = None
        self._fade_to = None
        self._exit_search()
        for d in (config.CACHE_DIR, config.ART_CACHE_DIR, config.LYR_CACHE_DIR,
                  config.COVER_ONLINE_DIR, config.LOG_DIR):
            try:
                os.makedirs(d, exist_ok=True)
            except Exception:
                pass
        self._toast(tr("已恢复出厂设置,重启中…"), 2.0)
        self._restart = True

    def _toggle_batch(self, kind):
        if self.batch.running:
            self.batch.cancel()
            self._toast("已停止批量获取", 1.5)
            return
        if not self.library.loaded:
            self._scan_now()
        started = self.batch.start(self.library.songs, kind, self.settings)
        if started:
            self._toast("开始批量获取%s,待处理 %d 首" % (
                "封面" if kind == "cover" else "歌词", self.batch.total), 2.5)
        else:
            self._toast("没有需要获取的歌曲", 2)

    # ---------- 设置项 ----------
    def _roots_text(self):
        found = []
        for root, label in config.STORAGE_LABELS:
            try:
                if os.path.isdir(root) and os.listdir(root):
                    found.append(label)
            except OSError:
                continue
        return " · ".join(tr(label) for label in found) or tr("未发现存储")

    def _scan_summary(self):
        """重新扫描那一行的副标题:入库数量 + 被异常时长挡掉了多少。"""
        txt = tr("共 %d 首歌曲", len(self.library.songs))
        if getattr(self.library, "filtered", 0):
            txt += tr(" · 已挡掉 %d 项异常时长") % self.library.filtered
        return txt

    def _settings_rows(self):
        """当前分组的设置项列表(设置页第 2 层用)。"""
        return self._current_group().get("rows", [])
    
    def _current_group(self):
        groups = self._setting_groups()
        if not groups:
            return {}
        return groups[max(0, min(self.set_tab, len(groups) - 1))]
    
    @staticmethod
    def _sum(*parts):
        return " · ".join([p for p in parts if p])
    
    def _res_label(self):
        cur = self.settings.get("res", "auto")
        for rid, lbl in config.RESOLUTIONS:
            if rid == cur:
                return lbl.split()[0] if " " in lbl else lbl
        return "自动识别"
    
    def _setting_groups(self):
        """设置主页只有一页 6 项(v0.3.15 用户要求):界面 / 音效 / 功能 /
        歌词与封面 / 数据与关于 / 退出程序。最后一项是可直接执行的 action,
        不再往下钻一层 —— 退出程序就该一下按到。
        具体项仍是“主页→组内项→候选值”三层,480 高的屏只能装 6 行,全摊在一页要 ↓ 十几次。"""
        s = self.settings
        bt = self.batch.progress_text()
        th = tname(theme.THEMES[s.get("theme", 0)])
        ms = MIN_SONGS_NAMES[s.get("min_songs_idx", 0)]
        on = lambda k, d=False: tr("开" if s.get(k, d) else "关")
        onk = on
        groups = [
            {"key": "ui", "label": "界面设置", "icon": "palette",
             "sub": self._sum(th, tr(self._res_label()),
                              tr("提示") + onk("hints"),
                              tr("简显") + onk("simplified")),
             "rows": [
                {"kind": "cycle", "key": "lang_idx", "icon": "info",
                 "label": "语言 / Language", "opts": LANGS,
                 "sub": "界面文字语言"},
                {"kind": "cycle", "key": "theme", "icon": "palette",
                 "label": "主题设置", "opts": [tname(t) for t in theme.THEMES]},
                {"kind": "cycle", "key": "res_idx", "icon": "sliders",
                 "label": "屏幕比例",
                 "opts": [lbl for _id, lbl in config.RESOLUTIONS],
                 "sub": "改后自动重启生效"},
                {"kind": "toggle", "key": "hints", "icon": "info",
                 "label": "按键提示", "sub": "顶部居中显示按键说明;关闭后该行显示时间/电量/网络",
                 "default": False},
                {"kind": "toggle", "key": "simplified", "icon": "text_size",
                 "label": "简化显示", "sub": "播放页隐藏队列计数等多余信息",
                 "default": False},
             ]},

            {"key": "audio", "label": "音效设置", "icon": "volume",
             "sub": self._sum(
                 tr("均衡器") + " " + onk("eq_enabled"),
                 tr(eqmod.PRESET_NAMES[s.get("eq_preset_idx", 0) % len(eqmod.PRESET_NAMES)])),
             "rows": [
                {"kind": "toggle", "key": "eq_enabled", "icon": "volume",
                 "label": "均衡器", "sub": "开启后按预设或自定义曲线调音",
                 "default": False},
                {"kind": "cycle", "key": "eq_preset_idx", "icon": "sliders",
                 "label": "均衡器预设", "opts": eqmod.PRESET_NAMES,
                 "sub": "选一项即套用该曲线(10 段 ±12 dB)"},
                {"kind": "action", "key": "eq_edit", "icon": "note",
                 "label": "自定义 10 段", "sub": "逐段手动微调",
                 "right": tr("编辑")},
             ]},
    
            {"key": "func", "label": "功能设置", "icon": "sliders",
             "sub": self._sum(tr(SPEED_NAMES[s.get("speed_idx", 2)]),
                              tr("定时") + " " + tr(SLEEP_NAMES[s.get("sleep_idx", 0)]),
                              tr("双击切歌") + onk("trig_double")),
             "rows": [
                {"kind": "cycle", "key": "speed_idx", "icon": "forward",
                 "label": "倍速播放", "opts": SPEED_NAMES},
                {"kind": "toggle", "key": "auto_play", "icon": "play",
                 "label": "启动后自动播放", "sub": "启动应用后自动续播上次的歌曲",
                 "default": False},
                {"kind": "toggle", "key": "prev_double", "icon": "prev",
                 "label": "上一曲双击确认",
                 "sub": "开启后双击才切上一曲;关闭后单击直接切歌", "default": False},
                {"kind": "toggle", "key": "trig_double", "icon": "prev",
                 "label": "扳机双击切歌",
                 "sub": "开启后需连按两次 L2/R2 才切歌(防误触);关闭后单击直接切",
                 "default": True},
                {"kind": "toggle", "key": "vol_zero_pause", "icon": "volume",
                 "label": "音量归零暂停", "sub": "音量降到 0 时自动暂停播放",
                 "default": False},
                {"kind": "toggle", "key": "keep_screen_on", "icon": "timer",
                 "label": "播放时不休眠",
                 "sub": "开启:合盖也不待机,继续播放;关闭:合盖就待机",
                 "default": True},
                *( [{"kind": "toggle", "key": "lid_blanking", "icon": "timer",
                     "label": "合盖关背光省电",
                     "sub": "仅在“播放时不休眠”开启时生效:合盖只熄屏,开盖自动恢复",
                     "default": True}] if BL_KIND else [] ),
                {"kind": "toggle", "key": "low_perf", "icon": "sliders",
                 "label": "低性能省电模式", "sub": "降低刷新频率、暂停在线获取",
                 "default": False},
                {"kind": "toggle", "key": "gapless", "icon": "note",
                 "label": "无缝切歌(实验)",
                 "sub": "切歌时不关音频流,过渡更干净;若变无声请关掉",
                 "default": False},
                {"kind": "cycle", "key": "sleep_idx", "icon": "timer",
                 "label": "睡眠定时器", "opts": SLEEP_NAMES},
                {"kind": "action", "key": "install_mpv", "icon": "cloud",
                 "label": tr("一键安装媒体组件"),
                 "sub": self._install_sub(),
                 "right": tr("安装")},
                {"kind": "action", "key": "factory_reset", "icon": "refresh",
                 "label": tr("恢复出厂设置"),
                 "sub": tr("删除全部应用数据并释放占用"),
                 "right": tr("重置")},
             ]},
    
            {"key": "scan", "label": "扫描设置", "icon": "queue",
             "sub": self._sum(tr("%d 首") % len(self.library.songs),
                              tr("%d 个文件夹") % len(self.library.folders),
                              tr("跳过") + tr(ms)),
             "rows": [
                {"kind": "action", "key": "rescan", "icon": "refresh",
                 "label": tr("重新扫描歌曲"),
                 "sub": self._scan_summary(), "right": tr("扫描")},
                {"kind": "toggle", "key": "auto_scan", "icon": "folder",
                 "label": "进入音乐库时自动扫描", "sub": "打开音乐库时检查并扫描新歌曲",
                 "default": True},
                {"kind": "cycle", "key": "min_songs_idx", "icon": "folder",
                 "label": "跳过歌曲过少的目录", "opts": MIN_SONGS_NAMES},
                {"kind": "toggle", "key": "scan_video", "icon": "play",
                 "label": "扫描视频文件(听视频)",
                 "sub": "mp4/mkv 等也扫进来,只放声音且不联网找歌词封面;开启会同时关闭跳过异常时长",
                 "default": True},
                {"kind": "toggle", "key": "skip_abnormal", "icon": "note",
                 "label": "跳过异常时长歌曲",
                 "sub": "<15s 或 >12min 不入库也不联网;开启会同时关闭扫描视频",
                 "default": False},
                {"kind": "info", "icon": "folder", "label": "扫描位置",
                 "sub": self._roots_text()},
             ]},
    
            {"key": "lyric", "label": "歌词设置", "icon": "note",
             "sub": self._sum(tr("在线") + on("online_lyrics", True),
                              tr(LYRIC_FIRST_NAMES[s.get("lyric_first_idx", 0) %
                                                  len(LYRIC_FIRST_NAMES)]),
                              tr(LYRIC_SIZE_NAMES[s.get("lyric_size", 0) %
                                                 len(LYRIC_SIZE_NAMES)])),
             "rows": [
                {"kind": "toggle", "key": "online_lyrics", "icon": "cloud",
                 "label": "在线歌词", "sub": "本地无歌词时联网搜索", "default": True},
                {"kind": "flags", "key": "src_lyric", "icon": "cloud",
                 "label": "启用的歌词源", "right": "多选",
                 "items": [("src_netease", "网易云音乐(中文命中率高)", True),
                           ("src_qq", "QQ音乐", True),
                           ("src_kugou", "酷狗音乐", True),
                           ("src_kuwo", "酷我音乐", True),
                           ("src_migu", "咪咕音乐", True),
                           ("src_lrclib", "LRCLIB(英文/纯音乐)", True)]},
                {"kind": "cycle", "key": "lyric_first_idx", "icon": "refresh",
                 "label": "优先尝试的歌词源", "opts": LYRIC_FIRST_NAMES,
                 "sub": "排第一的源先试,不行再按默认顺序试其余已启用的源"},
                {"kind": "cycle", "key": "lyric_size", "icon": "text_size",
                 "label": "歌词字体大小", "opts": LYRIC_SIZE_NAMES},
                {"kind": "cycle", "key": "lyric_offset_idx", "icon": "timer",
                 "label": "歌词时间偏移", "opts": OFFSET_NAMES,
                 "sub": "歌词早/晚于人声时调"},
                {"kind": "toggle", "key": "write_lrc", "icon": "queue",
                 "label": "写入歌词到文件", "sub": "获取后同时写同目录 .lrc",
                 "default": False},
                {"kind": "action", "key": "batch_lyrics", "icon": "note",
                 "label": "批量获取歌词",
                 "sub": bt or "为无歌词歌曲逐个联网获取(视频除外)",
                 "right": "停止" if self.batch.running else "开始"},
             ]},
    
            {"key": "cover", "label": "封面设置", "icon": "image",
             "sub": tr("在线") + onk("online_cover"),
             "rows": [
                {"kind": "toggle", "key": "online_cover", "icon": "image",
                 "label": "在线封面", "sub": "本地无封面时联网获取", "default": True},
                {"kind": "flags", "key": "src_cover", "icon": "image",
                 "label": "启用的封面源", "right": "多选",
                 "items": [("src_itunes", "iTunes(600x600)", True),
                           ("src_netease", "网易云(中文专辑命中好)", True),
                           ("src_deezer", "Deezer(掌机实测超时,建议关)", False)]},
                {"kind": "action", "key": "batch_cover", "icon": "image",
                 "label": "批量获取封面",
                 "sub": bt or "检查所有歌曲,为无封面歌曲逐个获取并写入(视频除外)",
                 "right": "停止" if self.batch.running else "开始"},
             ]},
    
            {"key": "about", "label": "关于", "icon": "info",
             "sub": "v%s" % config.VERSION, "rows": [
                {"kind": "action", "key": "guide", "icon": "info",
                 "label": "使用说明", "sub": "查看软件功能及操作方法", "right": "查看"},
                {"kind": "action", "key": "about", "icon": "info",
                 "label": "关于应用", "sub": "版本信息、数据源", "right": "查看"},
                {"kind": "action", "key": "clear_cache", "icon": "refresh",
                 "label": "清空缓存", "sub": "清除歌词、封面和应用缓存",
                 "right": "清理"},
                {"kind": "action", "key": "exit", "icon": "back",
                 "label": "退出程序", "sub": "返回启动器(也可长按 SELECT/START)",
                 "right": "退出"},
             ]},
        ]
        # ---- 7 组并作 6 项(只改拼装,具体项的定义不动) ----
        # 歌词 + 封面 → 「歌词与封面」;扫描 + 清空缓存/使用说明/关于应用
        # + 一键安装/恢复出厂 → 「数据与关于」;退出程序提到主页末项。
        by = {g["key"]: g for g in groups}
        moved = [r for r in by["func"]["rows"]
                 if r.get("key") in ("install_mpv", "factory_reset")]
        by["func"]["rows"] = [r for r in by["func"]["rows"]
                              if r.get("key") not in ("install_mpv", "factory_reset")]
        pick = lambda g, keys: [r for r in g["rows"] if r.get("key") in keys]
        lyric, cover, scan, about = by["lyric"], by["cover"], by["scan"], by["about"]
        lyric["key"] = "media"
        lyric["label"] = "歌词与封面"
        lyric["rows"] = lyric["rows"] + cover["rows"]
        lyric["sub"] = self._sum(tr("在线歌词") + on("online_lyrics", True),
                                 tr("在线封面") + on("online_cover", True))
        scan["key"] = "data"
        scan["label"] = "数据与关于"
        scan["icon"] = "info"          # 与安卓分组图标对齐
        scan["rows"] = (scan["rows"]
                        + pick(about, ("clear_cache",))
                        + moved
                        + pick(about, ("guide", "about")))   # 关于/说明永远放在该组最后
        scan["sub"] = self._sum(tr("%d 首") % len(self.library.songs),
                               "v%s" % config.VERSION)
        exit_row = pick(about, ("exit",))[0]
        exit_row["icon"] = "exit"      # 门框+箭头,不再复用返回箭头
        exit_row["rows"] = []          # 渲染/自检会直接取 groups[i]["rows"]
        return [by["ui"], by["audio"], by["func"], lyric, scan, exit_row]
    
    def _set_value(self, r):
        """卡片副标题里展示的当前值。"""
        k = r["kind"]
        if k == "cycle":
            return tr("当前:") + tr(self._opt_label(r))
        if k == "flags":
            picked = [tr(lbl.split("(")[0]) for key, lbl, _d in r["items"]
                      if self.settings.get(key, _d)]
            return tr("已启用:") + (" · ".join(picked) or tr("无"))
        if k == "step":
            return tr("当前:") + r["fmt"] % self.settings.get(r["key"], 70)
        return tr(r.get("sub", ""))
    
    def _opt_label(self, r):
        """cycle 项的当前选项文字(res_idx 按 res 值反查索引)。"""
        key = r["key"]
        if key == "res_idx":
            cur = self.settings.get("res", "auto")
            for rid, lbl in config.RESOLUTIONS:
                if rid == cur:
                    return lbl
            return config.RESOLUTIONS[0][1]
        opts = r["opts"]
        return opts[self.settings.get(key, 0) % len(opts)]
    
    def _opt_count(self, r):
        if r["kind"] == "flags":
            return len(r["items"])
        return len(r["opts"])
    
    def _opt_selected(self, r, i):
        """二级候选页上第 i 项是否处于选中/启用状态。"""
        if r["kind"] == "flags":
            key, _lbl, dflt = r["items"][i]
            return bool(self.settings.get(key, dflt))
        return self.settings.get(r["key"], 0) % len(r["opts"]) == i
    
    def _opt_label_at(self, r, i):
        if r["kind"] == "flags":
            return tr(r["items"][i][1])
        return tr(r["opts"][i])
    
    def _set_cycle(self, r, idx):
        """把 cycle 项设为第 idx 个选项(包含需额外副作用的项)。"""
        key = r["key"]
        opts = r["opts"]
        idx = max(0, min(idx, len(opts) - 1))
        if key == "res_idx":
            if config.RESOLUTIONS[idx][0] == self.settings.get("res"):
                return
            self.settings["res_idx"] = idx
            self.settings["res"] = config.RESOLUTIONS[idx][0]
            logger.log("屏幕比例改为 %s" % config.RESOLUTIONS[idx][0])
            self._restart = True          # 需重建窗口,下面会重启进程
        elif key == "lyric_first_idx":
            self.settings[key] = idx
            self.settings["lyric_first"] = LYRIC_FIRST_KEYS[idx % len(LYRIC_FIRST_KEYS)]
            logger.log("歌词优先源: %s" % self.settings["lyric_first"])
        elif key == "eq_preset_idx":
            # 预设下标 → 新一组增益;“自定义”(None) 保留现有曲线。
            # 选一个非零预设就顺手把均衡器开关拉到开。
            prev = self.settings.get("eq_gains") or [0] * eqmod.N_BANDS
            new = eqmod.gains_for_preset(idx, prev)
            self.settings["eq_preset_idx"] = idx
            self.settings["eq_gains"] = new
            if idx == 0:
                self.settings["eq_enabled"] = False
            elif any(v != 0 for v in new):
                self.settings["eq_enabled"] = True
            logger.log("均衡器预设 -> %s: %s" % (
                opts[idx], ",".join(str(int(v)) for v in new)))
            self._apply_eq()
        else:
            self.settings[key] = idx
            if key == "theme":
                theme.apply(self.ui, idx)
            elif key == "speed_idx":
                self._apply_speed()
            elif key == "lang_idx":
                I18n.set_lang(idx)      # 立即生效,无需重启
    
    def _install_sub(self):
        """安装项副标题:把专业术语翻译成大白话。"""
        txt = self.installer.progress_text()
        if txt:
            return txt
        if self.installer.missing():
            return tr("本机缺少它 → 界面正常但没声音;需先连好 WiFi")
        return tr("已安装,无需操作")

    def _do_action(self, key):
        if key == "rescan":
            self._toast("扫描中…", 4)
            self._scan_async()
        elif key == "clear_cache":
            self._clear_cache()
        elif key == "factory_reset":
            self._factory_reset()
        elif key == "install_mpv":
            started, msg = self.installer.start(logger)
            self._toast(msg, 3.0)
            logger.log("一键安装 mpv: started=%s %s" % (started, msg))
        elif key == "batch_cover":
            self._toggle_batch("cover")
        elif key == "batch_lyrics":
            self._toggle_batch("lyrics")
        elif key == "eq_edit":
            # 进均衡器逐段编辑页(level 3)。先备份一份,B 取消时回滚。
            self._eq_backup = list(self.settings.get(
                "eq_gains", [0] * eqmod.N_BANDS))
            self.eq_band_sel = max(0, min(eqmod.N_BANDS - 1,
                                          getattr(self, "eq_band_sel", 4)))
            self.set_level = 3
        elif key == "guide":
            self._panel_guide()
        elif key == "about":
            self._panel_about()
        elif key == "exit":
            self._should_exit = True
    
    # 两个开关互斥:视频普遍长于 12min,开着“跳过异常时长”就会把视频排除在
    # 在线获取之外;用户要的是“能扫到视频来听”,所以只允许留一个。
    SCAN_LINK_OTHER = {"scan_video": "skip_abnormal", "skip_abnormal": "scan_video"}
    SCAN_LINK_LABEL = {"scan_video": "扫描视频文件", "skip_abnormal": "跳过异常时长歌曲"}

    def _link_scan_flags(self, key):
        other = self.SCAN_LINK_OTHER[key]
        if self.settings.get(key):
            self.settings[other] = False
            logger.log("联动关闭 %s(%s 开启)" % (other, key))
            self._toast(tr("已同时关闭:%s") % tr(self.SCAN_LINK_LABEL[other]), 2.5)
        else:
            self._toast(tr("重新扫描中…"), 2.5)
        # 扫描范围变了:先同步开关(list_dir 浏览立即跟上),再后台重扫整个曲库
        self._sync_scan_flags()
        self._scan_async()

    def _apply_row(self, r):
        """A 键:开关翻转/cycle 与 flags 进候选页/动作执行。"""
        kind = r["kind"]
        if kind == "toggle":
            key = r["key"]
            self.settings[key] = not self.settings.get(key, r.get("default", False))
            logger.log("设置 %s = %s" % (key, self.settings[key]))
            if key == "keep_screen_on":
                self._apply_screen_blank()
            elif key == "gapless":
                # mpv 的启动参数,必须重启进程才能生效
                logger.log("无缝切歌 -> %s,重启生效" % self.settings[key])
                self._restart = True
            elif key == "eq_enabled":
                self._apply_eq()
            elif key in ("scan_video", "skip_abnormal"):
                self._link_scan_flags(key)
            self._save_settings()
        elif kind in ("cycle", "flags"):
            self.set_level = 2
            n = self._opt_count(r)
            cur = 0
            for i in range(n):
                if self._opt_selected(r, i):
                    cur = i
                    break
            self.opt_sel = cur
        elif kind == "action":
            self._do_action(r["key"])
            self._save_settings()
            self._save_state()

    def _opt_apply(self, r):
        """候选页里的 A 键。"""
        if r["kind"] == "flags":
            key, lbl, dflt = r["items"][self.opt_sel]
            self.settings[key] = not self.settings.get(key, dflt)
            logger.log("歌词/封面源 %s -> %s" % (lbl, self.settings[key]))
            self._save_settings()
            return
        self._set_cycle(r, self.opt_sel)
        self._save_settings()
        self._save_state()

    # ================= 渲染 =================
    def render(self):
        self.ui.begin_frame()
        if self.screen == SCREEN_SPLASH:
            self.render_splash()
            self._render_toast()
            self.ui.end_frame()
            return
        if self.screen == SCREEN_FULL:
            self.render_full()
            self._render_toast()
            self.ui.end_frame()
            return
        if self.searching:
            self._render_search()
            self._render_toast()
            self.ui.end_frame()
            return
        if self.page == PAGE_LIBRARY:
            self.render_library()
        elif self.page == PAGE_PLAYER:
            self.render_player()
        else:
            self.render_settings()
        self._render_nav()
        self._render_batch_status()
        if self.panel:
            if self.panel.get("kind") == "guide":
                self._render_guide(self.panel)
            else:
                self._render_panel(self.panel)
        self._render_toast()
        self.ui.end_frame()

    def _render_toast(self):
        """临时提示:居中置顶 + 半透底。
        (以前贴在选页栏上方会盖住歌词/列表,现在置顶并在按键提示让位)"""
        if self.status_msg and time.time() < self.status_until:
            ui = self.ui
            w = ui.screen_width
            tw = ui.measure(self.status_msg, 18) + 48
            x0 = max(6, (w - tw) // 2)
            y0 = 6
            y1 = y0 + 36
            ui.overlay_r([x0, y0, x0 + tw, y1], 18, "#0e1016", 0.62)
            ui.rect_r([x0, y0, x0 + tw, y1], 18, outline=ui.tint(ui.highlight, 0.55),
                      width=2)
            ui.text_centered(x0 + tw // 2, y0 + 18, self.status_msg,
                             size=18, color="#ffffff")

    def _topbar(self, title, right="", back=False, icons=()):
        ui = self.ui
        w = ui.screen_width
        title = tr(title)
        right = tr(right)
        y = self._hint_off() + TOPBAR_H // 2 + 2
        x = 14
        if back:
            ui.icon_aa(x + 8, y, "back", ui.highlight, r=11)
            x += 28
        ui.text((x, y), ui.clip(title, 24, w - x - 150), size=24, color=ui.fg,
                anchor="lm")
        rx = w - 14
        for kind in icons:
            ui.icon_aa(rx - 10, y, kind, ui.text_sub, r=10)
            rx -= 34
        if right:
            ui.text((rx, y), right, size=17, color=ui.text_sub, anchor="rm")
        ui.line((0, self._hint_off() + TOPBAR_H + 2), (w, self._hint_off() + TOPBAR_H + 2),
                ui.tint(ui.fg, 0.10), width=1)

    def _render_batch_status(self):
        """批量获取 / 一键安装时在选页栏上方显示一条状态。"""
        installing = self.installer.running
        if not (self.batch.running or installing):
            return
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        y = h - NAV_H - 10
        if installing:
            # apt 的进度无法量化,用“不确定进度”的来回条 + 阶段文字
            phase = (time.time() * 0.6) % 2.0
            frac = phase if phase < 1.0 else 2.0 - phase
            ui.rect_r([16, y - 5, w - 16, y + 5], 5, fill=ui.tint(ui.fg, 0.12))
            bw = max(28, int((w - 32) * 0.3))
            bx = 16 + int((w - 32 - bw) * frac)
            ui.rect_r([bx, y - 5, bx + bw, y + 5], 5, fill=ui.accent)
            ui.text_centered(w // 2, y - 18,
                             self.installer.progress_text() or "安装中…",
                             size=14, color=ui.text_sub)
            return
        ratio = (self.batch.done / self.batch.total) if self.batch.total else 0
        ui.rect_r([16, y - 5, w - 16, y + 5], 5, fill=ui.tint(ui.fg, 0.12))
        ui.rect_r([16, y - 5, 16 + int((w - 32) * ratio), y + 5], 5, fill=ui.accent)
        word = tr("封面图") if self.batch.kind == "cover" else tr("歌词")
        ui.text_centered(w // 2, y - 18,
                         tr("批量获取%s  %d/%d  命中 %d") % (word, self.batch.done,
                                                          self.batch.total, self.batch.hit),
                         size=14, color=ui.text_sub)

    def _render_nav(self):
        """底部三图标导航栏(对齐原项目 NavigationBar)。"""
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        top = h - NAV_H
        ui.rect([0, top, w, h], fill=ui.bg)
        ui.line((0, top), (w, top), ui.tint(ui.fg, 0.10), width=1)
        step = w / 3.0
        for i in range(3):
            cx = int(step * (i + 0.5))
            cy = top + NAV_H // 2
            sel = (i == self.page)
            focused = (self.focus == "nav" and i == self.nav_sel)
            label = tr(PAGE_LABELS[i])
            ir = 11                      # 图标半径
            gap = 11                     # 图标与文字间距
            tw = ui.measure(label, 16)
            gw = ir * 2 + gap + tw       # 内容总宽
            x0 = cx - gw // 2            # 整组居中
            pad = 16                     # 胶囊左右内边距
            if sel or focused:
                pw = gw + pad * 2
                ph = 20
                ui.rect_r([cx - pw // 2, cy - ph, cx + pw // 2, cy + ph], ph,
                          fill=ui.tint(ui.highlight, 0.12) if sel else None)
                if focused:
                    ui.rect_r([cx - pw // 2, cy - ph, cx + pw // 2, cy + ph], ph,
                              outline=ui.accent, width=2)
            col = ui.highlight if sel else ui.tint(ui.fg, 0.55)
            ui.icon_aa(x0 + ir, cy, PAGE_ICONS[i], col, r=ir)
            ui.text((x0 + ir * 2 + gap, cy), label, size=16, color=col, anchor="lm")
        self._render_top_strip()

    def _render_hints(self):
        """顶部按键提示条(受“按键提示”开关控制)。
        有临时提示时让位,两者不能叠在一起。"""
        if not self.settings.get("hints", False):
            return
        if self.panel:
            return            # 弹层自带底部操作提示,不再叠一层
        if self.status_msg and time.time() < self.status_until:
            return
        self._hint_bar(4)

    def _hint_bar(self, y):
        ui = self.ui
        # L2/R2 提示跟随“扳机双击切歌”开关,不然默认态下用户按一次没反应
        trig_lbl = "双击切歌" if self.settings.get("trig_double", True) else "切歌"
        if self.screen == SCREEN_FULL:
            items = [("B", "退出"), ("MENU", "歌词层"), ("L2/R2", trig_lbl), ("START", "暂停")]
        elif self.page == PAGE_LIBRARY and self.level == LEVEL_ROOT:
            items = [("↑↓", "选择"), ("←→", "翻页"), ("A", "进入"),
                     ("X", "排序"), ("Y", "搜索"), ("B×2", "退出")]
        elif self.page == PAGE_LIBRARY:
            items = [("↑↓", "选择"), ("←→", "翻页"), ("A", "播放"),
                     ("X", "排序"), ("Y", "搜索"), ("B", "返回")]
        elif self.page == PAGE_PLAYER:
            # 用户要求:去掉 ←→ 那一项(整条提示太长)
            items = [("L2/R2", trig_lbl), ("START", "暂停"),
                     ("X", "红心"), ("Y", "模式"), ("SELECT", "全屏"), ("B", "返回")]
        elif self.page == PAGE_SETTINGS and self.set_level == 0:
            items = [("↑↓", "选分组"), ("A", "进入"), ("←→", "翻页"),
                     ("L1/R1", "切页"), ("B", "退出设置")]
        elif self.page == PAGE_SETTINGS and self.set_level == 1:
            items = [("↑↓", "选项"), ("A", "修改"), ("←→", "翻页"), ("B", "回分组")]
        elif self.page == PAGE_SETTINGS:
            items = [("↑↓", "选项"), ("A", "确定"), ("←→", "翻页"), ("B", "返回")]
        else:
            items = [("↑↓", "选择"), ("A", "确认"), ("B", "返回"),
                     ("长按MENU", "退出")]
        # 窄屏(640/800 等比例)装不下时逐项降级,避免画到屏外
        def _w(its):
            t = 0
            for btn, label in its:
                t += max(24, ui.measure(btn, 15) + 12) + ui.measure(label, 15) + 24
            return t
        while len(items) > 3 and _w(items) > ui.screen_width - 20:
            items.pop()
        ui.help_bar([(k, tr(v)) for k, v in items], y=14)

    # ---------- 音乐库 ----------
    def render_library(self):
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        if self.level == LEVEL_ROOT:
            self._render_lib_root(w, h)
        else:
            self._render_lib_folder(w, h)

    # ---------- 搜索渲染 ----------
    def _render_search(self):
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        self._topbar(tr("搜索"), right=tr("%d 首") % len(self.search_results))
        top = self._chrome_top() + 6
        # 查询串输入框
        ui.rect_r([12, top, w - 12, top + 44], 10, fill=ui.tint(ui.fg, 0.08),
                  outline=ui.tint(ui.highlight, 0.5), width=2)
        shown = self.squery if self.squery else tr("输入关键词…")
        ui.text((24, top + 22), ui.clip(shown, 24, w - 60), size=24,
                color=ui.fg if self.squery else ui.text_sub, anchor="lm")
        y = top + 52
        if self.search_view == "list":
            self._render_search_results(w, h, y)
            ui.help_bar([("A", tr("播放")), ("B", tr("键盘")),
                         ("↑↓", tr("选择"))])
            return
        self._render_keyboard(w, y)
        ui.help_bar([("A", tr("输入")), ("B", tr("退格/退出")),
                     ("X", tr("清空")), ("Y", tr("结果"))])

    def _render_keyboard(self, w, y):
        ui = self.ui
        rows = KEY_ROWS
        ncol = max(len(r) for r in rows)
        pad = 6
        kw = (w - 24 - pad * (ncol - 1)) // ncol
        kh = 40
        for r, row in enumerate(rows):
            for c, ch in enumerate(row):
                x0 = 12 + c * (kw + pad)
                y0 = y + r * (kh + pad)
                sel = (r == self.sk_row and c == self.sk_col)
                bg = ui.tint(ui.highlight, 0.22) if sel else ui.tint(ui.fg, 0.08)
                if sel:
                    ui.rect_r([x0, y0, x0 + kw, y0 + kh], 8, fill=bg,
                              outline=ui.highlight, width=2)
                else:
                    ui.rect_r([x0, y0, x0 + kw, y0 + kh], 8, fill=bg)
                ui.text_centered(x0 + kw // 2, y0 + kh // 2,
                                 "␣" if ch == " " else ch, size=22, color=ui.fg)

    def _render_search_results(self, w, h, top):
        ui = self.ui
        rows = self.search_results
        n = len(rows)
        if not self.squery:
            ui.text_centered(w // 2, top + 40, tr("输入关键词…"), size=20,
                             color=ui.text_sub)
            return
        if not rows:
            ui.text_centered(w // 2, top + 40, tr("无匹配歌曲"), size=20,
                             color=ui.text_sub)
            return
        rh = SONG_ROW_H
        page = self._page_rows(rh)
        if self.sres_sel >= self.sres_scroll + page:
            self.sres_scroll = self.sres_sel - page + 1
        elif self.sres_sel < self.sres_scroll:
            self.sres_scroll = self.sres_sel
        simplified = self.settings.get("simplified", False)
        for i in range(self.sres_scroll, min(n, self.sres_scroll + page)):
            s = rows[i]
            y = top + (i - self.sres_scroll) * rh
            self._song_row(12, y, w - 24, rh - 4, i, s, i == self.sres_sel,
                           False, simplified)

    def _render_lib_root(self, w, h):
        ui = self.ui
        items = self._groups()
        n = len(items)
        cur = self.playlist.current()
        self._topbar(tr("音乐库"), right=tr("%d 个文件夹", max(0, n - 2)),
                     icons=("search",))
        top = self._chrome_top() + 6
        rows = self._page_rows(ROW_H)
        if self.root_sel >= self.root_scroll + rows:
            self.root_scroll = self.root_sel - rows + 1
        elif self.root_sel < self.root_scroll:
            self.root_scroll = self.root_sel
        if not items:
            self._empty_hint(top, h - NAV_H - 8)
            return
        for i in range(self.root_scroll, min(n, self.root_scroll + rows)):
            name, key, songs = items[i]
            y = top + (i - self.root_scroll) * ROW_H
            self._folder_row(12, y, w - 24, ROW_H - 6, name, key, songs,
                             i == self.root_sel,
                             bool(cur and any(s.path == cur.path for s in songs)))

    def _folder_row(self, x, y, w, hh, name, key, songs, selected, has_current):
        ui = self.ui
        if selected:
            ui.rect_r([x, y, x + w, y + hh], 10, fill=ui.tint(ui.highlight, 0.12))
            ui.rect_r([x, y + 8, x + 4, y + hh - 8], 2, fill=ui.highlight)
        box = 40
        iy = y + (hh - box) // 2
        if key == lib.FAV_KEY:
            icon, ibg, ifg = "heart", ui.tint(ui.heart, 0.16), ui.heart
        elif key == lib.ALL_KEY:
            icon, ibg, ifg = "queue", ui.tint(ui.highlight, 0.16), ui.highlight
        else:
            icon, ibg, ifg = "folder", ui.tint(ui.fg, 0.10), ui.tint(ui.fg, 0.62)
        ui.rect_r([x + 12, iy, x + 12 + box, iy + box], 8, fill=ibg)
        ui.icon_aa(x + 12 + box // 2, iy + box // 2, icon, ifg, r=13)
        tx = x + 12 + box + 14
        ui.text((tx, y + hh // 2 - 9), ui.clip(tr(name), 22, w - 150), size=22,
                color=ui.fg, anchor="lm")
        ui.text((tx, y + hh // 2 + 12), tr("%d 首", len(songs)), size=15,
                color=ui.text_sub, anchor="lm")
        rx = x + w - 16
        if has_current:
            ui.icon_aa(rx - 8, y + hh // 2, "play", ui.highlight, r=9)
        else:
            ui.icon_aa(rx, y + hh // 2, "chevron", ui.tint(ui.fg, 0.35), r=9)

    def _render_lib_folder(self, w, h):
        ui = self.ui
        name, key, songs = self.folder
        n = len(songs)
        cur = self.playlist.current()
        idx = self._current_song_index(songs) if cur else 0
        right = "%d/%d" % (min(idx + 1, max(1, n)), n) if n else "0/0"
        self._topbar(name, right=right, back=True, icons=("refresh",))
        top = self._chrome_top() + 6
        rows = self._page_rows(SONG_ROW_H)
        bottom = h - NAV_H - 8
        if self.song_sel >= self.song_scroll + rows:
            self.song_scroll = self.song_sel - rows + 1
        elif self.song_sel < self.song_scroll:
            self.song_scroll = self.song_sel
        if not songs:
            self._empty_hint(top, bottom, "这个文件夹没有歌曲")
            return
        simplified = self.settings.get("simplified", False)
        for i in range(self.song_scroll, min(n, self.song_scroll + rows)):
            s = songs[i]
            y = top + (i - self.song_scroll) * SONG_ROW_H
            self._song_row(12, y, w - 24, SONG_ROW_H - 4, i, s,
                           i == self.song_sel, bool(cur and cur.path == s.path),
                           simplified)

    def _thumb_loop(self):
        """后台解码列表缩略图:解析整首 MP3 很费 CPU,不能放在绘帧线程里。"""
        while True:
            try:
                path, size = self._thumb_q.get(timeout=1.0)
            except Exception:
                continue
            key = (path, size)
            if key in self._thumb_cache:
                continue
            img = None
            try:
                src = cvr.load_local(path)
                if src is not None:
                    img = src.convert("RGB").resize((size, size), Image.LANCZOS)
            except Exception as e:
                logger.error("缩略图解码失败", e)
                img = None
            if img is None:
                # 无封面统一用唱机图(与安卓 drawable/disk.png 同一张,三端一致)
                img = self._deck_full_img(size)
            with self._thumb_lock:
                if len(self._thumb_cache) > 400:
                    self._thumb_cache.clear()
                self._thumb_cache[key] = img

    def _thumb(self, song, size=40):
        """取缩略图。实机只读缓存(缺则交给后台解码);
        离屏截图时同步解码,保证单帧也能看到封面。"""
        key = (song.path, size)
        if config.OFFSCREEN:
            with self._thumb_lock:
                if key in self._thumb_cache:
                    return self._thumb_cache[key]
            try:
                src = cvr.load_local(song.path)
                img = src.convert("RGB").resize((size, size), Image.LANCZOS) if src else None
            except Exception:
                img = None
            if img is None:
                img = self._deck_full_img(size)
            self._thumb_cache[key] = img
            return img
        with self._thumb_lock:
            hit = key in self._thumb_cache
            if hit:
                return self._thumb_cache[key]
        if not hit:
            self._thumb_q.put((song.path, size))
        return None

    def _song_row(self, x, y, w, hh, i, song, selected, playing, simplified):
        ui = self.ui
        if selected:
            ui.rect_r([x, y, x + w, y + hh], 10, fill=ui.tint(ui.highlight, 0.12))
            ui.rect_r([x, y + 6, x + 4, y + hh - 6], 2, fill=ui.highlight)
        tx = x + 14
        if not simplified:
            mark = "▶" if playing else "%d" % (i + 1)
            ui.text((tx + 12, y + hh // 2), mark, size=15,
                    color=ui.highlight if playing else ui.text_sub, anchor="mm")
            tx += 28
        # 40x40 缩略图(对齐原项目 SongItem:圆角 6dp,底色 surfaceVariant)
        ts = 40
        ty = y + (hh - ts) // 2
        ui.rect_r([tx, ty, tx + ts, ty + ts], 6, fill=ui.button)
        img = self._thumb(song, ts)
        if img is not None:
            ui.paste_cover(img, [tx, ty, tx + ts, ty + ts], rounded=6)
        else:
            ui.icon_aa(tx + ts // 2, ty + ts // 2, "note",
                       ui.tint(ui.fg, 0.40), r=11)
        tx += ts + 14
        col = ui.highlight if playing else ui.fg
        sub = song.artist or song.folder_name
        if song.duration:
            sub = "%s · %s" % (sub, fmt_time(song.duration))
        ui.text((tx, y + hh // 2 - 9), ui.clip(song.title, 21, w - (tx - x) - 60),
                size=21, color=col, anchor="lm")
        ui.text((tx, y + hh // 2 + 12), ui.clip(sub, 14, w - (tx - x) - 60),
                size=14, color=ui.text_sub, anchor="lm")
        if song.path in self.favs:
            ui.icon_aa(x + w - 22, y + hh // 2, "heart", ui.heart, r=9)

    def _empty_hint(self, top, bottom, msg=None):
        ui = self.ui
        w = ui.screen_width
        cy = (top + bottom) // 2
        ui.icon_aa(w // 2, cy - 46, "note", ui.tint(ui.fg, 0.35), r=30)
        ui.text_centered(w // 2, cy + 6, tr(msg or "没有找到音乐文件"), size=22,
                         color=ui.text_sub)
        ui.text_centered(w // 2, cy + 34, tr("把歌曲放进 TF 卡 Music 目录后重新扫描"),
                         size=15, color=ui.tint(ui.fg, 0.45))

    # ---------- 播放页 ----------
    def render_player(self):
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        cur = self.playlist.current()
        bottom = h - NAV_H
        btn_cy = bottom - 38          # 上提,避免播放键贴到底部选页栏
        ty = btn_cy - 46
        slider_y = ty - 16
        top = self._hint_off() + 10
        ch = slider_y - top - 14
        cs = min(ch, int(min(w, h) * 0.5))
        if not cur:
            # 这是启动后的默认页,没队列时就会走到这里 —— 必须过 tr()
            ui.text_centered(w // 2, (top + bottom) // 2, tr("未在播放"), size=26,
                             color=ui.text_sub)
            return
        # 左:封面(圆角 12,底色 primary@0.15)
        pad = 14
        cb = [pad, top + max(0, (ch - cs) // 2), pad + cs, top + max(0, (ch - cs) // 2) + cs]
        ui.rect_r(cb, 12, fill=ui.tint(ui.highlight, 0.15))
        if not self._draw_slide(cb, 12):
            if self.song_cover:
                ui.paste_cover(self.song_cover, cb, rounded=12)
            else:
                self._draw_deck(cb)
        tx = pad + cs + 12
        tw = w - pad - tx
        # 歌名行与封面顶部对齐(中心下移半个字高)
        # 歌名用字号而不是假粗体作强调(24px 描边会糊)
        ui.text((tx, cb[1] + 15), ui.clip(cur.title, 26, tw - 60), size=26,
                color=ui.fg, anchor="lm", bold=True)
        sub = "%s - %s" % (cur.artist or "未知歌手", cur.album or cur.folder_name)
        ui.text((tx, cb[1] + 43), ui.clip(sub, 15, tw), size=15,
                color=ui.tint(ui.fg, 0.6), anchor="lm")
        self._render_lyrics(tx, cb[1], tw, cs)
        # 进度条
        pos = self._position()
        dur = self._duration() or cur.duration
        ratio = (pos / dur) if dur else 0
        self._thin_slider(pad, slider_y, w - pad, ratio)
        # 唱臂只配黑胶:有封面(照片/专辑图)时不叠唱针;针尖随进度外圈→标签外,暂停抬起
        if not self.song_cover:
            self._draw_tonearm(cb, pos, dur)
        ui.text((pad, ty), fmt_time(pos), size=13, color=ui.tint(ui.fg, 0.5), anchor="lm")
        if not self.settings.get("simplified", False):
            ui.text_centered(w // 2, ty, "%d/%d" % (self.playlist.index + 1,
                                                    len(self.playlist.items)),
                             size=13, color=ui.tint(ui.fg, 0.4))
        ui.text((w - pad, ty), fmt_time(dur), size=13, color=ui.tint(ui.fg, 0.5), anchor="rm")
        self._button_bar(pad, w - pad, btn_cy)

    def _thin_slider(self, x0, y, x1, ratio):
        ui = self.ui
        ui.line((x0, y), (x1, y), ui.tint(ui.fg, 0.15), width=2)
        px = x0 + int((x1 - x0) * max(0.0, min(1.0, ratio)))
        ui.line((x0, y), (px, y), ui.tint(ui.accent, 0.45), width=2)
        ui.circle(px, y, 6, fill=ui.accent)

    def _button_bar(self, x0, x1, cy, on_dark=False):
        ui = self.ui
        cur = self.playlist.current()
        # 尺寸比例对齐原版:播放键 48dp 圆 + 26dp 图标,其余 Material 图标 24dp
        # 即上一/下一约为播放键直径的 0.5 倍,且不加圆圈底
        slots = [("mode", 13), ("prev", 13), ("play", 26), ("next", 13), ("heart", 12)]
        n = len(slots)
        step = (x1 - x0) / n
        centers = [x0 + step * (i + 0.5) for i in range(n)]
        playing = self._is_playing()
        is_fav = cur and cur.path in self.favs
        # fg 先算好:模式图标要用它,不能等到下面再赋值
        if on_dark:
            fg = "#ffffff"
            dim = "#cfcfcf"
        else:
            fg = ui.fg
            dim = ui.text_sub
        for i, (kind, r) in enumerate(slots):
            cx = centers[i]
            if self.focus == "ctrl" and i == self.ctrl_sel % n:
                ui.circle_aa(cx, cy, r + 9, outline=ui.accent if not on_dark else "#ffffff",
                             width=2)
            if kind == "play":
                ui.circle_aa(cx, cy, r, fill=ui.accent)
                ui.icon_aa(cx, cy, "pause" if playing else "play", "#ffffff",
                           r=int(r * 0.54))
            elif kind == "prev":
                ui.icon_aa(cx, cy, "prev", fg, r=r)
            elif kind == "next":
                ui.icon_aa(cx, cy, "next", fg, r=r)
            elif kind == "mode":
                # 四个模式用同一个颜色:靠图标形状区分模式,不靠颜色。
                # (以前默认态灰、其余橙,用户反馈看着像不同类的控件)
                ui.icon_aa(cx, cy, self._mode_kind(), fg, r=r)
            else:
                ui.icon_aa(cx, cy, "heart", ui.heart if is_fav else dim, r=r)

    def _is_playing(self):
        """优先读看门狗本帧已经取过的快照。以前这里每帧发一次
        get_property pause 的阻塞 IPC(超时 0.3s),既是卡顿源
        也是切歌瞬间挤占 mpv 的原因之一。"""
        if not (self.player and self.player.alive()) or not self._loaded:
            return False
        st = self._probe or {}
        if "pause" in st:
            return not bool(st["pause"])
        return not self.player.is_paused()

    def _mode_kind(self):
        return {lib.NORMAL: "order", lib.REPEAT_FOLDER: "repeat",
                lib.REPEAT_ONE: "repeat_one", lib.SHUFFLE: "shuffle"}[self.playlist.mode]

    def _video_note(self):
        """当前曲目是不是视频(视频一律不联网,歌词区要说明原因)。"""
        cur = self.playlist.current()
        return bool(cur and lib.is_video(cur.path))

    def _render_lyrics(self, x, y, wmax, hmax):
        ui = self.ui
        offset = OFFSETS[self.settings.get("lyric_offset_idx", 3)]
        size = LYRIC_SIZES[self.settings.get("lyric_size", 1)]
        # 居中行不得进入标题带(屏幕矮、cs 变小时 y+hmax//2 会顶到歌名/歌手两行)
        cy = y + max(LYRIC_HEAD + size // 2, hmax // 2)
        if not self.song_lyrics or not self.song_lyrics.usable():
            if self._video_note():
                # 分两行画 —— 单行在窄屏上会被 clip 成省略号
                ui.text_centered(x + wmax // 2, cy - 15, tr("当前是视频文件"),
                                 size=20, color=ui.text_sub, max_width=wmax)
                ui.text_centered(x + wmax // 2, cy + 15,
                                 tr("不联网获取 歌词/封面 信息"),
                                 size=18, color=ui.tint(ui.text_sub, 0.75),
                                 max_width=wmax)
                return
            if self.lyric_state == "pending":
                msg = "正在获取歌词…"
            elif self.lyric_state == "none":
                msg = "未找到匹配歌词"
            elif not self.settings.get("online_lyrics", True):
                msg = "未开启在线歌词"
            else:
                msg = "暂无歌词"
            ui.text_centered(x + wmax // 2, cy, tr(msg),
                             size=20, color=ui.text_sub, max_width=wmax)
            return
        pos = self._position()
        idx = self.song_lyrics.active_index(pos, offset)
        if self.song_lyrics.plain:
            # 只有无时间轴的纯文本歌词才整段列出。纯音乐命中到的往往就是
            # 「此歌曲为没有填词的纯音乐」那一行,从区顶起画会直接压在歌名上
            # (实拍坑),所以让开 LYRIC_HEAD 并按剩余高度限行数。
            top = y + LYRIC_HEAD
            step = size + 8
            lines = [t for _s, t in self.song_lyrics.lines]
            for k, line in enumerate(lines[:max(1, (y + hmax - top) // step)]):
                ui.text((x, top + k * step), ui.clip(line, size, wmax),
                        size=size, color=ui.text_sub, anchor="la")
            return
        if idx < 0:
            # 带时间轴但还没唱到第一句:仅居中暗显首句。
            # 之前这里落入"整段列出"分支,导致满屏歌词很乱。
            ui.text_centered(x + wmax // 2, cy,
                             self.song_lyrics.lines[0][1], size=size,
                             color=ui.tint(ui.fg, 0.28), max_width=wmax)
            return
        # 当前句用满色,上下句压到 30% 左右 —— 之前用 text_sub
        # 与当前句对比不够,一眼看不出在唱哪行
        ui.text_centered(x + wmax // 2, cy, self.song_lyrics.lines[idx][1],
                         size=size, color=ui.fg, max_width=wmax, bold=True)
        if idx - 1 >= 0:
            ui.text_centered(x + wmax // 2, cy - (size + 12),
                             self.song_lyrics.lines[idx - 1][1], size=size - 3,
                             color=ui.tint(ui.fg, 0.30), max_width=wmax)
        if idx + 1 < len(self.song_lyrics.lines):
            ui.text_centered(x + wmax // 2, cy + (size + 12),
                             self.song_lyrics.lines[idx + 1][1], size=size - 3,
                             color=ui.tint(ui.fg, 0.30), max_width=wmax)

    def _draw_slide(self, box, rounded=12):
        """切歌封面动画(对齐安卓):旧图淡出 + 新图按方向滑入,SLIDE_S 秒。
        返回 True 表示本帧已画完(调用方不要再画静态封面)。"""
        ui = self.ui
        if not self._slide_t:
            return False
        k = (time.time() - self._slide_t) / SLIDE_S
        if k >= 1.0:
            self._slide_t = 0.0
            self._slide_old = None
            return False
        x0, y0, x1, y1 = box
        w, h = x1 - x0, y1 - y0
        if w < 8 or h < 8:
            return False
        mask = ui._round_mask((w, h), rounded)
        # 旧帧淡出 → 新帧按方向滑入(无封面时两者的“帧”就是旋转中的唱片图)
        old_src = self._cover_frame(self._slide_old, w, h)
        ui.active_image.paste(old_src, (x0, y0), mask.point(lambda v: int(v * (1.0 - k))))
        new_src = self._cover_frame(self.song_cover, w, h)
        dx = int(self._slide_dir * (1.0 - k) * w)
        sx0, sx1 = max(0, -dx), min(w, w - dx)
        if sx1 > sx0:
            sub = new_src.crop((sx0, 0, sx1, h))
            m = mask.crop((sx0 + dx, 0, sx1 + dx, h)).point(lambda v: int(v * k))
            ui.active_image.paste(sub, (x0 + sx0 + dx, y0), m)
        return True

    def _draw_tonearm(self, box, pos_sec, dur_sec):
        """唱臂叠在面板上:枢轴/臂长用面板归一化坐标(与 gen_deck.py 一致),
        针尖随播放进度从外圈滑到标签外缘;self._arm_lift 0=落在盘上 1=抬起(暂停)。
        图层按角度量化缓存,见 _arm_layer。"""
        ui = self.ui
        x0, y0, x1, y1 = box
        W = x1 - x0
        if W < 60:
            return
        cx = x0 + W * DECK_DISK_C[0]
        cy = y0 + W * DECK_DISK_C[1]
        rd = W * DECK_DISK_R
        px = x0 + W * DECK_PIVOT[0]
        py = y0 + W * DECK_PIVOT[1]
        arm = W * DECK_ARM
        lift = getattr(self, "_arm_lift", 0.0)
        # 严格按进度:用户要求 20 分钟的歌必须 20 分钟走完,不封顶
        k = max(0.0, min(1.0, (pos_sec or 0.0) / dur_sec)) if dur_sec and dur_sec > 0 else 0.0
        rho = rd * (DECK_RHO[0] - (DECK_RHO[0] - DECK_RHO[1]) * k)
        dx0, dy0 = px - cx, py - cy
        dd = math.hypot(dx0, dy0)
        a = (rho * rho + dd * dd - arm * arm) / (2.0 * dd)
        h2 = rho * rho - a * a
        h = math.sqrt(h2) if h2 > 0 else 0.0
        ux0, uy0 = dx0 / dd, dy0 / dd
        tx = cx + a * ux0 - h * uy0                   # 圆(转盘,rho)∩圆(枢轴,臂长)
        ty = cy + a * uy0 + h * ux0
        if lift > 0.0:
            ang = math.radians(-DECK_LIFT * lift)     # 抬起:针头向盘外摆开
            ca, sa = math.cos(ang), math.sin(ang)
            ddx, ddy = tx - px, ty - py
            tx = px + ddx * ca - ddy * sa
            ty = py + ddx * sa + ddy * ca
        # 用“臂的绝对角度”做缓存 key:同一角度必然同一图层,与 progress/lift 的组合无关。
        # cProfile 实测每帧重建图层+超采样缩回要 23ms(占播放页渲染的 42%),
        # 而唱臂整首歌才扫 20°,绝大多数帧应该吃缓存。
        key = (W, int(round(math.degrees(math.atan2(ty - py, tx - px)) / ARM_STEP)))
        cache = getattr(self, "_arm_cache", None)
        if cache is None:
            cache = self._arm_cache = {}
        hit = cache.get(key)
        if hit is None:
            hit = self._arm_layer(px, py, tx, ty, rd)
            if len(cache) > 12:                       # 切歌/seek 角度回头时清一轮
                cache.clear()
            cache[key] = hit
        lay, ox, oy = hit
        ui.active_image.paste(lay, (ox, oy), lay)

    def _arm_layer(self, px, py, tx, ty, rd):
        """画一张唱臂图层:先画到 ARM_SS 倍超采样再缩回,否则斜边全是锯齿。
        返回 (图层, 左上角 x, 左上角 y)。"""
        from PIL import ImageDraw
        S = ARM_SS
        pad = int(rd * 0.42)
        bx0 = int(min(px, tx)) - pad
        by0 = int(min(py, ty)) - pad
        bx1 = int(max(px, tx)) + pad
        by1 = int(max(py, ty)) + pad
        lw, lh = max(1, bx1 - bx0), max(1, by1 - by0)
        lay = Image.new("RGBA", (lw * S, lh * S), (0, 0, 0, 0))
        dl = ImageDraw.Draw(lay)
        ax, ay = (px - bx0) * S, (py - by0) * S
        bx, by = (tx - bx0) * S, (ty - by0) * S
        vx, vy = bx - ax, by - ay
        ln = math.hypot(vx, vy) or 1.0
        ux, uy = vx / ln, vy / ln
        nx, ny = -uy, ux
        tube, tube2 = (44, 46, 52), (92, 97, 107)
        # 极淡的接触阴影(只给一点悬浮感,重了在小图上就脏)
        dl.line([(ax, ay + rd * 0.016 * S), (bx, by + rd * 0.016 * S)], fill=(8, 6, 4, 70),
                width=max(2, int(rd * 0.030 * S)))
        # 管身:一条深色细管 + 一侧更细的亮边
        dl.line([(ax, ay), (bx, by)], fill=tube, width=max(2, int(rd * 0.030 * S)))
        dl.line([(ax + nx * rd * 0.006 * S, ay + ny * rd * 0.006 * S),
                 (bx + nx * rd * 0.005 * S, by + ny * rd * 0.005 * S)],
                fill=tube2, width=max(1, int(rd * 0.010 * S)))
        # 唱头块 + 针尖亮点
        hl, hw = rd * 0.10 * S, rd * 0.030 * S
        sx, sy = bx - ux * hl, by - uy * hl
        dl.polygon([(sx + nx * hw, sy + ny * hw), (bx + nx * hw * 0.8, by + ny * hw * 0.8),
                    (bx - nx * hw * 0.8, by - ny * hw * 0.8), (sx - nx * hw, sy - ny * hw)],
                   fill=(28, 29, 33))
        tr = rd * 0.014 * S
        dl.ellipse([bx - tr, by - tr, bx + tr, by + tr], fill=(186, 192, 202))
        # 枢轴盖压在臂根上(与面板上那个小枢轴对齐)
        cap = rd * 0.030 * S
        dl.ellipse([ax - cap, ay - cap, ax + cap, ay + cap], fill=(46, 48, 54),
                   outline=(150, 156, 166), width=max(2, int(rd * 0.007 * S)))
        dl.ellipse([ax - cap * 0.3, ay - cap * 0.3, ax + cap * 0.3, ay + cap * 0.3],
                   fill=(200, 206, 216))
        rs = getattr(Image, "Resampling", Image).LANCZOS
        lay = lay.resize((lw, lh), rs)
        return lay, bx0, by0

    def _deck_img(self, side):
        """唱机面板 deck.png 按边长缓存(缺文件返回 None → 退回纯唱片)。"""
        try:
            cache = getattr(self, "_deck_cache", None)
            if cache is None:
                cache = self._deck_cache = {}
            hit = cache.get(side)
            if hit is not None:
                return hit or None
            if not os.path.isfile(config.DECK_FILE):
                cache[side] = False
                return None
            im = Image.open(config.DECK_FILE).convert("RGBA")
            rs = getattr(Image, "Resampling", Image).LANCZOS
            im = im.resize((side, side), rs)
            cache[side] = im
            return im
        except Exception:
            return None

    def _deck_full_img(self, size):
        """列表缩略图用的静态唱机图(deck_full.png,面板+黑胶+唱臂,与安卓同源)。"""
        try:
            cache = getattr(self, "_deckfull_cache", None)
            if cache is None:
                cache = self._deckfull_cache = {}
            hit = cache.get(size)
            if hit is not None:
                return hit or None
            if not os.path.isfile(config.DECK_FULL_FILE):
                cache[size] = False
                return None
            im = Image.open(config.DECK_FULL_FILE).convert("RGB")
            rs = getattr(Image, "Resampling", Image).LANCZOS
            im = im.resize((size, size), rs)
            cache[size] = im
            return im
        except Exception:
            return None

    def _deck_frame(self, w, h):
        """唱机一帧图(RGBA):木纹面板 + 旋转黑胶。切歌动画也用这个源。"""
        fr = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        panel = self._deck_img(w)
        if panel is None:
            # 降级:没面板图就把唱片居中铺满(旧观感)
            r = int(min(w, h) * 0.44)
            vin = self._vinyl_img(max(8, int(round(r * 2 / VINYL_FILL))), self.cover_angle)
            if vin is not None:
                fr.paste(vin, ((w - vin.width) // 2, (h - vin.height) // 2), vin)
            return fr
        fr.paste(panel, (0, 0), panel)
        rd = int(w * DECK_DISK_R)
        vin = self._vinyl_img(rd * 2, self.cover_angle)
        if vin is not None:
            fr.paste(vin, (int(w * DECK_DISK_C[0]) - rd, int(h * DECK_DISK_C[1]) - rd), vin)
        return fr

    def _draw_deck(self, box):
        """无封面时画整台唱机(唱臂由 _draw_tonearm 叠在最上层)。"""
        x0, y0, x1, y1 = box
        w, h = x1 - x0, y1 - y0
        if w < 40 or h < 40:
            return
        fr = self._deck_frame(w, h)
        self.ui.active_image.paste(fr, (x0, y0), fr)

    def _cover_frame(self, cover, w, h):
        """切歌动画用的一帧图(w×h):有封面裁封面;无封面用整台唱机。
        无封面时也要走同一条渲染路径,否则动画结束瞬间会跳一下。"""
        if cover is not None:
            return self.ui.cover_fit(cover, w, h, 12)
        fr = Image.new("RGB", (w, h), self.ui.tint(self.ui.highlight, 0.15))
        deck = self._deck_frame(w, h)
        fr.paste(deck, (0, 0), deck)
        return fr

    def _vinyl_img(self, side, angle=0.0):
        """按目标边长取一份无封面唱片(disk.png,三端同一张)。
        angle 以 6° 为步进量化后缓存(base + 当前旋转帧;每帧都 rotate 太贵,
        但 6° 一换在黑胶转速下足够连贯)。缺文件/失败返 None → 退回旧手绘。"""
        try:
            from PIL import Image
            cache = getattr(self, "_vinyl_cache", None)
            if cache is None:
                cache = self._vinyl_cache = {}
            q = int(round((angle % 360) / VINYL_STEP)) % int(round(360 / VINYL_STEP))
            ent = cache.get(side)
            if ent is not None and ent[0] == q:
                return ent[1]
            base = ent[2] if ent is not None else None
            if base is None:
                if not os.path.isfile(config.DISK_FILE):
                    cache[side] = (q, None, None)
                    return None
                base = Image.open(config.DISK_FILE).convert("RGBA")
                # Pillow 9 没有 Image.Resampling,10+ 才有 —— 两边都兼容
                rs = getattr(Image, "Resampling", Image).LANCZOS
                base = base.resize((side, side), rs)
            if q == 0:
                img = base
            else:
                # 只转 RGB,圆周边缘沿用原 alpha:整张 RGBA 一起转会把透明/不透明
                # 边界重新采样,缩到 200px 后就是一圈锯齿;而圆形轮廓旋转后不变。
                rs2 = getattr(Image, "Resampling", Image).BILINEAR
                mask = base.getchannel("A")
                rgb = Image.new("RGB", base.size, (0, 0, 0))
                rgb.paste(base, (0, 0), base)
                rot = rgb.rotate(-q * VINYL_STEP, resample=rs2)
                img = Image.merge("RGBA", (*rot.split(), mask))
            cache[side] = (q, img, base)
            return img
        except Exception:
            return None

    def render_full(self):
        """全屏播放(对齐原项目 FullScreenMode):
        封面铺满 / 歌词层(封面模糊作底),底部强遮罩 + 7 个圆形按钮。"""
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        cur = self.playlist.current()
        if not cur:
            self.screen = ""
            return
        bg = self.song_cover
        if self.full_lyrics:
            if bg is not None:
                # 用户要求全屏不要模糊封面:直接铺原图,靠半透黑底保证歌词可读
                ui.paste_cover(bg, [0, 0, w, h])
                ui.overlay([0, 0, w, h], "#000000", 0.45)
            else:
                # 无封面:以前是纯色平铺,很单调 → 改成深色垂直渐变 + 居中唱机。
                # 渐变按尺寸缓存,不然每帧画几百条线白扔几毫秒。
                from PIL import ImageDraw as _ID
                grad = getattr(self, "_full_grad", None)
                if grad is None or grad.size != (w, h):
                    grad = Image.new("RGB", (w, h))
                    gd = _ID.Draw(grad)
                    for yy in range(h):
                        gd.line((0, yy, w, yy),
                                ui._blend_hex("#26313f", "#0a0e14", yy / max(1, h - 1)))
                    self._full_grad = grad
                ui.active_image.paste(grad, (0, 0))
                # 控件收起后整屏都是它的地盘 → 按屏高放大;
                # 控件还在时仍要给歌名/进度条/按钮留位置,只能缩小上移。
                if self._chrome_hidden:
                    side = int(h * 0.94)
                    cyc = h // 2
                else:
                    side = int(min(w, h) * 0.56)
                    cyc = int(h * 0.355)
                dbox = [(w - side) // 2, cyc - side // 2,
                        (w + side) // 2, cyc + side // 2]
                self._draw_deck(dbox)
                _dur0 = self._duration() or (cur.duration or 0)
                self._draw_tonearm(dbox, self._position(), _dur0)
                ui.overlay([0, 0, w, h], "#000000", 0.22)
            self._render_full_lyrics(40, 40, w - 80, h - 190)
        else:
            if bg is not None:
                ui.paste_cover(bg, [0, 0, w, h])
            else:
                ui.fill([0, 0, w, h], "#000000")
                side = min(w, h) - 150
                dbox = [(w - side) // 2, (h - side) // 2 - 40,
                        (w + side) // 2, (h + side) // 2 - 40]
                self._draw_deck(dbox)
                _cd = self.playlist.current()
                _dur = self._duration() or (_cd.duration if _cd else 0)
                self._draw_tonearm(dbox, self._position(), _dur)
        # 沉浸模式:控件已收起,只留封面/歌词层
        if self._chrome_hidden:
            return
        # 底部遮罩:保证按钮在任何封面上都看得清
        ui.overlay([0, h - 176, w, h], "#000000", 0.38)
        ui.overlay([0, h - 132, w, h], "#000000", 0.50)
        # 顶部小遮罩 + 状态行
        ui.overlay([0, 0, w, 34], "#000000", 0.35)
        mode = tr("歌词层") if self.full_lyrics else tr("封面图")
        ui.text((14, 17), tr("全屏 · %s") % mode, size=14, color="#ffffff", anchor="lm")
        ui.text((w - 14, 17), tr("B 退出   MENU 切换   ←→ ±10s"), size=14,
                color="#ffffff", anchor="rm")
        # 歌名 / 歌手
        ui.text_centered(w // 2, h - 158, ui.clip(cur.title, 26, w - 60),
                         size=26, color="#ffffff", bold=True)
        ui.text_centered(w // 2, h - 136,
                         "%s - %s" % (cur.artist or "未知歌手", cur.album or cur.folder_name),
                         size=14, color="#d8d8d8")
        # 进度(主题色,不再用硬编码白色轨道)
        pos = self._position()
        dur = self._duration() or cur.duration
        ratio = (pos / dur) if dur else 0
        self._thin_slider_dark(24, h - 104, w - 24, ratio)
        ui.text((24, h - 88), fmt_time(pos), size=13, color="#dddddd", anchor="lm")
        ui.text_centered(w // 2, h - 88, "%d/%d" % (self.playlist.index + 1,
                                                    len(self.playlist.items)),
                         size=13, color="#bbbbbb")
        ui.text((w - 24, h - 88), fmt_time(dur), size=13, color="#dddddd", anchor="rm")
        # 按钮行:与播放页同一套主题色与尺寸比例,不再单独画一套
        self._button_bar(24, w - 24, h - 40, on_dark=True)

    def _thin_slider_dark(self, x0, y, x1, ratio):
        ui = self.ui
        ui.line((x0, y), (x1, y), "#ffffff", width=2)
        px = x0 + int((x1 - x0) * max(0.0, min(1.0, ratio)))
        ui.line((x0, y), (px, y), ui.accent, width=3)
        ui.circle_aa(px, y, 6, fill="#ffffff")

    def _blurred(self, img):
        """歌词层背景:封面高斯模糊(按曲缓存,避免每帧重算)。"""
        cur = self.playlist.current()
        key = cur.path if cur else None
        if self._blur_cache and self._blur_cache[0] == key:
            return self._blur_cache[1]
        try:
            from PIL import ImageFilter
            small = img.convert("RGB").resize((180, 180))
            small = small.filter(ImageFilter.GaussianBlur(9))
            out = small.resize((self.ui.screen_width, self.ui.screen_height), 3)
        except Exception:
            out = img.convert("RGB")
        self._blur_cache = (key, out)
        return out

    def _render_full_lyrics(self, x, y, wmax, hmax):
        """歌词层:当前行居中放大,上下各给几行。"""
        ui = self.ui
        offset = OFFSETS[self.settings.get("lyric_offset_idx", 3)]
        if not self.song_lyrics or not self.song_lyrics.usable():
            # 全屏不再显示「当前是视频文件 / 不联网获取…」那两行(用户要求):
            # 无封面时这里要被唱机大图占满,叠文字很难看。播放页右侧仍保留该提示。
            if self._chrome_hidden:
                ui.text_centered(x + wmax // 2, ui.screen_height - 60, tr("暂无歌词"),
                                 size=20, color="#9aa3b2", max_width=wmax)
            else:
                ui.text_centered(x + wmax // 2, y + hmax // 2, tr("暂无歌词"),
                                 size=24, color="#dddddd", max_width=wmax)
            return
        pos = self._position()
        idx = self.song_lyrics.active_index(pos, offset)
        cx = x + wmax // 2
        if self._chrome_hidden or self.song_cover is None:
            # 沉浸模式(控件已收起)或无封面全屏:底部只留当前句 + 下一句,
            # 不加粗、字号收小。无封面时走这套是为了不压在居中唱机上。
            # 位置按屏底算,不跟着 hmax 走(原本底部 190px 是留给控件的)。
            # 控件还在时(只可能是无封面那种)贴屏底会撞上进度条、按钮和歌名行,
            # 改放到顶部状态行下方。
            cur_y = (ui.screen_height - 74) if self._chrome_hidden else 64
            if idx < 0:
                ui.text_centered(cx, cur_y, self.song_lyrics.lines[0][1],
                                 size=22, color="#e8e8e8", max_width=wmax)
                return
            ui.text_centered(cx, cur_y, self.song_lyrics.lines[idx][1],
                             size=22, color="#ffffff", max_width=wmax)
            if idx + 1 < len(self.song_lyrics.lines):
                ui.text_centered(cx, cur_y + 32, self.song_lyrics.lines[idx + 1][1],
                                 size=18, color="#9aa3b2", max_width=wmax)
            return
        if idx < 0:
            # 还没唱到第一句:只暗显首句,不整段铺列
            ui.text_centered(cx, y + hmax // 2, self.song_lyrics.lines[0][1],
                             size=24, color="#8f97a6", max_width=wmax)
            return
        ui.text_centered(cx, y + hmax // 2, self.song_lyrics.lines[idx][1],
                         size=30, color="#ffffff", max_width=wmax, bold=True)
        if idx - 1 >= 0:
            ui.text_centered(cx, y + hmax // 2 - 44, self.song_lyrics.lines[idx - 1][1],
                             size=20, color="#8f97a6", max_width=wmax)
        if idx + 1 < len(self.song_lyrics.lines):
            ui.text_centered(cx, y + hmax // 2 + 44, self.song_lyrics.lines[idx + 1][1],
                             size=20, color="#8f97a6", max_width=wmax)

    # ---------- 设置页(分组主页 → 组内项 → 候选值) ----------
    def _list_page(self, row_step, nav_top=True):
        """当前屏能放几行设置卡片。nav_top=False 表示不预留面包屑顶栏。"""
        h = self.ui.screen_height
        top = self._chrome_top() + (TOPBAR_H if nav_top else 0) + 8
        bottom = h - NAV_H - 6
        return max(3, int(bottom - top) // max(1, row_step))

    def render_settings(self):
        if self.set_level == 3:
            self._render_eq_editor()
        elif self.set_level == 2:
            self._render_set_options()
        elif self.set_level == 1:
            self._render_set_rows()
        else:
            self._render_set_home()

    def _render_set_home(self):
        """第一层:只列分组,每行带上当前配置的摘要。"""
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        groups = self._setting_groups()
        if not groups:
            return
        page = self._list_page(GROUP_ROW_H + SET_GAP, nav_top=False)
        start, end = self._list_view(len(groups), self.set_sel, page)
        top = self._chrome_top() + 10
        for i in range(start, end):
            g = groups[i]
            self._group_card(16, top + (i - start) * (GROUP_ROW_H + SET_GAP),
                             w - 32, g, i == self.set_sel)
        self._page_mark(len(groups), self.set_sel, page, top, h)

    def _group_card(self, x, y, w, g, selected):
        ui = self.ui
        hh = GROUP_ROW_H
        bg = ui.button if not selected else ui.tint(ui.highlight, 0.20)
        ui.rect_r([x, y, x + w, y + hh], 14, fill=bg)
        if selected:
            # 选中态:细描边 + 左侧高亮竖条(整块反白看上去像选中了一个矩形,
            # 不像安卓的卡片;靠边条指示当前项更接近 Material)
            ui.rect_r([x, y, x + w, y + hh], 14, outline=ui.tint(ui.highlight, 0.60), width=2)
            ui.rect_r([x + 3, y + 13, x + 7, y + hh - 13], 2, fill=ui.highlight)
        cy = y + hh // 2
        ui.rect_r([x + 14, cy - 18, x + 50, cy + 18], 12,
                  fill=ui.tint(ui.highlight, 0.16))
        ui.icon_aa(x + 32, cy, g.get("icon", "info"), ui.highlight, r=12)
        tx = x + 62
        ui.text((tx, cy - 9), tr(g["label"]), size=21, color=ui.fg, anchor="lm", bold=True)
        ui.text((tx, cy + 12), ui.clip(tr(g.get("sub", "")), 14, w - 116), size=14,
                color=ui.text_sub, anchor="lm")
        if g.get("kind") == "action":
            # 退出程序这种直接执行项:右侧给动作词而不是“进去”的箭头
            ui.text((x + w - 16, cy), tr(g.get("right", "")), size=15,
                    color=ui.highlight, anchor="rm")
        else:
            ui.icon_aa(x + w - 22, cy, "chevron", ui.tint(ui.fg, 0.35), r=10)

    def _page_mark(self, n, sel, page, top, h):
        """右侧翻页指示:页数多于 1 时才画,兼做当前位置条。"""
        if page >= n:
            return
        ui = self.ui
        w = ui.screen_width
        cur = (sel // page) + 1
        total = (n + page - 1) // page
        label = "%d/%d" % (cur, total)
        ui.text((w - 10, h - NAV_H - 18), label, size=13,
                color=ui.text_sub, anchor="rm")
        bottom = h - NAV_H - 12
        track = max(24, bottom - top)
        bar_h = max(18, int(track * page / n))
        pos = (sel // page) / max(1, total - 1) if total > 1 else 0
        by = top + int((track - bar_h) * pos)
        ui.rect_r([w - 7, by, w - 3, by + bar_h], 2, fill=ui.tint(ui.fg, 0.28))

    def _render_set_rows(self):
        """第二层:当前分组的具体设置项。"""
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        g = self._current_group()
        rows = g.get("rows") or []
        if not rows:
            return
        self._topbar(tr(g.get("label", "设置")), right=tr("%d 项", len(rows)),
                     back=True)
        page = self._list_page(SET_ROW_H + SET_GAP)
        start, end = self._list_view(len(rows), self.row_sel, page)
        top = self._chrome_top() + TOPBAR_H + 8
        for i in range(start, end):
            self._set_card(16, top + (i - start) * (SET_ROW_H + SET_GAP),
                           w - 32, rows[i], i == self.row_sel)
        self._page_mark(len(rows), self.row_sel, page, top, h)

    def _render_set_options(self):
        """第三层:某一项的候选值(单选确认 / 多选直接翻转)。"""
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        rows = self._settings_rows()
        if not rows:
            self.set_level = 0
            return
        r = rows[min(self.row_sel, len(rows) - 1)]
        n = self._opt_count(r)
        self._topbar(tr(r["label"]),
                     right=tr("多选") if r["kind"] == "flags" else tr("单选"),
                     back=True)
        page = self._list_page(OPT_ROW_H + SET_GAP)
        start, end = self._list_view(n, self.opt_sel, page)
        top = self._chrome_top() + TOPBAR_H + 8
        for i in range(start, end):
            self._opt_card(16, top + (i - start) * (OPT_ROW_H + SET_GAP),
                           w - 32, r, i, i == self.opt_sel)
        self._page_mark(n, self.opt_sel, page, top, h)

    def _render_eq_editor(self):
        """均衡器逐段编辑页:10 个纵向柱状滑块,中轴为 0 dB。"""
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        gains = eqmod.normalize(self.settings.get("eq_gains") or
                                [0] * eqmod.N_BANDS)
        sel = max(0, min(eqmod.N_BANDS - 1, self.eq_band_sel))
        self._topbar(tr("均衡器 · 自定义"), right=tr("±%d dB") % eqmod.GAIN_MAX,
                     back=True)
        top = self._chrome_top() + TOPBAR_H + 6
        bottom = h - NAV_H - 46               # 留一行提示
        area_x = 18
        area_w = w - 36
        n = eqmod.N_BANDS
        col_w = area_w // n
        bar_w = max(10, col_w - 12)
        cy = (top + bottom) // 2
        half_h = max(40, min(130, (bottom - top) // 2 - 22))
        # 中轴参考线
        ui.line((area_x, cy), (area_x + area_w, cy),
                ui.tint(ui.fg, 0.18), width=1)
        for i in range(n):
            cx = area_x + col_w * i + col_w // 2
            g = int(gains[i])
            active = (i == sel)
            fill = ui.accent if active else ui.tint(ui.fg, 0.35)
            # 柱长
            mag = abs(g)
            bar_h = int(round(mag / float(eqmod.GAIN_MAX) * half_h)) if mag else 0
            if bar_h > 0:
                if g >= 0:
                    ui.rect_r([cx - bar_w // 2, cy - bar_h,
                               cx + bar_w // 2, cy], 3, fill=fill)
                else:
                    ui.rect_r([cx - bar_w // 2, cy,
                               cx + bar_w // 2, cy + bar_h], 3, fill=fill)
            else:
                ui.rect([cx - bar_w // 2, cy - 1, cx + bar_w // 2, cy + 1], fill=fill)
            # 边框
            ui.rect_r([cx - bar_w // 2 - 2, cy - half_h - 2,
                       cx + bar_w // 2 + 2, cy + half_h + 2], 5,
                      outline=(ui.highlight if active else ui.tint(ui.fg, 0.18)),
                      width=(2 if active else 1))
            # 频段标签(底部)
            ui.text_centered(cx, cy + half_h + 14, eqmod.BAND_LABELS[i], size=13,
                             color=(ui.highlight if active else ui.text_sub))
            # 当前选中项顶部显示 dB
            if active:
                ui.text_centered(cx, cy - half_h - 14,
                                 ("%+d" % g) if g else "0",
                                 size=15, color=ui.highlight)
        # 底部提示
        hint = tr("↑↓ 选频段 · ←→ ±1dB · X 当前归零 · Y 全归零 · A 应用 · B 取消")
        ui.text_centered(w // 2, h - NAV_H - 20, hint, size=13, color=ui.text_sub)

    def _opt_card(self, x, y, w, row, i, cursor):
        ui = self.ui
        hh = OPT_ROW_H
        chosen = self._opt_selected(row, i)
        bg = ui.button if not cursor else ui.tint(ui.highlight, 0.30)
        ui.rect_r([x, y, x + w, y + hh], 12, fill=bg)
        if cursor:
            ui.rect_r([x, y, x + w, y + hh], 12, outline=ui.highlight, width=2)
        cy = y + hh // 2
        if row["kind"] == "flags":
            box = 22
            ui.rect_r([x + 18, cy - box // 2, x + 18 + box, cy + box // 2], 6,
                      fill=ui.accent if chosen else None,
                      outline=ui.accent if chosen else ui.tint(ui.fg, 0.35),
                      width=2)
            if chosen:
                ui.line((x + 23, cy), (x + 27, cy + 5), "#ffffff", width=3)
                ui.line((x + 27, cy + 5), (x + 35, cy - 6), "#ffffff", width=3)
        else:
            rad = 11
            ui.circle(x + 18 + rad, cy, rad, fill=None,
                      outline=ui.accent if chosen else ui.tint(ui.fg, 0.35),
                      width=2)
            if chosen:
                ui.circle(x + 18 + rad, cy, rad - 5, fill=ui.accent)
        ui.text((x + 58, cy), ui.clip(self._opt_label_at(row, i), 20, w - 150),
                size=20, color=ui.fg if chosen else ui.tint(ui.fg, 0.7),
                anchor="lm", bold=chosen)
        if chosen:
            ui.text((x + w - 18, cy),
                    tr("使用中") if row["kind"] != "flags" else tr("已启用"),
                    size=14, color=ui.accent, anchor="rm")

    def _set_card(self, x, y, w, r, selected):
        ui = self.ui
        hh = SET_ROW_H
        bg = ui.button if not selected else ui.tint(ui.highlight, 0.30)
        ui.rect_r([x, y, x + w, y + hh], 12, fill=bg)
        if selected:
            ui.rect_r([x, y, x + w, y + hh], 12, outline=ui.highlight, width=2)
        cy = y + hh // 2
        ui.icon_aa(x + 26, cy, r.get("icon", "info"), ui.highlight, r=11)
        rx = x + w - 16
        kind = r["kind"]
        right_w = 0
        if kind == "toggle":
            on = bool(self.settings.get(r["key"], r.get("default", False)))
            bw, bh = 46, 26
            ui.rect_r([rx - bw, cy - bh // 2, rx, cy + bh // 2], bh // 2,
                      fill=ui.accent if on else ui.tint(ui.fg, 0.20))
            kx = rx - bh // 2 if on else rx - bw + bh // 2
            ui.circle(kx, cy, bh // 2 - 4, fill="#ffffff")
            right_w = bw + 14
        elif kind == "info":
            right_w = 10
        elif kind in ("cycle", "flags"):
            # 这类项点 A 进第三层选,卡片右侧用面包屑箭头表示"还有下一层"
            word = r.get("right", "选择")
            ui.text((rx, cy), tr(word), size=16, color=ui.highlight, anchor="rm")
            ui.icon_aa(rx - ui.measure(tr(word), 16) - 12, cy,
                       "chevron", ui.tint(ui.fg, 0.40), r=8)
            right_w = ui.measure(tr(word), 16) + 34
        else:
            right = tr(r.get("right", ""))
            ui.text((rx, cy), right, size=16, color=ui.highlight, anchor="rm")
            right_w = ui.measure(right, 16) + 14
        avail = w - 48 - right_w - 16
        tx = x + 46
        ui.text((tx, cy - 9), ui.clip(tr(r["label"]), 19, avail), size=19,
                color=ui.fg, anchor="lm")
        sub = self._set_value(r)
        ui.text((tx, cy + 11), ui.clip(sub, 13, avail), size=13,
                color=ui.text_sub, anchor="lm")

    def _render_panel(self, panel):
        """居中弹层:支持纯文本行(使用说明)与 label/value 卡片(关于页)。"""
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        title = panel.get("title", "")
        sub = panel.get("sub", "")
        lines = panel.get("lines") or []
        rows = panel.get("rows") or []
        footer = panel.get("footer", "")
        lh = 26
        rh = 46
        head = 34 if panel.get("logo") else 0
        ph = 44 + head + lh + len(lines) * lh + len(rows) * rh + (28 if footer else 0) + 20
        if sub:
            ph += 24
        pw = min(w - 60, 580)
        py = max(8, (h - ph) // 2)
        px = (w - pw) // 2
        ui.overlay([0, 0, w, h], "#000000", 0.40)
        ui.rect_r([px, py, px + pw, py + ph], 16, fill=ui.bg,
                  outline=ui.tint(ui.highlight, 0.5), width=2)
        y = py + 10
        if head:
            try:
                from PIL import Image
                if os.path.isfile(config.LOGO_FILE):
                    img = Image.open(config.LOGO_FILE).convert("RGBA")
                    img.thumbnail((head, head))
                    ui.active_image.paste(img, (px + (pw - img.width) // 2, y), img)
                    y += head + 6
            except Exception:
                pass
        ui.text_centered(px + pw // 2, y + 12, title, size=24, color=ui.fg, bold=True)
        y += 30
        if sub:
            ui.text_centered(px + pw // 2, y + 8, sub, size=16, color=ui.text_sub)
            y += 24
        for ln in lines:
            if ln.startswith("#"):
                ui.text((px + 22, y + lh // 2), ln[1:].strip(), size=16,
                        color=ui.highlight, anchor="lm")
            else:
                ui.text((px + 22, y + lh // 2), ln, size=16, color=ui.fg, anchor="lm")
            y += lh
        for label, value in rows:
            ui.rect_r([px + 18, y, px + pw - 18, y + rh - 8], 12, fill=ui.button)
            ui.text((px + 32, y + (rh - 8) // 2), tr(label), size=16,
                    color=ui.text_sub, anchor="lm")
            ui.text((px + pw - 32, y + (rh - 8) // 2),
                    ui.clip(tr(value), 16, pw - 190), size=16, color=ui.fg,
                    anchor="rm", bold=True)
            y += rh
        if footer:
            y += 6
            ui.text_centered(px + pw // 2, y + 8, footer, size=14,
                             color=ui.tint(ui.fg, 0.5))
        ui.text_centered(px + pw // 2, py + ph - 12, tr("B / A 关闭"), size=13,
                         color=ui.text_sub)

    def _panel_guide(self):
        """使用说明:分区 + (按键, 说明) 行,由 _render_guide 排版。"""
        self.panel = {"kind": "guide", "title": tr("使用说明"), "sections": [
            (tr("页面切换"), [
                ("启动", tr("默认落在播放页")),
                ("L1 / R1", tr("音乐库 / 播放 / 设置")),
                ("↑ / ↓", tr("选择;到底后 ↓ 进入底部选页栏")),
                ("← / →", tr("返回 / 进入;播放页为 ±10 秒")),
                ("A / B", tr("确定 / 返回")),
            ]),
            (tr("播放控制"), [
                ("START", tr("播放 / 暂停")),
                ("L2 / R2", tr("上一曲 / 下一首")),
                ("双击 L2/R2", tr("默认防误触;功能设置可改回单击")),
                ("X", tr("收藏")),
                ("Y", tr("切换播放模式")),
                ("SELECT", tr("全屏 / 退出全屏")),
                ("MENU", tr("全屏页切换歌词层")),
            ]),
            (tr("退出程序"), [
                ("B ×2", tr("音乐库首页连按两次")),
                ("长按 MENU", tr("约 1 秒直接退出")),
            ]),
            (tr("音量"), [
                ("+ / −", tr("机身音量键")),
            ]),
            (tr("盒盖与待机"), [
                ("不休眠 开", tr("合盖不待机,继续播放")),
                *( [("关背光 开", tr("合盖只熄屏省电,开盖自动亮"))] if BL_KIND
                   else [("关背光", tr("本机未找到亮度节点,不支持"))] ),
                ("不休眠 关", tr("合盖自动待机,唤醒后可接着听")),
            ]),
            (tr("顶栏与状态"), [
                ("按键提示 开", tr("顶部居中显示按键说明")),
                ("按键提示 关", tr("该行自动显示时间/电量/网络")),
            ]),
            (tr("均衡器"), [
                ("预设", tr("设置 → 音效设置 → 均衡器预设")),
                ("自定义", tr("进“自定义 10 段”逐段调")),
                ("编辑页", tr("↑↓ 选段 · ←→ ±1dB · A 应用")),
            ]),
            (tr("歌词与封面"), [
                ("自动", tr("连上 WiFi 后播放时自动获取")),
                ("批量", tr("设置 → 歌词与封面")),
                ("听视频", tr("设置→数据与关于:扫描视频文件,只放声音且不联网")),
                ("异常时长", tr("<15s 或 >12min 不入库也不联网;与扫描视频互斥")),
            ]),
        ]}
    
    def _render_guide(self, panel):
        """说明页:居中标题 + 分区卡片,卡片里左键帽右说明。"""
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        sections = panel.get("sections") or []
        # 先把整屏压暗,否则背后页面透过来很乱
        ui.overlay([0, 0, w, h], "#000000", 0.55)
        HEAD, ROW, PAD, GAP = 30, 30, 16, 10
        heights = [HEAD + PAD * 2 + max(0, len(rows) - 1) * ROW for _t, rows in sections]
        content = sum(heights) + GAP * max(0, len(sections) - 1)
        top = self._chrome_top() + 6
        bottom = h - NAV_H - 34
        vis = max(80, bottom - top)
        # 选中项所在分区自动滚到可见区
        sel = min(self.guide_sel, len(sections) - 1)
        off = 0
        y = 0
        for i, hh in enumerate(heights):
            if i == sel and y < off:
                off = y
            if i == sel and y + hh > off + vis:
                off = y + hh - vis
            y += hh + GAP
        off = max(0, min(off, max(0, content - vis)))
        ui.text((w // 2, top - 22 if off == 0 else top + 2),
                panel.get("title", ""), size=22,
                color=theme.contrast(ui.bg, [ui.highlight, ui.accent, ui.fg]),
                anchor="mm")
        yy = top + 4 - off
        col_k = theme.contrast(ui.bg, [ui.highlight, ui.accent, ui.fg])
        for i, ((title, rows), hh) in enumerate(zip(sections, heights)):
            if yy > bottom:
                break                 # 已滞出可见区不再画,否则会泄到页脚/选页栏上
            yb = min(yy + hh, bottom)  # 尾卡按可见区裁切
            if yb - yy < 20:
                break
            active = (i == sel)
            ui.rect_r([16, yy, w - 16, yb], 14,
                      fill=ui.tint(ui.highlight, 0.10 if not active else 0.20))
            if active:
                ui.rect_r([16, yy, w - 16, yb], 14, outline=ui.highlight, width=2)
            ty = yy + HEAD + PAD          # 第一行让开分区标题(以前算成 yy+24 会叠上)
            for key, desc in rows:
                if ty > yb - 10:
                    break
                key = tr(key)          # 键帽里也可能有中文("长按 MENU"/"自动"/"批量")
                kw = min(150, max(54, ui.measure(key, 15) + 22))
                ui.rect_r([30, ty - 13, 30 + kw, ty + 13], 8,
                          fill=ui.tint(ui.highlight, 0.22))
                ui.text((30 + kw // 2, ty), key, size=15, color=col_k, anchor="mm")
                ui.text((40 + kw, ty), ui.clip(desc, 17, w - 96 - kw),
                        size=17, color=ui.fg, anchor="lm")
                ty += ROW
            ui.text((32, yy + 15), tr(title), size=15,
                    color=ui.tint(ui.highlight, 0.85), anchor="lm")
            yy += hh + GAP
        foot = tr("↑↓ 翻页  B 关闭")
        fw = ui.measure(foot, 14) + 28
        ui.overlay_r([(w - fw) // 2, h - NAV_H - 28, (w + fw) // 2, h - NAV_H + 2],
                     13, "#0e1016", 0.62)
        ui.text_centered(w // 2, h - NAV_H - 13, foot, size=14, color="#ffffff")
        if content > vis:
            bar_h = max(20, int(vis * vis / content))
            by = top + int((vis - bar_h) * (off / max(1, content - vis)))
            ui.rect_r([w - 7, by, w - 3, by + bar_h], 2, fill=ui.tint(ui.fg, 0.28))
    
    def _panel_about(self):
        """关于页:对齐原项目 AboutPage(logo + 名称 + 版本 + 信息卡片,无鸣谢区)。"""
        self.panel = {
            "title": config.APP_NAME,
            "sub": "v%s" % config.VERSION,
            "logo": True,
            "rows": [
                ("作者", "沐木SD (Hua Miller)"),
                ("歌词来源", "网易云/QQ/酷狗/酷我/咪咕/LRCLIB"),
                ("封面来源", "iTunes / 网易云 / Deezer"),
                ("运行环境", "%s · Linux · mpv" % config.board_name()),
                ("曲库", tr("%d 首 / %d 个文件夹",
                            len(self.library.songs), len(self.library.folders))),
            ],
            "footer": tr("感谢使用"),
        }

    # ---------- 启动页 ----------
    def render_splash(self):
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        for yy in range(h):
            t = yy / h
            ui.line((0, yy), (w, yy), ui._blend_hex("#2196f3", "#0d47a1", t), width=1)
        try:
            from PIL import Image
            if os.path.isfile(config.LOGO_FILE):
                img = Image.open(config.LOGO_FILE).convert("RGBA")
                img.thumbnail((200, 200))
                ui.active_image.paste(img, (w // 2 - img.width // 2,
                                            h // 2 - img.height // 2 - 30), img)
        except Exception:
            pass
        ui.text_centered(w // 2, h // 2 + 96, config.APP_NAME, size=40, color="#ffffff", bold=True)
        ui.text_centered(w // 2, h // 2 + 134, "MuMu 音乐 · Linux 掌机版", size=16, color="#e3f2fd")
        ui.text_centered(w // 2, h - 20, config.APP_VERSION, size=13, color="#bbdefb")

    # ---------- 离屏截图(验证用) ----------
    def shot(self, name):
        self.screen = ""
        # 名称以 _h 结尾时强制打开按键提示(验证顶部布局)
        if name.endswith("_h"):
            name = name[:-2]
            self.settings["hints"] = True
        # 以 _en 结尾时切换到英文(验证双语)
        if name.endswith("_en"):
            name = name[:-3]
            self.settings["lang_idx"] = 1
            I18n.set_lang(1)
        # 以 _wm / _gb 结尾时切换 Walkman 金属质感主题
        if name.endswith("_wm"):
            name = name[:-3]
            self.settings["theme"] = theme.index_of("walkman_classic")
            theme.apply(self.ui, self.settings["theme"])
        elif name.endswith("_gb"):
            name = name[:-3]
            self.settings["theme"] = theme.index_of("walkman_blackgold")
            theme.apply(self.ui, self.settings["theme"])
        if name in ("splash",):
            self.screen = SCREEN_SPLASH
        elif name in ("lib", "library", "list", "folders"):
            self.page = PAGE_LIBRARY
            self.level = LEVEL_ROOT
            self._ensure_data()
        elif name in ("songs", "folder", "now_playing_list"):
            self.page = PAGE_LIBRARY
            self._ensure_data()
            groups = self._groups()
            pick = next((g for g in groups if g[1] not in (lib.FAV_KEY, lib.ALL_KEY) and g[2]),
                        groups[0] if groups else None)
            if pick:
                self.folder = pick
                self.level = LEVEL_FOLDER
                self.song_sel = 0
        elif name in ("player", "now"):
            self.page = PAGE_PLAYER
            self._ensure_data()
            self._make_fake_now()
        elif name in ("player_mode",):    # 验证四个模式图标(随机/单曲高亮)
            self.page = PAGE_PLAYER
            self._ensure_data()
            self._make_fake_now()
            self.playlist.mode = lib.SHUFFLE
            self.focus = "ctrl"
            self.ctrl_sel = 0
        elif name in ("player_modes",):   # 四个模式并排渲染到一张图
            self._ensure_data()
            self._make_fake_now()
            self._skip_render = True
            self._shot_modes()
        elif name in ("nav_icons",):    # 候选图标对比图
            self._ensure_data()
            self._make_fake_now()
            self._skip_render = True
            self._shot_nav_icons()
        elif name in ("player_toast",):   # 验证顶部提示条与按键提示不重叠
            self.page = PAGE_PLAYER
            self._ensure_data()
            self._make_fake_now()
            self.playlist.mode = lib.SHUFFLE
            self.settings["hints"] = True
            self._toast("播放模式:随机播放", 60)
        elif name in ("set_lyric_opts",):  # 六个歌词源的多选页
            self.page = PAGE_SETTINGS
            self._ensure_data()
            _gs = self._setting_groups()
            _i = next((i for i, g in enumerate(_gs) if g["key"] == "lyric"), 0)
            self.set_tab = _i
            self.row_sel = 1
            self.set_level = 2
            self.opt_sel = 2
        elif name in ("player_pre",):
            # 模拟刚开始播放、还没唱到第一句的场景
            self.page = PAGE_PLAYER
            self._ensure_data()
            self._make_fake_now()
            if not self.song_lyrics or not self.song_lyrics.lines:
                self.song_lyrics = lyr.parse_lrc(
                    "[01:20.00]第一句歌词\n[01:26.00]第二句歌词\n")
            self.sim_pos = 3.0
        elif name in ("full",):
            self.page = PAGE_PLAYER
            self.screen = SCREEN_FULL
            self._ensure_data()
            self._make_fake_now()
        elif name in ("full_lyrics",):
            self.page = PAGE_PLAYER
            self.screen = SCREEN_FULL
            self.full_lyrics = True
            self._ensure_data()
            self._make_fake_now()
        elif name in ("settings",):
            self.page = PAGE_SETTINGS
            self.set_level = 0
            self._ensure_data()
        elif name in ("set_group",):
            # 第二层:选一个项数最多的分组验证翻页
            self.page = PAGE_SETTINGS
            self._ensure_data()
            groups = self._setting_groups()
            pick = max(range(len(groups)), key=lambda i: len(groups[i]["rows"]))
            self.set_tab = pick
            self.set_level = 1
            self.row_sel = 0
        elif name in ("set_group2",):
            self.page = PAGE_SETTINGS
            self._ensure_data()
            groups = self._setting_groups()
            pick = max(range(len(groups)), key=lambda i: len(groups[i]["rows"]))
            self.set_tab = pick
            self.set_level = 1
            self.row_sel = self._list_page(SET_ROW_H + SET_GAP)  # 第二页
        elif name in ("set_opts",):
            # 第三层:候选值列表(主题有 6 个以上选项,能验证分页)
            self.page = PAGE_SETTINGS
            self._ensure_data()
            self.set_tab = 0
            self.set_level = 2
            self.row_sel = 0
            self.opt_sel = 1
        elif name in ("set_flags",):
            self.page = PAGE_SETTINGS
            self._ensure_data()
            groups = self._setting_groups()
            idx = next((i for i, g in enumerate(groups) if g["key"] == "media"), 0)
            rows = groups[idx]["rows"]
            self.set_tab = idx
            self.row_sel = next(i for i, x in enumerate(rows)
                                if x["kind"] == "flags")
            self.set_level = 2
            self.opt_sel = 0
        elif name in ("status_bar",):
            # 验证顶栏状态栏:关掉按键提示后自动显示,落在播放页
            self.page = PAGE_PLAYER
            self._ensure_data()
            self._make_fake_now()
            self.settings["hints"] = False
            # 强制重新读一次系统节点(否则会用上次缓存的 None)
            self._bat_pct = None; self._bat_t = 0.0; self._batst_t = 0.0
            self._net_up = None; self._net_t = 0.0
        elif name in ("set_eq",):
            # 均衡器逐段编辑页(预设 低音增强,便于截图看到曲线)
            self.page = PAGE_SETTINGS
            self._ensure_data()
            self.settings["eq_enabled"] = True
            self.settings["eq_preset_idx"] = 2
            self.settings["eq_gains"] = list(eqmod.PRESETS[2][1])
            _gs = self._setting_groups()
            _i = next((i for i, g in enumerate(_gs) if g["key"] == "audio"), 0)
            self.set_tab = _i
            _rows = _gs[_i]["rows"]
            self.row_sel = next((j for j, r in enumerate(_rows)
                                 if r.get("key") == "eq_edit"), 0)
            self.set_level = 3
            self.eq_band_sel = 2
        elif name in ("guide_end",):    # 说明页滚到底(审计下半截分区用)
            self.page = PAGE_SETTINGS
            self._ensure_data()
            self._panel_guide()
            self.guide_sel = max(0, len(self.panel.get("sections") or []) - 1)
        elif name in ("about",):
            self.page = PAGE_SETTINGS
            self._ensure_data()
            self._panel_about()
        elif name in ("guide",):
            self.page = PAGE_SETTINGS
            self._ensure_data()
            self._panel_guide()
        if not getattr(self, "_skip_render", False):
            self.render()
        self._skip_render = False

    def _ensure_data(self):
        if not self.library.loaded:
            self._scan_now()

    def _shot_modes(self):
        """调试用:把四个播放模式的按钮栏纵向拼成一张图。"""
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        ui.begin_frame()
        for i, mode in enumerate((lib.NORMAL, lib.REPEAT_FOLDER,
                                  lib.REPEAT_ONE, lib.SHUFFLE)):
            self.playlist.mode = mode
            self.focus = "none"
            cy = 70 + i * 100
            ui.text((16, cy), lib.MODE_LABELS[mode], size=18, color=ui.text_sub,
                    anchor="lm")
            self._button_bar(180, w - 40, cy)
        ui.end_frame()

    def _shot_nav_icons(self):
        """把候选的音乐库图标画成一张对比图。"""
        ui = self.ui
        w, h = ui.screen_width, ui.screen_height
        ui.begin_frame()
        cands = ["queue", "library", "disc", "grid", "stack", "folder", "note"]
        row_h = 54
        top = 40
        ui.text((20, top - 22), "音乐库图标候选(第 2 个为当前默认)", size=18,
                color=ui.text_sub, anchor="lm")
        for i, kind in enumerate(cands):
            y = top + 20 + i * row_h
            sel = (i == NAV_LIB_ICON_IDX)
            ui.rect_r([20, y - 18, 300, y + 18], 12,
                      fill=ui.tint(ui.highlight, 0.12 if sel else 0.05))
            ui.icon_aa(48, y, kind, ui.highlight if sel else ui.tint(ui.fg, 0.6), r=13)
            ui.text((74, y), kind, size=18, color=ui.fg if sel else ui.text_sub,
                    anchor="lm")
            if sel:
                ui.text((250, y), "\u2190 \u5f53\u524d", size=14, color=ui.highlight,
                        anchor="lm")
            # 模拟导航栏里的观感(带文字)
            ui.icon_aa(360, y, kind, ui.highlight, r=11)
            ui.text((378, y), tr("音乐库"), size=16, color=ui.highlight, anchor="lm")
        ui.end_frame()

    def _make_fake_now(self):
        songs = self.library.songs
        if not songs:
            s = lib.Song("/mnt/mmc/Music/示例 - 周杰伦.flac", title="稻香",
                         artist="周杰伦", album="魔天伦", duration=223.0)
            songs = [s]
        self.playlist.items = list(songs[:3])
        self.playlist.index = 0
        cur = self.playlist.items[0]
        self.sim_pos = 42.0
        self.song_cover = cvr.load_local(cur.path)
        self.song_lyrics = lyr.load_local(cur.path)
