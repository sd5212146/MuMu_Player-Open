#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""库级批量获取:为缺少封面/歌词的歌曲逐个联网获取。
对齐原项目 SettingsScreen 的 batchFetchCover(“检查所有歌曲,为无封面歌曲逐个获取并写入”),
并实现 skipAbnormalDuration(时长 <15s 或 >12min 的歌曲跳过)。"""
import time
import threading

from core import config
from core.i18n import tr
from meta import cover as cvr
from meta import lyrics as lyr

# 判据只住在 config —— 播放时的在线获取(ui/app.py)要用同一个值。
ABNORMAL_MIN = config.ABNORMAL_MIN
ABNORMAL_MAX = config.ABNORMAL_MAX
GAP = 0.25          # 每次请求之间的间隔,避免打爆接口


def is_video(path):
    """视频一律不联网 —— 文件名多是动漫/影片标题,拿它去搜歌词封面纯属白跑流量。"""
    return bool(path) and path.lower().endswith(config.VIDEO_EXTS)


class BatchFetcher:
    def __init__(self):
        self.thread = None
        self.kind = ""          # "cover" | "lyrics"
        self.total = 0
        self.done = 0
        self.hit = 0
        self.running = False
        self._cancel = False
        self.finished_at = 0.0

    # ---- 统计待处理数量(不联网,快) ----
    def pending(self, songs, kind):
        out = []
        for s in songs:
            if is_video(s.path):
                continue          # 不计入待处理,否则进度条白走一截
            if kind == "cover":
                if cvr.load_local(s.path) is None:
                    out.append(s)
            else:
                if lyr.load_local(s.path) is None:
                    out.append(s)
        return out

    def start(self, songs, kind, settings=None):
        if self.running:
            return False
        settings = settings or {}
        jobs = self.pending(songs, kind)
        self.kind = kind
        self.total = len(jobs)
        self.done = 0
        self.hit = 0
        self._cancel = False
        if not jobs:
            self.running = False
            self.finished_at = time.time()
            return False
        self.running = True
        self.thread = threading.Thread(target=self._run, args=(jobs, settings),
                                       daemon=True)
        self.thread.start()
        return True

    def cancel(self):
        self._cancel = True

    def _run(self, jobs, settings):
        skip_abnormal = settings.get("skip_abnormal", False)
        write_lrc = settings.get("write_lrc", False)
        for s in jobs:
            if self._cancel:
                break
            if is_video(s.path):      # 保险:旧缓存里可能混着视频
                self.done += 1
                continue
            d = float(s.duration or 0)
            if skip_abnormal and d and (d < ABNORMAL_MIN or d > ABNORMAL_MAX):
                self.done += 1
                continue
            title = s.title or ""
            artist = s.artist or ""
            try:
                if self.kind == "cover":
                    if cvr.fetch_sync(s.path, title, artist, s.album or "", settings):
                        self.hit += 1
                else:
                    if lyr.fetch_sync(s.path, title, artist, s.album or "",
                                      s.duration, write_sidecar=write_lrc,
                                      settings=settings):
                        self.hit += 1
            except Exception:
                pass
            self.done += 1
            time.sleep(GAP)
        self.running = False
        self.finished_at = time.time()

    # ---- UI 文案 ----
    def progress_text(self):
        # 注意:先 tr(模板, 参数),不能先 % 再 tr(key 已被格式化就查不到表)
        word = tr("封面") if self.kind == "cover" else tr("歌词")
        if self.running:
            return tr("批量获取%s %d/%d(命中 %d)", word, self.done, self.total,
                      self.hit)
        if self.finished_at and (time.time() - self.finished_at) < 6:
            return tr("%s获取完成:共 %d 首,新增 %d", word, self.total, self.hit)
        return ""
