#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""集中配置:路径、屏幕、默认值、主题引用。"""
import json
import os

# 包根目录(mu_music/),本文件在 core/ 下多一层
APP_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

APP_NAME = "MuMuPlayer"
# 全局版本号(唯一来源,启动页/关于页/日志均引用此处)
# 约定:版本号各位不得出现数字 4(用户要求),make_release.ps1 会拦住。
# (0.2.3 = folder 图标的一次实验性部署,未发布;0.2.4 按跳 4 规则跳过)
VERSION = "1.0.12"
APP_VERSION = VERSION
LOGO_FILE = os.path.join(APP_DIR, "logo.png")
# 无封面时的唱片占位图(与安卓 drawable/disk.png 同源,由 Dev/tools/gen_vinyl.py 生成)
DISK_FILE = os.path.join(APP_DIR, "disk.png")
# 唱机面板(木纹 + 银色转盘外沿 + 枢轴塔 + 右下旋钮),盖在 disk.png 下面
DECK_FILE = os.path.join(APP_DIR, "deck.png")
# 静态合成图(面板+黑胶+唱臂):列表缩略图用,与安卓 drawable/disk.png 同一张
DECK_FULL_FILE = os.path.join(APP_DIR, "deck_full.png")

# 运行时可写目录(内部存储,避免 SD 卡 vfat 无执行位与同步问题)
RUNTIME_DIR = "/userdata/mu_music"
CACHE_DIR = os.path.join(RUNTIME_DIR, "cache")
ART_CACHE_DIR = os.path.join(CACHE_DIR, "album_art")
LYR_CACHE_DIR = os.path.join(CACHE_DIR, "lyrics")
COVER_ONLINE_DIR = os.path.join(CACHE_DIR, "cover_online")
SETTINGS_FILE = os.path.join(RUNTIME_DIR, "settings.json")
STATE_FILE = os.path.join(RUNTIME_DIR, "state.json")
FAV_FILE = os.path.join(RUNTIME_DIR, "favorites.json")
DB_FILE = os.path.join(RUNTIME_DIR, "library.json")
LOG_DIR = os.path.join(RUNTIME_DIR, "log")
LOG_FILE = os.path.join(LOG_DIR, "mu_music.log")
DUMP_FILE = "/tmp/mu_frame.png"

for d in (RUNTIME_DIR, CACHE_DIR, ART_CACHE_DIR, LYR_CACHE_DIR, COVER_ONLINE_DIR, LOG_DIR):
    try:
        os.makedirs(d, exist_ok=True)
    except Exception:
        pass

# 音乐扫描根目录:两块 TF 卡 + 内置存储全部覆盖
# 实测 RG34xxSP: /mnt/mmc = 内置 eMMC 分区(卡1), /mnt/sdcard = TF 卡2, /mnt/udisk = USB
# 未插入的卡目录为空,扫描会自动跳过(STORAGE_LABELS 同时用于显示名)
STORAGE_LABELS = [
    ("/mnt/mmc", "内置存储"),
    ("/mnt/sdcard", "TF卡1"),
    ("/mnt/udisk", "TF卡2/U盘"),
]
MUSIC_ROOTS = ["/mnt/mmc/Music", "/mnt/sdcard/Music", "/mnt/udisk/Music",
               "/mnt/mmc", "/mnt/sdcard", "/mnt/udisk"]
# 视频目录:开了 scan_video 才额外走。H700 的 MUSIC_ROOTS 已含整张卡,
# 这几条只是与 MIYOO 保持同一形式(重复路径由 realpath 去重,不会重复入库)。
VIDEO_ROOTS = ["/mnt/mmc/Video", "/mnt/mmc/video",
               "/mnt/sdcard/Video", "/mnt/sdcard/video"]
SKIP_DIR_NAMES = {"roms", "save", "bezels", "bios", "saves", "states", "thumbnails",
                  ".config", "system volume information", "anbernic", "emulators",
                  "ports", "retroarch", "ruffle", "steam", "wine", "tmp", "cache",
                  "android", "lost+found", "mnt", "proc", "sys", "dev"}

# 支持的音频扩展(对齐原项目:MP3/FLAC/APE/WAV/OGG/AAC/WMA/M4A 等)
# 注:.mp4 已移到 VIDEO_EXTS —— 是否扫进曲库由设置项 scan_video 决定。
AUDIO_EXTS = (".mp3", ".flac", ".ape", ".wav", ".ogg", ".oga", ".m4a", ".aac",
              ".wma", ".opus", ".aiff", ".aif", ".m4b", ".dsf")

# 视频扩展:mpv 是 --no-video 启动的,放视频只出声音,正好拿来“听视频”。
# 扫不扫由 settings["scan_video"] 控制(默认开),见 library.is_audio。
VIDEO_EXTS = (".mp4", ".m4v", ".mkv", ".avi", ".wmv", ".flv", ".mov", ".webm",
              ".ts", ".m2ts", ".mpg", ".mpeg", ".3gp", ".vob", ".rm", ".rmvb",
              ".ogv")

# “异常时长”判据(秒):短于此或长于此不像一首歌(短视频/录音/坏文件)。
# 批量获取(core/batch.py)与播放时的在线获取(ui/app.py)共用这一处。
ABNORMAL_MIN = 15.0
ABNORMAL_MAX = 720.0

# 屏幕基准。H700 系列有多种比例,分辨率由板型自动识别,也可在设置里手动改。
# 布局代码均按 SCREEN_W/SCREEN_H 相对计算,改分辨率后自动重排。
RESOLUTIONS = [
    ("auto",      "自动识别(按板型)"),
    ("720x480",   "3:2  720×480  RG34xx / RG34xxSP"),
    ("720x720",   "1:1  720×720  RGcubexx / RG30xx / RG40xx"),
    ("640x480",   "4:3  640×480  RG35xx 系列"),
    ("800x480",   "5:3  800×480  宽屏机型"),
    ("960x540",   "16:9  960×540  横屏宽屏"),
    ("480x270",   "16:9  480×270  低分辨率宽屏"),
]
BOARD_RES = {
    "RG34xxSP": "720x480", "RG34xx": "720x480", "RGSP": "720x480",
    "RGcubexx": "720x720", "RG30xx": "720x720", "RG40xxH": "720x720",
    "RG40xxV": "720x720",
    "RG35xxH": "640x480", "RG35xxPRO": "640x480", "RG35xx+_P": "640x480",
    "RG28xx": "640x480",
}
BOARD_FILE = "/mnt/vendor/oem/board.ini"

SCREEN_W = 720
SCREEN_H = 480
MAX_ELEM = 11  # 列表每页可显示行数(与系统 App 保持一致)


def board_name():
    try:
        with open(BOARD_FILE, "r", encoding="utf-8", errors="ignore") as f:
            return f.readline().strip()
    except Exception:
        return ""


def read_settings():
    try:
        with open(SETTINGS_FILE, "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return {}


def detect_resolution():
    return BOARD_RES.get(board_name(), "720x480")


def apply_resolution(choice=None, settings=None):
    """确定并写入屏幕尺寸。返回 (实际分辨率, 来源说明)。"""
    global SCREEN_W, SCREEN_H
    if choice is None:
        if settings is None:
            settings = read_settings()
        choice = settings.get("res", "auto")
    source = "设置"
    if choice == "auto" or choice not in [r[0] for r in RESOLUTIONS[1:]]:
        choice = detect_resolution()
        source = "自动识别(%s)" % (board_name() or "未知板型")
    w, h = (int(v) for v in choice.split("x"))
    SCREEN_W, SCREEN_H = w, h
    return choice, source
# 网格导航(保留给旧代码参考,当前 UI 为单列列表)
GRID_COLS = 2
GRID_ROWS = 5

# mpv IPC socket
MPV_SOCKET = "/tmp/mu_mpv.sock"

# 字体:优先用系统默认(含中文),否则 App 内自带
SYS_FONT = "/mnt/vendor/bin/default.ttf"
LOCAL_FONT = os.path.join(APP_DIR, "font", "font.ttf")
FONT_FILE = LOCAL_FONT if os.path.exists(LOCAL_FONT) else SYS_FONT

# 离屏渲染(供无头验证/调试)
OFFSCREEN = os.environ.get("MU_OFFSCREEN") == "1"
