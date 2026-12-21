#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""歌词:LRC 解析、侧边 .lrc、在线(LRCLIB)、缓存、偏移、当前行定位。"""
import os
import re
import json
import time
import hashlib
import threading
import urllib.request
import urllib.parse

from core import config

# 时间戳两种写法都吃:标准 `[mm:ss.xx]` 与某些源发的 `[mm:ss:xx]`
# (设备实测网易云回过 `[00:00:00]此歌曲为没有填词的纯音乐`)。
# 以前第三种写法匹配不上 → 整行退化成“无时间轴纯文本”,
# 既不跟进度走,还从区顶铺下来压住歌名。
TS_RE = re.compile(r"\[(\d+):(\d+(?:\.\d+)?)(?:[:.](\d{1,3}))?\]")

# 对齐原项目 LyricsFetcher.BROWSER_UA:网易云会直接忽略非浏览器 UA
BROWSER_UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
              "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")


def _headers(referer=None):
    h = {
        "User-Agent": BROWSER_UA,
        "Accept": "application/json, text/plain, */*",
        "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
    }
    if referer:
        h["Referer"] = referer
    return h


class Lyrics:
    def __init__(self):
        self.lines = []        # [(sec, text), ...]
        self.plain = False     # 无时间轴
        self.placeholder = False   # 整段都是“纯音乐占位套话”→ 不当作歌词显示
        self.source = ""       # sidecar/online/embedded/none
        self.query = ""        # 命中的查询候选(调试用)

    def __bool__(self):
        return bool(self.lines)

    def usable(self):
        """有可显示的歌词(有内容且不是占位句)。"""
        return bool(self.lines) and not self.placeholder

    def active_index(self, pos, offset=0.0):
        if not self.lines or self.plain:
            return -1
        p = pos - offset
        idx = -1
        for i, (t, _txt) in enumerate(self.lines):
            if t <= p + 0.001:
                idx = i
            else:
                break
        return idx

    def current_text(self, pos, offset=0.0):
        i = self.active_index(pos, offset)
        return self.lines[i][1] if 0 <= i < len(self.lines) else ""


def _cache_key(song_path):
    return hashlib.md5(song_path.encode("utf-8")).hexdigest()


def _cache_file(song_path):
    return os.path.join(config.LYR_CACHE_DIR, _cache_key(song_path) + ".lrc")


# 纯音乐占位句:各源在“无词曲目”上返回的固定套话(网易云/QQ 常见
# “此歌曲为没有填词的纯音乐，请您欣赏”)。它会被当成正经歌词缓存下来,
# 界面上就是一行压在歌名上的噪声 —— 所以整段都是套话时直接当无歌词处理。
# 判据保守:行数 ≤ 3 且**每一行**都命中占位短语才算,真歌词不会整首都是套话。
PLACEHOLDER_MARKS = (
    "没有填词的纯音乐", "没有歌词的纯音乐", "无歌词的纯音乐", "此曲为纯音乐",
    "该曲为纯音乐", "本曲为纯音乐", "歌曲为纯音乐", "纯音乐请欣赏", "纯音乐请",
    "请欣赏", "暂无歌词", "没有歌词", "无歌词", "纯音乐", "纯奏",
    "instrumental", "nolyrics", "nolyric", "novocal", "onlymusic", "pleaseenjoy",
)


def _norm_mark(text):
    """只留汉字/字母/数字,去掉标点与括号(占位句写法五花八门)。"""
    return re.sub(r"[^0-9a-z\u4e00-\u9fff]", "", (text or "").lower())


def is_placeholder(lines):
    if not lines or len(lines) > 3:
        return False
    for _t, txt in lines:
        n = _norm_mark(txt)
        if not n or not any(m in n for m in PLACEHOLDER_MARKS):
            return False
    return True


def _stamp_sec(mm, ss, frac):
    """把时间戳三元组换成秒。第三段 1~2 位当百分秒、3 位当毫秒。"""
    t = int(mm) * 60 + float(ss)
    if frac:
        t += int(frac) / (100.0 if len(frac) <= 2 else 1000.0)
    return t


def parse_lrc(text):
    out = []
    for raw in text.splitlines():
        raw = raw.strip()
        stamps = TS_RE.findall(raw)
        content = TS_RE.sub("", raw).strip()
        if not stamps:
            if content:
                out.append((None, content))
            continue
        for mm, ss, frac in stamps:
            try:
                t = _stamp_sec(mm, ss, frac)
            except ValueError:
                continue
            out.append((t, content))
    timed = [(t, x) for t, x in out if t is not None]
    if timed:
        timed.sort(key=lambda e: e[0])
        ly = Lyrics()
        ly.lines = timed
        ly.source = "timed"
        ly.placeholder = is_placeholder(timed)
        return ly
    # 纯文本歌词
    ly = Lyrics()
    ly.lines = [(0.0, x) for _t, x in out]
    ly.plain = True
    ly.source = "plain"
    ly.placeholder = is_placeholder(ly.lines)
    return ly


def sidecar_path(song_path):
    stem = os.path.splitext(song_path)[0]
    for cand in (stem + ".lrc", song_path + ".lrc",
                 os.path.join(os.path.dirname(song_path),
                              os.path.splitext(os.path.basename(song_path))[0] + ".lrc")):
        if os.path.isfile(cand):
            return cand
    return None


def load_local(song_path):
    cf = _cache_file(song_path)
    for src in (sidecar_path(song_path), cf):
        if src and os.path.isfile(src):
            try:
                with open(src, "r", encoding="utf-8", errors="ignore") as f:
                    return parse_lrc(f.read())
            except Exception:
                pass
    return None


def _http_json(url, timeout=10, referer=None):
    req = urllib.request.Request(url, headers=_headers(referer))
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode("utf-8", "ignore"))


def _lrclib_exact(title, artist):
    """精确匹配。注意:只传 track_name + artist_name。
    额外传 album_name/duration 会变成四元严格匹配,中文专辑别名场景几乎必 404。"""
    q = urllib.parse.urlencode({"track_name": title, "artist_name": artist})
    return _http_json("https://lrclib.net/api/get?" + q)


def _lrclib_search(title, artist, duration=0.0):
    """模糊搜索兜底(对齐原项目 LyricsFetcher 的第二步),按时长接近度选最优。"""
    q = urllib.parse.urlencode({"q": ("%s %s" % (title, artist)).strip()})
    data = _http_json("https://lrclib.net/api/search?" + q)
    if not isinstance(data, list) or not data:
        return None
    dur = float(duration or 0)

    def score(item):
        s = 0.0
        if dur and item.get("duration"):
            diff = abs(float(item["duration"]) - dur)
            s -= min(diff, 120.0)          # 时长越接近越好
        else:
            s -= 5.0
        if item.get("syncedLyrics"):
            s += 30.0                       # 有时间轴优先
        nm = (item.get("trackName") or "").lower()
        if nm and (nm == title.lower() or title.lower() in nm):
            s += 20.0
        if artist and (item.get("artistName") or "").lower().find(artist.lower()) >= 0:
            s += 10.0
        return s

    return max(data, key=score)


def _lrclib_text(title, artist, duration=0.0):
    """LRCLIB 两步:精确 -> 模糊搜索。返回歌词文本或空串。"""
    try:
        data = _lrclib_exact(title, artist)
    except Exception:
        data = None
    if isinstance(data, dict):
        text = data.get("syncedLyrics") or data.get("plainLyrics") or ""
        if text.strip():
            return text
    try:
        best = _lrclib_search(title, artist, duration)
    except Exception:
        best = None
    if best:
        return best.get("syncedLyrics") or best.get("plainLyrics") or ""
    return ""


NETEASE_ENDPOINTS = (
    # 实测:/api/search/get/web 在部分网络下返回 code=405(风控),
    # 而去掉 /web 的 /api/search/get 正常返回 200。优先用后者。
    "https://music.163.com/api/search/get",
    "https://music.163.com/api/search/get/web",
)


def _netease_artist_str(song):
    arts = song.get("artists")
    if isinstance(arts, list) and arts:
        return "/".join(a.get("name", "") for a in arts if isinstance(a, dict) and a.get("name"))
    a = song.get("artist")
    if isinstance(a, str):
        return a
    if isinstance(a, dict):
        return a.get("name", "")
    return ""


def netease_search(keyword):
    """对应原项目 searchFromNetease,但用实测可用的端点。"""
    params = {"type": 1, "limit": 10, "offset": 0, "s": keyword}
    for base in NETEASE_ENDPOINTS:
        url = base + "?" + urllib.parse.urlencode(params)
        try:
            data = _http_json(url, referer="https://music.163.com")
        except Exception:
            continue
        if not isinstance(data, dict):
            continue
        code = data.get("code")
        if code != 200:
            continue                       # 405 等风控码:换下一个端点
        songs = (data.get("result") or {}).get("songs") or []
        if not songs:
            continue
        out = []
        for s in songs:
            out.append({"id": s.get("id"), "title": s.get("name", ""),
                        "artist": _netease_artist_str(s),
                        "duration": (s.get("duration") or 0) / 1000.0})
        return out
    return []


def netease_lyric(song_id):
    """对应原项目 fetchLyricFromNetease。"""
    if not song_id:
        return ""
    data = _http_json("https://music.163.com/api/song/lyric?" +
                      urllib.parse.urlencode({"id": song_id, "lv": 1, "kv": 0, "tv": 0}),
                      referer="https://music.163.com")
    if not isinstance(data, dict):
        return ""
    return ((data.get("lrc") or {}).get("lyric") or "").strip()


def normalize_for_match(text):
    """对应原项目 normalizeForMatch:去括号、去标点、压缩空格、转小写。"""
    t = (text or "").lower()
    t = BRACKET_RE.sub(" ", t)
    t = re.sub(r"[\(\)\[\]【】《》\u3000\-_/·.,!'\"]", " ", t)
    return re.sub(r"\s{2,}", " ", t).strip()


def rank_candidates(results, title, artist, duration=0.0):
    """对应原项目 rankCandidates:标题全等 100 / 包含 60,歌手包含 40,
    时长接近加分。避免首条是翻唱/伴奏。"""
    if len(results) <= 1:
        return results
    tt = normalize_for_match(title)
    ta = normalize_for_match(artist)
    dur = float(duration or 0)

    def score(c):
        s = 0
        ct = normalize_for_match(c.get("title", ""))
        if tt and ct == tt:
            s += 100
        elif tt and ct and (tt in ct or ct in tt):
            s += 60
        ca = normalize_for_match(c.get("artist", ""))
        if ta and ca and (ta in ca or ca in ta):
            s += 40
        cd = float(c.get("duration") or 0)
        if dur and cd:
            diff = abs(cd - dur)
            if diff <= 5:
                s += 30
            elif diff <= 20:
                s += 12
        return s

    return sorted(results, key=score, reverse=True)


def netease_synced(title, artist, duration=0.0):
    """对应原项目 fetchFromNetease:搜索后取排序前 3 的候选逐个拿歌词。"""
    results = netease_search(("%s %s" % (title, artist)).strip())
    if not results:
        return ""
    for cand in rank_candidates(results, title, artist, duration)[:3]:
        lrc = netease_lyric(cand.get("id"))
        if lrc:
            return lrc
    return ""


# ==================== QQ 音乐 ====================

QQ_SEARCH = "https://c.y.qq.com/soso/fcgi-bin/client_search_cp"
QQ_LYRIC = "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg"


def qq_search(keyword):
    """对应原项目 searchFromQQ。"""
    url = QQ_SEARCH + "?" + urllib.parse.urlencode(
        {"w": keyword, "t": 0, "n": 10, "format": "json"})
    data = _http_json(url, referer="https://y.qq.com")
    lst = ((data.get("data") or {}).get("song") or {}).get("list") or []
    out = []
    for s in lst:
        sing = s.get("singer") or []
        out.append({"id": s.get("songmid") or "",
                    "title": s.get("songname", ""),
                    "artist": "/".join(x.get("name", "") for x in sing if isinstance(x, dict)),
                    "duration": float(s.get("interval") or 0)})
    return out


def qq_lyric(song_mid):
    """QQ 的歌词字段是 base64。"""
    if not song_mid:
        return ""
    for extra in ({"g_tk": 0, "uin": 0}, {}):
        params = {"songmid": song_mid, "format": "json"}
        params.update(extra)
        try:
            data = _http_json(QQ_LYRIC + "?" + urllib.parse.urlencode(params),
                              referer="https://y.qq.com")
        except Exception:
            continue
        raw = (data.get("lyric") or "").strip()
        if raw:
            try:
                import base64 as _b64
                return _b64.b64decode(raw + "===").decode("utf-8", "ignore")
            except Exception:
                return raw
    return ""


def qq_synced(title, artist, duration=0.0):
    results = qq_search(("%s %s" % (title, artist)).strip())
    if not results:
        return ""
    for cand in rank_candidates(results, title, artist, duration)[:3]:
        lrc = qq_lyric(cand.get("id"))
        if lrc and lrc.strip():
            return lrc
    return ""


# ==================== 酷狗音乐 ====================

KG_SEARCH = "https://songsearch.kugou.com/song_search_v2"
KG_KRCS = "https://krcs.kugou.com/search"
KG_DOWN = "https://lyrics.kugou.com/download"


def kugou_search(keyword):
    """对应原项目 searchFromKuGou:FileName 形如 "歌手 - 歌名"。"""
    url = KG_SEARCH + "?" + urllib.parse.urlencode(
        {"keyword": keyword, "page": 1, "pagesize": 10})
    data = _http_json(url)
    lst = ((data.get("data") or {}).get("lists") or [])
    out = []
    for s in lst:
        name = s.get("FileName", "") or ""
        parts = name.split(" - ", 1)
        if len(parts) == 2:
            artist, title = parts[0].strip(), parts[1].strip()
        else:
            artist, title = "", name
        out.append({"id": s.get("FileHash") or s.get("hash") or "",
                    "title": title, "artist": artist,
                    "duration": float(s.get("Duration") or 0)})
    return out


def kugou_lyric(file_hash, duration=0.0):
    """两步:krcs 拿 id/accesskey -> download 拿 base64 LRC。"""
    if not file_hash:
        return ""
    lyric_id, access_key = file_hash, ""
    try:
        data = _http_json(KG_KRCS + "?" + urllib.parse.urlencode({
            "ver": 1, "man": "yes", "client": "mobi", "keyword": "",
            "duration": int(float(duration) * 1000) if duration else "",
            "hash": file_hash}), referer="https://www.kugou.com")
        cand = ((data.get("candidates") or [{}])[0])
        lyric_id = cand.get("id") or file_hash
        access_key = cand.get("accesskey") or ""
    except Exception:
        pass
    try:
        data = _http_json(KG_DOWN + "?" + urllib.parse.urlencode({
            "ver": 1, "client": "pc", "id": lyric_id, "accesskey": access_key,
            "fmt": "lrc", "charset": "utf8"}), referer="https://www.kugou.com")
    except Exception:
        return ""
    st = data.get("status")
    if st not in (200, 1, None):
        return ""
    raw = (data.get("content") or "").strip()
    if not raw:
        return ""
    try:
        import base64 as _b64
        txt = _b64.b64decode(raw + "===").decode("utf-8", "ignore")
    except Exception:
        return ""
    return txt.lstrip("\ufeff")


def kugou_synced(title, artist, duration=0.0):
    results = kugou_search(("%s %s" % (title, artist)).strip())
    if not results:
        return ""
    for cand in rank_candidates(results, title, artist, duration)[:3]:
        lrc = kugou_lyric(cand.get("id"), cand.get("duration") or duration)
        if lrc and lrc.strip():
            return lrc
    return ""


# ==================== 酷我音乐 ====================

KW_SEARCH = "http://search.kuwo.cn/r.s"
KW_LYRIC = "http://m.kuwo.cn/newh5/singles/songinfoandlrc"


def _kuwo_json(url, referer=None):
    """酷我 r.s 接口实测会返回 **单引号的 Python 字面量**而不是合法 JSON,
    所以 json.loads 失败时要回退到 ast.literal_eval。"""
    import ast
    req = urllib.request.Request(url, headers=_headers(referer))
    with urllib.request.urlopen(req, timeout=12) as r:
        body = r.read().decode("utf-8", "ignore").strip()
    try:
        return json.loads(body)
    except ValueError:
        return ast.literal_eval(body)


def kuwo_search(keyword):
    url = KW_SEARCH + "?" + urllib.parse.urlencode({
        "all": keyword, "ft": "music", "itemset": "web_2013", "client": "kt",
        "encoding": "utf8", "pn": 0, "rn": 10, "rformat": "json"})
    data = _kuwo_json(url, referer="http://www.kuwo.cn")
    out = []
    for it in (data.get("abslist") or []):
        rid = str(it.get("MUSICRID", "")).replace("MUSIC_", "")
        out.append({"id": rid,
                    "title": _unescape(it.get("NAME", "")),
                    "artist": _unescape(it.get("ARTIST", "")),
                    "duration": float(it.get("DURATION") or 0)})
    return out


def _unescape(s):
    import html as _html
    return _html.unescape(str(s or "")).replace("&nbsp;", " ").strip()


def kuwo_lyric(music_id):
    """酷我返回的是 lrclist[{time(秒), lineLyric}],要自己拼成 LRC。"""
    if not music_id:
        return ""
    try:
        data = _kuwo_json(KW_LYRIC + "?" + urllib.parse.urlencode({"musicId": music_id}),
                          referer="http://www.kuwo.cn")
    except Exception:
        return ""
    rows = ((data.get("data") or {}).get("lrclist")) or data.get("lrclist") or []
    lines = []
    for it in rows:
        t = str(it.get("time", "")).strip()
        txt = str(it.get("lineLyric", "")).strip()
        if not t or not txt:
            continue
        try:
            sec = float(t)
        except ValueError:
            continue
        lines.append("[%02d:%06.3f]%s" % (int(sec // 60), sec % 60, txt))
    return "\n".join(lines)


def kuwo_synced(title, artist, duration=0.0):
    try:
        results = kuwo_search(("%s %s" % (title, artist)).strip())
    except Exception:
        return ""
    if not results:
        return ""
    for cand in rank_candidates(results, title, artist, duration)[:3]:
        lrc = kuwo_lyric(cand.get("id"))
        if lrc and lrc.strip():
            return lrc
    return ""


# ==================== 咪咕音乐 ====================

MG_SEARCH = "https://pd.musicapp.migu.cn/MIGUM2.0/v1.0/content/search_all.do"
MG_LYRIC = "https://music.migu.cn/v3/api/music/audioPlayer/getLyric"
MG_SWITCH = '{"song":1,"album":0,"singer":0,"tagSong":0,"mvSong":0,"songlist":0,"bestShow":1}'


def migu_search(keyword):
    url = (MG_SEARCH + "?" + urllib.parse.urlencode({
        "ua": "Android_migu", "version": "5.0.1", "text": keyword,
        "pageNo": 1, "pageSize": 10, "searchSwitch": MG_SWITCH}))
    data = _http_json(url)
    lst = ((data.get("songResultData") or {}).get("result") or [])
    out = []
    for s in lst:
        sing = s.get("singers") or []
        out.append({"id": s.get("copyrightId", ""),
                    "title": s.get("name", ""),
                    "artist": "/".join(x.get("name", "") for x in sing if isinstance(x, dict)),
                    "duration": float(s.get("duration") or 0),
                    "lyricUrl": s.get("lyricUrl", "")})
    return out


def migu_lyric(copyright_id, lyric_url=""):
    """优先用搜索结果里的 lyricUrl 直链(标准 LRC 文本);
    旧的 getLyric 接口已下线(返回 HTML),只当兵底。"""
    if lyric_url:
        u = lyric_url.replace("http://", "https://", 1) if lyric_url.startswith("http://") else lyric_url
        try:
            req = urllib.request.Request(u, headers=_headers())
            with urllib.request.urlopen(req, timeout=12) as r:
                body = r.read().decode("utf-8", "ignore")
            if TS_RE.search(body):
                return body
        except Exception:
            pass
    if not copyright_id:
        return ""
    try:
        data = _http_json(MG_LYRIC + "?" + urllib.parse.urlencode({"copyrightId": copyright_id}),
                          referer="https://music.migu.cn")
    except Exception:
        return ""
    txt = (data.get("lyric") or "") if isinstance(data, dict) else ""
    return txt if TS_RE.search(txt or "") else ""


def migu_synced(title, artist, duration=0.0):
    try:
        results = migu_search(("%s %s" % (title, artist)).strip())
    except Exception:
        return ""
    if not results:
        return ""
    for cand in rank_candidates(results, title, artist, duration)[:3]:
        lrc = migu_lyric(cand.get("id"), cand.get("lyricUrl", ""))
        if lrc and lrc.strip():
            return lrc
    return ""


BRACKET_RE = re.compile(r"[（(\[【][^）)\]】]*[）)\]】]")
TAIL_RE = re.compile(r"\s*[-–—]\s*(inst|instrumental|acappella|伴奏|纯音乐|纯奏|现场|live)\b.*$", re.I)
NUM_TAIL_RE = re.compile(r"\s\d{1,2}$")


def query_variants(title, artist=""):
    """生成多个查询候选,提高命中率。
    处理三种常见脏标题:
      "歌手 - 歌名"        → 拆开当 artist/title
      "xxx（译名）"        → 去掉括号部分
      "xxx (1) / - Inst." → 去掉编号与版本后缀
    """
    raw_t = (title or "").strip()
    raw_a = (artist or "").strip()
    cands = []
    if raw_a:
        cands.append((raw_t, raw_a))
    else:
        cands.append((raw_t, ""))
        if " - " in raw_t:
            left, right = raw_t.split(" - ", 1)
            if right.strip():
                cands.append((right.strip(), left.strip()))
    cleaned = BRACKET_RE.sub(" ", raw_t)
    cleaned = TAIL_RE.sub("", cleaned)
    cleaned = NUM_TAIL_RE.sub("", cleaned)
    cleaned = re.sub(r"\s{2,}", " ", cleaned).strip(" -·/")
    if cleaned and cleaned not in [c[0] for c in cands]:
        cands.append((cleaned, raw_a))
        if not raw_a and " - " in cleaned:
            left, right = cleaned.split(" - ", 1)
            if right.strip():
                cands.append((right.strip(), left.strip()))
    out, seen = [], set()
    for t, a in cands:
        if t and (t.lower(), a.lower()) not in seen:
            seen.add((t.lower(), a.lower()))
            out.append((t, a))
    return out or [(raw_t, raw_a)]


# 歌词源注册表(对齐原项目 LyricsFetcher.allSources 的六个源)
SOURCES = [
    ("netease", "网易云音乐"),
    ("qq", "QQ音乐"),
    ("kugou", "酷狗音乐"),
    ("kuwo", "酷我音乐"),
    ("migu", "咪咕音乐"),
    ("lrclib", "LRCLIB"),
]

FETCHERS = {
    "netease": netease_synced,
    "qq": qq_synced,
    "kugou": kugou_synced,
    "kuwo": kuwo_synced,
    "migu": migu_synced,
    "lrclib": _lrclib_text,
}


def ordered_sources(settings):
    """排出实际要尝试的源:把用户选的"优先源"提到最前,再按默认顺序
    补全,最后过滤掉设置里关掉的。"""
    order = [k for k, _n in SOURCES]
    first = (settings or {}).get("lyric_first") or "netease"
    if first in order:
        order.remove(first)
        order.insert(0, first)
    return [k for k in order if (settings or {}).get("src_" + k, True)]


def fetch_sync(song_path, title, artist="", album="", duration=0.0, write_sidecar=False,
               settings=None):
    """同步获取歌词。源顺序由 ordered_sources 决定(默认网易云优先),
    每个源按 query_variants 的多个候选标题重试,每源最多 2 轮。
    命中后写入缓存;write_sidecar=True 时同时写同目录 .lrc。"""
    if not title:
        return None
    settings = settings or {}
    order = ordered_sources(settings)
    cands = query_variants(title, artist)[:3]
    dur = float(duration or 0)
    text = ""
    used = ""
    for source in order:
        fetcher = FETCHERS.get(source)
        if fetcher is None:
            continue
        for attempt in range(2):
            for t, a in cands:
                try:
                    got = fetcher(t, a, dur)
                except Exception:
                    got = ""
                if got and got.strip():
                    text = got
                    used = "%s:%s/%s" % (source, t, a or "-")
                    break
            if text.strip():
                break
        if text.strip():
            break
    if not text.strip():
        return None
    ly = parse_lrc(text)
    timed = ly.source == "timed"
    ly.source = "online"
    ly.query = used
    try:
        cf = _cache_file(song_path)
        with open(cf, "w", encoding="utf-8") as f:
            f.write(text)
    except Exception:
        pass
    if write_sidecar and timed:
        try:
            side = os.path.splitext(song_path)[0] + ".lrc"
            with open(side, "w", encoding="utf-8") as f:
                f.write(text)
        except Exception:
            pass
    return ly


def fetch_online(song_path, title, artist, album="", duration=0.0, cb=None, settings=None):
    """后台获取歌词,回调 cb(Lyrics 或 None)。settings 控制启用哪些源。"""
    settings = settings or {}

    def worker():
        result = None
        try:
            result = fetch_sync(song_path, title, artist, album, duration,
                                write_sidecar=bool(settings.get("write_lrc", False)),
                                settings=settings)
        except Exception:
            result = None
        if cb:
            cb(result)

    t = threading.Thread(target=worker, daemon=True)
    t.start()
    return t


# 兼容:缓存文件变量在闭包内引用
def _cf(song_path):
    return _cache_file(song_path)
