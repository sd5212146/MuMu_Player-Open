#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""纯 Python 读取音频标签与内嵌封面(不依赖 ffmpeg)。支持 MP3(ID3v2) 与 FLAC。
返回 dict: title/artist/album/cover(bytes 或 None)。
另提供 read_duration():自己解容器头拿时长(扫描时要靠它把异常时长的文件挡在曲库外),
解不出来返回 0.0 —— 调用方必须把 0 当“未知”,宁可多列一首也别误删。"""
import os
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


# ================= 时长探测(只读头部,不起 mpv) =================
# MP3 帧头表:键 = (版本档, 层号)。层号用 3/2 表示 Layer III / II(Layer I 不认)
MP3_BR = {
    ("v1", 3): [0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0],
    ("v1", 2): [0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384, 0],
    ("v2", 3): [0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0],
    ("v2", 2): [0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0],
}
MP3_SPF = {("v1", 3): 1152, ("v1", 2): 1152, ("v2", 3): 576, ("v2", 2): 576}
MP3_FACTOR = {("v1", 3): 144, ("v1", 2): 144, ("v2", 3): 72, ("v2", 2): 72}
MP3_RATE = {"v1": [44100, 48000, 32000, 0], "v2": [22050, 24000, 16000, 0],
            "v25": [11025, 12000, 8000, 0]}


def read_duration(path):
    """返回秒(float);解不出来给 0.0(调用方得当“未知”处理)。"""
    low = path.lower()
    try:
        if low.endswith(".mp3"):
            return _dur_mp3(path)
        if low.endswith(".flac"):
            return _dur_flac(path)
        if low.endswith((".mp4", ".m4a", ".m4b", ".m4v", ".mov", ".3gp", ".aac")):
            return _dur_mp4(path)
        if low.endswith((".wav", ".wave")):
            return _dur_wav(path)
    except Exception:
        pass
    return 0.0


def _dur_mp3(path):
    """优先 Xing/Info(VBR 也准) → VBRI → 否则按首帧比特率估算。
    CBR 估得准;VBR 没 Xing 头时会偏短,但不会把短文件估成长文件。"""
    size = os.path.getsize(path)
    with open(path, "rb") as f:
        head = f.read(10)
        start = 0
        if len(head) >= 10 and head[:3] == b"ID3":
            tsz = ((head[6] & 0x7f) << 21) | ((head[7] & 0x7f) << 14) | \
                  ((head[8] & 0x7f) << 7) | (head[9] & 0x7f)
            start = 10 + tsz
            if head[5] & 0x10:
                start += 10          # ID3v2 footer
        f.seek(start)
        buf = f.read(64 * 1024)
    for i in range(0, len(buf) - 4):
        if buf[i] != 0xFF or (buf[i + 1] & 0xE0) != 0xE0:
            continue
        b1, b2 = buf[i + 1], buf[i + 2]
        vbits, lbits = (b1 >> 3) & 3, (b1 >> 1) & 3
        if vbits == 1 or lbits == 0:          # 版本/层的保留值
            continue
        layer = {1: 3, 2: 2, 3: 1}[lbits]     # 位值 01/10/11 → Layer III/II/I
        if layer == 1:                        # Layer I 极少见,不认
            return 0.0
        v = "v1" if vbits == 3 else ("v25" if vbits == 0 else "v2")
        key = ("v2" if v == "v25" else v, layer)   # 2.5 沿用 MPEG2 的比特率表
        table = MP3_BR.get(key)
        rates = MP3_RATE[v]
        if not table:
            return 0.0
        bri, sri = (b2 >> 4) & 15, (b2 >> 2) & 3
        pad = (b2 >> 1) & 1
        kbps = table[bri]
        rate = rates[sri]
        if not kbps or not rate:
            return 0.0
        spf = MP3_SPF[key]
        flen = MP3_FACTOR[key] * kbps * 1000 // rate + pad
        if flen <= 0:
            return 0.0
        seg = buf[i:i + flen + 96]
        for tag in (b"Xing", b"Info"):
            k = seg.find(tag)
            if k > 0 and len(seg) >= k + 12:
                if struct.unpack(">I", seg[k + 4:k + 8])[0] & 1:
                    frames = struct.unpack(">I", seg[k + 8:k + 12])[0]
                    return frames * float(spf) / rate
        k = seg.find(b"VBRI")
        if k > 0 and len(seg) >= k + 18:
            frames = struct.unpack(">I", seg[k + 14:k + 18])[0]
            if frames:
                return frames * float(spf) / rate
        audio = max(0, size - start - 128)          # 减掉可能的 ID3v1
        return audio * 8.0 / (kbps * 1000.0)
    return 0.0


def _dur_flac(path):
    """STREAMINFO 块:sample rate 20bit + total samples 36bit。"""
    with open(path, "rb") as f:
        if f.read(4) != b"fLaC":
            return 0.0
        while True:
            b0 = f.read(1)
            if not b0:
                break
            b = b0[0]
            ln = struct.unpack(">I", b"\x00" + f.read(3))[0]
            if (b & 0x7f) == 0 and ln >= 18:
                d = f.read(ln)
                v = int.from_bytes(d[10:14], "big")
                sr = v >> 12
                total = ((v & 0x0F) << 32) | int.from_bytes(d[14:18], "big")
                if sr > 0 and total > 0:
                    return total / float(sr)
                return 0.0
            if b & 0x80:
                break
            f.seek(ln, 1)
    return 0.0


def _dur_mp4(path):
    """ISO-BMFF 的 mvhd:timescale + duration 就是整体时长。
    moov 常在非 faststart 视频的尾部,所以头尾各读 1MB 再找。"""
    size = os.path.getsize(path)
    win = 1 << 20
    with open(path, "rb") as f:
        d = _mvhd(f.read(win))
        if d:
            return d
        if size > win:
            f.seek(max(win, size - win))
            d = _mvhd(f.read())
            if d:
                return d
    return 0.0


def _mvhd(buf):
    i = buf.find(b"mvhd")
    while i >= 4:
        try:
            sz = struct.unpack(">I", buf[i - 4:i])[0]
            # 真实 mvhd 连头算下来是 108(v0) / 120(v1),别把上限卡得太小
            if 24 <= sz <= 1024 and i + 32 <= len(buf):
                p = i + 4                       # box payload = version/flags 起
                if buf[p] == 1:
                    ts = struct.unpack(">I", buf[p + 20:p + 24])[0]
                    du = struct.unpack(">Q", buf[p + 24:p + 32])[0]
                else:
                    ts = struct.unpack(">I", buf[p + 12:p + 16])[0]
                    du = struct.unpack(">I", buf[p + 16:p + 20])[0]
                if ts > 0 and du > 0:
                    return du / float(ts)
        except Exception:
            pass
        i = buf.find(b"mvhd", i + 4)
    return 0.0


def _dur_wav(path):
    """fmt 块的 byte_rate + data 块声明的字节数。流式文件(data=0xFFFFFFFF)按大小估。"""
    size = os.path.getsize(path)
    byte_rate = 0
    with open(path, "rb") as f:
        hdr = f.read(12)
        if len(hdr) < 12 or hdr[:4] != b"RIFF" or hdr[8:12] != b"WAVE":
            return 0.0
        while True:
            pos = f.tell()
            cid = f.read(4)
            if len(cid) < 4:
                break
            lb = f.read(4)
            if len(lb) < 4:
                break
            ln = struct.unpack("<I", lb)[0]
            if cid == b"fmt " and ln >= 12:
                byte_rate = struct.unpack("<I", f.read(12)[8:12])[0]
            elif cid == b"data":
                if not byte_rate:
                    break
                n = ln
                if n in (0, 0xFFFFFFFF) or pos + 8 + n > size:
                    n = max(0, size - (pos + 8))
                return n / float(byte_rate)
            f.seek(pos + 8 + ln + (ln & 1))
    return 0.0
