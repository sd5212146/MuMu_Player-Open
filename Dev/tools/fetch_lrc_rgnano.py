# -*- coding: utf-8 -*-
"""RG Nano 版:给 TF 卡上的 mp3 批量抓歌词,写到同目录同名 .lrc。

参考 GW 版 Dev/tools/fetch_netease_lrc.py 的批量流程(ID3 读标题/歌手 → 搜索 →
写 .lrc);抓取部分直接借用 H700 版的多源(h700/meta/lyrics.py:网易云/QQ/酷狗/
酷我/咪咕/lrclib),命中率比只查网易云高得多。

用法(Windows 上直接跑):
    C:\\python-3.13.3\\python.exe Dev\\tools\\fetch_lrc_rgnano.py --adb
    ... --dir G:\\Music     # 卡插在读卡器时用本地目录模式(默认 G:\\Music)
    ... --limit 10          # 只处理前 N 首(试跑)
    ... --dry               # 只看会写什么,不真写
    ... --force             # 已有 .lrc 也重下(默认跳过)
    ... --sleep 0.5         # 每首之间的间隔秒数

adb 模式:设备开着 `adb` 标记、插 USB 就连上;不需要读卡器。
  - 文件列表: adb shell find /mnt/Music -type f
  - 读 ID3:   adb exec-out head -c 65536 <mp3>(只读开头 64KB)
  - 写 .lrc:  adb push 临时文件 <同名 .lrc>

- 解析 mp3 的 ID3v2(TIT2/TPE1)拿歌名/歌手;没有标题就用文件名“歌手 - 歌名”拆
- 纯音乐占位句/没时间轴的歌词不要(换下一个源或候选)
- 已存在同名 .lrc 的跳过(不分大小写)
- 写入 UTF-8 + LF
"""
import os
import sys
import time
import re
import subprocess
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "h700"))
from meta import lyrics as HL    # noqa: E402  (H700 的多源歌词抓取)

DEFAULT_DIR = r"G:\Music"          # RG Nano 的卡(TF 卡卷标 NANO)


def synchsafe(b):
    return (b[0] << 21) | (b[1] << 14) | (b[2] << 7) | b[3]


def decode_text(enc, data):
    data = data.split(b"\x00")[0] if enc == 0 or enc == 3 else data
    try:
        if enc == 3:
            return data.decode("utf-8", "ignore").rstrip("\x00")
        if enc == 0:
            return data.decode("latin1", "ignore").rstrip("\x00")
        return data.decode("utf-16", "ignore").rstrip("\x00")
    except Exception:
        return ""


def parse_id3_bytes(blob):
    """从一段(至少包含完整 ID3v2 头的)字节里取 (title, artist)。"""
    if len(blob) < 10 or blob[:3] != b"ID3":
        return "", ""
    ver = blob[3]
    size = synchsafe(blob[6:10])
    d = blob[10:10 + size]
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


def read_id3(path):
    """返回 (title, artist)"""
    try:
        with open(path, "rb") as f:
            blob = f.read(65536)
    except Exception:
        return "", ""
    return parse_id3_bytes(blob)


# ---- adb 模式的小工具 ------------------------------------------------------

def shq(s):
    return "'" + s.replace("'", "'\\''") + "'"


def adb_out(adb, args):
    r = subprocess.run([adb] + args, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
    return r.stdout


def adb_shell(adb, cmd):
    return adb_out(adb, ["shell", cmd]).decode("utf-8", "replace")


def adb_read_head(adb, path, n=65536):
    return adb_out(adb, ["exec-out", "head -c %d %s" % (n, shq(path))])


def find_lrc(stem):
    """同目录下已存在的 .lrc(不分大小写);返回路径或 None。"""
    d = os.path.dirname(stem)
    b = (os.path.basename(stem) + ".lrc").lower()
    try:
        for f in os.listdir(d):
            if f.lower() == b:
                return os.path.join(d, f)
    except OSError:
        pass
    return None


def fetch_text(title, artist):
    """按 H700 的多源顺序抓歌词文本;返回 (text, source_tag),没抓到返回 ("", "")。"""
    try:
        cands = HL.query_variants(title, artist)[:3]
    except Exception:
        cands = [(title, artist)]
    for key, _name in HL.SOURCES:
        fetcher = HL.FETCHERS.get(key)
        if not fetcher:
            continue
        for t, a in cands:
            try:
                got = fetcher(t, a, 0.0)
            except Exception:
                got = ""
            if not got or not got.strip():
                continue
            ly = HL.parse_lrc(got)
            if ly.placeholder or ly.source != "timed":
                continue              # 纯音乐占位句 / 没时间轴 → 换下一个
            return got, "%s:%s/%s" % (key, t, a or "-")
    return "", ""


def _title_artist_from_blob(blob, filename):
    title, artist = parse_id3_bytes(blob)
    fnbase = os.path.splitext(os.path.basename(filename))[0]
    if not title:
        m = re.match(r"^(.*?)\s*-\s*(.+)$", fnbase)
        if m:
            artist = artist or m.group(1).strip()
            title = m.group(2).strip()
        else:
            title = fnbase
    return title, artist


def run_local(base, limit, dry, force, pause):
    files = []
    for root, _, fs in os.walk(base):
        for f in sorted(fs):
            if f.lower().endswith(".mp3"):
                files.append(os.path.join(root, f))
    print("dir:", base, " mp3 total:", len(files))
    done = exist = nolyr = 0
    for p in files:
        stem = os.path.splitext(p)[0]
        if not force and find_lrc(stem):
            exist += 1
            continue
        if limit is not None and done >= limit:
            break
        try:
            with open(p, "rb") as f:
                blob = f.read(65536)
        except OSError:
            blob = b""
        title, artist = _title_artist_from_blob(blob, p)
        text, src = fetch_text(title, artist)
        if not text:
            print("NO LYRIC :", os.path.basename(p)[:44], "|", (title + " / " + artist)[:30])
            nolyr += 1
            time.sleep(pause)
            continue
        nlines = text.count("\n")
        if dry:
            print("WOULD WRITE:", os.path.basename(p)[:44], "<=", src)
        else:
            with open(stem + ".lrc", "w", encoding="utf-8", newline="\n") as fo:
                fo.write(text)
        done += 1
        print("OK %-40s <= %s (%d lines)" % (os.path.basename(p)[:40], src, nlines))
        time.sleep(pause)
    print("== done:%d wrote, %d existed, %d no-lyric ==" % (done, exist, nolyr))


def run_adb(adb_bin, base, limit, dry, force, pause):
    outp = adb_shell(adb_bin, "find %s -type f" % shq(base))
    if not outp.strip():
        print("adb find 没结果(设备没连? 卡没挂?):", outp.strip()[:120])
        return
    allf = [l.strip("\r") for l in outp.splitlines() if l.strip()]
    mp3s = sorted(p for p in allf if p.lower().endswith(".mp3"))
    have = set(p[:-4].lower() for p in allf if p.lower().endswith(".lrc"))
    print("adb:", base, " mp3 total:", len(mp3s), " existing lrc:", len(have))
    done = exist = nolyr = 0
    for p in mp3s:
        stem = p[:-4]
        if not force and stem.lower() in have:
            exist += 1
            continue
        if limit is not None and done >= limit:
            break
        blob = adb_read_head(adb_bin, p)
        title, artist = _title_artist_from_blob(blob, p)
        text, src = fetch_text(title, artist)
        if not text:
            print("NO LYRIC :", os.path.basename(p)[:44], "|", (title + " / " + artist)[:30])
            nolyr += 1
            time.sleep(pause)
            continue
        nlines = text.count("\n")
        if dry:
            print("WOULD WRITE:", os.path.basename(p)[:44], "<=", src)
        else:
            tf = tempfile.NamedTemporaryFile("wb", suffix=".lrc", delete=False)
            tf.write(text.encode("utf-8"))
            tf.close()
            try:
                r = subprocess.run([adb_bin, "push", tf.name, stem + ".lrc"],
                                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
                if r.returncode != 0:
                    print("PUSH FAIL:", os.path.basename(p)[:44])
                    continue
            finally:
                try:
                    os.unlink(tf.name)
                except OSError:
                    pass
            have.add(stem.lower())
        done += 1
        print("OK %-40s <= %s (%d lines)" % (os.path.basename(p)[:40], src, nlines))
        time.sleep(pause)
    print("== done:%d wrote, %d existed, %d no-lyric ==" % (done, exist, nolyr))


def main():
    sys.stdout.reconfigure(errors="replace")   # GBK 控制台遇到罕用字符别炸
    base = None
    use_adb = False
    adb_bin = os.environ.get("ADB", "adb")
    limit = None
    dry = False
    force = False
    pause = 0.5
    args = sys.argv[1:]
    i = 0
    while i < len(args):
        a = args[i]
        if a == "--dir" and i + 1 < len(args):
            base = args[i + 1]; i += 1
        elif a == "--limit" and i + 1 < len(args):
            limit = int(args[i + 1]); i += 1
        elif a == "--sleep" and i + 1 < len(args):
            pause = float(args[i + 1]); i += 1
        elif a == "--adb-bin" and i + 1 < len(args):
            adb_bin = args[i + 1]; i += 1
        elif a == "--adb":
            use_adb = True
        elif a == "--dry":
            dry = True
        elif a == "--force":
            force = True
        i += 1

    if use_adb:
        run_adb(adb_bin, base or "/mnt/Music", limit, dry, force, pause)
        return

    base = base or DEFAULT_DIR
    if not os.path.isdir(base):
        print("找不到歌单目录: %s" % base)
        print("插着设备用 adb 模式(--adb);或插读卡器用 --dir G:\\Music")
        sys.exit(2)
    run_local(base, limit, dry, force, pause)


if __name__ == "__main__":
    main()
