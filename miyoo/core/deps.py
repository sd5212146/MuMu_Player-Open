#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""运行依赖自检与自动补齐 (MIYOO Flip 355 版)。

MIYOO 环境特点:
  - Python 3.10 在 /mnt/sdcard/pyui/bin/python3
  - PySDL2 + Pillow 已在 pyui 环境中
  - SDL2 .so 在 /usr/lib, 需要 PYSDL2_DLL_PATH=/usr/lib
  - mpv 在 /mnt/sdcard/Emu/MPV/, 需要 LD_LIBRARY_PATH
本模块确保环境变量正确并验证导入可用。
"""
import os
import sys


def _has(mod):
    try:
        __import__(mod)
        return True
    except Exception:
        return False


def missing():
    out = []
    if not _has("sdl2"):
        out.append("sdl2")
    if not _has("PIL"):
        out.append("Pillow")
    if not _has_mpv():
        out.append("mpv")
    return out


def _has_mpv():
    """检查 mpv 是否可用(系统 PATH 或 SD 卡 Emu/MPV)"""
    for p in os.environ.get("PATH", "/usr/bin:/bin").split(os.pathsep):
        if os.path.isfile(os.path.join(p, "mpv")):
            return True
    # MIYOO 特殊路径
    try:
        from core import config
        if os.path.isfile(config.MPV_BIN):
            return True
    except Exception:
        pass
    return False


def ensure(app_dir=None, logger=None):
    """返回 (ok, 提示文字)。ok=False 表示无法继续运行。"""
    def say(msg):
        if logger:
            logger.log(msg)
        else:
            print(msg)

    # MIYOO: 确保 PYSDL2_DLL_PATH 指向系统 SDL2
    if not os.environ.get("PYSDL2_DLL_PATH"):
        for dll_dir in ("/usr/lib", "/usr/lib/aarch64-linux-gnu", "/usr/local/lib"):
            if any("libSDL2" in f for f in os.listdir(dll_dir) if os.path.isdir(dll_dir)):
                os.environ["PYSDL2_DLL_PATH"] = dll_dir
                say("PYSDL2_DLL_PATH = %s" % dll_dir)
                break

    miss = missing()
    if not miss:
        return True, ""
    say("缺少依赖: %s" % ",".join(miss))

    # sdl2 / Pillow 在 pyui 环境中应该已有,如果缺可能路径不对
    if "sdl2" in miss or "Pillow" in miss:
        # 尝试把 pyui 的 site-packages 加入路径
        pyui_site = "/mnt/sdcard/pyui/lib/python3.10/site-packages"
        if os.path.isdir(pyui_site) and pyui_site not in sys.path:
            sys.path.insert(0, pyui_site)
            # 刷新模块缓存
            for m in list(sys.modules):
                if m.startswith("sdl2") or m.startswith("PIL"):
                    del sys.modules[m]
            miss = [x for x in miss if x not in ("sdl2", "Pillow") or not _has(
                "sdl2" if x == "sdl2" else "PIL")]

    # mpv 缺失只影响出声,不阻断界面
    miss_critical = [m for m in miss if m != "mpv"]
    if not miss_critical:
        if "mpv" in miss:
            say("mpv 未找到,将无法出声(请确认 Emu/MPV/mpv 存在)")
        return True, ""

    tip = "缺少运行库: %s,请确认 pyui 环境完整。" % ",".join(miss_critical)
    say(tip)
    try:
        with open("/tmp/mu_deps.txt", "w", encoding="utf-8") as f:
            f.write(tip + "\n")
    except Exception:
        pass
    return False, tip
