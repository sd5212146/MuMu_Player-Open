// MuMuPlayer Switch - embedded picture assets (built into the .nro via bin2s)
// data/*.bin layout: [u32 w][u32 h][w*h RGBA8888], produced by
// Dev/tools/gen_switch_assets.py from the shared H700 art.
#ifndef MUMU_ASSETS_H
#define MUMU_ASSETS_H
#include "gfx.h"

void        assets_init(void);
const Img*  as_logo(void);       // 256x256 app logo
const Img*  as_deck(void);       // 576x576 turntable panel
const Img*  as_disk(void);       // 448x448 vinyl record (rotated at runtime)
const Img*  as_deckfull(void);   // 192x192 static deck, list thumbnails

#endif
