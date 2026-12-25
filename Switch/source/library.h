// MuMuPlayer Switch - music library: scan, folders, favourites, playlist
#ifndef MUMU_LIBRARY_H
#define MUMU_LIBRARY_H
#include "settings.h"

#define SONG_PATH  420
#define SONG_TXT   160
#define PL_MAX     2000
#define FAV_MAX    1000
#define LIB_MAX    6000

#define GRP_FAV "__favorites__"
#define GRP_ALL "__all_songs__"

// play modes (same order as the H700 build)
#define MODE_NORMAL 0
#define MODE_FOLDER 1
#define MODE_ONE    2
#define MODE_SHUFFLE 3

typedef struct {
    char path[SONG_PATH];
    char title[SONG_TXT];
    char artist[120];
    char album[120];
    char folder[160];          // display name of the parent directory
    float duration;
    int has_meta;
} Song;

typedef struct {
    char name[160];
    char path[SONG_PATH];
    int first;                 // index into the song array
    int count;
} Folder;

void   lib_init(void);
// scan the card; with_video/skip_abnormal follow the settings.
// returns the number of songs; progress_cb(count) may be NULL.
int    lib_scan(const Settings* set, void (*progress_cb)(int));
int    lib_count(void);
Song*  lib_song(int i);
Song*  lib_find(const char* path);
int    lib_folder_count(void);
Folder* lib_folder(int i);
// songs of a folder (pointer list, capped)
int    lib_folder_songs(int fi, Song** out, int max);
// all songs / favourites, sorted by the current sort mode
int    lib_all_songs(Song** out, int max, int sort_idx);
int    lib_fav_songs(Song** out, int max, int sort_idx);
void   lib_sort(Song** arr, int n, int sort_idx);
// tiered search: title/filename > artist/album > folder name
int    lib_search(const char* q, Song** out, int max, int sort_idx);
void   lib_save_cache(void);

// ---- favourites ----
void   fav_load(void);
void   fav_save(void);
int    fav_has(const char* path);
int    fav_toggle(const char* path);      // returns 1 when now favourited
int    fav_count(void);
const char* fav_path(int i);

// ---- playlist ----
typedef struct {
    Song* items[PL_MAX];
    int n;
    int index;
    int mode;
    int shuf[PL_MAX];
    int shuf_n;
    int shuf_pos;
} Playlist;

void  pl_set(Playlist* p, Song** items, int n, int start);
Song* pl_cur(const Playlist* p);
Song* pl_next(Playlist* p, int wrap);
Song* pl_prev(Playlist* p);
int   pl_cycle_mode(Playlist* p);
void  pl_relink(Playlist* p);             // refresh Song* after a rescan

// ---- persisted playback state ----
void  state_save(Playlist* p, double pos);
int   state_load(Playlist* p, double* pos, char* cur_path, int cap);

int   is_audio_ext(const char* path, int with_video);
int   is_video_ext(const char* path);

#endif
