// Lyrics parser — see music_lyrics.h.
//
// 相比上游版本的修正(对齐 MuMuPlayer H700 的 meta/lyrics.py 行为):
//   1. 一行多个时间标签 `[00:12.00][01:30.00] 副歌` 会展开成两条,副歌重复时
//      高亮不再只认第一次;
//   2. 解析后按时间排序(很多网上下的 .lrc 顺序是乱的);
//   3. 支持 `[offset:+/-毫秒]` 全局时间偏移;
//   4. `[ar:] [ti:] [al:] [by:] [re:] [ve:]` 等元信息行不再当成歌词行显示;
//   5. 当前行查找改二分(原来每帧线性扫全表)。

#include "music_lyrics.h"
#include <stdio.h>
#include <stdlib.h>          /* atoi(RG Nano 这边 musl 不会隐式声明) */
#include <string.h>
#include <strings.h>

// "[mm:ss]" / "[mm:ss.x]" / "[mm:ss.xx]" / "[mm:ss.xxx]" -> 毫秒;不是时间标签返回 -1。
// 手写解析:网上下的 lrc 常用 3 位毫秒([00:15.624]),原来的 sscanf 当百分秒×10 会错十倍。
static int parse_ts(const char *s)
{
    if (*s != '[') return -1;
    const char *p = s + 1;
    int mm = 0, ss = 0, frac = 0, fn = 0, any = 0;
    while (*p >= '0' && *p <= '9') { mm = mm * 10 + (*p++ - '0'); any = 1; }
    if (!any || *p != ':') return -1;
    p++; any = 0;
    while (*p >= '0' && *p <= '9') { ss = ss * 10 + (*p++ - '0'); any = 1; }
    if (!any || ss > 59) return -1;
    if (*p == '.') {
        p++;
        while (*p >= '0' && *p <= '9') {
            if (fn < 3) frac = frac * 10 + (*p - '0');
            fn++; p++;
        }
    }
    if (*p != ']') return -1;
    if (fn == 0) fn = 3;                 /* 无小数位 -> 0ms */
    while (fn < 3) { frac *= 10; fn++; } /* 1位→*100, 2位→*10, 3位不变 */
    return mm * 60000 + ss * 1000 + frac;
}

// 元信息标签([ar:..] [offset:..] 等):返回 1 表示这行不是歌词。
static int is_meta_tag(const char *s)
{
    static const char *keys[] = {"ar:", "ti:", "al:", "by:", "re:", "ve:",
                                 "au:", "la:", "km:", "mi:", "offset:"};
    if (s[0] != '[') return 0;
    for (unsigned i = 0; i < sizeof(keys) / sizeof(keys[0]); i++)
        if (strncasecmp(s + 1, keys[i], strlen(keys[i])) == 0)
            return 1;
    return 0;
}

static int parse_offset(const char *s)
{
    if (s[0] != '[') return 0;
    if (strncasecmp(s + 1, "offset:", 7) != 0) return 0;
    return atoi(s + 1 + 7);
}

static void insert_sorted(lyrics_t *out, int ms, char *text)
{
    if (out->n >= LRC_MAX_LINES) return;
    int i = out->n++;
    while (i > 0 && out->time_ms[i - 1] > ms) {
        out->time_ms[i] = out->time_ms[i - 1];
        out->line[i] = out->line[i - 1];
        i--;
    }
    out->time_ms[i] = ms;
    out->line[i] = text;
}

void lyrics_parse(char *buf, lyrics_t *out)
{
    out->n = 0;
    out->synced = false;
    out->offset_ms = 0;
    if (!buf) return;

    char *p = buf;
    while (*p && out->n < LRC_MAX_LINES) {
        char *eol = strchr(p, '\n');
        if (eol) *eol = '\0';
        size_t ln = strlen(p);
        if (ln && p[ln - 1] == '\r') p[ln - 1] = '\0';

        char *text = p;
        int ms_first = -1;

        // 先吃掉元信息标签(可能混在时间标签前面)
        while (*text == '[' && is_meta_tag(text)) {
            if (strncasecmp(text + 1, "offset:", 7) == 0)
                out->offset_ms = parse_offset(text);
            char *close = strchr(text, ']');
            if (!close) { text = ""; break; }
            text = close + 1;
            while (*text == ' ') text++;
        }

        // 收集本行所有时间标签,逐个展开成条目
        while (*text == '[') {
            int t = parse_ts(text);
            char *close = strchr(text, ']');
            if (!close || t < 0) break;
            if (ms_first < 0) ms_first = t;
            out->synced = true;
            text = close + 1;
            while (*text == ' ') text++;
            // 同一行多个时间:先把前面的挂上,文本用最终位置
            insert_sorted(out, t, text);
        }

        if (ms_first < 0 && *text) {
            // 纯文本行(无时间轴)
            insert_sorted(out, -1, text);
        }

        if (!eol) break;
        p = eol + 1;
    }

    // 应用全局偏移(只影响有时间轴的条目)
    if (out->offset_ms) {
        for (int i = 0; i < out->n; i++)
            if (out->time_ms[i] >= 0) out->time_ms[i] += out->offset_ms;
    }
}

int lyrics_active_line(const lyrics_t *ly, int ms)
{
    if (!ly->synced || ly->n <= 0) return -1;

    // 二分找最后一个 time_ms <= ms 的有时间轴条目
    int lo = 0, hi = ly->n - 1, act = -1;
    while (lo <= hi) {
        int mid = (lo + hi) / 2;
        if (ly->time_ms[mid] >= 0 && ly->time_ms[mid] <= ms) {
            act = mid;
            lo = mid + 1;
        } else {
            hi = mid - 1;
        }
    }
    return act;
}
