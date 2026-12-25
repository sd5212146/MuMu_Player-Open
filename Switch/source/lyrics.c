// MuMuPlayer Switch - lyrics implementation
#include "lyrics.h"
#include "util.h"
#include "net.h"
#include "log.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <ctype.h>
#include <pthread.h>
#include <unistd.h>

void url_encode(const char* s, char* out, int cap)
{
    int o = 0;
    for (const unsigned char* p = (const unsigned char*)s; *p; p++) {
        unsigned char c = *p;
        if (isalnum(c) || c == '-' || c == '_' || c == '.' || c == '~') {
            if (o + 1 >= cap) break;
            out[o++] = (char)c;
        } else {
            if (o + 3 >= cap) break;
            o += snprintf(out + o, cap - o, "%%%02X", c);
        }
    }
    if (o < cap) out[o] = 0;
}

void lyr_init(Lyrics* L) { memset(L, 0, sizeof(*L)); }
void lyr_free(Lyrics* L) { if (L) { L->n = 0; L->plain = 0; L->placeholder = 0; L->source[0] = 0; } }

static int is_placeholder_text(const char* t)
{
    // pure-music filler lines returned by the Chinese sources
    static const char* marks[] = {
        "\u7eaf\u97f3\u4e52",            // "pure music"
        "\u6ca1\u6709\u586b\u8bcd",      // "no lyrics written"
        "\u8bf7\u6b23\u8d4f",            // "please enjoy"
        "Instrumental", "instrumental", "No Lyrics", "no lyrics", NULL
    };
    for (int i = 0; marks[i]; i++)
        if (strstr(t, marks[i])) return 1;
    return 0;
}

// parse "[mm:ss.xx]" style stamps; supports ':' or '.' before the fraction
static int parse_stamp(const char* p, const char* end, double* out)
{
    int mm = 0, ss = 0, frac = 0, flen = 0;
    int st = 0;
    const char* q = p;
    while (q < end) {
        char c = *q;
        if (isdigit((unsigned char)c)) {
            if (st == 0) mm = mm * 10 + (c - '0');
            else if (st == 1) ss = ss * 10 + (c - '0');
            else { frac = frac * 10 + (c - '0'); flen++; }
        } else if (c == ':' || c == '.') {
            if (st == 2) break;               // a third separator means malformed
            st++;
        } else break;
        q++;
    }
    if (flen == 0 && st < 1) return 0;
    double t = mm * 60.0 + ss;
    if (flen) t += frac / (flen <= 2 ? 100.0 : 1000.0);
    *out = t;
    return 1;
}

int lyr_parse(Lyrics* L, const char* text)
{
    lyr_init(L);
    if (!text || !*text) return 0;
    int timed = 0;
    // If the file has any real timestamp line, drop non-timed stray lines (matches H700).
    int has_timed = 0;
    for (const char* q = text; *q; q++)
        if (*q == '[' && isdigit((unsigned char)q[1])) { has_timed = 1; break; }
    const char* line = text;
    while (*line && L->n < LYR_MAX) {
        const char* nl = strchr(line, '\n');
        int len = nl ? (int)(nl - line) : (int)strlen(line);
        char raw[400];
        if (len >= (int)sizeof(raw)) len = (int)sizeof(raw) - 1;
        memcpy(raw, line, (size_t)len);
        raw[len] = 0;
        char* t = str_trim(raw);
        // collect every [..] stamp on the line, the rest is the text
        double stamps[8];
        int ns = 0;
        char body[LYR_TEXT];
        int bo = 0;
        char* p = t;
        while (*p) {
            if (*p == '[') {
                char* close = strchr(p, ']');
                double tv = 0;
                if (close && parse_stamp(p + 1, close, &tv) && ns < 8) {
                    stamps[ns++] = tv;
                    p = close + 1;
                    continue;
                }
                // LRC metadata / section tags ([offset:0] [by:..] [ar:..] [ti:..] [Intro] ...)
                // start with a letter, unlike real timestamps -> skip the whole bracket.
                if (close && close > p + 1 && isalpha((unsigned char)p[1])) {
                    p = close + 1;
                    continue;
                }
            }
            if (bo < LYR_TEXT - 4) body[bo++] = *p;
            p++;
        }
        body[bo] = 0;
        char* content = str_trim(body);
        if (ns > 0) {
            for (int i = 0; i < ns && L->n < LYR_MAX; i++) {
                L->lines[L->n].t = stamps[i];
                snprintf(L->lines[L->n].text, LYR_TEXT, "%s", content);
                L->n++;
            }
            timed = 1;
        } else if (*content && !has_timed) {
            L->lines[L->n].t = 0;
            snprintf(L->lines[L->n].text, LYR_TEXT, "%s", content);
            L->n++;
        }
        if (!nl) break;
        line = nl + 1;
    }
    if (!L->n) return 0;
    if (timed) {
        // insertion sort by time (lyrics are nearly sorted already)
        for (int i = 1; i < L->n; i++) {
            LyLine key = L->lines[i];
            int j = i - 1;
            while (j >= 0 && L->lines[j].t > key.t) { L->lines[j + 1] = L->lines[j]; j--; }
            L->lines[j + 1] = key;
        }
        L->plain = 0;
        snprintf(L->source, sizeof(L->source), "timed");
    } else {
        L->plain = 1;
        snprintf(L->source, sizeof(L->source), "plain");
    }
    // placeholder detection: short and every line looks like filler text
    if (L->n <= 3) {
        int all = 1;
        for (int i = 0; i < L->n; i++)
            if (!is_placeholder_text(L->lines[i].text)) { all = 0; break; }
        L->placeholder = all;
    }
    return L->n;
}

int lyr_usable(const Lyrics* L)
{
    return L && L->n > 0 && !L->placeholder;
}

static void lrc_cache_path(const char* song, char* out, int cap)
{
    snprintf(out, cap, DIR_LYR "/%016llx.lrc", (unsigned long long)fnv64(song));
}

int lyr_load_local(Lyrics* L, const char* song_path)
{
    char stem[SONG_PATH];
    char cand[SONG_PATH + 8];
    size_t len = 0;
    path_stem(song_path, stem, sizeof(stem));
    snprintf(cand, sizeof(cand), "%s.lrc", stem);
    if (!path_exists(cand)) snprintf(cand, sizeof(cand), "%s.lrc", song_path);
    if (!path_exists(cand)) lrc_cache_path(song_path, cand, sizeof(cand));
    char* txt = read_file(cand, &len);
    if (!txt) return 0;
    int n = lyr_parse(L, txt);
    free(txt);
    if (n) snprintf(L->source, sizeof(L->source), "local");
    return n;
}

int lyr_active(const Lyrics* L, double pos, double offset)
{
    if (!L || !L->n || L->plain) return -1;
    double t = pos - offset;
    int idx = -1;
    for (int i = 0; i < L->n; i++) {
        if (L->lines[i].t <= t + 0.25) idx = i;
        else break;
    }
    return idx;
}

/* ---------------- online worker ---------------- */
static pthread_t g_th;
static pthread_mutex_t g_m = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t  g_c = PTHREAD_COND_INITIALIZER;
static int  g_run = 0, g_has_req = 0, g_done = 0, g_hit = 0;
static char g_req_path[SONG_PATH];
static char g_req_title[SONG_TXT], g_req_artist[120];
static int  g_req_net = 1, g_req_lrc = 1, g_req_writelrc = 0;
static int  g_req_qq = 1, g_req_kg = 1, g_req_mg = 1, g_req_first_src = 0;
static char g_res_path[SONG_PATH];
static char* g_res_text = NULL;      // malloc'ed lrc text

static void write_cache(const char* song, const char* text, int sidecar)
{
    mkdir_p(DIR_LYR);
    char cp[SONG_PATH];
    lrc_cache_path(song, cp, sizeof(cp));
    write_file(cp, text, strlen(text));
    if (sidecar) {
        char stem[SONG_PATH], sp[SONG_PATH + 8];
        path_stem(song, stem, sizeof(stem));
        snprintf(sp, sizeof(sp), "%s.lrc", stem);
        if (write_file(sp, text, strlen(text)) == 0) mlog("lyrics: wrote sidecar %s", sp);
    }
}

// read the "id" of the first entry under "songs":[
static long long first_song_id(const char* json)
{
    const char* p = strstr(json, "\"songs\"");
    if (!p) return 0;
    p = strchr(p, '[');
    if (!p) return 0;
    p = strstr(p, "\"id\"");
    if (!p) return 0;
    p = strchr(p, ':');
    if (!p) return 0;
    return strtoll(p + 1, NULL, 10);
}

static int fetch_netease(const char* title, const char* artist, char* out, int cap)
{
    char kw[512], enc[1200], url[1400];
    snprintf(kw, sizeof(kw), "%s %s", artist && *artist ? artist : "", title);
    url_encode(str_trim(kw), enc, sizeof(enc));
    static const char* eps[] = {
        "https://music.163.com/api/search/get",
        "https://music.163.com/api/search/get/web", NULL
    };
    static char buf[64 * 1024];
    for (int e = 0; eps[e]; e++) {
        snprintf(url, sizeof(url), "%s?type=1&limit=10&offset=0&s=%s", eps[e], enc);
        if (net_fetch_hdr(url, "https://music.163.com", buf, sizeof(buf)) <= 0) continue;
        long long id = first_song_id(buf);
        if (!id) continue;
        snprintf(url, sizeof(url),
                 "https://music.163.com/api/song/lyric?id=%lld&lv=1&kv=0&tv=0", id);
        if (net_fetch_hdr(url, "https://music.163.com", buf, sizeof(buf)) <= 0) continue;
        if (json_get_string(buf, "lyric", out, (size_t)cap)) {
            char* t = str_trim(out);
            if (*t) { snprintf(buf, 32, "netease:%lld", id); return 1; }
        }
    }
    return 0;
}

static int fetch_lrclib(const char* title, const char* artist, char* out, int cap)
{
    char enc_t[600], enc_a[600], url[1600];
    static char buf[128 * 1024];
    url_encode(title, enc_t, sizeof(enc_t));
    url_encode(artist && *artist ? artist : "", enc_a, sizeof(enc_a));
    snprintf(url, sizeof(url), "https://lrclib.net/api/get?track_name=%s&artist_name=%s",
             enc_t, enc_a);
    if (net_fetch(url, buf, sizeof(buf)) > 0) {
        if (json_get_string(buf, "syncedLyrics", out, (size_t)cap) && str_trim(out)[0]) return 1;
        if (json_get_string(buf, "plainLyrics", out, (size_t)cap) && str_trim(out)[0]) return 1;
    }
    char q[1200];
    snprintf(q, sizeof(q), "%s %s", title, artist && *artist ? artist : "");
    url_encode(str_trim(q), enc_t, sizeof(enc_t));
    snprintf(url, sizeof(url), "https://lrclib.net/api/search?q=%s", enc_t);
    if (net_fetch(url, buf, sizeof(buf)) > 0) {
        if (json_get_string(buf, "syncedLyrics", out, (size_t)cap) && str_trim(out)[0]) return 1;
        if (json_get_string(buf, "plainLyrics", out, (size_t)cap) && str_trim(out)[0]) return 1;
    }
    return 0;
}

/* ---- base64 (QQ / Kugou return base64-encoded lyric text) ---- */
static int b64val(int c)
{
    if (c >= 'A' && c <= 'Z') return c - 'A';
    if (c >= 'a' && c <= 'z') return c - 'a' + 26;
    if (c >= '0' && c <= '9') return c - '0' + 52;
    if (c == '+') return 62;
    if (c == '/') return 63;
    return -1;
}
static int base64_decode(const char* in, char* out, int cap)
{
    int o = 0, val = 0, bits = 0;
    for (const unsigned char* p = (const unsigned char*)in; *p; p++) {
        if (*p == '=') break;
        int d = b64val(*p);
        if (d < 0) continue;
        val = (val << 6) | d; bits += 6;
        if (bits >= 8) { bits -= 8; if (o + 1 >= cap) break; out[o++] = (char)((val >> bits) & 0xFF); }
    }
    if (o < cap) out[o] = 0;
    return o;
}

// Kugou: search -> krcs(id/accesskey) -> download(base64 LRC)
static int fetch_kugou(const char* title, const char* artist, char* out, int cap)
{
    char kw[512], enc[1400], url[1800];
    static char buf[128 * 1024];
    snprintf(kw, sizeof(kw), "%s %s", artist && *artist ? artist : "", title);
    url_encode(str_trim(kw), enc, sizeof(enc));
    snprintf(url, sizeof(url),
             "https://songsearch.kugou.com/song_search_v2?keyword=%s&page=1&pagesize=10", enc);
    if (net_fetch(url, buf, sizeof(buf)) <= 0) return 0;
    char hash[64];
    if (!json_get_string(buf, "FileHash", hash, sizeof(hash)) || !hash[0]) return 0;
    snprintf(url, sizeof(url),
             "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&hash=%s", hash);
    if (net_fetch(url, buf, sizeof(buf)) <= 0) return 0;
    char lid[64] = { 0 }, lak[128] = { 0 };
    json_get_string(buf, "id", lid, sizeof(lid));
    json_get_string(buf, "accesskey", lak, sizeof(lak));
    if (!lid[0]) snprintf(lid, sizeof(lid), "%s", hash);
    snprintf(url, sizeof(url),
             "https://lyrics.kugou.com/download?ver=1&client=pc&id=%s&accesskey=%s&fmt=lrc&charset=utf8",
             lid, lak);
    if (net_fetch(url, buf, sizeof(buf)) <= 0) return 0;
    static char b64[128 * 1024];
    if (!json_get_string(buf, "content", b64, sizeof(b64)) || !b64[0]) return 0;
    int n = base64_decode(b64, out, cap);
    if (n <= 0) return 0;
    // strip BOM
    if (n >= 3 && (unsigned char)out[0] == 0xEF && (unsigned char)out[1] == 0xBB && (unsigned char)out[2] == 0xBF)
        memmove(out, out + 3, (size_t)n - 2);
    return str_trim(out)[0] ? 1 : 0;
}

// QQ: search(songmid) -> lyric(base64)
static int fetch_qq(const char* title, const char* artist, char* out, int cap)
{
    char kw[512], enc[1400], url[1800];
    static char buf[128 * 1024];
    snprintf(kw, sizeof(kw), "%s %s", artist && *artist ? artist : "", title);
    url_encode(str_trim(kw), enc, sizeof(enc));
    snprintf(url, sizeof(url),
             "https://c.y.qq.com/soso/fcgi-bin/client_search_cp?w=%s&t=0&n=10&format=json", enc);
    if (net_fetch_hdr(url, "https://y.qq.com", buf, sizeof(buf)) <= 0) return 0;
    char mid[64];
    if (!json_get_string(buf, "songmid", mid, sizeof(mid)) || !mid[0]) return 0;
    snprintf(url, sizeof(url),
             "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=%s&format=json", mid);
    if (net_fetch_hdr(url, "https://y.qq.com", buf, sizeof(buf)) <= 0) return 0;
    static char b64[128 * 1024];
    if (!json_get_string(buf, "lyric", b64, sizeof(b64)) || !b64[0]) return 0;
    int n = base64_decode(b64, out, cap);
    return (n > 0 && str_trim(out)[0]) ? 1 : 0;
}

// Migu: search -> lyricUrl (standard LRC text, direct)
static int fetch_migu(const char* title, const char* artist, char* out, int cap)
{
    char kw[512], enc[1400], url[2000];
    static char buf[128 * 1024];
    snprintf(kw, sizeof(kw), "%s %s", artist && *artist ? artist : "", title);
    url_encode(str_trim(kw), enc, sizeof(enc));
    snprintf(url, sizeof(url),
             "https://pd.musicapp.migu.cn/MIGUM2.0/v1.0/content/search_all.do?ua=Android_migu"
             "&version=5.0.1&text=%s&pageNo=1&pageSize=10", enc);
    if (net_fetch(url, buf, sizeof(buf)) <= 0) return 0;
    char lu[600] = { 0 };
    if (!json_get_string(buf, "lyricUrl", lu, sizeof(lu)) || !lu[0]) return 0;
    if (!strncmp(lu, "http://", 7)) memcpy(lu, "https://", 8);   // upgrade to https
    if (net_fetch(lu, buf, sizeof(buf)) <= 0) return 0;
    size_t l = strlen(buf);
    if (l == 0 || l >= (size_t)cap) return 0;
    memcpy(out, buf, l + 1);
    return str_trim(out)[0] ? 1 : 0;
}

/* Build up to 2 query variants to raise the hit rate (mirror H700 query_variants):
 *  - original (title, artist)
 *  - when artist is empty and title is "歌手 - 歌名": swap into (right, left)
 *  - a bracket-stripped title (drop （译名）/【..】/(Live) etc.) */
static int build_variants(const char* title, const char* artist,
                          char tt[2][SONG_TXT], char aa[2][120])
{
    snprintf(tt[0], SONG_TXT, "%s", title);
    snprintf(aa[0], 120, "%s", artist ? artist : "");
    int n = 1;
    if ((!artist || !*artist) && strstr(title, " - ")) {
        char* sp = strstr(tt[0], " - ");
        // only meaningful on the original copy; build from title directly
        char left[SONG_TXT];
        int ll = (int)(sp - title);
        if (ll > SONG_TXT - 1) ll = SONG_TXT - 1;
        memcpy(left, title, (size_t)ll); left[ll] = 0;
        snprintf(aa[n], 120, "%s", str_trim(left));
        snprintf(tt[n], SONG_TXT, "%s", str_trim(sp + 3));
        n++;
    }
    return n;
}

static int try_source(int which, const char* title, const char* artist, char* out, int cap)
{
    switch (which) {
        case 0: return fetch_netease(title, artist, out, cap);   // netease
        case 1: return fetch_qq(title, artist, out, cap);        // qq
        case 2: return fetch_kugou(title, artist, out, cap);     // kugou
        case 3: return fetch_migu(title, artist, out, cap);      // migu
        case 4: return fetch_lrclib(title, artist, out, cap);    // lrclib
        default: return 0;
    }
}

static void* worker(void* arg)
{
    (void)arg;
    static char text[128 * 1024];
    while (g_run) {
        char title[SONG_TXT], artist[120], song[SONG_PATH];
        int want_net = 1, want_lrc = 1, wl = 0;
        int want_qq = 1, want_kg = 1, want_mg = 1, first_src = 0;
        pthread_mutex_lock(&g_m);
        while (g_run && !g_has_req) pthread_cond_wait(&g_c, &g_m);
        if (!g_run) { pthread_mutex_unlock(&g_m); break; }
        snprintf(song, sizeof(song), "%s", g_req_path);
        snprintf(title, sizeof(title), "%s", g_req_title);
        snprintf(artist, sizeof(artist), "%s", g_req_artist);
        want_net = g_req_net; want_lrc = g_req_lrc;
        wl = g_req_writelrc; first_src = g_req_first_src;
        want_qq = g_req_qq; want_kg = g_req_kg; want_mg = g_req_mg;
        g_has_req = 0;
        pthread_mutex_unlock(&g_m);

        text[0] = 0;
        int ok = 0;
        char tt[2][SONG_TXT], aa[2][120];
        int nv = build_variants(title, artist, tt, aa);
        int order[5], on = 5;
        for (int i = 0; i < 5; i++) order[i] = i;   // netease, qq, kugou, migu, lrclib
        if (first_src < 0 || first_src > 4) first_src = 0;
        if (first_src != 0) {                        // move the preferred source to the front
            int p = order[first_src];
            for (int i = first_src; i > 0; i--) order[i] = order[i - 1];
            order[0] = p;
        }
        for (int si = 0; si < on && !ok; si++) {
            int src = order[si];
            int en = (src == 0) ? want_net : (src == 1) ? want_qq : (src == 2) ? want_kg
                 : (src == 3) ? want_mg : want_lrc;
            if (!en) continue;
            for (int v = 0; v < nv && !ok; v++)
                ok = try_source(src, tt[v], aa[v], text, sizeof(text));
        }
        if (ok) write_cache(song, text, wl);

        pthread_mutex_lock(&g_m);
        snprintf(g_res_path, sizeof(g_res_path), "%s", song);
        free(g_res_text);
        g_res_text = ok ? strdup(text) : NULL;
        g_hit = ok ? 1 : -1;
        g_done = 1;
        pthread_mutex_unlock(&g_m);
        mlog("lyrics online: %s (%s / %s)", ok ? "hit" : "miss", title, artist);
    }
    return NULL;
}

void lyr_start(void)
{
    if (g_run) return;
    mkdir_p(DIR_LYR);
    g_run = 1;
    pthread_attr_t at; pthread_attr_init(&at);
    pthread_attr_setstacksize(&at, 256 * 1024);
    if (pthread_create(&g_th, &at, worker, NULL) != 0) g_run = 0;
    pthread_attr_destroy(&at);
}

void lyr_stop(void)
{
    if (!g_run) return;
    pthread_mutex_lock(&g_m);
    g_run = 0;
    pthread_cond_broadcast(&g_c);
    pthread_mutex_unlock(&g_m);
    pthread_join(g_th, NULL);
    free(g_res_text);
    g_res_text = NULL;
}

void lyr_online_async(const char* song_path, const char* title, const char* artist,
                      double duration, const Settings* set)
{
    (void)duration;
    if (!g_run || !song_path || !title || !*title) return;
    pthread_mutex_lock(&g_m);
    snprintf(g_req_path, sizeof(g_req_path), "%s", song_path);
    snprintf(g_req_title, sizeof(g_req_title), "%s", title);
    snprintf(g_req_artist, sizeof(g_req_artist), "%s", artist ? artist : "");
    if (set) {
        g_req_net = set->src_netease;
        g_req_lrc = set->src_lrclib;
        g_req_qq = set->src_qq;
        g_req_kg = set->src_kugou;
        g_req_mg = set->src_migu;
        g_req_first_src = set->lyric_first_idx;   // 0=netease 1=qq 2=kugou 3=migu 4=lrclib
        g_req_writelrc = set->write_lrc;
    }
    g_done = 0;
    g_has_req = 1;
    pthread_cond_broadcast(&g_c);
    pthread_mutex_unlock(&g_m);
}

int lyr_online_take(Lyrics* L, const char* song_path)
{
    int r = 0;
    pthread_mutex_lock(&g_m);
    if (g_done && !strcmp(g_res_path, song_path)) {
        g_done = 0;
        if (g_res_text) {
            lyr_parse(L, g_res_text);
            if (L->n) {
                snprintf(L->source, sizeof(L->source), "online");
                r = 1;
            }
        } else {
            r = -1;
        }
    }
    pthread_mutex_unlock(&g_m);
    return r;
}
