#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""mpv 播放控制器:通过 JSON IPC 驱动一个常驻 mpv 实例。
- 支持全格式(mp3/flac/ape/wav/ogg/aac/wma/m4a ...)
- 提供 load/play/pause/toggle/seek/position/duration/volume/eof/metadata
注意:mpv 响应与异步 event 会交错返回,须按 request_id 匹配。"""
import os
import json
import time
import socket
import shutil
import subprocess

# 送给声卡的固定采样率(避开切歌时 codec PLL 重锁)
OUTPUT_RATE = 48000


def kill_stale(socket_path):
    """清理上一次异常退出残留的 mpv(它们仍持有 IPC socket 与音频设备)。
    不依赖 pgrep,直接扫 /proc。返回杀掉的 pid 列表。"""
    killed = []
    me = os.getpid()
    tag = os.path.basename(socket_path)
    for name in os.listdir("/proc"):
        if not name.isdigit():
            continue
        pid = int(name)
        if pid == me:
            continue
        try:
            with open("/proc/%s/cmdline" % name, "rb") as f:
                cmd = f.read().replace(b"\x00", b" ").decode("utf-8", "ignore")
        except Exception:
            continue
        if "mpv" not in cmd or tag not in cmd:
            continue
        # 先尝试优雅退出,再强杀
        try:
            c = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
            c.settimeout(0.4)
            c.connect(socket_path)
            c.sendall(b'{"command":["quit"]}\n')
            c.close()
            time.sleep(0.25)
        except Exception:
            pass
        try:
            os.kill(pid, 15)
            for _ in range(6):
                if not os.path.isdir("/proc/%d" % pid):
                    break
                time.sleep(0.1)
            if os.path.isdir("/proc/%d" % pid):
                os.kill(pid, 9)
            killed.append(pid)
        except Exception:
            pass
    if killed:
        try:
            os.remove(socket_path)
        except OSError:
            pass
    return killed


class MpvPlayer:
    def __init__(self, socket_path, volume=70):
        self.socket_path = socket_path
        self.volume = volume
        self.proc = None
        self.conn = None
        self._rid = 0
        self._buf = b""
        self.pending_events = []   # 解析出的 mpv event(如 end-file)
        self._seek_at = None       # 等 file-loaded 后再执行的续播定位
        self._seek_deadline = 0.0

    # ---- 生命周期 ----
    def start(self, first_file=None, gapless=False):
        self.kill()
        # 关键: 上一次会话残留的 mpv 会占住 socket 与 ALSA 设备,导致本次静音/卡死
        try:
            stale = kill_stale(self.socket_path)
            if stale:
                print("[player] cleaned stale mpv:", stale)
        except Exception as e:
            print("[player] kill_stale failed:", e)
        try:
            os.remove(self.socket_path)
        except OSError:
            pass
        mpv = shutil.which("mpv") or "mpv"
        # MIYOO: mpv 在 SD 卡 Emu/MPV/ 下,需要设置 LD_LIBRARY_PATH
        env = os.environ.copy()
        try:
            from core import config
            if os.path.isfile(config.MPV_BIN):
                mpv = config.MPV_BIN
            if hasattr(config, 'MPV_LIB') and os.path.isdir(config.MPV_LIB):
                ld = env.get("LD_LIBRARY_PATH", "")
                env["LD_LIBRARY_PATH"] = config.MPV_LIB + (":" + ld if ld else "")
        except Exception:
            pass
        cmd = [
            mpv, "--no-config", "--really-quiet", "--no-video",
            "--idle=yes", "--force-window=no", "--keep-open=yes",
            "--input-ipc-server=" + self.socket_path,
            "--volume=%d" % self.volume,
            "--volume-max=130",
            "--no-resume-playback",
            # 音频缓冲与预读调大:切歌瞬间 UI 要解封面、线程池在抢 IO,
            # 默认 0.2s 的 AO 缓冲不够就会被饿死,表现为前几秒刺啦作响。
            # (以下选项已在设备 mpv 0.35 上逐个验证可用)
            "--audio-buffer=1.0",
            "--demuxer-readahead-secs=10",
            "--demuxer-max-bytes=10M",
            # 把送给声卡的采样率钉死在 48000。曲库里 44.1k 与 48k 混在一起,
            # 切歌时 ao_alsa 会重新 hw_params,全志驱动每次都重算 codec PLL
            # (dmesg 里 set_pll 在 90316800/98304000 之间跳,频率=采样率×2048),
            # 重锁期间 DAC 输出是乱的 —— 这才是切歌后刺啦 1-2 秒的真因。
            # 设备实测:加此选项后 44100Hz 的歌 hw_params 也变成 rate: 48000。
            # 注意子选项名是 srate,写成 rate 会直接 Fatal error。
            "--af=format:srate=%d" % OUTPUT_RATE,
            # 注:不要随便加 mpv 选项,--no-config 下未知选项会
            #     "Fatal error" 直接退出,表现为"完全无法播放"。
            #     验证方法:看完整 stderr 里有没有 Fatal,不能只看退出码;
            #     或用 --ao=null + --msg-level=ao=v 看 "AO: [null] <rate>Hz" 行。
        ]
        if gapless:
            # 无缝切歌:跨曲目不关 AO,从根上避开 hw_params/set_pll 重锁。
            # 以前在全志 audiocodec 上出现过"PCM 已停但 pause=False"的假死,
            # 所以默认关,做成设置项让用户自己试。
            cmd.append("--gapless-audio=yes")
        if first_file:
            cmd.append(first_file)
        self.proc = subprocess.Popen(cmd, stdout=subprocess.DEVNULL,
                                     stderr=subprocess.DEVNULL, env=env)
        if not self._connect(timeout=6):
            return False
        self._cmd("observe_property", 1, "eof-reached")
        self._cmd("observe_property", 2, "idle-active")
        return True

    def _connect(self, timeout=6):
        end = time.time() + timeout
        while time.time() < end:
            try:
                c = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
                c.settimeout(0.5)
                c.connect(self.socket_path)
                self.conn = c
                return True
            except OSError:
                if self.proc and self.proc.poll() is not None:
                    return False
                time.sleep(0.2)
        return False

    def alive(self):
        return self.proc is not None and self.proc.poll() is None

    def kill(self):
        if self.conn:
            try:
                self.conn.sendall(b'{"command":["quit"]}\n')
                time.sleep(0.1)
            except Exception:
                pass
            try:
                self.conn.close()
            except Exception:
                pass
            self.conn = None
        if self.proc and self.proc.poll() is None:
            try:
                self.proc.terminate()
                for _ in range(10):
                    if self.proc.poll() is not None:
                        break
                    time.sleep(0.1)
                if self.proc.poll() is None:
                    self.proc.kill()
            except Exception:
                pass
        self.proc = None

    # ---- IPC 基础 ----
    def _send(self, command):
        if not self.conn:
            return None
        self._rid += 1
        rid = self._rid
        payload = {"command": command, "request_id": rid}
        try:
            self.conn.sendall((json.dumps(payload) + "\n").encode())
        except OSError:
            return None
        return rid

    def _readline(self, timeout=1.0):
        """读取一行(以 \n 结尾),超时返回 None。"""
        self.conn.settimeout(timeout)
        while b"\n" not in self._buf:
            try:
                chunk = self.conn.recv(4096)
            except socket.timeout:
                return None
            except OSError:
                return None
            if not chunk:
                return None
            self._buf += chunk
        line, self._buf = self._buf.split(b"\n", 1)
        return line

    def _cmd(self, *args, wait=True, timeout=1.5):
        rid = self._send(list(args))
        if rid is None:
            return None
        if not wait:
            return None
        deadline = time.time() + timeout
        while time.time() < deadline:
            line = self._readline(timeout=max(0.05, deadline - time.time()))
            if line is None:
                continue
            try:
                obj = json.loads(line.decode("utf-8", "ignore"))
            except ValueError:
                continue
            if obj.get("event"):
                self.pending_events.append(obj)
                continue
            if obj.get("request_id") == rid:
                if obj.get("error") not in (None, "success"):
                    return None
                return obj.get("data")
        return None

    def _cmd_ok(self, *args, timeout=1.5):
        """同 _cmd,但返回 (success, data) 元组 —— 用于 set_property 这类
        成功时 data 也为 None 的命令(单看返回值分不出成败)。"""
        rid = self._send(list(args))
        if rid is None:
            return False, None
        deadline = time.time() + timeout
        while time.time() < deadline:
            line = self._readline(timeout=max(0.05, deadline - time.time()))
            if line is None:
                continue
            try:
                obj = json.loads(line.decode("utf-8", "ignore"))
            except ValueError:
                continue
            if obj.get("event"):
                self.pending_events.append(obj)
                continue
            if obj.get("request_id") == rid:
                err = obj.get("error")
                return (err in (None, "success")), obj.get("data")
        return False, None

    def drain_events(self):
        """非阻塞取出已到达的行,收集 event。"""
        if not self.conn:
            return
        self.conn.settimeout(0.0)
        try:
            while True:
                chunk = self.conn.recv(8192)
                if not chunk:
                    break
                self._buf += chunk
        except (BlockingIOError, OSError):
            pass
        while b"\n" in self._buf:
            line, self._buf = self._buf.split(b"\n", 1)
            try:
                obj = json.loads(line.decode("utf-8", "ignore"))
            except ValueError:
                continue
            if obj.get("event"):
                self.pending_events.append(obj)
        self._maybe_pending_seek()

    # ---- 播放控制 ----
    def load(self, path, play=True, start_at=None):
        """加载曲目。start_at>0 时等 file-loaded 事件后再定位。
        坑 1:loadfile 后立刻 set_property time-pos 会被新文件的
              playback-restart 丢掉(实测停在 1.2s 而不是 30s)。
        坑 2:本机 mpv 0.35 的 loadfile 第三个参数(options dict)直接
              返回 "invalid parameter",不能用官方文档里的 {"start": x}。"""
        self._cmd("loadfile", path, "replace")
        if play:
            self.set_pause(False)
        if start_at and start_at > 1.0:
            # 先丢掉上一首残留的 file-loaded,否则会当场 seek 又被
            # 新文件的 playback-restart 抹回 0
            self.pending_events = [ev for ev in self.pending_events
                                   if ev.get("event") != "file-loaded"]
            self._seek_at = float(start_at)
            self._seek_deadline = time.time() + 3.0
        else:
            self._seek_at = None

    def _maybe_pending_seek(self):
        """收到 file-loaded 才执行挂起的续播定位。"""
        if self._seek_at is None:
            return
        hit = any(ev.get("event") == "file-loaded" for ev in self.pending_events)
        if not hit:
            if time.time() < self._seek_deadline:
                return
            # 没等到事件就退一步:能读到走带位置说明文件已装载完;
            # 还是读不到就放弃续播,别在装载中途乱 seek 把曲子弄跳
            v = self._cmd("get_property", "time-pos", timeout=0.3)
            if not isinstance(v, (int, float)):
                self._seek_at = None
                return
        val, self._seek_at = self._seek_at, None
        self.seek_to(val)

    def idle(self):
        """mpv 是否处于空闲(没有装载任何文件)。查询失败时保守返回 False。"""
        v = self._cmd("get_property", "idle-active", timeout=0.3)
        return bool(v)

    def play(self):
        self.set_pause(False)

    def pause(self):
        self.set_pause(True)

    def set_pause(self, val):
        self._cmd("set_property", "pause", bool(val))

    def toggle(self):
        cur = self._cmd("get_property", "pause")
        if cur is None:
            cur = False
        self._cmd("set_property", "pause", not bool(cur))
        return not bool(cur)

    def stop(self):
        self._cmd("stop")

    def seek_to(self, seconds):
        self._cmd("set_property", "time-pos", float(max(0, seconds)))

    def seek_rel(self, delta):
        self._cmd("seek", float(delta), "relative+exact")

    def position(self):
        v = self._cmd("get_property", "time-pos", timeout=0.3)
        return float(v) if isinstance(v, (int, float)) else 0.0

    def probe(self, timeout=0.6):
        """一次发出四个 get_property,收齐即返回 dict(部分回包也返回)。
        坑:mpv 的属性查询回包里 **不带 name**,只有 data/request_id,
        所以四个查询必须用四个不同的 request_id,否则无法区分是哪个属性
        (实测设备 mpv 0.35 回包:{"data":0.907,"request_id":101,"error":"success"})。"""
        if not self.conn:
            return None
        keys = ["time-pos", "duration", "pause", "idle-active"]
        base = self._rid + 1
        try:
            for i, k in enumerate(keys):
                self.conn.sendall((json.dumps(
                    {"command": ["get_property", k],
                     "request_id": base + i}) + "\n").encode())
        except OSError:
            return None
        self._rid = base + len(keys) - 1
        names = dict((base + i, k) for i, k in enumerate(keys))
        out = {}
        deadline = time.time() + timeout
        while len(out) < len(keys) and time.time() < deadline:
            line = self._readline(timeout=max(0.05, deadline - time.time()))
            if line is None:
                continue          # 本轮没数据,继续等到 deadline
            try:
                obj = json.loads(line.decode("utf-8", "ignore"))
            except ValueError:
                continue
            if obj.get("event"):
                self.pending_events.append(obj)
                continue
            rid = obj.get("request_id")
            if rid in names:
                out[names[rid]] = obj.get("data")
        self._maybe_pending_seek()
        return out or None

    def duration(self):
        v = self._cmd("get_property", "duration", timeout=0.3)
        return float(v) if isinstance(v, (int, float)) else 0.0

    def is_paused(self):
        return bool(self._cmd("get_property", "pause", timeout=0.3))

    def eof(self):
        v = self._cmd("get_property", "eof-reached", timeout=0.3)
        return bool(v)

    def is_finished(self, pos=None, dur=None):
        """判断当前曲目是否真的播完了。返回 (bool, 原因字符串)。

        坑:`loadfile replace` 会让 mpv 为被替换掉的旧文件发一条
        `end-file reason="stop"` —— 它不是播完!以前不分 reason 一律当
        播完,导致切歌后 2.5s 缓冲期一过又判定“播完”→ 连环自动跳歌
        (日志里 703.0/705.8/708.6 三连跳就是这个)。
        只有 reason=="end-file" 才是自然播完;reload/stop/error 一律忽略。

        位置判断要求 pos > 1.0,否则刚 loadfile 时旧 duration/time-pos 会误判。"""
        for ev in self.pending_events:
            name = ev.get("event")
            if name == "end-file":
                reason = ev.get("reason") or ""
                if reason in ("end-file", "eof"):
                    return True, "end-file:%s" % reason
            if name == "property-change" and ev.get("name") == "eof-reached":
                if ev.get("data"):
                    return True, "eof-reached"
        if pos is None:
            pos = self.position()
        if dur is None:
            dur = self.duration()
        if dur > 1.0 and pos > 1.0 and pos >= dur - 0.3:
            return True, "pos%.1f>=dur%.1f-0.3" % (pos, dur)
        return False, ""

    def metadata(self):
        md = self._cmd("get_property", "metadata", timeout=0.5) or {}
        title = md.get("Title") or md.get("title")
        artist = md.get("Artist") or md.get("artist")
        album = md.get("Album") or md.get("album")
        return {"title": title, "artist": artist, "album": album}

    def media_title(self):
        return self._cmd("get_property", "media-title") or ""

    def set_volume(self, vol, remember=True):
        """设置 mpv 音量。remember=False 用于起播淡入的中间步:那只是
        瞬时值,不能覆盖 self.volume —— self.volume 是 mpv 被重启时
        `--volume=` 的取值,一旦被淡入的半程值污染,重启后音量就“莫名变低”。"""
        v = max(0, min(130, int(vol)))
        if remember:
            self.volume = v
        self._cmd("set_property", "volume", v)
        return v

    def get_volume(self, timeout=0.4):
        v = self._cmd("get_property", "volume", timeout=timeout)
        return int(v) if isinstance(v, (int, float)) else self.volume

    def set_mute(self, val):
        """整机静音开关(与 volume 独立,不会被音量看门狗覆盖)。
        MIYOO 用它在系统音量归零时压掉输出:0 档系统是把 ALSA 的
        `Playback Path` 切成 OFF,而通道一关耳机线就浮空出电流声 ——
        静音必须做在我们这一侧。见 ui/app.py:_fix_zero_output。
        返回是否真的写进去(调用方靠它决定要不要接着打开通路,否则会变成漏音)。"""
        ok, _ = self._cmd_ok("set_property", "mute", bool(val), timeout=0.6)
        return ok

    def is_muted(self, timeout=0.3):
        return bool(self._cmd("get_property", "mute", timeout=timeout))

    def set_speed(self, spd):
        self._cmd("set_property", "speed", float(spd))

    def apply_equalizer(self, chain):
        """用新的 af 数组替换整条音频滤镜链。chain 由 core.eq.build_chain
        生成(list[dict]),第一项必须是 format:srate 以保持 48k 固定输出。

        设备实测(mp_v 0.35):
          - `set_property af <裸数组>` 可用,立即生效;
          - `set_property af {"user": [...]}` 报 unsupported format;
          - `af` IPC 命令(list/set/toggle)一律 invalid parameter,不能用。
        返回是否成功;失败也不影响播放,只是 EQ 不生效。"""
        if not chain:
            return False
        ok, _ = self._cmd_ok("set_property", "af", chain, timeout=1.2)
        return ok
