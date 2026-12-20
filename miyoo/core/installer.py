#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""缺件联网安装:把"缺 mpv 就没声音"变成设置页里的一个 A 键。

用户不必进终端敲命令。流程:检查联网 → apt update → apt install -y mpv,
全过程写进 mu_music.log 便于失败时排查。接口形状与 batch.BatchFetcher 一致
(running / progress_text),复用同一条状态条。
"""
import os
import shutil
import socket
import subprocess
import threading
import time

from core.i18n import tr

TARGETS = ("mpv",)
# 探测外网用国内 DNS,避免依赖域名解析本身
PROBES = (("223.5.5.5", 53), ("114.114.114.114", 53), ("8.8.8.8", 53))
APT_TIMEOUT = 420


class Installer:
    def __init__(self):
        self.running = False
        self.stage = ""
        self.ok = None
        self.finished_at = 0.0
        self.thread = None

    # ---- 状态查询 ----
    def missing(self):
        """缺不缺媒体组件(mpv)。
        MIYOO 的 mpv 不在 PATH 上(在 /mnt/sdcard/Emu/MPV/mpv,由 player.py
        按 config.MPV_BIN 直调),所以只查 `shutil.which("mpv")` 会误报
        "缺组件" —— 实际播放完全正常。改成先看随系统部署的那个路径。"""
        from core import config
        for cand in (getattr(config, "MPV_BIN", ""), shutil.which("mpv"),
                     "/usr/bin/mpv", "/usr/local/bin/mpv"):
            if cand and os.path.exists(cand) and os.access(cand, os.X_OK):
                return []
        return list(TARGETS)

    @staticmethod
    def online():
        for host, port in PROBES:
            try:
                s = socket.create_connection((host, port), timeout=3)
                s.close()
                return True
            except OSError:
                continue
        return False

    def progress_text(self):
        # 先 tr 模板再代参,否则查不到表
        if self.running:
            return tr(self.stage) or tr("安装中…")
        if self.ok is True and time.time() - self.finished_at < 20:
            return tr("已安装完成,重启 App 后就有声音")
        if self.ok is False and time.time() - self.finished_at < 40:
            return tr(self.stage)
        return ""

    # ---- 执行 ----
    def start(self, logger=None):
        """开始安装。返回 (是否启动, 提示)。"""
        if self.running:
            return False, "已经在安装了,请稍候"
        if not self.missing():
            return False, "本机已具备,无需安装"
        self.running = True
        self.ok = None
        self.stage = "准备中…"
        self.thread = threading.Thread(target=self._run, args=(logger,), daemon=True)
        self.thread.start()
        return True, "开始联网安装,请勿退出程序"

    def _say(self, msg, logger=None):
        self.stage = msg
        if logger:
            try:
                logger.log("安装: %s" % msg)
            except Exception:
                pass

    def _exec(self, argv, logger=None, timeout=APT_TIMEOUT):
        """跑一条命令,返回 (退出码, 末尾摘要)。完整输出写日志。"""
        try:
            p = subprocess.run(argv, capture_output=True, text=True, timeout=timeout)
            lines = ((p.stdout or "") + "\n" + (p.stderr or "")).splitlines()
            if logger:
                try:
                    logger.log("$ %s" % " ".join(argv))
                    for ln in lines[-60:]:
                        logger.log("  | %s" % ln.strip())
                except Exception:
                    pass
            tail = " / ".join(x.strip() for x in lines[-3:] if x.strip())
            return p.returncode, tail[:160]
        except subprocess.TimeoutExpired:
            return -1, "超时(%ds)" % timeout
        except FileNotFoundError:
            return 127, "命令不存在:%s" % argv[0]
        except Exception as e:
            return -1, repr(e)[:150]

    def _run(self, logger):
        try:
            if not self.online():
                self._say(tr("没连上网络:请先在系统设置里连好 WiFi 再试"), logger)
                self.ok = False
                return
            pm = next((c for c in ("apt-get", "apt") if shutil.which(c)), None)
            if not pm:
                self._say(tr("本机没有 apt,只能手动刷带 mpv 的固件"), logger)
                self.ok = False
                return
            self._say(tr("第 1 步:刷新软件列表(约 10-60 秒)…"), logger)
            rc, tail = self._exec([pm, "update"], logger, timeout=240)
            if rc != 0:
                # update 失败不致命:本地缓存里可能已经有 mpv
                self._say(tr("刷新不太顺(继续尝试安装):%s", tail), logger)
            self._say(tr("第 2 步:安装 mpv(约 1-3 分钟,别退出)…"), logger)
            rc, tail = self._exec([pm, "install", "-y", "mpv"], logger)
            if rc != 0 and shutil.which("busybox"):
                rc, tail = self._exec(["busybox", "apt", "install", "-y", "mpv"],
                                      logger)
            if shutil.which("mpv"):
                ver = ""
                try:
                    out = subprocess.run(["mpv", "--version"], capture_output=True,
                                         text=True, timeout=10).stdout
                    ver = (out.splitlines() or [""])[0][:40]
                except Exception:
                    pass
                self._say(tr("安装成功:%s", ver or tr("mpv 已就位")), logger)
                self.ok = True
            else:
                self._say(tr("安装失败:%s", tail or tr("未知错误")), logger)
                self.ok = False
        except Exception as e:
            self._say(tr("安装异常:%r", e), logger)
            self.ok = False
        finally:
            self.running = False
            self.finished_at = time.time()
