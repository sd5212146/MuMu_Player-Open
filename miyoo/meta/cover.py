#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""专辑封面:侧边文件优先 -> 缓存 -> 在线(iTunes -> 网易云 -> Deezer)。"""
import os
import json
import hashlib
import threading
import urllib.request
import urllib.parse

from PIL import Image

from core import config

# 对齐歌词源用的浏览器 UA(网易云会过滤非浏览器 UA)
BROWSER_UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
              "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")

IMG_EXTS = (".jpg", ".jpeg", ".png", ".webp", ".bmp")
FOLDER_NAMES = ("folder", "cover", "front", "album", "albumart", "albumcover")


def _key(song_path):
    return hashlib.md5(song_path.encode("utf-8")).hexdigest()


def cache_path(song_path):
    return os.path.join(config.ART_CACHE_DIR, _key(song_path) + ".jpg")


def online_cache_path(song_path):
    return os.path.join(config.COVER_ONLINE_DIR, _key(song_path) + ".jpg")


def sidecar(song_path):
    d = os.path.dirname(song_path)
    stem = os.path.splitext(os.path.basename(song_path))[0]
    cands = []
    # 同名图片:xxx.mp3 -> xxx.jpg / xxx.png
    for e in IMG_EXTS:
        cands.append(os.path.join(d, stem + e))
    # 原项目约定:把音频路径直接加后缀,xxx.mp3 -> xxx.mp3.jpg
    # (注意不能写 e[4:],那会得到空串,候选变成音频文件本身)
    for e in IMG_EXTS:
        cands.append(song_path + e)
    # 文件夹通用封面
    for n in FOLDER_NAMES:
        for e in IMG_EXTS:
            cands.append(os.path.join(d, n + e))
    for c in cands:
        if c == song_path:
            continue
        if os.path.isfile(c):
            return c
    return None


def load_local(song_path):
    """返回 PIL Image 或 None(侧边/缓存/内嵌,不联网)。"""
    for p in (sidecar(song_path), cache_path(song_path), online_cache_path(song_path)):
        if p and os.path.isfile(p):
            try:
                img = Image.open(p)
                img.load()
                return img
            except Exception:
                continue
    # 内嵌封面(纯 Python 提取)
    img = embedded(song_path)
    if img is not None:
        return img
    return None


def embedded(song_path):
    """从音频文件提取内嵌封面,缓存到 ART_CACHE 并返回 PIL Image。"""
    try:
        from core import tags
        info = tags.read_tags(song_path)
        data = info.get("cover")
        if not data:
            return None
        dest = cache_path(song_path)
        tmp = dest + ".part"
        with open(tmp, "wb") as f:
            f.write(data)
        os.replace(tmp, dest)
        img = Image.open(dest)
        img.load()
        return img
    except Exception:
        return None


def _download(url, dest):
    req = urllib.request.Request(url, headers={"User-Agent": "MuMuMusic/1.0"})
    with urllib.request.urlopen(req, timeout=12) as r:
        data = r.read()
    if not data:
        return False
    tmp = dest + ".part"
    with open(tmp, "wb") as f:
        f.write(data)
    os.replace(tmp, dest)
    return True


def itunes_lookup(title, artist, album=""):
    term = " ".join(x for x in (artist, title) if x)
    if not term:
        return None
    params = {"term": term, "entity": "song", "limit": "1"}
    url = "https://itunes.apple.com/search?" + urllib.parse.urlencode(params)
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "MuMuMusic/1.0"})
        with urllib.request.urlopen(req, timeout=10) as r:
            data = json.loads(r.read().decode("utf-8", "ignore"))
        res = data.get("results") or []
        if res:
            art = res[0].get("artworkUrl100")
            if art:
                return art.replace("100x100", "600x600")
    except Exception:
        pass
    return None


def deezer_lookup(title, artist):
    """Deezer 封面源(对齐原项目 coverSourceList 里的 Deezer)。
    注意:掌机实测 api.deezer.com 直接超时,所以超时缩到 4 秒,
    不然批量获取时每首歌白等 10 秒。"""
    term = " ".join(x for x in (artist, title) if x)
    if not term:
        return None
    url = "https://api.deezer.com/search?" + urllib.parse.urlencode({"q": term, "limit": 5})
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (MuMuMusic/1.0)"})
        with urllib.request.urlopen(req, timeout=4) as r:
            data = json.loads(r.read().decode("utf-8", "ignore"))
        for item in (data.get("data") or []):
            cov = (item.get("album") or {}).get("cover_xl") or (item.get("album") or {}).get("cover_medium")
            if cov:
                return cov
    except Exception:
        pass
    return None


NETEASE_SEARCH = "https://music.163.com/api/search/get"


def _netease_album_pic(album_id):
    """搜索结果里的 album 不带 picUrl,要再查一次专辑详情。"""
    try:
        req = urllib.request.Request(
            "https://music.163.com/api/album/%s" % album_id,
            headers={"User-Agent": BROWSER_UA, "Referer": "https://music.163.com"})
        with urllib.request.urlopen(req, timeout=10) as r:
            data = json.loads(r.read().decode("utf-8", "ignore"))
        return ((data.get("album") or {}).get("picUrl")) or None
    except Exception:
        return None


def netease_lookup(title, artist):
    """网易云封面(掌机实测可用,代替被墙/超时的 Deezer 做兵底)。"""
    term = " ".join(x for x in (artist, title) if x) or (title or "")
    if not term:
        return None
    url = NETEASE_SEARCH + "?" + urllib.parse.urlencode(
        {"type": 1, "limit": 5, "offset": 0, "s": term})
    try:
        req = urllib.request.Request(url, headers={"User-Agent": BROWSER_UA,
                                                   "Referer": "https://music.163.com"})
        with urllib.request.urlopen(req, timeout=10) as r:
            data = json.loads(r.read().decode("utf-8", "ignore"))
    except Exception:
        return None
    for s in ((data.get("result") or {}).get("songs") or []):
        alb = s.get("album") or {}
        pic = alb.get("picUrl") or _netease_album_pic(alb.get("id"))
        if pic:
            return pic
    return None


# Deezer 连续失败保护:掌机实测 api.deezer.com 根本连不上(每次要耗 8 秒才超时),
# 而用户旧配置里 src_deezer 可能是开着的 —— 连续失败几次后本次运行不再试,
# 避免批量获取时每首歌白等。
_deezer_fails = [0]
DEEZER_GIVEUP = 2


def fetch_sync(song_path, title, artist="", album="", settings=None):
    """按启用顺序尝试在线封面源(iTunes -> 网易云 -> Deezer)。"""
    settings = settings or {}
    dest = online_cache_path(song_path)
    chain = []
    if settings.get("src_itunes", True):
        chain.append(("itunes", lambda: itunes_lookup(title, artist, album)))
    if settings.get("src_netease", True):
        chain.append(("netease", lambda: netease_lookup(title, artist)))
    if settings.get("src_deezer", True) and _deezer_fails[0] < DEEZER_GIVEUP:
        chain.append(("deezer", lambda: deezer_lookup(title, artist)))
    for name, lookup in chain:
        try:
            url = lookup()
            if url and _download(url, dest):
                if name == "deezer":
                    _deezer_fails[0] = 0
                return True
            if name == "deezer":
                _deezer_fails[0] += 1
        except Exception:
            if name == "deezer":
                _deezer_fails[0] += 1
            continue
    return False


def fetch_online(song_path, title, artist, album="", cb=None, settings=None):
    """后台下载在线封面到缓存,回调 cb(PIL Image 或 None)。"""
    dest = online_cache_path(song_path)
    settings = settings or {}

    def worker():
        result = None
        try:
            if fetch_sync(song_path, title, artist, album, settings):
                img = Image.open(dest)
                img.load()
                result = img
        except Exception:
            result = None
        if cb:
            cb(result)

    t = threading.Thread(target=worker, daemon=True)
    t.start()
    return t
