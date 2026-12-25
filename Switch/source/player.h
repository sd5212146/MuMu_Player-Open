// MuMuPlayer Switch - audio playback engine (ffmpeg decode -> audren)
#ifndef MUMU_PLAYER_H
#define MUMU_PLAYER_H
#include "library.h"

typedef struct {
    char path[SONG_PATH];
    int  active;
    int  paused;
    int  ended;
    double duration;
    double pos;
} Player;

// starts a decode thread that lives until player_shutdown()
int  player_open_system(void);
void player_shutdown(void);

// load and start playing `path` (start_sec for resume). returns 0 = accepted.
int  player_play(Player* p, const char* path, double start_sec);
void player_stop(Player* p);
void player_set_paused(Player* p, int paused);
int  player_is_paused(const Player* p);
void player_seek(Player* p, double sec);
double player_pos(Player* p);
double player_dur(Player* p);
int  player_ended(Player* p);
int  player_active(Player* p);

// 10-band graphic EQ, gains in dB (-12..12), applied inline in the decode thread
void player_set_eq(int enabled, const int gains[10]);

#endif
