#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""运行依赖自检与自动补齐。

客户掌机可能缺 PySDL2 / Pillow(官方 clock / img_browser 也是靠随包 sdl2.zip 自解压解决)。
本模块在启动最早期执行:
  1. 检测 sdl2 / PIL / mpv
  2. 缺 sdl2  → 自动解压随包 sdl2.zip 到 /(与官方 App 同机制),无需联网
  3. 缺 Pillow → 自动解压随包 pillow.tar.gz 到 /userdata/mu_music/pylibs
               并加入 sys.path(不污染系统目录),无需联网
  4. 缺 mpv   → 只影响出声;它依赖 37 个系统库(22MB)且跟固件绑定,
               不适合随包搬运,因此只给出联网提示
"""
import os
import sys
import zipfile

APP_DIR_DEFAULT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# 自带的第三方库解压到这里(同一分区可执行,且不碰系统目录)
PYLIBS = "/userdata/mu_music/pylibs"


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
    for p in os.environ.get("PATH", "/usr/bin:/bin").split(os.pathsep):
        if os.path.isfile(os.path.join(p, "mpv")):
            return True
    return False


def install_sdl2(app_dir=None):
    """从随包 sdl2.zip 安装 PySDL2。返回 (成功, 消息)。"""
    app_dir = app_dir or APP_DIR_DEFAULT
    zip_path = os.path.join(app_dir, "sdl2.zip")
    if not os.path.isfile(zip_path):
        return False, "未找到随包 sdl2.zip:%s" % zip_path
    try:
        with zipfile.ZipFile(zip_path, "r") as zf:
            zf.extractall("/")
    except PermissionError:
        return False, "无权限写入系统目录,请用 root 运行"
    except Exception as e:
        return False, "解压 sdl2.zip 失败:%r" % e
    if _has("sdl2"):
        return True, "已自动安装 PySDL2"
    # 有些固件解压后需要刷新导入缓存
    for m in list(sys.modules):
        if m.startswith("sdl2"):
            del sys.modules[m]
    return _has("sdl2"), ("已自动安装 PySDL2" if _has("sdl2") else "安装后仍无法导入 sdl2")


def install_pillow(app_dir=None):
    """从随包 pillow.tar.gz 解压到 PYLIBS 并加入 sys.path。返回 (成功, 消息)。"""
    app_dir = app_dir or APP_DIR_DEFAULT
    tgz = os.path.join(app_dir, "pillow.tar.gz")
    if not os.path.isfile(tgz):
        return False, "未找到随包 pillow.tar.gz:%s" % tgz
    try:
        import tarfile
        os.makedirs(PYLIBS, exist_ok=True)
        with tarfile.open(tgz, "r:gz") as tf:
            # Python 3.12+ 才有 data 过滤器,旧版直接 extractall
            try:
                tf.extractall(PYLIBS, filter="data")
            except TypeError:
                tf.extractall(PYLIBS)
    except Exception as e:
        return False, "解压 pillow.tar.gz 失败:%r" % e
    if PYLIBS not in sys.path:
        sys.path.insert(0, PYLIBS)
    for m in list(sys.modules):
        if m == "PIL" or m.startswith("PIL."):
            del sys.modules[m]
    ok = _has("PIL")
    return ok, ("已自动安装 Pillow 到 %s" % PYLIBS) if ok else "解压后仍无法导入 PIL"


def ensure(app_dir=None, logger=None):
    """返回 (ok, 提示文字)。ok=False 表示无法继续运行。"""
    def say(msg):
        if logger:
            logger.log(msg)
        else:
            print(msg)

    miss = missing()
    if not miss:
        return True, ""
    say("缺少依赖: %s" % ",".join(miss))

    if "sdl2" in miss:
        ok, msg = install_sdl2(app_dir)
        say("sdl2 自举: %s" % msg)

    if "Pillow" in miss:
        ok, msg = install_pillow(app_dir)
        say("Pillow 自举: %s" % msg)

    miss = [m for m in missing() if m != "mpv"]      # 缺 mpv 只影响出声,不阻断界面
    if not miss:
        return True, "已自动补齐随包依赖,无需手动安装"

    if "Pillow" in miss:
        tip = ("缺少 Pillow(图像库)且自动安装失败。可让掌机连 WiFi 后执行:"
               "  pip3 install pillow   或重新下载完整发布包。")
    else:
        tip = "缺少运行库: %s,请联网安装后重试。" % ",".join(miss)
    say(tip)
    try:
        with open("/tmp/mu_deps.txt", "w", encoding="utf-8") as f:
            f.write(tip + "\n")
    except Exception:
        pass
    return False, tip
