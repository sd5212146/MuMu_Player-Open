// MuMuPlayer Switch - embedded asset access
#include "assets.h"
#include "log.h"
#include <string.h>
#include "logo_bin.h"
#include "deck_bin.h"
#include "disk_bin.h"
#include "deckfull_bin.h"

static Img g_logo, g_deck, g_disk, g_deckfull;
static int g_done = 0;

static void bind(Img* im, const unsigned char* bin, size_t bytes)
{
    memset(im, 0, sizeof(*im));
    if (bytes < 8) return;
    unsigned w = 0, h = 0;
    memcpy(&w, bin, 4);
    memcpy(&h, bin + 4, 4);
    if (w == 0 || h == 0 || bytes < 8 + (size_t)w * h * 4) return;
    im->rgba = (unsigned char*)(bin + 8);
    im->w = (int)w;
    im->h = (int)h;
}

void assets_init(void)
{
    if (g_done) return;
    g_done = 1;
    bind(&g_logo, logo_bin, logo_bin_size);
    bind(&g_deck, deck_bin, deck_bin_size);
    bind(&g_disk, disk_bin, disk_bin_size);
    bind(&g_deckfull, deckfull_bin, deckfull_bin_size);
    mlog("assets: logo %dx%d deck %dx%d disk %dx%d deckfull %dx%d",
         g_logo.w, g_logo.h, g_deck.w, g_deck.h, g_disk.w, g_disk.h,
         g_deckfull.w, g_deckfull.h);
}

const Img* as_logo(void)     { return &g_logo; }
const Img* as_deck(void)     { return &g_deck; }
const Img* as_disk(void)     { return &g_disk; }
const Img* as_deckfull(void) { return &g_deckfull; }
