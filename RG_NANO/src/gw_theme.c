/* MuMuPlayer 皮肤表:逐条对应 H700 的 ui/theme.py(_RAW + 派生规则),
 * 皮肤表里的「赛博蓝」(cyber_blue) 作为默认皮肤(用户 2026-12-26 指定)。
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
#include <math.h>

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
#define SKIN_DEFAULT 3   /* 默认皮肤:赛博蓝(RAW[3]=cyber_blue;改 RAW 顺序时记得同步) */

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

/* ---------- 对比度兜底(用户要求“每个皮肤的文字都清晰”) ----------------------
 * 按 WCAG 2.x 算相对亮度/对比度(只在换肤时跑几次,用 double 没关系),
 * 不达标就把颜色朝黑/白逐步混,直到达标。
 * 阈值:正文类文字 4.5:1(AA 级)。 */
static double cc_lin(int v8)
{
    double u = v8 / 255.0;
    return (u <= 0.04045) ? u / 12.92 : pow((u + 0.055) / 1.055, 2.4);
}

static double cc_lum(uint16_t c)
{
    return 0.2126 * cc_lin(((c >> 11) & 31) * 255 / 31)
         + 0.7152 * cc_lin(((c >> 5) & 63) * 255 / 63)
         + 0.0722 * cc_lin((c & 31) * 255 / 31);
}

static double cc_ratio(uint16_t a, uint16_t b)
{
    double la = cc_lum(a), lb = cc_lum(b);
    if (la < lb) { double t = la; la = lb; lb = t; }
    return (la + 0.05) / (lb + 0.05);
}

/* 把 c 朝 toward 逐段混(5% 步),直到对 against[0..n) 的对比度均 >= min_cr */
static uint16_t cc_ensure(uint16_t c, uint16_t toward, const uint16_t *against, int n, double min_cr)
{
    for (int k = 0; k <= 100; k += 5) {
        uint16_t m = gw_mix(toward, c, k, 100);   /* k=0 → c;k=100 → toward */
        int ok = 1;
        for (int i = 0; i < n; i++)
            if (cc_ratio(m, against[i]) < min_cr) { ok = 0; break; }
        if (ok)
            return m;
    }
    return toward;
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
    MT.bar_bg    = gw_mix(MT.fg, MT.bg, 15, 100);
    MT.heart     = from24(0xE53935);

    int r = (int)((s->background >> 16) & 0xFF);
    int g = (int)((s->background >> 8) & 0xFF);
    int b = (int)(s->background & 0xFF);
    MT.is_dark = (r + g + b) < 300;

    /* ---- 对比度兜底(换肤时算一次) ----
     * 背景、强调色都要跟当前底色拉开:浅底向黑调、深底向白调。
     * 注:设置页选中卡片的底原本写成了 gw_mix(bg,accent,50,255)(实际 80% accent),
     *     文字压上去对比度很差(黑金皮肤 fg 只有 2.38)→ 改成 28% accent 轻底(MT.sel)。 */
    uint16_t toward = MT.is_dark ? 0xFFFF : 0x0000;
    MT.accent   = cc_ensure(MT.accent, toward, &MT.bg, 1, 4.5);       /* 强调色当文字/胶囊底 */
    MT.sel      = gw_mix(MT.accent, MT.bg, 28, 100);                  /* 选中卡片轻底:28% accent */
    MT.accent_d = cc_ensure(MT.accent, toward, &MT.sel, 1, 4.5);      /* 选中卡片上的强调色文字 */
    {
        /* 次要文字:对页面底/按钮卡片/面板/顶栏都要 >= 4.5;不够就向主文字色靠 */
        uint16_t against[4] = {
            MT.bg, MT.button, MT.panel, gw_mix(MT.bg, 0xFFFF, 200, 255)
        };
        MT.text_sub = cc_ensure(gw_mix(MT.fg, MT.bg, 60, 100), MT.fg, against, 4, 4.5);
    }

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
