# -*- coding: utf-8 -*-
"""从网易云给 TF 卡上的 mp3 批量抓歌词,写到同目录同名的 .lrc。

用法: python3 fetch_netease_lrc.py [--limit N] [--dry]
- 解析 mp3 的 ID3v2(TIT2/TPE1)拿歌名/歌手;没有标题就用文件名“歌手 - 歌名”拆
- 网易云搜索(需浏览器 UA;H700 的 lyrics.py 里也是这么写的)取最佳匹配
- 歌词为空的(纯音乐)跳过;已存在同名 .lrc 的跳过
"""
import os
import sys
import json
import time
import re
import urllib.parse
import urllib.request

BASE = "/mnt/f/music"
UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
HDR = {
    "User-Agent": UA,
    "Accept": "application/json, text/plain, */*",
    "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
    "Referer": "https://music.163.com/",
}


def http_json(url, timeout=12):
    for attempt in range(5):
        try:
            req = urllib.request.Request(url, headers=HDR)
            raw = urllib.request.urlopen(req, timeout=timeout).read().decode("utf-8", "replace")
            return json.loads(raw)
        except Exception as e:
            if attempt == 4:
                print("   HTTP ERR", url[:70], repr(e)[:80])
                return None
            time.sleep(3.0 + attempt * 3.0)   # 被限速时退避重试
    return None


def synchsafe(b):
    return (b[0] << 21) | (b[1] << 14) | (b[2] << 7) | b[3]


def decode_text(enc, data):
    data = data.split(b"\x00")[0] if enc == 0 or enc == 3 else data
    try:
        if enc == 3:
            return data.decode("utf-8", "ignore").rstrip("\x00")
        if enc == 0:
            return data.decode("latin1", "ignore").rstrip("\x00")
        # utf-16
        s = data.decode("utf-16", "ignore")
        return s.rstrip("\x00")
    except Exception:
        return ""


def read_id3(path):
    """返回 (title, artist)"""
    try:
        with open(path, "rb") as f:
            head = f.read(10)
            if head[:3] != b"ID3":
                return "", ""
            ver = head[3]
            size = synchsafe(head[6:10])
            d = f.read(size)
    except Exception:
        return "", ""
    pos = 0
    title = artist = ""
    while pos + 10 <= len(d):
        fid = d[pos:pos + 4]
        if fid[0] == 0:
            break
        if ver >= 4:
            fsz = synchsafe(d[pos + 4:pos + 8])
        else:
            fsz = int.from_bytes(d[pos + 4:pos + 8], "big")
        if fsz <= 0 or pos + 10 + fsz > len(d):
            break
        body = d[pos + 10:pos + 10 + fsz]
        if fid == b"TIT2":
            title = decode_text(body[0], body[1:]).strip()
        elif fid == b"TPE1":
            artist = decode_text(body[0], body[1:]).strip()
        pos += 10 + fsz
    return title, artist


def norm(s):
    s = s.lower()
    s = re.sub(r"[\(（\[【].*?[\)）\]】]", "", s)   # 去括号里的翻译名
    s = re.sub(r"[\s\-_·・.,，。!！?？'\"’”]", "", s)
    return s


def score(song, title, artist):
    st = norm(song.get("name", ""))
    sa = " ".join(a.get("name", "") for a in (song.get("artists") or []))
    nt, na = norm(title), norm(artist)
    sc = 0
    if st == nt:
        sc += 6
    elif nt and (nt in st or st in nt):
        sc += 3
    if na:
        ns = norm(sa)
        if na in ns or ns in na:
            sc += 4
    return sc


def search_song(title, artist):
    q = urllib.parse.quote(("%s %s" % (title, artist)).strip())
    # 用旧接口 /api/search/get: /web 那个返回的是加密串
    url = ("https://music.163.com/api/search/get?s=%s&type=1&offset=0&limit=5"
           % q)
    j = http_json(url)
    if not j or j.get("code") != 200:
        return None, None
    res = j.get("result") or {}
    if isinstance(res, str):
        return None, None
    songs = res.get("songs") or []
    best, bs = None, 0
    for s in songs:
        sc = score(s, title, artist)
        if sc > bs:
            best, bs = s, sc
    return best, bs


def fetch_lyric(song_id):
    url = ("https://music.163.com/api/song/lyric?os=pc&id=%d&lv=-1&kv=-1&tv=-1"
           % song_id)
    j = http_json(url)
    if not j:
        return ""
    return (j.get("lrc") or {}).get("lyric", "") or ""


def main():
    limit = None
    dry = False
    args = sys.argv[1:]
    for i, a in enumerate(args):
        if a == "--limit":
            limit = int(args[i + 1])
        if a == "--dry":
            dry = True
    files = []
    for root, _, fs in os.walk(BASE):
        for f in sorted(fs):
            if f.lower().endswith(".mp3"):
                files.append(os.path.join(root, f))
    print("mp3 total:", len(files))

    done = exist = nolyr = fail = 0
    for p in files:
        stem = os.path.splitext(p)[0]
        if os.path.exists(stem + ".lrc"):
            exist += 1
            continue
        if limit is not None and done >= limit:
            break
        title, artist = read_id3(p)
        base = os.path.splitext(os.path.basename(p))[0]
        if not title:
            # 文件名 "歌手 - 歌名"
            m = re.match(r"^(.*?)\s*-\s*(.+)$", base)
            if m:
                artist = artist or m.group(1).strip()
                title = m.group(2).strip()
            else:
                title = base
        best, bs = search_song(title, artist)
        if not best:
            print("NO SEARCH:", os.path.basename(p)[:40])
            fail += 1
            time.sleep(1.2)
            continue
        lrc = fetch_lyric(best["id"])
        if not lrc.strip() or "[00:" not in lrc:
            print("NO LYRIC :", os.path.basename(p)[:40], "->", best.get("name"))
            nolyr += 1
            time.sleep(1.2)
            continue
        if dry:
            print("WOULD WRITE:", os.path.basename(p)[:40], "score", bs, "lines", lrc.count("\n"))
        else:
            with open(stem + ".lrc", "w", encoding="utf-8", newline="\n") as fo:
                fo.write(lrc)
        done += 1
        print("OK %-34s <= %s - %s (score %d, %d lines)" % (
            os.path.basename(p)[:34], (best.get("artists") or [{}])[0].get("name", ""),
            best.get("name", ""), bs, lrc.count("\n")))
        time.sleep(1.2)
    print("== done:%d wrote, %d existed, %d no-lyric, %d fail ==" % (done, exist, nolyr, fail))


if __name__ == "__main__":
    main()
