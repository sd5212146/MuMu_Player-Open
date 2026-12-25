// MuMuPlayer Switch - settings persistence (plain key=value, easy to read on PC)
#include "settings.h"
#include "util.h"
#include "log.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stddef.h>

struct KV { const char* key; int* p; };

static int g_min_songs_def = 0;

void settings_default(Settings* s)
{
    memset(s, 0, sizeof(*s));
    s->theme = 0;
    s->lang_idx = 0;
    s->hints = 0;
    s->simplified = 0;
    s->eq_enabled = 0;
    s->eq_preset_idx = 0;
    s->auto_play = 0;
    s->prev_double = 0;
    s->trig_double = 1;
    s->vol_zero_pause = 0;
    s->low_perf = 0;
    s->sleep_idx = 0;
    s->auto_scan = 1;
    s->min_songs_idx = g_min_songs_def;
    s->scan_video = 1;              // h700 default: "listen to video" is wanted
    s->skip_abnormal = 0;
    s->online_lyrics = 1;
    s->lyric_first_idx = 0;
    s->lyric_size = 1;
    s->lyric_offset_idx = 3;        // 0.0 s
    s->write_lrc = 0;
    s->src_netease = 1; s->src_qq = 1; s->src_kugou = 1;
    s->src_kuwo = 1; s->src_migu = 1; s->src_lrclib = 1;
    s->online_cover = 1;
    s->src_itunes = 1; s->src_netease_cover = 1; s->src_deezer = 0;
    s->sort_idx = 0;
    for (int i = 0; i < EQ_BANDS; i++) s->eq_gains[i] = 0;
}

static struct KV* table(Settings* s, int* n)
{
    static struct KV t[] = {
        { "theme", 0 }, { "lang_idx", 0 }, { "hints", 0 }, { "simplified", 0 },
        { "eq_enabled", 0 }, { "eq_preset_idx", 0 },
        { "auto_play", 0 }, { "prev_double", 0 }, { "trig_double", 0 },
        { "vol_zero_pause", 0 }, { "low_perf", 0 }, { "sleep_idx", 0 },
        { "auto_scan", 0 }, { "min_songs_idx", 0 }, { "scan_video", 0 },
        { "skip_abnormal", 0 },
        { "online_lyrics", 0 }, { "lyric_first_idx", 0 }, { "lyric_size", 0 },
        { "lyric_offset_idx", 0 }, { "write_lrc", 0 },
        { "src_netease", 0 }, { "src_qq", 0 }, { "src_kugou", 0 },
        { "src_kuwo", 0 }, { "src_migu", 0 }, { "src_lrclib", 0 },
        { "online_cover", 0 }, { "src_itunes", 0 }, { "src_netease_cover", 0 },
        { "src_deezer", 0 }, { "sort_idx", 0 },
    };
    int i = 0;
#define SETK(name) t[i].p = &s->name; i++;
    SETK(theme) SETK(lang_idx) SETK(hints) SETK(simplified)
    SETK(eq_enabled) SETK(eq_preset_idx)
    SETK(auto_play) SETK(prev_double) SETK(trig_double)
    SETK(vol_zero_pause) SETK(low_perf) SETK(sleep_idx)
    SETK(auto_scan) SETK(min_songs_idx) SETK(scan_video) SETK(skip_abnormal)
    SETK(online_lyrics) SETK(lyric_first_idx) SETK(lyric_size)
    SETK(lyric_offset_idx) SETK(write_lrc)
    SETK(src_netease) SETK(src_qq) SETK(src_kugou) SETK(src_kuwo) SETK(src_migu)
    SETK(src_lrclib)
    SETK(online_cover) SETK(src_itunes) SETK(src_netease_cover) SETK(src_deezer)
    SETK(sort_idx)
#undef SETK
    *n = i;
    return t;
}

void settings_load(Settings* s)
{
    settings_default(s);
    size_t len = 0;
    char* txt = read_file(F_SETTINGS, &len);
    if (!txt) { mlog("settings: none, using defaults"); return; }
    int nkv = 0;
    struct KV* kv = table(s, &nkv);
    char* line = txt;
    while (line && *line) {
        char* nl = strchr(line, '\n');
        if (nl) *nl = 0;
        char* eq = strchr(line, '=');
        if (eq) {
            *eq = 0;
            const char* key = str_trim(line);
            const char* val = str_trim(eq + 1);
            if (strcmp(key, "eq_gains") == 0) {
                const char* p = val;
                for (int i = 0; i < EQ_BANDS && *p; i++) {
                    s->eq_gains[i] = atoi(p);
                    p = strchr(p, ',');
                    if (p) p++;
                }
            } else {
                for (int i = 0; i < nkv; i++)
                    if (strcmp(kv[i].key, key) == 0) { *kv[i].p = atoi(val); break; }
            }
        }
        line = nl ? nl + 1 : NULL;
    }
    free(txt);
    // scan_video and skip_abnormal are mutually exclusive (same rule as H700)
    if (s->scan_video && s->skip_abnormal) {
        s->skip_abnormal = 0;
        mlog("settings: scan_video+skip_abnormal conflict -> keep scan_video");
    }
    if (s->theme < 0) s->theme = 0;
    if (s->lang_idx < 0 || s->lang_idx > 1) s->lang_idx = 0;
    if (s->lyric_size < 0 || s->lyric_size > 4) s->lyric_size = 1;
    if (s->lyric_offset_idx < 0 || s->lyric_offset_idx > 6) s->lyric_offset_idx = 3;
}

void settings_save(const Settings* s)
{
    mkdir_p(DIR_APP);
    FILE* fp = fopen(F_SETTINGS, "wb");
    if (!fp) { mlog("settings_save: fopen FAIL"); return; }
    int nkv = 0;
    struct KV* kv = table((Settings*)s, &nkv);
    for (int i = 0; i < nkv; i++) fprintf(fp, "%s=%d\n", kv[i].key, *kv[i].p);
    fprintf(fp, "eq_gains=%d", s->eq_gains[0]);
    for (int i = 1; i < EQ_BANDS; i++) fprintf(fp, ",%d", s->eq_gains[i]);
    fprintf(fp, "\n");
    fclose(fp);
}
