/* MuMuPlayer 皮肤表:逐条对应 H700 的 ui/theme.py(_RAW + 派生规则),
 * 另加用户指定的「粉白」作默认皮肤。
 *
 * 派生规则(照抄 theme.py):
 *   panel    = secondary
 *   panel_d  = blend(text, bg, 0.06)
 *   text_sub = blend(text, bg, 0.60)
 *   accent_d = darken(accent, 0.82)
 *   bar_bg   = blend(text, bg, 0.15)
 *   heart    = #E53935
 *   is_dark  = (r+g+b of background) < 300
 *
 * 中文皮肤名一律用 \xNN 转义写,避免源文件编码在工具链之间来回出错。
 */
#include "gw_theme.h"
#include <string.h>

gw_theme_t MT;        /* MuMu Theme */
colors_t   MU_COLORS; /* 旧 curr_colors->xxx 写法的落点,由 apply 刷新 */

typedef struct {
    const char *id;
    const char *name_cn;
    const char *name_en;
    uint32_t primary;    /* 24bit RGB */
    uint32_t secondary;
    uint32_t background;
    uint32_t text;
    uint32_t accent;
    uint32_t button;
} skin_raw_t;

static const skin_raw_t RAW[] = {
    {"pink_white",        "\xE7\xBB\xA2\xE7\x99\xBD", "Pink White",
     0xD81B60, 0xFCE4EC, 0xFFF6F7, 0x4A2233, 0xEC407A, 0xF8BBD0},
    {"classic_black",     "\xE7\xBB\x8F\xE5\x85\xB8\xE7\x99\xBD", "Classic White",
     0x1565C0, 0xE3F2FD, 0xFFFFFF, 0x1A1A1A, 0x1976D2, 0xBBDEFB},
    {"retro_orange",      "\xE5\xA4\x8D\xE5\x8F\xA4\xE6\xA9\x99", "Retro Orange",
     0xE65100, 0xFFF3E0, 0xFDF5E6, 0x3E2723, 0xFF6F00, 0xFFE0B2},
    {"cyber_blue",        "\xE8\xB5\x9B\xE5\x8D\x9A\xE8\x93\x9D", "Cyber Blue",
     0x1565C0, 0xBBDEFB, 0xE3F2FD, 0x00173E, 0x1E88E5, 0xBBDEFB},
    {"forest_green",      "\xE6\xA3\xAE\xE6\x9E\x97\xE7\xBB\xBF", "Forest Green",
     0x2E7D32, 0xC8E6C9, 0xE8F5E9, 0x002D04, 0x43A047, 0xC8E6C9},
    {"china_red",         "\xE4\xB8\xAD\xE5\x9B\xBD\xE7\xBA\xA2", "China Red",
     0xD32F2F, 0xFFEBEE, 0xFFF5F5, 0x5C0000, 0xE53935, 0xFFCDD2},
    {"walkman_classic",   "Walkman \xE7\xBB\x8F\xE5\x85\xB8", "Walkman Classic",
     0x1A237E, 0xFFCC80, 0xF0F2F5, 0x1A237E, 0xFF6D00, 0xC5CAE9},
    {"walkman_blackgold", "Walkman \xE9\xBB\x91\xE9\x87\x91", "Walkman BlackGold",
     0xC9A84C, 0x1A1A1A, 0x050505, 0xE8D5A3, 0xD4AF37, 0x222222},
};
#define N_SKINS ((int)(sizeof(RAW) / sizeof(RAW[0])))
#define SKIN_DEFAULT 0   /* 粉白 */

uint16_t gw_rgb565(int r, int g, int b)
{
    return (uint16_t)(((r >> 3) << 11) | ((g >> 2) << 5) | (b >> 3));
}

/* a*num + b*(den-num),按通道线性混合(等价 theme.py 的 _blend) */
uint16_t gw_mix(uint16_t a, uint16_t b, int num, int den)
{
    int ar = (a >> 11) & 31, ag = (a >> 5) & 63, ab = a & 31;
    int br = (b >> 11) & 31, bg = (b >> 5) & 63, bb = b & 31;
    int r = (ar * num + br * (den - num)) / den;
    int g = (ag * num + bg * (den - num)) / den;
    int l = (ab * num + bb * (den - num)) / den;
    return (uint16_t)((r << 11) | (g << 5) | l);
}

uint16_t gw_darken(uint16_t c, int num, int den)
{
    return gw_mix(c, 0x0000, num, den);
}

static uint16_t from24(uint32_t hex)
{
    return gw_rgb565((int)((hex >> 16) & 0xFF), (int)((hex >> 8) & 0xFF), (int)(hex & 0xFF));
}

void gw_theme_apply(int i)
{
    if (i < 0 || i >= N_SKINS)
        i = SKIN_DEFAULT;
    const skin_raw_t *s = &RAW[i];

    MT.bg        = from24(s->background);
    MT.panel     = from24(s->secondary);
    MT.fg        = from24(s->text);
    MT.accent    = from24(s->accent);
    MT.highlight = from24(s->primary);
    MT.button    = from24(s->button);
    MT.panel_d   = gw_mix(MT.fg, MT.bg, 6, 100);
    MT.text_sub  = gw_mix(MT.fg, MT.bg, 60, 100);
    MT.accent_d  = gw_darken(MT.accent, 82, 100);
    MT.bar_bg    = gw_mix(MT.fg, MT.bg, 15, 100);
    MT.heart     = from24(0xE53935);

    int r = (int)((s->background >> 16) & 0xFF);
    int g = (int)((s->background >> 8) & 0xFF);
    int b = (int)(s->background & 0xFF);
    MT.is_dark = (r + g + b) < 300;

    /* 兼容上游 4 色写法:底/主文字/强调/变淡 */
    MU_COLORS.bg_c   = MT.bg;
    MU_COLORS.main_c = MT.fg;
    MU_COLORS.sel_c  = MT.accent;
    MU_COLORS.dis_c  = MT.text_sub;
}

int gw_theme_count(void) { return N_SKINS; }

const char *gw_theme_name(int i)
{
    return (i >= 0 && i < N_SKINS) ? RAW[i].name_cn : RAW[SKIN_DEFAULT].name_cn;
}

const char *gw_theme_name_en(int i)
{
    return (i >= 0 && i < N_SKINS) ? RAW[i].name_en : RAW[SKIN_DEFAULT].name_en;
}

int gw_theme_find(const char *id)
{
    if (!id || !*id)
        return SKIN_DEFAULT;
    for (int i = 0; i < N_SKINS; i++)
        if (strcmp(RAW[i].id, id) == 0)
            return i;
    return SKIN_DEFAULT;
}
