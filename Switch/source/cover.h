// MuMuPlayer Switch - album cover resolution (sidecar / embedded / online)
#ifndef MUMU_COVER_H
#define MUMU_COVER_H
#include "gfx.h"
#include "settings.h"
#include "library.h"

void cov_start(void);
void cov_stop(void);

// queue the local chain (sidecar image, then embedded picture)
void cov_request(const char* song_path);
// must be called while the image cache is locked (inside img_frame_begin/end)
const Img* cov_peek(const char* song_path);
// 1 when a sidecar image exists for this song
int  cov_sidecar_path(const char* song_path, char* out, int cap);

// background lookup + download (iTunes then netease); result goes to the
// image cache under "img:<cache/cover_online/<hash>.jpg>"
void cov_online_async(const char* song_path, const char* title, const char* artist,
                      const Settings* set);

#endif
