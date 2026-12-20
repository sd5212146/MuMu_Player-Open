#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""音乐库:扫描、按文件夹分组、收藏、播放模式、元数据缓存。"""
import os
import json
import time
import random

from . import config


class Song:
    __slots__ = ("path", "title", "artist", "album", "duration",
                 "folder_name", "folder_path", "has_meta")

    def __init__(self, path, title=None, artist="", album="", duration=0.0,
                 has_meta=False):
        self.path = path
        self.artist = artist or ""
        self.album = album or ""
        self.duration = float(duration or 0.0)
        self.has_meta = has_meta
        if title:
            self.title = title
        else:
            self.title = os.path.splitext(os.path.basename(path))[0]
        parent = os.path.dirname(path)
        self.folder_path = parent
        self.folder_name = _folder_display_name(parent)

    def to_dict(self):
        return {"path": self.path, "title": self.title, "artist": self.artist,
                "album": self.album, "duration": self.duration,
                "has_meta": self.has_meta}

    @staticmethod
    def from_dict(d):
        return Song(d["path"], d.get("title"), d.get("artist", ""),
                    d.get("album", ""), d.get("duration", 0),
                    d.get("has_meta", False))

    def __repr__(self):
        return "Song(%r)" % self.title


def _folder_display_name(path):
    p = path.rstrip("/")
    if not p:
        return "ROOT"
    for root, label in config.STORAGE_LABELS:
        if p == root.rstrip("/"):
            return label
    name = os.path.basename(p)
    return name or p


def storage_of(path):
    """返回该路径所属存储卡的挂载点(不在任何存储上时返回 None)。"""
    for root, _label in config.STORAGE_LABELS:
        r = root.rstrip("/")
        if path == r or path.startswith(r + "/"):
            return r
    return None


def storage_label(root):
    for r, label in config.STORAGE_LABELS:
        if r.rstrip("/") == root:
            return label
    return root


def is_audio(path):
    return path.lower().endswith(config.AUDIO_EXTS)


class Library:
    def __init__(self):
        self.songs = []            # 全部歌曲
        self.folders = []          # [(folder_name, folder_path, [Song,...]), ...]
        self._by_path = {}
        self.loaded = False

    # ---- 扫描 ----
    def scan(self, roots=None, progress_cb=None):
        roots = roots or config.MUSIC_ROOTS
        found = {}
        seen_real = set()
        for root in roots:
            if not os.path.isdir(root):
                continue
            for dirpath, dirnames, filenames in os.walk(root):
                # 过滤目录
                dirnames[:] = [d for d in dirnames
                               if not d.startswith(".")
                               and d.lower() not in config.SKIP_DIR_NAMES]
                for fn in filenames:
                    if not is_audio(fn):
                        continue
                    full = os.path.join(dirpath, fn)
                    try:
                        key = os.path.realpath(full)
                    except OSError:
                        key = full
                    if key in seen_real:
                        continue
                    seen_real.add(key)
                    found[key] = full
                if progress_cb:
                    progress_cb(len(found))
        paths = sorted(found.values(), key=lambda p: (p.lower()))
        self.songs = [Song(p) for p in paths]
        self._by_path = {s.path: s for s in self.songs}
        self._merge_cache()
        self._group_folders()
        self.loaded = True
        return self.songs

    def _group_folders(self):
        groups = {}
        order = []
        for s in self.songs:
            if s.folder_path not in groups:
                groups[s.folder_path] = []
                order.append(s.folder_path)
            groups[s.folder_path].append(s)
        self.folders = []
        for fp in order:
            ss = groups[fp]
            self.folders.append((ss[0].folder_name, fp, ss))

    # ---- 缓存合并(标签/时长) ----
    def _cache(self):
        try:
            with open(config.DB_FILE, "r", encoding="utf-8") as f:
                return json.load(f)
        except Exception:
            return {}

    def _merge_cache(self):
        cache = self._cache()
        changed = False
        try:
            from . import tags
        except Exception:
            tags = None
        for s in self.songs:
            c = cache.get(s.path)
            if c:
                s.title = c.get("title", s.title)
                s.artist = c.get("artist", "")
                s.album = c.get("album", "")
                s.duration = c.get("duration", 0.0)
                s.has_meta = c.get("has_meta", False)
            elif tags is not None:
                info = tags.read_tags(s.path)
                if info.get("title"):
                    s.title = info["title"]
                if info.get("artist"):
                    s.artist = info["artist"]
                if info.get("album"):
                    s.album = info["album"]
                if any(info.get(k) for k in ("title", "artist", "album")):
                    s.has_meta = True
                    cache[s.path] = s.to_dict()
                    changed = True
        if changed:
            try:
                tmp = config.DB_FILE + ".tmp"
                with open(tmp, "w", encoding="utf-8") as f:
                    json.dump(cache, f, ensure_ascii=False)
                os.replace(tmp, config.DB_FILE)
            except Exception:
                pass

    def update_meta(self, song):
        """把某首歌的元数据写回缓存文件。"""
        try:
            cache = self._cache()
            cache[song.path] = song.to_dict()
            tmp = config.DB_FILE + ".tmp"
            with open(tmp, "w", encoding="utf-8") as f:
                json.dump(cache, f, ensure_ascii=False)
            os.replace(tmp, config.DB_FILE)
        except Exception:
            pass

    def get(self, path):
        return self._by_path.get(path)

    def list_dir(self, path):
        """返回该目录下的 (子目录[含音乐], 歌曲) 用于多级浏览。
        每项: (name, fullpath, is_dir, song_or_None)。"""
        dirs, songs = [], []
        try:
            entries = sorted(os.listdir(path), key=lambda x: x.lower())
        except Exception:
            return []
        for name in entries:
            full = os.path.join(path, name)
            if os.path.isdir(full):
                if name.startswith(".") or name.lower() in config.SKIP_DIR_NAMES:
                    continue
                if self._dir_has_music(full):
                    dirs.append((name, full, True, None))
            elif is_audio(full):
                s = self._by_path.get(full) or Song(full)
                songs.append((s.title or name, full, False, s))
        return dirs + songs

    def _dir_has_music(self, path, depth=0):
        if depth > 6:
            return False
        try:
            for name in os.listdir(path):
                full = os.path.join(path, name)
                if os.path.isdir(full):
                    if not name.startswith(".") and name.lower() not in config.SKIP_DIR_NAMES:
                        if self._dir_has_music(full, depth + 1):
                            return True
                elif is_audio(full):
                    return True
        except Exception:
            pass
        return False

    def songs_in_folder(self, folder_path):
        return [s for s in self.songs if s.folder_path == folder_path]

    # ---- 分组(1:1 对齐原项目 LibraryViewModel.groupByFolder) ----
    def folder_groups(self, favs=None, min_songs=1, hidden=None, sort_key=None):
        """返回 [(显示名, key, [Song,...]), ...]。
        排序: 非字母开头优先, 再按名称不区分大小写; 置顶 红心收藏 / 全部歌曲。
        sort_key: 组内歌曲/全部/收藏的排序 key 函数(默认按曲名)。"""
        hidden = hidden or set()
        favs = favs or set()
        sk = sort_key or (lambda x: (x.title or "").lower())
        groups = {}
        order = []
        for s in self.songs:
            if s.folder_path in hidden:
                continue
            if s.folder_path not in groups:
                groups[s.folder_path] = []
                order.append(s.folder_path)
            groups[s.folder_path].append(s)
        out = []
        for fp in order:
            ss = groups[fp]
            if len(ss) < max(1, int(min_songs)):
                continue
            ss = sorted(ss, key=sk)
            out.append((ss[0].folder_name, fp, ss))
        out.sort(key=lambda g: (g[0][:1].isalpha(), g[0].lower()))
        fav_songs = sorted([s for s in self.songs if s.path in favs], key=sk)
        visible = sorted(self.songs, key=sk)
        res = [("红心收藏", FAV_KEY, fav_songs), ("全部歌曲", ALL_KEY, visible)]
        # 不再列“内置存储(整卡)”这类入口(用户反馈多余):
        # 每张卡的歌已经按文件夹分组列出,再加一个包含全量歌曲的入口只让列表变长。
        res.extend(out)
        return res

    # ---- 收藏 ----
    def load_favorites(self):
        try:
            with open(config.FAV_FILE, "r", encoding="utf-8") as f:
                return set(json.load(f))
        except Exception:
            return set()

    def save_favorites(self, favs):
        try:
            with open(config.FAV_FILE, "w", encoding="utf-8") as f:
                json.dump(sorted(favs), f, ensure_ascii=False)
        except Exception:
            pass


# ---- 特殊分组 key(对齐原项目 __favorites__ / __all_songs__) ----
FAV_KEY = "__favorites__"
ALL_KEY = "__all_songs__"
STORAGE_KEY = "__storage__"


# ---- 播放模式(对齐原项目 PlayMode) ----
NORMAL = 0
REPEAT_FOLDER = 1
REPEAT_ONE = 2
SHUFFLE = 3
MODE_LABELS = ["顺序播放", "文件夹循环", "单曲循环", "随机播放"]
MODE_LABELS_EN = ["Sequence", "Folder Loop", "Repeat One", "Shuffle"]


class Playlist:
    """当前播放队列 + 索引 + 模式。"""

    def __init__(self):
        self.items = []       # list[Song]
        self.index = -1
        self.mode = NORMAL
        self._shuffle_order = []
        self._shuffle_pos = 0

    def set_list(self, songs, start_index=0):
        self.items = list(songs)
        self.index = start_index if 0 <= start_index < len(self.items) else 0
        if self.mode == SHUFFLE:
            self._rebuild_shuffle()

    def current(self):
        if 0 <= self.index < len(self.items):
            return self.items[self.index]
        return None

    def _rebuild_shuffle(self):
        idxs = list(range(len(self.items)))
        random.shuffle(idxs)
        if self.index in idxs:
            idxs.remove(self.index)
            idxs.insert(0, self.index)
        self._shuffle_order = idxs
        self._shuffle_pos = 0

    def next(self, wrap=True):
        if not self.items:
            return None
        # 注:REPEAT_ONE 下手动切歌仍需前进 index（自然播完的回播由 app.next_track(auto=True) 先拦截处理）
        if self.mode == SHUFFLE:
            self._shuffle_pos += 1
            if self._shuffle_pos >= len(self._shuffle_order):
                if self.mode == SHUFFLE:
                    self._rebuild_shuffle()
                self._shuffle_pos = 0 if self._shuffle_order else 0
            self.index = self._shuffle_order[self._shuffle_pos] if self._shuffle_order else self.index
            return self.current()
        # NORMAL / REPEAT_FOLDER 都前进;到末尾时 REPEAT_FOLDER 自动回绕,
        # NORMAL 下手动(wrap=True)回绕、自然播完(wrap=False)则停住。
        self.index += 1
        if self.index >= len(self.items):
            if self.mode == REPEAT_FOLDER or wrap:
                self.index = 0
            else:
                self.index = len(self.items) - 1
                return None  # 顺序自然播到末尾停止
        return self.current()

    def prev(self):
        if not self.items:
            return None
        if self.mode == SHUFFLE and self._shuffle_pos > 0:
            self._shuffle_pos -= 1
            self.index = self._shuffle_order[self._shuffle_pos]
            return self.current()
        self.index -= 1
        if self.index < 0:
            # prev 仅手动触发，统一回绕到末尾(NORMAL 下也能从第一首 L2 到最后一首)
            self.index = len(self.items) - 1
        return self.current()

    def cycle_mode(self):
        self.mode = (self.mode + 1) % 4
        if self.mode == SHUFFLE:
            self._rebuild_shuffle()
        return self.mode
