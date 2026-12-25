// MuMuPlayer Switch - lyrics: .lrc parsing, sidecar/cache loading, online fetch
#ifndef MUMU_LYRICS_H
#define MUMU_LYRICS_H
#include "settings.h"
#include "library.h"

#define LYR_MAX   900
#define LYR_TEXT  220

typedef struct {
    double t;
    char text[LYR_TEXT];
} LyLine;

typedef struct {
    LyLine lines[LYR_MAX];
    int n;
    int plain;          // no timestamps at all
    int placeholder;    // "\u6b64\u6b4c\u66f2\u4e3a\u6ca1\u6709\u586b\u8bcd\u7684\u7eaf\u97f3\u4e50" style filler
    char source[48];
} Lyrics;

void lyr_init(Lyrics* L);
void lyr_free(Lyrics* L);
// local sources: sidecar .lrc / app cache. returns 1 when lines were loaded
int  lyr_load_local(Lyrics* L, const char* song_path);
// parse lrc text into L
int  lyr_parse(Lyrics* L, const char* text);
int  lyr_usable(const Lyrics* L);
int  lyr_active(const Lyrics* L, double pos, double offset);

// online (background worker). `set` decides the enabled sources.
void lyr_start(void);
void lyr_stop(void);
void lyr_online_async(const char* song_path, const char* title, const char* artist,
                      double duration, const Settings* set);
// 0 = nothing ready, 1 = lyrics applied into L, -1 = finished with no match
int  lyr_online_take(Lyrics* L, const char* song_path);
void url_encode(const char* s, char* out, int cap);

#endif
