#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""纯 Python 读取音频标签与内嵌封面(不依赖 ffmpeg)。支持 MP3(ID3v2) 与 FLAC。
返回 dict: title/artist/album/cover(bytes 或 None)。"""
import struct


def _decode_text(enc, raw):
    raw = raw.rstrip(b"\x00")
    try:
        if enc == 0:
            return raw.decode("latin1", "ignore")
        if enc == 1:
            return raw.decode("utf-16", "ignore")
        if enc == 2:
            return raw.decode("utf-16-be", "ignore")
        return raw.decode("utf-8", "ignore")
    except Exception:
        return raw.decode("latin1", "ignore")


def _id3(path):
    out = {"title": None, "artist": None, "album": None, "cover": None}
    with open(path, "rb") as f:
        head = f.read(10)
        if len(head) < 10 or head[:3] != b"ID3":
            return out
        ver = head[3]
        flags = head[5]
        size = ((head[6] & 0x7f) << 21) | ((head[7] & 0x7f) << 14) | \
               ((head[8] & 0x7f) << 7) | (head[9] & 0x7f)
        body = f.read(size)
    off = 0
    if flags & 0x40:  # extended header
        if ver == 4:
            esz = ((body[0] & 0x7f) << 21) | ((body[1] & 0x7f) << 14) | \
                  ((body[2] & 0x7f) << 7) | (body[3] & 0x7f)
        else:
            esz = 4 + struct.unpack(">I", body[0:4])[0]
        off += esz
    while off + 10 <= len(body):
        fid = body[off:off + 4]
        if fid == b"\x00\x00\x00\x00" or not (0x20 <= fid[0] < 0x7f):
            break
        if ver >= 4:
            fsz = ((body[off+4] & 0x7f) << 21) | ((body[off+5] & 0x7f) << 14) | \
                  ((body[off+6] & 0x7f) << 7) | (body[off+7] & 0x7f)
        else:
            fsz = struct.unpack(">I", body[off+4:off+8])[0]
        fdata = body[off+10:off+10+fsz]
        off += 10 + fsz
        if fsz <= 0:
            continue
        if fid in (b"TIT2", b"TPE1", b"TALB"):
            enc = fdata[0]
            s = _decode_text(enc, fdata[1:]).strip()
            key = {b"TIT2": "title", b"TPE1": "artist", b"TALB": "album"}[fid]
            if s:
                out[key] = s
        elif fid == b"APIC" and out["cover"] is None:
            enc = fdata[0]
            rest = fdata[1:]
            nul = rest.find(b"\x00")
            if nul < 0:
                continue
            rest = rest[nul + 1:]      # skip mime
            if not rest:
                continue
            rest = rest[1:]            # skip picture type
            if enc in (1, 2):
                i = 0
                while i + 1 < len(rest):
                    if rest[i] == 0 and rest[i + 1] == 0:
                        break
                    i += 2
                rest = rest[i + 2:]
            else:
                nul2 = rest.find(b"\x00")
                rest = rest[nul2 + 1:] if nul2 >= 0 else rest
            if len(rest) > 100:
                out["cover"] = rest
    return out


def _flac(path):
    out = {"title": None, "artist": None, "album": None, "cover": None}
    with open(path, "rb") as f:
        if f.read(4) != b"fLaC":
            return out
        while True:
            b0 = f.read(1)
            if not b0:
                break
            b = b0[0]
            last = b & 0x80
            btype = b & 0x7f
            ln = struct.unpack(">I", b"\x00" + f.read(3))[0]
            data = f.read(ln)
            if btype == 4:
                _vorbis_into(data, out)
            elif btype == 6 and out["cover"] is None:
                _picture_into(data, out)
            if last:
                break
    return out


def _vorbis_into(data, out):
    try:
        p = 0
        vlen = struct.unpack("<I", data[p:p+4])[0]; p += 4 + vlen
        cnt = struct.unpack("<I", data[p:p+4])[0]; p += 4
        for _ in range(cnt):
            if p + 4 > len(data):
                break
            clen = struct.unpack("<I", data[p:p+4])[0]; p += 4
            item = data[p:p+clen]; p += clen
            if b"=" not in item:
                continue
            k, v = item.split(b"=", 1)
            k = k.decode("latin1").upper()
            v = v.decode("utf-8", "ignore")
            if k == "TITLE" and not out["title"]:
                out["title"] = v
            elif k == "ARTIST" and not out["artist"]:
                out["artist"] = v
            elif k == "ALBUM" and not out["album"]:
                out["album"] = v
    except Exception:
        pass


def _picture_into(data, out):
    try:
        p = 0
        w, h, depth, colors = struct.unpack("<IIII", data[p:p+16]); p += 16
        mlen = struct.unpack("<I", data[p:p+4])[0]; p += 4 + mlen
        dlen = struct.unpack("<I", data[p:p+4])[0]; p += 4 + dlen
        ilen = struct.unpack("<I", data[p:p+4])[0]; p += 4
        img = data[p:p+ilen]
        if len(img) > 100:
            out["cover"] = img
    except Exception:
        pass


def read_tags(path):
    low = path.lower()
    try:
        if low.endswith((".mp3", ".aif", ".aiff", ".wav")):
            return _id3(path)
        if low.endswith((".flac", ".ogg", ".oga", ".opus")):
            return _flac(path) if low.endswith(".flac") else {"title": None, "artist": None, "album": None, "cover": None}
        if low.endswith((".m4a", ".aac", ".mp4", ".m4b")):
            return _mp4(path)
    except Exception:
        pass
    return {"title": None, "artist": None, "album": None, "cover": None}


# ---- MP4/M4A (best-effort) ----
def _mp4(path):
    out = {"title": None, "artist": None, "album": None, "cover": None}
    KEYMAP = {b"\xa9nam": "title", b"\xa9ART": "artist", b"\xa9alb": "album", b"covr": "cover"}
    with open(path, "rb") as f:
        data = f.read(2 * 1024 * 1024)  # 前 2MB 足够含标签
    def walk(buf, base):
        i = 0
        while i + 8 <= len(buf):
            sz = struct.unpack(">I", buf[i:i+4])[0]
            typ = buf[i+4:i+8]
            if sz < 8:
                break
            if typ in (b"moov", b"udta", b"meta", b"ilst"):
                off = i + 8
                if typ == b"meta":
                    off += 4
                walk(buf[off:i+sz], base)
            elif typ in KEYMAP:
                d = buf[i+8:i+sz]
                di = 0
                while di + 8 <= len(d):
                    dsz = struct.unpack(">I", d[di:di+4])[0]
                    dt = d[di+4:di+8]
                    if dt == b"data":
                        payload = d[di+16:di+dsz]
                        k = KEYMAP[typ]
                        if k == "cover":
                            if len(payload) > 100:
                                out["cover"] = payload
                        else:
                            out[k] = payload.decode("utf-8", "ignore")
                        break
                    if dsz < 8:
                        break
                    di += dsz
            i += sz
    try:
        walk(data, 0)
    except Exception:
        pass
    return out
