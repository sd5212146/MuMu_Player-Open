// MuMuPlayer Switch - settings + on-card paths
#ifndef MUMU_SETTINGS_H
#define MUMU_SETTINGS_H

// single source of truth for the version string (Makefile APP_VERSION must match)
#define MUMU_VERSION "1.0.12"

#define DIR_APP       "sdmc:/switch/MuMuPlayer"
#define F_SETTINGS    DIR_APP "/settings.txt"
#define F_STATE       DIR_APP "/state.txt"
#define F_FAV         DIR_APP "/favorites.txt"
#define F_LIB         DIR_APP "/library.txt"
#define F_ROOTS       DIR_APP "/roots.txt"
#define DIR_CACHE     DIR_APP "/cache"
#define DIR_ART       DIR_CACHE "/art"
#define DIR_LYR       DIR_CACHE "/lyrics"
#define DIR_COV       DIR_CACHE "/cover_online"

#define EQ_BANDS 10

typedef struct {
    int theme;
    int lang_idx;              // 0 = 中文, 1 = English
    int hints;                 // top strip shows key hints (else clock/battery)
    int simplified;            // player page hides the queue counter

    int eq_enabled;
    int eq_preset_idx;
    int eq_gains[EQ_BANDS];

    int auto_play;
    int prev_double;
    int trig_double;
    int vol_zero_pause;
    int low_perf;
    int sleep_idx;

    int auto_scan;
    int min_songs_idx;
    int scan_video;
    int skip_abnormal;

    int online_lyrics;
    int lyric_first_idx;
    int lyric_size;
    int lyric_offset_idx;
    int write_lrc;
    int src_netease, src_qq, src_kugou, src_kuwo, src_migu, src_lrclib;

    int online_cover;
    int src_itunes, src_netease_cover, src_deezer;

    int sort_idx;
} Settings;

void settings_default(Settings* s);
void settings_load(Settings* s);
void settings_save(const Settings* s);

#endif
