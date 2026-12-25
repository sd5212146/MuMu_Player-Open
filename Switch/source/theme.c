// MuMuPlayer Switch - theme palette implementation
#include "theme.h"
#include "i18n.h"
#include <string.h>

typedef struct {
    const char* id; const char* name; const char* name_en;
    uint32_t primary, secondary, background, text, accent, button;
} Raw;

static const Raw RAW[] = {
    { "classic_black", "\u7ecf\u5178\u767d", "Classic White",
      0x1565C0, 0xE3F2FD, 0xFFFFFF, 0x1A1A1A, 0x1976D2, 0xBBDEFB },
    { "retro_orange", "\u590d\u53e4\u6a59", "Retro Orange",
      0xE65100, 0xFFF3E0, 0xFDF5E6, 0x3E2723, 0xFF6F00, 0xFFE0B2 },
    { "cyber_blue", "\u8d5b\u535a\u84dd", "Cyber Blue",
      0x1565C0, 0xBBDEFB, 0xE3F2FD, 0x00173E, 0x1E88E5, 0xBBDEFB },
    { "forest_green", "\u68ee\u6797\u7eff", "Forest Green",
      0x2E7D32, 0xC8E6C9, 0xE8F5E9, 0x002D04, 0x43A047, 0xC8E6C9 },
    { "china_red", "\u4e2d\u56fd\u7ea2", "China Red",
      0xD32F2F, 0xFFEBEE, 0xFFF5F5, 0x5C0000, 0xE53935, 0xFFCDD2 },
    { "walkman_classic", "Walkman \u7ecf\u5178", "Walkman Classic",
      0x1A237E, 0xFFCC80, 0xF0F2F5, 0x1A237E, 0xFF6D00, 0xC5CAE9 },
    { "walkman_blackgold", "Walkman \u9ed1\u91d1", "Walkman BlackGold",
      0xC9A84C, 0x1A1A1A, 0x050505, 0xE8D5A3, 0xD4AF37, 0x222222 },
};
#define RAW_N ((int)(sizeof(RAW) / sizeof(RAW[0])))

static Theme g_themes[8];
static int   g_n = 0;
static Theme g_cur;

static uint32_t mix(uint32_t a, uint32_t b, double t)
{
    uint32_t ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
    uint32_t br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
    uint32_t r = (uint32_t)(ar * t + br * (1.0 - t));
    uint32_t g = (uint32_t)(ag * t + bg * (1.0 - t));
    uint32_t u = (uint32_t)(ab * t + bb * (1.0 - t));
    return (r << 16) | (g << 8) | u;
}

void theme_init(void)
{
    if (g_n) return;
    for (int i = 0; i < RAW_N; i++) {
        const Raw* r = &RAW[i];
        Theme* t = &g_themes[g_n++];
        t->id = r->id; t->name = r->name; t->name_en = r->name_en;
        t->bg = r->background;
        t->panel = r->secondary;
        t->panel_d = mix(r->text, r->background, 0.06);
        t->fg = r->text;
        t->text_sub = mix(r->text, r->background, 0.60);
        t->accent = r->accent;
        {
            uint32_t ar = (uint32_t)(((r->accent >> 16) & 0xFF) * 0.82);
            uint32_t ag = (uint32_t)(((r->accent >> 8) & 0xFF) * 0.82);
            uint32_t ab = (uint32_t)((r->accent & 0xFF) * 0.82);
            t->accent_d = (ar << 16) | (ag << 8) | ab;
        }
        t->highlight = r->primary;
        t->heart = 0xE53935;
        t->bar_bg = mix(r->text, r->background, 0.15);
        t->button = r->button;
        t->is_dark = (((r->background >> 16) & 0xFF) + ((r->background >> 8) & 0xFF)
                      + (r->background & 0xFF)) < 300;
    }
    theme_apply(0);
}

void theme_apply(int idx)
{
    if (!g_n) theme_init();
    if (idx < 0) idx = 0;
    g_cur = g_themes[idx % g_n];
}

const Theme* theme_cur(void)
{
    if (!g_n) theme_init();
    return &g_cur;
}

int theme_index_of(const char* id)
{
    if (!g_n) theme_init();
    for (int i = 0; i < g_n; i++)
        if (strcmp(g_themes[i].id, id) == 0) return i;
    return 0;
}

const char* theme_label(int idx)
{
    if (!g_n) theme_init();
    if (idx < 0 || idx >= g_n) idx = 0;
    if (i18n_lang() == 1 && g_themes[idx].name_en) return g_themes[idx].name_en;
    return g_themes[idx].name;
}

uint32_t ui_tint(uint32_t c, int pa)
{
    if (pa < 0) pa = 0;
    if (pa > 100) pa = 100;
    return mix(c, g_cur.bg, pa / 100.0);
}
