// MuMuPlayer Switch - theme palette (same 7 presets as the H700 build)
#ifndef MUMU_THEME_H
#define MUMU_THEME_H
#include <stdint.h>

typedef struct {
    const char* id;
    const char* name;      // utf-8, escaped in the .c
    const char* name_en;
    uint32_t bg, panel, panel_d, fg, text_sub;
    uint32_t accent, accent_d, highlight, heart, bar_bg, button;
    int is_dark;
} Theme;

void         theme_init(void);
void         theme_apply(int idx);
const Theme* theme_cur(void);
int          theme_index_of(const char* id);
const char*  theme_label(int idx);           // follows the active language

// blend the background towards c (c stays the target hue), pa = 0..100
uint32_t     ui_tint(uint32_t c, int pa);

#endif
