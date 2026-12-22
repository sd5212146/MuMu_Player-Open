#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""集中配置:路径、屏幕、默认值、主题引用。
MIYOO Flip 355 (RK3566) 移植版。"""
import json
import os
import subprocess

# 包根目录(mu_music/),本文件在 core/ 下多一层
APP_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

APP_NAME = "MuMuPlayer"
# MIYOO 移植版基号与 H700/安卓统一;2026-12-22 用户定加 a 后缀(0 档耳机电流声修复版)
VERSION = "1.0.12a"
APP_VERSION = VERSION
LOGO_FILE = os.path.join(APP_DIR, "logo.png")
# 无封面时的唱片占位图(与安卓 drawable/disk.png 同源,由 Dev/tools/gen_vinyl.py 生成)
DISK_FILE = os.path.join(APP_DIR, "disk.png")
# 唱机面板(木纹 + 银色转盘外沿 + 枢轴塔 + 右下旋钮),盖在 disk.png 下面
DECK_FILE = os.path.join(APP_DIR, "deck.png")
# 静态合成图(面板+黑胶+唱臂):列表缩略图用,与安卓 drawable/disk.png 同一张
DECK_FULL_FILE = os.path.join(APP_DIR, "deck_full.png")

# ============================================================
# MIYOO Flip 355 路径布局
# 根文件系统 squashfs 只读,应用与数据必须放 SD 卡
# ============================================================
SDCARD = "/mnt/sdcard"
# 运行时可写目录(Saves 下,避免污染 App 目录)
RUNTIME_DIR = os.path.join(SDCARD, "Saves", "mu_music")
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

# mpv 路径(MIYOO 上 mpv 随 Emu/MPV 部署,自带依赖库)
MPV_BIN = os.path.join(SDCARD, "Emu", "MPV", "mpv")
MPV_LIB = os.path.join(SDCARD, "Emu", "MPV", "lib")

# 防休眠:MIYOO keymon 检测此文件存在则跳过合盖待机
STAY_AWAKE = "/tmp/stay_awake"

# 音乐扫描根目录
# MIYOO Flip: /mnt/sdcard 即主存储(TF/eMMC 合一),音乐通常放 /mnt/sdcard/music
STORAGE_LABELS = [
    ("/mnt/sdcard", "SD卡"),
]
MUSIC_ROOTS = ["/mnt/sdcard/music", "/mnt/sdcard/Music"]
# 视频目录:开了“扫描视频文件”(scan_video)才额外走这几棵树。
# 不能像 H700 那样把整张卡当根 —— 实测扫整卡会超时(见 Dev/notes/music-miyoo.md)。
VIDEO_ROOTS = ["/mnt/sdcard/video", "/mnt/sdcard/Video"]
SKIP_DIR_NAMES = {"roms", "save", "bezels", "bios", "saves", "states", "thumbnails",
                  ".config", "system volume information", "emulationstation",
                  "emulators", "ports", "retroarch", "ruffle", "steam", "wine",
                  "tmp", "cache", "android", "lost+found", "mnt", "proc", "sys",
                  "dev", "app", "pyui", "miyoo355", "themes", "imgs", "bios",
                  "persistent", "rapp", "bootretroarch", "bootretroarch64",
                  "portmaster", "gmu_chs", "wiliwili"}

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

# 屏幕基准。MIYOO Flip 固定 640×480(4:3),KMSDRM 驱动。
# 布局代码均按 SCREEN_W/SCREEN_H 相对计算。
RESOLUTIONS = [
    ("auto",      "自动识别"),
    ("640x480",   "4:3  640×480  MIYOO Flip"),
    ("720x480",   "3:2  720×480"),
    ("720x720",   "1:1  720×720"),
]

SCREEN_W = 640
SCREEN_H = 480
MAX_ELEM = 9  # 640×480 略小,列表每页显示 9 行


def board_name():
    """MIYOO Flip 通过 device-tree compatible 识别"""
    try:
        with open("/proc/device-tree/compatible", "r", encoding="utf-8", errors="ignore") as f:
            content = f.read()
            if "miyoo" in content.lower():
                return "MIYOO-Flip-355"
    except Exception:
        pass
    return "MIYOO-Flip-355"


def read_settings():
    try:
        with open(SETTINGS_FILE, "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return {}


def detect_resolution():
    """MIYOO Flip 固定 640x480,也可从 fb 读取确认"""
    try:
        with open("/sys/class/graphics/fb0/virtual_size") as f:
            parts = f.read().strip().split(",")
            return "%sx%s" % (parts[0].strip(), parts[1].strip())
    except Exception:
        return "640x480"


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

# 字体:MIYOO 系统自带文泉驿微米黑(含中文)
MIYOO_FONTS = [
    "/mnt/sdcard/miyoo355/app/wqy-microhei.ttc",
    "/mnt/sdcard/miyoo355/app/HENB.TTF",
]
SYS_FONT = next((f for f in MIYOO_FONTS if os.path.exists(f)), "")
LOCAL_FONT = os.path.join(APP_DIR, "font", "font.ttf")
FONT_FILE = LOCAL_FONT if os.path.exists(LOCAL_FONT) else (SYS_FONT or "/usr/share/fonts/wqy-microhei.ttf")

# 离屏渲染(供无头验证/调试)
OFFSCREEN = os.environ.get("MU_OFFSCREEN") == "1"
