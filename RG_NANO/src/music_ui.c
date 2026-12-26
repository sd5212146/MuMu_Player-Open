// Drawing layer for the Music app — see music_ui.h.
//
// The now-playing screen is a Winamp-style "deck": a beveled title bar, a dark
// LCD glass panel holding a 7-segment elapsed-time readout, the bit-rate / kHz,
// a scrolling track-title marquee and a live spectrum analyzer (Goertzel over
// the audio PCM), then a position slider and a volume / status row, with the
// always-on button-hint bar at the foot. The STATIC layer (title bar + panels +
// hints) is drawn once per track into both framebuffers; the DYNAMIC layer (the
// LCD, analyzer, slider, volume) is repainted every frame into the active one.

#include "music_ui.h"
#include "music_cover.h"
#include "music_audio.h"
#include "gw_lcd.h"
#include "gui.h"
#include "rg_i18n.h"
#include "rg_rtc.h"
#include <stdio.h>
#include <string.h>
#include <math.h>

#include "gw_core_bridge.h"
#include "gw_theme.h"
#include "gw_theme_override.h"   /* 必须在 bridge 之后:把 curr_colors 覆盖成我们自己的 */
#include "gw_shell.h"
#include "gw_settings.h"
#include "rgn_platform.h"
#include "rgn_i18n.h"

/* Float wrappers — ABI exposes double pow only; analyzer uses float. */
#ifndef powf
#define powf(x, y) ((float)pow((double)(x), (double)(y)))
#endif
#ifndef log10f
#define log10f(x) ((float)log10((double)(x)))
#endif

#define SCR_W  GW_LCD_WIDTH
#define SCR_H  GW_LCD_HEIGHT
#define FONT_H 12

// now-playing: MuMuPlayer(H700) 风格卡片布局(320x240)。
// 顶:单层顶栏(页名 + 时间 + 电量);中:左封面/唱片 + 右信息列;
// 下:进度条 + 时间;底:统一按钮条 + 按键提示 + 三页导航。
#define TITLEBAR_H SH_SYS_H              // 28,单层顶栏(不再画启动器 chrome)
#define LCD_Y      28                      // 主卡片顶(顶栏之下)
#define LCD_H      122                     // 28 .. 150
#define COVER_X    8                       // 封面/唱片(无封面时程序画唱片)
#define COVER_Y    32
#define COVER_SZ   88                      // 32 .. 120(与 main_music.DECK_COVER_SZ 一致)
#define TXT_X      106                     // 信息列(封面右缘 8+88=96,再留 10px)
#define TXT_W      (SCR_W - TXT_X - 8)     // 206
#define SEG_X      12                      // 7 段码已播时间
#define SEG_Y      184
#define SEG_W      11                      // per-digit cell
#define SEG_H      12
#define INFO_X     166                     // (兼容保留)
#define STAT_Y     130                     // 收藏/循环/随机 + 音量点
#define MARQUEE_Y  62                      // 标题行(信息列第一行)
#define VIS_X      8
#define VIS_TOP    116
#define VIS_BASE   182
#define VIS_BARS   20
#define SEEK_X     12
#define HINT_DIV   214                     // 导航栏起点(与外壳 SH_NAV_Y 一致)
#define SEEK_Y     178                     // 进度条
#define LYRIC_Y    162                     // 当前歌词行

// --- primitives -------------------------------------------------------------

void ui_fill(int x, int y, int w, int h, uint16_t c)
{
    uint16_t *fb = lcd_get_active_buffer();
    for (int j = 0; j < h; j++) {
        int yy = y + j;
        if (yy < 0 || yy >= SCR_H) continue;
        uint16_t *row = fb + yy * SCR_W;
        for (int i = 0; i < w; i++) {
            int xx = x + i;
            if (xx >= 0 && xx < SCR_W) row[xx] = c;
        }
    }
}

static void ui_px(int x, int y, uint16_t c)
{
    if (x >= 0 && x < SCR_W && y >= 0 && y < SCR_H) {
        uint16_t *fb = lcd_get_active_buffer();
        fb[y * SCR_W + x] = c;
    }
}

// Paint the four corner cut-outs of a rect with `c`, giving a radius-`r` round.
static void round_corners(int x, int y, int w, int h, int r, uint16_t c)
{
    for (int j = 0; j < r; j++)
        for (int i = 0; i < r; i++) {
            int dx = r - i, dy = r - j;
            if (dx * dx + dy * dy > r * r) {
                ui_px(x + i, y + j, c);
                ui_px(x + w - 1 - i, y + j, c);
                ui_px(x + i, y + h - 1 - j, c);
                ui_px(x + w - 1 - i, y + h - 1 - j, c);
            }
        }
}

// A rounded outline (used for the cover frame).
static void ui_rrect(int x, int y, int w, int h, int r, uint16_t c)
{
    ui_fill(x + r, y, w - 2 * r, 1, c);
    ui_fill(x + r, y + h - 1, w - 2 * r, 1, c);
    ui_fill(x, y + r, 1, h - 2 * r, c);
    ui_fill(x + w - 1, y + r, 1, h - 2 * r, c);
    for (int j = 0; j < r; j++)
        for (int i = 0; i < r; i++) {
            int dx = r - i, dy = r - j, d = dx * dx + dy * dy;
            if (d <= r * r && d > (r - 1) * (r - 1)) {
                ui_px(x + i, y + j, c);
                ui_px(x + w - 1 - i, y + j, c);
                ui_px(x + i, y + h - 1 - j, c);
                ui_px(x + w - 1 - i, y + h - 1 - j, c);
            }
        }
}

int ui_text(int x, int y, int w, const char *t, uint16_t fg, uint16_t bg)
{
    return i18n_draw_text_line(x, y, w, t, fg, bg, 0);
}

int ui_text_t(int x, int y, int w, const char *t, uint16_t fg)
{
    return i18n_draw_text_line(x, y, w, t, fg, 0, 1);
}

void ui_text_center(int y, const char *t, uint16_t fg)
{
    int w = i18n_get_text_width(t);
    ui_text_t((SCR_W - w) / 2, y, w + 2, t, fg);
}

void ui_text_center_t(int y, const char *t, uint16_t fg) { ui_text_center(y, t, fg); }

void ui_text_bold_center_t(int y, const char *t, uint16_t fg)
{
    int w = i18n_get_text_width(t);
    int x = (SCR_W - w) / 2;
    ui_text_t(x, y, w + 3, t, fg);
    ui_text_t(x + 1, y, w + 3, t, fg);    // faux-bold: second pass offset 1px
}

uint16_t ui_dim(uint16_t c, int num, int den)
{
    int r = (c >> 11) & 0x1F, g = (c >> 5) & 0x3F, b = c & 0x1F;
    r = r * num / den; g = g * num / den; b = b * num / den;
    return (uint16_t)((r << 11) | (g << 5) | b);
}

// Blend a toward b by t/16.
static uint16_t ui_mix(uint16_t a, uint16_t b, int t)
{
    int ar = (a >> 11) & 0x1F, ag = (a >> 5) & 0x3F, ab = a & 0x1F;
    int br = (b >> 11) & 0x1F, bg = (b >> 5) & 0x3F, bb = b & 0x1F;
    int r = ar + (br - ar) * t / 16;
    int g = ag + (bg - ag) * t / 16;
    int bl = ab + (bb - ab) * t / 16;
    return (uint16_t)((r << 11) | (g << 5) | bl);
}

// A lifted, lightly accent-tinted control surface relative to the theme — so the
// title/control bars read as distinct panels instead of melting into a dark bg.
// MuMuPlayer:取自己的皮肤表(MT),不再借启动器全局主题。
static uint16_t ui_player_surface(void)
{
    return gw_mix(MT.bg, MT.panel, 200, 255);
}

// 平铺底色(H700 风格是纯色底,不做大面积渐变)
static void draw_vbg(void)
{
    uint16_t *fb = lcd_get_active_buffer();
    for (int y = 0; y < SCR_H; y++) {
        uint16_t *row = fb + y * SCR_W;
        for (int x = 0; x < SCR_W; x++) row[x] = MT.bg;
    }
}

// --- small geometric icons --------------------------------------------------

static void icon_play(int x, int y, int w, int h, uint16_t c)
{
    for (int cx = 0; cx < w; cx++) {
        int colh = h * (w - cx) / w;
        if (colh < 1) colh = 1;
        ui_fill(x + cx, y + (h - colh) / 2, 1, colh, c);
    }
}

static void icon_pause(int x, int y, int w, int h, uint16_t c)
{
    int bw = w * 3 / 8;
    ui_fill(x, y, bw, h, c);
    ui_fill(x + w - bw, y, bw, h, c);
}

// small filled circle (knob)
static void dot(int cx, int cy, int r, uint16_t c)
{
    uint16_t *fb = lcd_get_active_buffer();
    // +r in the radius test fills the cardinal extents so small circles read as
    // round rather than blocky (≈ the (r+0.5)^2 mid-point rule).
    for (int y = -r; y <= r; y++)
        for (int x = -r; x <= r; x++)
            if (x * x + y * y <= r * r + r) {
                int px = cx + x, py = cy + y;
                if (px >= 0 && px < SCR_W && py >= 0 && py < SCR_H)
                    fb[py * SCR_W + px] = c;
            }
}

// hardware-like vertical volume pips
static void draw_vol_pips(int x, int y, int vol)
{
    uint16_t accent = curr_colors->sel_c;
    uint16_t bg = curr_colors->bg_c;
    uint16_t dim = ui_mix(curr_colors->dis_c, bg, 10);
    for (int i = 0; i < 9; i++) {
        int h = 2 + i; // height from 2 to 10
        int px = x + i * 3;
        int py = y + 10 - h; // bottom-aligned
        uint16_t c = (i < vol) ? accent : dim;
        ui_fill(px, py, 2, h, c);
    }
}

// language-neutral function icons
// Feather "volume-2": speaker body + cone + two sound arcs.
static void icon_speaker(int x, int y, uint16_t c)
{
    ui_fill(x, y + 3, 3, 4, c);                       // body
    for (int cx = 0; cx < 4; cx++) {                  // cone
        int hh = 2 + cx * 2;
        ui_fill(x + 3 + cx, y + 5 - hh / 2, 1, hh, c);
    }
    ui_px(x + 8, y + 2, c); ui_px(x + 9, y + 3, c);   // inner arc
    ui_px(x + 9, y + 4, c); ui_px(x + 9, y + 5, c);
    ui_px(x + 8, y + 6, c);
}

// Feather "skip-forward"/track: a filled triangle nudged by an end bar.
static void icon_track(int x, int y, uint16_t c)
{
    for (int i = 0; i < 6; i++) {                      // right triangle
        int hh = 9 - i; if (hh < 1) hh = 1;
        ui_fill(x + i, y + (9 - hh) / 2 + 1, 1, hh, c);
    }
    ui_fill(x + 7, y + 1, 2, 9, c);                    // end bar
}

static void icon_menu(int x, int y, uint16_t c)       // hamburger
{
    ui_fill(x, y + 1, 11, 2, c);
    ui_fill(x, y + 5, 11, 2, c);
    ui_fill(x, y + 9, 11, 2, c);
}

// folder icon centered in an sz×sz cell
static void icon_folder(int x, int y, int sz, uint16_t c)
{
    int w = sz - 4, h = sz - 12, ox = x + 2, oy = y + (sz - h) / 2 + 2;
    ui_fill(ox, oy - 3, w / 2, 3, c);                 // tab
    ui_fill(ox, oy, w, h, c);                         // body
    ui_px(ox + w / 2, oy - 3, c);
}

static void icon_shuffle(int x, int y, uint16_t c)
{
    for (int i = 0; i < 8; i++) { ui_px(x + 1 + i, y + 1 + i, c); ui_px(x + 1 + i, y + 8 - i, c); }
    ui_px(x + 7, y, c); ui_px(x + 9, y, c); ui_px(x + 9, y + 2, c);     // arrow tips
    ui_px(x + 7, y + 9, c); ui_px(x + 9, y + 9, c); ui_px(x + 9, y + 7, c);
}

static void icon_repeat(int x, int y, uint16_t c)
{
    ui_fill(x + 1, y + 1, 8, 1, c);                   // top
    ui_fill(x + 8, y + 1, 1, 6, c);                   // right
    ui_fill(x + 2, y + 7, 7, 1, c);                   // bottom
    ui_fill(x + 1, y + 3, 1, 4, c);                   // left
    ui_px(x + 2, y - 1, c); ui_px(x + 3, y, c); ui_px(x + 3, y + 2, c);  // arrowhead
}

// Copy `s` into `out`, truncating with a trailing ".." if it is wider than maxw.
static void ui_ellipsize(char *out, int cap, const char *s, int maxw)
{
    if (!s) { out[0] = '\0'; return; }
    if (i18n_get_text_width(s) <= maxw) {
        snprintf(out, cap, "%s", s);
        return;
    }
    int dotw = i18n_get_text_width("..");
    int budget = maxw - dotw;
    int o = 0;
    const unsigned char *p = (const unsigned char *)s;
    while (*p && o < cap - 4) {
        int n = (*p < 0x80) ? 1 : (*p & 0xE0) == 0xC0 ? 2 : (*p & 0xF0) == 0xE0 ? 3 : 4;
        char tmp[8];
        for (int i = 0; i < n; i++) tmp[i] = (char)p[i];
        tmp[n] = '\0';
        out[o] = '\0';
        char probe[256];
        snprintf(probe, sizeof(probe), "%s%s", out, tmp);
        if (i18n_get_text_width(probe) > budget) break;
        for (int i = 0; i < n; i++) out[o++] = (char)p[i];
        p += n;
    }
    out[o] = '\0';
    snprintf(out + o, cap - o, "..");
}

// --- LCD 7-segment time -----------------------------------------------------

// segment bitmask: a=0x01 b=0x02 c=0x04 d=0x08 e=0x10 f=0x20 g=0x40
static const uint8_t SEG_MAP[10] = {
    0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F
};

static void draw_7seg(int x, int y, int digit, uint16_t on, uint16_t off)
{
    const int t = 3, W = SEG_W, H = SEG_H;
    int vlen = (H - 3 * t) / 2;
    int midY = y + t + vlen;
    uint8_t m = (digit >= 0 && digit <= 9) ? SEG_MAP[digit] : 0;
    ui_fill(x + t,     y,         W - 2 * t, t,    (m & 0x01) ? on : off);  // a
    ui_fill(x + W - t, y + t,     t,         vlen, (m & 0x02) ? on : off);  // b
    ui_fill(x + W - t, midY + t,  t,         vlen, (m & 0x04) ? on : off);  // c
    ui_fill(x + t,     y + H - t, W - 2 * t, t,    (m & 0x08) ? on : off);  // d
    ui_fill(x,         midY + t,  t,         vlen, (m & 0x10) ? on : off);  // e
    ui_fill(x,         y + t,     t,         vlen, (m & 0x20) ? on : off);  // f
    ui_fill(x + t,     midY,      W - 2 * t, t,    (m & 0x40) ? on : off);  // g
}

// Render M:SS (minutes 0..99) as lit/unlit segments; returns the end x.
static int draw_lcd_time(int sec, uint16_t on, uint16_t off)
{
    if (sec < 0) sec = 0;
    int mm = sec / 60, ss = sec % 60;
    if (mm > 99) mm = 99;
    int x = SEG_X;
    if (mm >= 10) { draw_7seg(x, SEG_Y, mm / 10, on, off); x += SEG_W + 4; }
    draw_7seg(x, SEG_Y, mm % 10, on, off); x += SEG_W + 7;
    ui_fill(x, SEG_Y + 7, 3, 3, on); ui_fill(x, SEG_Y + 18, 3, 3, on); x += 3 + 7;  // colon
    draw_7seg(x, SEG_Y, ss / 10, on, off); x += SEG_W + 4;
    draw_7seg(x, SEG_Y, ss % 10, on, off); x += SEG_W;
    return x;
}

// --- spectrum analyzer (Goertzel over captured PCM) -------------------------

#define VIS_FS 48000                       // engine resamples mono to 48 kHz
#define VIS_N  256                          // analysis window (power of two)

static int16_t g_vis[VIS_N];
static int      g_vis_w;                    // ring write index (free-running)
static float    g_bar[VIS_BARS], g_peak[VIS_BARS], g_coeff[VIS_BARS];
static bool     g_vis_ready;

// Capture one mono sample for the analyzer (called from the audio feed loop).
void ui_vis_push(int16_t s) { g_vis[g_vis_w & (VIS_N - 1)] = s; g_vis_w++; }

static void vis_init(void)
{
    for (int i = 0; i < VIS_BARS; i++) {
        float frac = (VIS_BARS > 1) ? (float)i / (VIS_BARS - 1) : 0.0f;
        float f = 60.0f * powf(14000.0f / 60.0f, frac);     // log-spaced 60Hz..14kHz
        g_coeff[i] = 2.0f * cosf(2.0f * 3.14159265f * f / (float)VIS_FS);
        g_bar[i] = g_peak[i] = 0.0f;
    }
    g_vis_ready = true;
}

// One Goertzel pass per band over the latest VIS_N samples (when `active`),
// then bar gravity + slowly-falling peak caps — the classic analyzer feel.
static void vis_compute(bool active)
{
    if (!g_vis_ready) vis_init();
    int w = g_vis_w;
    for (int b = 0; b < VIS_BARS; b++) {
        float v = 0.0f;
        if (active) {
            float coeff = g_coeff[b], s1 = 0.0f, s2 = 0.0f;
            for (int n = 0; n < VIS_N; n++) {
                float x = (float)g_vis[(w - VIS_N + n) & (VIS_N - 1)];
                float s0 = x + coeff * s1 - s2;
                s2 = s1; s1 = s0;
            }
            float mag2 = s1 * s1 + s2 * s2 - coeff * s1 * s2;
            float mag = (mag2 > 0.0f) ? sqrtf(mag2) / (float)VIS_N : 0.0f;
            // log map with headroom so loud content sits near ~0.85 (not pegged)
            // and quiet detail still lifts off the floor.
            v = log10f(1.0f + mag * 0.5f) / log10f(1.0f + 30000.0f);
            if (v < 0.0f) v = 0.0f;
            if (v > 1.0f) v = 1.0f;
        }
        if (v > g_bar[b]) g_bar[b] = v; else g_bar[b] -= 0.07f;
        if (g_bar[b] < 0.0f) g_bar[b] = 0.0f;
        if (g_bar[b] > g_peak[b]) g_peak[b] = g_bar[b]; else g_peak[b] -= 0.025f;
        if (g_peak[b] < 0.0f) g_peak[b] = 0.0f;
    }
}

// Retro LED-VU analyzer: each bar is a stack of discrete LED segments (lit ones
// coloured by zone like a hardware meter, unlit ones a faint ghost), with a
// floating peak-hold LED on top.
#define VIS_SEG  4                          // LED segment height
#define VIS_GAP  1
static void draw_spectrum(uint16_t lcd_bg)
{
    const int STEP = VIS_SEG + VIS_GAP;
    int pitch = (SCR_W - 2 * VIS_X) / VIS_BARS;
    int bw = pitch - 4; if (bw < 3) bw = 3;
    int H = VIS_BASE - VIS_TOP;
    int rows = H / STEP;
    uint16_t lo   = curr_colors->sel_c;                     // green zone
    uint16_t mid  = ui_mix(lo, curr_colors->main_c, 9);     // amber zone
    uint16_t hi   = curr_colors->main_c;                    // hot zone
    uint16_t off  = ui_mix(lcd_bg, lo, 1);                  // unlit ghost LED
    uint16_t peak = ui_mix(curr_colors->main_c, lo, 2);

    ui_fill(VIS_X, VIS_TOP - 2, SCR_W - 2 * VIS_X, H + 4, lcd_bg);
    for (int b = 0; b < VIS_BARS; b++) {
        int x = VIS_X + b * pitch + 1;
        int lit = (int)(g_bar[b] * rows + 0.5f);
        int pk  = (int)(g_peak[b] * rows + 0.5f);
        for (int s = 0; s < rows; s++) {
            int yy = VIS_BASE - (s + 1) * STEP + VIS_GAP;
            uint16_t c;
            if (s == pk - 1 && pk > 0)      c = peak;        // peak-hold LED
            else if (s < lit) {
                int z = s * 100 / (rows > 1 ? rows - 1 : 1);
                c = (z < 55) ? lo : (z < 80) ? mid : hi;
            } else                          c = off;
            ui_fill(x, yy, bw, VIS_SEG, c);
        }
    }
}

// --- scrolling title marquee ------------------------------------------------

static char     g_marquee[256];     // "Artist - Title" for the LCD panel
static int      g_marquee_w;        // pixel width (set per track in static layer)
static uint32_t g_anim;             // frame counter (marquee scroll + analyzer)

static int utf8_len(const unsigned char *p)
{
    return (*p < 0x80) ? 1 : (*p & 0xE0) == 0xC0 ? 2 : (*p & 0xF0) == 0xE0 ? 3 : 4;
}

// Copy as many whole glyphs of `src` as fit within `maxw` pixels into `out`.
// The result is always <= maxw wide, so it can be drawn at a fixed x without
// ever running past the screen edge (the i18n renderer does not clip overlong
// lines, and its x_pos is unsigned — negative/overflowing x corrupts memory).
static void marquee_fit(char *out, int cap, const char *src, int maxw)
{
    int o = 0;
    const unsigned char *p = (const unsigned char *)src;
    while (*p && o < cap - 5) {
        int n = utf8_len(p);
        char probe[260];
        memcpy(probe, out, o); memcpy(probe + o, p, n); probe[o + n] = '\0';
        if (i18n_get_text_width(probe) > maxw) break;
        for (int i = 0; i < n; i++) out[o++] = (char)p[i];
        p += n;
    }
    out[o] = '\0';
}

// LED-sign marquee: when the title overflows the band, advance one glyph at a
// time through "TITLE    TITLE    " and show the window that fits. Safe by
// construction — text is always pre-fitted and drawn at a fixed x = VIS_X.
static void draw_marquee(uint16_t lcd_bg)
{
    uint16_t lit = ui_mix(curr_colors->sel_c, curr_colors->main_c, 6);
    int region = SCR_W - 2 * VIS_X;
    ui_fill(VIS_X, MARQUEE_Y - 1, region, 14, lcd_bg);

    if (g_marquee_w <= region) {
        int x = VIS_X + (region - g_marquee_w) / 2;
        ui_text(x, MARQUEE_Y, g_marquee_w + 2, g_marquee, lit, lcd_bg);
        return;
    }

    char period[300];
    snprintf(period, sizeof(period), "%s    ", g_marquee);     // 4-space gap
    int glyphs = 0;
    for (const unsigned char *p = (const unsigned char *)period; *p; p += utf8_len(p))
        glyphs++;
    if (glyphs < 1) glyphs = 1;

    int s = (int)((g_anim / 6) % (uint32_t)glyphs);            // ~1 glyph / 6 frames
    char dbl[600];
    snprintf(dbl, sizeof(dbl), "%s%s", period, period);
    const unsigned char *p = (const unsigned char *)dbl;
    for (int i = 0; i < s && *p; i++) p += utf8_len(p);

    char win[256];
    marquee_fit(win, sizeof(win), (const char *)p, region);
    ui_text(VIS_X, MARQUEE_Y, region, win, lit, lcd_bg);
}

// --- button-hint chips ------------------------------------------------------

enum { ICN_NONE = 0, ICN_PLAY, ICN_TRACK, ICN_SPEAKER, ICN_MENU };
typedef struct { const char *key; int icon; } chip_t;

static int chip_icon_w(int icon)
{
    if (icon == ICN_NONE) return 0;
    return 11;
}

static void chip_icon_draw(int icon, int x, int y, uint16_t c)
{
    switch (icon) {
        case ICN_PLAY:    icon_play(x, y + 1, 9, 10, c); break;
        case ICN_TRACK:   icon_track(x, y, c); break;
        case ICN_SPEAKER: icon_speaker(x, y + 1, c); break;
        case ICN_MENU:    icon_menu(x, y, c); break;
        default: break;
    }
}

// Draw a centered row of button hints. Each chip is the button label rendered
// as a little keycap (when kh>0) followed by the function icon, e.g. [Ⓐ]▶.
// kh==0 falls back to plain text (for the short list footer with no room).
static const int CHIP_GAP = 9;          // between chips

// draw a chip row starting at x0 (left-aligned). Returns the x past the last chip.
static int chip_row_at(int x, int y, const chip_t *h, int n, uint16_t keyc, uint16_t iconc, int kh)
{
    const int PADX = (kh > 0) ? 5 : 0;
    uint16_t bg = curr_colors->bg_c, accent = curr_colors->sel_c;
    uint16_t surface = ui_player_surface();
    uint16_t cap_fill = ui_mix(bg, accent, 3);
    uint16_t cap_brd  = ui_mix(accent, bg, 6);
    // center the 12px label vertically in the keycap; keep the corner radius
    // small relative to the height so short keycaps stay rectangular (not ovals).
    int cy = y - (kh > 0 ? (kh - FONT_H) / 2 : 0);
    int cr = kh >= 18 ? 4 : 3;
    for (int i = 0; i < n; i++) {
        if (i) x += CHIP_GAP;
        int tw = i18n_get_text_width(h[i].key);
        int kw = tw + 2 * PADX;
        if (kh > 0) {                       // keycap behind the label
            ui_fill(x, cy, kw, kh, cap_fill);
            round_corners(x, cy, kw, kh, cr, surface);
            ui_rrect(x, cy, kw, kh, cr, cap_brd);
        }
        ui_text_t(x + PADX, y, tw + 2, h[i].key, keyc);
        x += kw;
        int iw = chip_icon_w(h[i].icon);
        if (iw) { x += 4; chip_icon_draw(h[i].icon, x, y, iconc); x += iw; }
    }
    return x;
}

// The one and only bottom hint bar: a thin panel pinned to the screen bottom
// with a centered chip row. Shared by the list, the deck and the info/lyrics
// views so every screen's footer looks identical.
// The one bottom hint bar, identical on every screen: button-style keycaps
// left-aligned, and (when given) the track/position count on the right.
static void draw_footer(const chip_t *h, int n, const char *pos)
{
    uint16_t bg = curr_colors->bg_c, fg = curr_colors->main_c, accent = curr_colors->sel_c;
    int fy = HINT_DIV + (SCR_H - HINT_DIV - FONT_H) / 2;   // vertically centered
    ui_fill(0, HINT_DIV, SCR_W, SCR_H - HINT_DIV, ui_player_surface());
    ui_fill(0, HINT_DIV, SCR_W, 1, ui_mix(accent, bg, 4));
    chip_row_at(8, fy, h, n, ui_mix(fg, bg, 1), accent, 16);
    if (pos && pos[0]) {
        int pw = i18n_get_text_width(pos);
        ui_text_t(SCR_W - pw - 8, fy, pw + 2, pos, ui_mix(fg, bg, 7));
    }
}

// --- now-playing: the Winamp deck -------------------------------------------

// Deep, faintly accent-tinted "LCD glass".
static uint16_t ui_lcd_bg(void)
{
    uint16_t base = ui_mix(curr_colors->bg_c, curr_colors->sel_c, 1);
    return ui_dim(base, 2, 5);
}

static void blit_thumb(const uint16_t *art, int sz, int x, int y);

// Small album-art thumbnail for the deck — decoded once per track by the player
// (cheap, list-sized) and handed to us as a pointer into its static buffer.
static const uint16_t *g_deck_cover;
static int             g_deck_cover_sz;
static bool            g_deck_has_cover;

void ui_player_set_cover(const uint16_t *thumb, int sz, bool has)
{
    g_deck_cover = thumb; g_deck_cover_sz = sz; g_deck_has_cover = has;
}

// A little record (concentric grooves + centre label) — the no-cover stand-in.

/* ---- 几何小图标:这台机器的中文字体(DroidSansFallback)没有 ♥ ★ ♪ 等符号,
 * 直接写这些字符会画成空白(之前底部播放图标、收藏红星就是这样消失的)。
 * 所以心形/星标/音符全部改用圆·三角·多边形画出来。 */
static void icon_heart(int cx, int cy, int sz, uint16_t c)
{
    int r = (sz + 2) / 4;
    if (r < 2) r = 2;
    int top = cy - r;
    sh_disc_aa(cx - r + 1, top, r, c);
    sh_disc_aa(cx + r - 1, top, r, c);
    int h = 2 * r + 1;
    for (int j = 0; j < h; j++) {
        int half = (h - 1 - j) * (2 * r - 1) / (h - 1);
        ui_fill(cx - half, top + j, half * 2 + 1, 1, c);
    }
}

static void icon_star(int cx, int cy, int r, uint16_t c)
{
    float px[10], py[10];
    for (int i = 0; i < 10; i++) {
        float ang = -1.5707963f + (float)i * 0.62831853f;   /* -90° + i*36° */
        float rr = (i & 1) ? (float)r * 0.42f : (float)r;
        px[i] = (float)cx + cosf(ang) * rr;
        py[i] = (float)cy + sinf(ang) * rr;
    }
    for (int y = cy - r; y <= cy + r; y++) {
        float xs[10]; int n = 0;
        for (int i = 0; i < 10; i++) {
            int j = (i + 1) % 10;
            float y1 = py[i], y2 = py[j];
            if ((y1 <= (float)y && y2 > (float)y) || (y2 <= (float)y && y1 > (float)y)) {
                float t = ((float)y - y1) / (y2 - y1);
                xs[n++] = px[i] + t * (px[j] - px[i]);
            }
        }
        for (int a = 1; a < n; a++) { float v = xs[a]; int b = a - 1; while (b >= 0 && xs[b] > v) { xs[b + 1] = xs[b]; b--; } xs[b + 1] = v; }
        for (int k = 0; k + 1 < n; k += 2) {
            int x0 = (int)(xs[k] + 0.5f), x1 = (int)(xs[k + 1] + 0.5f);
            if (x1 >= x0) ui_fill(x0, y, x1 - x0 + 1, 1, c);
        }
    }
}

static void icon_note(int cx, int cy, uint16_t c)
{
    sh_disc_aa(cx - 2, cy + 3, 2, c);     /* 符头 */
    ui_fill(cx, cy - 5, 2, 8, c);         /* 符干 */
    ui_fill(cx + 1, cy - 5, 4, 2, c);     /* 符尾 */
}

static void draw_disc(int cx, int cy, int r, uint16_t accent, uint16_t bg)
{
    uint16_t slate  = ui_mix(bg, accent, 2);
    uint16_t groove = ui_mix(bg, accent, 5);
    sh_disc_aa(cx, cy, r,            slate);     /* 唱片主体(大→小叠出来,AA 圆) */
    sh_disc_aa(cx, cy, r * 86 / 100, groove);
    sh_disc_aa(cx, cy, r * 84 / 100, slate);
    sh_disc_aa(cx, cy, r * 68 / 100, groove);
    sh_disc_aa(cx, cy, r * 66 / 100, slate);
    sh_disc_aa(cx, cy, r * 50 / 100, groove);
    sh_disc_aa(cx, cy, r * 48 / 100, slate);
    sh_disc_aa(cx, cy, r * 34 / 100, accent);   /* bright centre label */
    icon_note(cx, cy, bg);
}

// Album art (or the record stand-in), rounded + thin-framed, in the LCD panel.
/* 四角双线性插值(RGB565 分量各自插),wx/wy 是 0..den 的小数权重 */
static uint16_t blit_lerp565(uint16_t a, uint16_t b, uint16_t c, uint16_t d, int wx, int wy, int den)
{
    int ar = (a >> 11) & 0x1F, ag = (a >> 5) & 0x3F, ab = a & 0x1F;
    int br = (b >> 11) & 0x1F, bg = (b >> 5) & 0x3F, bb = b & 0x1F;
    int cr = (c >> 11) & 0x1F, cg = (c >> 5) & 0x3F, cb = c & 0x1F;
    int dr = (d >> 11) & 0x1F, dg = (d >> 5) & 0x3F, db = d & 0x1F;
    int iw = den * den;
    int r = (ar * (den - wx) * (den - wy) + br * wx * (den - wy) + cr * (den - wx) * wy + dr * wx * wy) / iw;
    int g = (ag * (den - wx) * (den - wy) + bg * wx * (den - wy) + cg * (den - wx) * wy + dg * wx * wy) / iw;
    int b2 = (ab * (den - wx) * (den - wy) + bb * wx * (den - wy) + cb * (den - wx) * wy + db * wx * wy) / iw;
    return (uint16_t)((r << 11) | (g << 5) | b2);
}

/* 缩略图贴图:源尺寸 src_sz,目标框 dst_sz。
 * 放大(回退的小图贴进 76 框)用双线性,不再是一块一块的像素格;
 * 等大/缩小时就是直接取样(w=0 且步长≥1,退化为原行为)。 */
static void blit_thumb_s(const uint16_t *art, int src_sz, int dst_sz, int x, int y)
{
    uint16_t *fb = lcd_get_active_buffer();
    if (!art || src_sz < 2 || dst_sz < 1) return;
    int den = (dst_sz > 1) ? (dst_sz - 1) : 1;
    for (int j = 0; j < dst_sz; j++) {
        int dy = y + j; if (dy < 0 || dy >= SCR_H) continue;
        int fy = j * (src_sz - 1);
        int y0 = fy / den, wy = fy % den;
        if (y0 >= src_sz) { y0 = src_sz - 1; wy = 0; }
        int y1 = (y0 + 1 < src_sz) ? y0 + 1 : y0;
        for (int i = 0; i < dst_sz; i++) {
            int dx = x + i; if (dx < 0 || dx >= SCR_W) continue;
            int fx = i * (src_sz - 1);
            int x0 = fx / den, wx = fx % den;
            if (x0 >= src_sz) { x0 = src_sz - 1; wx = 0; }
            int x1 = (x0 + 1 < src_sz) ? x0 + 1 : x0;
            const uint16_t *r0 = art + (size_t)y0 * src_sz, *r1 = art + (size_t)y1 * src_sz;
            fb[dy * SCR_W + dx] = blit_lerp565(r0[x0], r0[x1], r1[x0], r1[x1], wx, wy, den);
        }
    }
}

static void draw_deck_cover(uint16_t lcd_bg)
{
    uint16_t accent = curr_colors->sel_c;
    int x = COVER_X, y = COVER_Y, s = COVER_SZ;
    if (g_deck_has_cover && g_deck_cover && g_deck_cover_sz > 0) {
        ui_fill(x, y, s, s, ui_mix(lcd_bg, accent, 1));
        blit_thumb_s(g_deck_cover, g_deck_cover_sz, s, x, y);
    } else {
        ui_fill(x, y, s, s, ui_mix(lcd_bg, accent, 1));
        draw_disc(x + s / 2, y + s / 2, s / 2 - 2, accent, lcd_bg);
    }
    round_corners(x, y, s, s, 6, lcd_bg);
    ui_rrect(x, y, s, s, 6, ui_mix(accent, lcd_bg, 6));
}

// Battery level [0..100] + charging flag — provided by the firmware (main_music)
// or the host preview, so this rendering layer stays free of hardware headers.
// 顶栏由 gw_shell 的 sh_titlebar 画(单层:页名 + 时间 + 电量);启动器那条
// "Retro Game & Watch" chrome 不再画了。
static void draw_player_hints(const player_state_t *ps);

// Static layer: drawn once per track into BOTH framebuffers. The album-art
// thumbnail is supplied separately via ui_player_set_cover().
/* 播放页按键提示已改为运行时拼(要跟着语言变),见 ui_player_dynamic。 */

void ui_player_static(const player_state_t *ps)
{
    draw_vbg();

    /* H700:封面下方衬一块 highlight@15% 圆角底(radius 约 10) */
    uint16_t tile = ui_mix(MT.bg, MT.accent, 2);
    sh_rrect(COVER_X - 2, COVER_Y - 2, COVER_SZ + 4, COVER_SZ + 4, 8, tile);
    draw_deck_cover(tile);

    /* 按键提示已并入顶栏(由“按键提示”开关控制),底部不再单独一行 */
    sh_navbar(SH_PAGE_PLAYER);
}

// The deck animates continuously while playing — there is no separate "spin".
bool ui_player_has_spin(void) { return true; }

// 当前歌词三行由 main_music 推过来(上一行 / 当前行 / 下一行)
static const char *g_ly_prev, *g_ly_cur, *g_ly_next;

void ui_player_set_lyric(const char *prev, const char *cur, const char *next)
{
    g_ly_prev = prev; g_ly_cur = cur; g_ly_next = next;
}

/* 当前歌词行不再放大(1.5 倍最近邻放大后笔画发粗、中文难认),回到普通 12px + 强调色 */

/* H700 底部五格按钮条:模式 / 上一首 / 播放(圆钮) / 下一首 / 红心。
 * ink/inkOff 由调用方给:播放页用主题的文字色,全屏(直接叠封面上)用主题亮色;
 * sh != 0 时每个元素先画一份 1px 偏移阴影(全屏无遮罩,靠阴影辨认)。 */
static void draw_button_bar(const player_state_t *ps, int cy, uint16_t ink, uint16_t inkOff, uint16_t sh)
{
    const int x0 = 10, x1 = SCR_W - 10;
    int step = (x1 - x0) / 5;
    for (int i = 0; i < 5; i++) {
        int cx = x0 + step * i + step / 2;
        if (i == 0) {                       /* 播放模式:图标(随机 / 循环 / 单曲 / 关),不再是文字 */
            if (ps->shuffle) {              /* 随机:交叉箭头 */
                if (sh) icon_shuffle(cx - 4, cy - 4, sh);
                icon_shuffle(cx - 5, cy - 5, MT.accent);
            } else if (ps->repeat == REPEAT_OFF) {   /* 不循环:循环图标调暗 */
                if (sh) icon_repeat(cx - 5, cy - 3, sh);
                icon_repeat(cx - 6, cy - 4, inkOff);
            } else {                        /* 列表循环 / 单曲循环:循环箭头(+ 单曲右下角标 1) */
                if (sh) icon_repeat(cx - 5, cy - 3, sh);
                icon_repeat(cx - 6, cy - 4, MT.accent);
                if (ps->repeat == REPEAT_ONE)
                    ui_text_t(cx + 4, cy - 2, 10, "1", MT.accent);
            }
        } else if (i == 1) {                /* 上一首:两个左三角(AA) */
            if (sh) { sh_tri_aa(cx, cy + 1, 8, 5, -1, sh); sh_tri_aa(cx + 8, cy + 1, 8, 5, -1, sh); }
            sh_tri_aa(cx - 1, cy, 8, 5, -1, ink);
            sh_tri_aa(cx + 7, cy, 8, 5, -1, ink);
        } else if (i == 2) {                /* 播放/暂停 圆钮(AA 圆):显示“按 A 会发生什么” */
            if (sh) sh_disc_aa(cx + 1, cy + 1, 12, sh);
            sh_disc_aa(cx, cy, 12, MT.accent);
            if (ps->paused) {
                sh_tri_aa(cx - 3, cy, 9, 6, +1, MT.bg);   /* 暂停中 → ▶(用主题底色,黑金皮肤上是深字压金底) */
            } else {
                ui_fill(cx - 4, cy - 6, 3, 12, MT.bg);    /* 播放中 → ❚❚ */
                ui_fill(cx + 1, cy - 6, 3, 12, MT.bg);
            }
        } else if (i == 3) {                /* 下一首:两个右三角(AA) */
            if (sh) { sh_tri_aa(cx - 6, cy + 1, 8, 5, +1, sh); sh_tri_aa(cx + 2, cy + 1, 8, 5, +1, sh); }
            sh_tri_aa(cx - 7, cy, 8, 5, +1, ink);
            sh_tri_aa(cx + 1, cy, 8, 5, +1, ink);
        } else {                            /* 红心(几何图形画;字体里没有 ♥) */
            if (sh) icon_heart(cx + 1, cy + 1, 14, sh);
            icon_heart(cx, cy, 14, ps->favorite ? MT.heart : inkOff);
        }
    }
}

// Dynamic layer: 信息列 + 状态图标 + 当前歌词 + 进度条/时间。
void ui_player_dynamic(const player_state_t *ps)
{
    uint16_t bg = curr_colors->bg_c, main_c = curr_colors->main_c;
    uint16_t accent = curr_colors->sel_c, dim = curr_colors->dis_c;
    uint16_t panel = ui_mix(bg, MT.panel, 150);
    uint16_t soft = MT.text_sub;
    char buf[256];
    bool scrubbing = ps->scrub >= 0.0f;

    g_anim++;

    // 顶栏:提示开→页名+提示;提示关→页名+时间+电量(不再显示曲序计数)
    /* 提示文案运行时拼(SELECT=全屏;MENU=菜单) */
    {
        const char *ph[] = {
            "A", rgn_tr("\xE6\x9A\x82\xE5\x81\x9C"),              /* 暂停 */
            "B", rgn_tr("\xE8\xBF\x94\xE5\x9B\x9E"),              /* 返回 */
            "\xE2\x96\xB2\xE2\x96\xBC", rgn_tr("\xE9\x9F\xB3\xE9\x87\x8F"),   /* ▲▼ 音量 */
            "START", rgn_tr("\xE8\x8F\x9C\xE5\x8D\x95"),       /* 菜单(START 键) */
            "SELECT", rgn_tr("\xE5\x85\xA8\xE5\xB1\x8F"),       /* 全屏 */
            "PWR", rgn_tr("\xE9\x94\x81\xE5\xB1\x8F"),            /* 锁屏 */
        };
        sh_titlebar(rgn_tr("\xE6\x92\xAD\xE6\x94\xBE"), ph, 6);   /* 播放 */
    }

    float frac = scrubbing ? ps->scrub
               : (ps->total > 0 ? (float)ps->sec / (float)ps->total : 0.0f);
    if (frac < 0) frac = 0;
    if (frac > 1) frac = 1;

    // ---- 右侧信息列(标题 / “歌手 - 专辑” / 三行歌词)----
    ui_fill(TXT_X - 2, 34, SCR_W - TXT_X - 4, 96, bg);
    {
        /* 行高用实测字体高度(不是 GW 假设的 12px):歌词三行 + 标题/歌手都靠它排,
         * 否则字体比 12px 高时几行会叠在一起。 */
        int fh = rgn_font_height();
        int y_title = 34;
        int y_artist = y_title + fh;
        int y_l0 = y_artist + fh + 2;              /* 歌词上一行 */
        const char *t = (ps->title && ps->title[0]) ? ps->title : "(no title)";
        ui_ellipsize(buf, sizeof(buf), t, TXT_W);
        ui_text_t(TXT_X, y_title, TXT_W, buf, main_c);
        char sb[128];
        snprintf(sb, sizeof(sb), "%s%s%s",
                 (ps->artist && ps->artist[0]) ? ps->artist : "",
                 (ps->album && ps->album[0]) ? " - " : "",
                 (ps->album && ps->album[0]) ? ps->album : "");
        if (sb[0]) {
            ui_ellipsize(buf, sizeof(buf), sb, TXT_W);
            ui_text_t(TXT_X, y_artist, TXT_W, buf, soft);
        }
        int colcx = TXT_X + TXT_W / 2;
        if (g_ly_prev && g_ly_prev[0]) {
            ui_ellipsize(buf, sizeof(buf), g_ly_prev, TXT_W);
            int w = i18n_get_text_width(buf);
            ui_text_t(colcx - w / 2, y_l0, w + 2, buf, MT.text_sub);
        }
        if (g_ly_cur && g_ly_cur[0]) {
            ui_ellipsize(buf, sizeof(buf), g_ly_cur, TXT_W);
            int w = i18n_get_text_width(buf);
            ui_text_t(colcx - w / 2, y_l0 + fh, w + 2, buf, accent);
        }
        if (g_ly_next && g_ly_next[0]) {
            ui_ellipsize(buf, sizeof(buf), g_ly_next, TXT_W);
            int w = i18n_get_text_width(buf);
            ui_text_t(colcx - w / 2, y_l0 + 2 * fh, w + 2, buf, MT.text_sub);
        }
    }

    // ---- 进度条(H700 _thin_slider):全宽 2px 轨 + 强调色进度 + 圆滑块 ----
    int gw = SCR_W - 20;
    int fillw = (int)(frac * gw);
    /* 清屏区必须盖住抗锯齿滑块的下缘(中心 139 + 半径 5 = 到 144),
     * 否则滑块每往右走一格就在下面留一段,连成一条拖尾横线。 */
    ui_fill(0, 130, SCR_W, 16, bg);
    ui_fill(10, 138, gw, 2, MT.bar_bg);
    ui_fill(10, 138, fillw, 2, gw_mix(MT.bg, accent, 115, 255));
    float fk = 10 + fillw; int kx = (int)fk, ky = 139;
    sh_disc_aa(kx, ky, 5, accent);
    // ---- 时间行:左已播 / 中 曲序 / 右总时长 ----
    ui_fill(0, 146, SCR_W, 14, bg);
    int shown = scrubbing ? (int)(frac * ps->total) : ps->sec;
    {
        char tb[16];
        snprintf(tb, sizeof(tb), "%d:%02d", shown / 60, shown % 60);
        ui_text_t(10, 147, 50, tb, MT.text_sub);
        if (!GSET.simplified) {                 /* 简化显示:隐藏中间曲序计数(H700 同义) */
            snprintf(tb, sizeof(tb), "%d/%d", ps->track_index + 1, ps->track_count);
            int mw = i18n_get_text_width(tb);
            ui_text_t((SCR_W - mw) / 2, 147, mw + 2, tb, MT.text_sub);
        }
        snprintf(tb, sizeof(tb), "%d:%02d", ps->total / 60, ps->total % 60);
        int tw = i18n_get_text_width(tb);
        ui_text_t(SCR_W - tw - 10, 147, tw + 2, tb, MT.text_sub);
    }

    // ---- 底部五格按钮条 ----
    ui_fill(0, 162, SCR_W, 50, bg);
    draw_button_bar(ps, 188, MT.fg, MT.text_sub, 0);

    (void)panel; (void)scrubbing; (void)dim; (void)ky;
}

// ---------------------------------------------------------------------------
// 全屏播放(照 H700 render_full:封面铺满 / 歌词层;控件几秒不动自动收起)
// ---------------------------------------------------------------------------

static const uint16_t *g_full_cover;
static int  g_full_cover_sz;
static bool g_full_cover_has;

void ui_full_set_cover(const uint16_t *art, int sz, bool has)
{
    g_full_cover = art; g_full_cover_sz = sz; g_full_cover_has = has;
}

/* 无封面歌词层底:深色(wash)竖渐变,顶部掺一点主题强调色 */
static void full_gradient(uint16_t wash)
{
    uint16_t top = gw_mix(wash, MT.accent, 14, 100), bot = wash;
    uint16_t *fb = lcd_get_active_buffer();
    for (int y = 0; y < SCR_H; y++) {
        uint16_t c = gw_mix(top, bot, y * 255 / (SCR_H - 1), 255);
        uint16_t *row = fb + y * SCR_W;
        for (int x = 0; x < SCR_W; x++) row[x] = c;
    }
}

/* 全屏文字:无遮罩,靠 1px 四向描边阴影在任意封面上保持可读(先画阴影再画本体) */
static void full_text(int x, int y, const char *t, uint16_t fg, uint16_t sh)
{
    int w = i18n_get_text_width(t);
    ui_text_t(x + 1, y,     w + 2, t, sh);
    ui_text_t(x - 1, y,     w + 2, t, sh);
    ui_text_t(x,     y + 1, w + 2, t, sh);
    ui_text_t(x,     y - 1, w + 2, t, sh);
    ui_text_t(x,     y,     w + 2, t, fg);
}

static void full_text_center(int y, const char *t, uint16_t fg, uint16_t sh)
{
    int w = i18n_get_text_width(t);
    full_text((SCR_W - w) / 2, y, t, fg, sh);
}

/* 大字号居中一行(sh=描边阴影色;bold=双推 1px 伪粗体) */
static void big_text_center(int y, const char *t, uint16_t fg, uint16_t sh, int bold)
{
    int w = rgn_big_text_width(t);
    int x = (SCR_W - w) / 2; if (x < 6) x = 6;
    rgn_draw_text_big((uint16_t)(x + 1), (uint16_t)y,     (uint16_t)(SCR_W - 8), t, sh, 1);
    rgn_draw_text_big((uint16_t)(x - 1), (uint16_t)y,     (uint16_t)(SCR_W - 8), t, sh, 1);
    rgn_draw_text_big((uint16_t)x,       (uint16_t)(y + 1), (uint16_t)(SCR_W - 8), t, sh, 1);
    rgn_draw_text_big((uint16_t)x,       (uint16_t)(y - 1), (uint16_t)(SCR_W - 8), t, sh, 1);
    rgn_draw_text_big((uint16_t)x,       (uint16_t)y,     (uint16_t)(SCR_W - 8), t, fg, 1);
    if (bold)
        rgn_draw_text_big((uint16_t)(x + 1), (uint16_t)y, (uint16_t)(SCR_W - 8), t, fg, 1);
}

/* 铺满整屏的封面:尺寸正好 240 就直接拷贝(全屏会反复重画,别每帧走双线性插值) */
static void full_cover_fill(void)
{
    uint16_t *fb = lcd_get_active_buffer();
    if (g_full_cover_sz == SCR_W)
        memcpy(fb, g_full_cover, (size_t)SCR_W * SCR_H * sizeof(uint16_t));
    else
        blit_thumb_s(g_full_cover, g_full_cover_sz, SCR_W, 0, 0);
}

/* 半透明圆角面板(全屏底部控件底框):逐行按圆角收边,该区域保留 keep% 原像素、其余换成 c。
 * 用户 2026-12-26:控件显示时底部要像 H700 那样有一块底框,好看一点(收起时整块撤掉,画面还是纯封面)。 */
static void full_panel(int x, int y, int w, int h, int rad, uint16_t c, int keep)
{
    uint16_t *fb = lcd_get_active_buffer();
    for (int j = 0; j < h; j++) {
        int inset = 0;
        int dist = (j < rad) ? j : (j >= h - rad ? h - 1 - j : rad);
        if (dist < rad) {
            int dy = rad - dist;
            int in = rad - (int)sqrtf((float)(rad * rad - dy * dy + dy));
            if (in < 0) in = 0;
            inset = in;
        }
        int yy = y + j; if (yy < 0 || yy >= SCR_H) continue;
        for (int i = inset; i < w - inset; i++) {
            int xx = x + i; if (xx < 0 || xx >= SCR_W) continue;
            fb[yy * SCR_W + xx] = gw_mix(fb[yy * SCR_W + xx], c, keep, 100);
        }
    }
}

/* 全屏播放(不加任何色罩:用户要“就看封面”;文字/图标靠 1px 描边阴影保可读):
 *   full_lyrics    1=歌词层 0=封面图
 *   chrome_hidden  1=沉浸(只留封面/歌词);0=带顶部状态行 + 底部歌名/进度/按钮
 *   active         当前歌词行下标(-1 = 前奏/无) */
void ui_full_draw(const player_state_t *ps, const lyrics_t *ly, int full_lyrics,
                  int chrome_hidden, int active)
{
    char buf[256];
    /* 文字/描边取主题里的一亮一暗:
     * 浅色皮肤 → 亮字=背景色(纸色 c_hi)、描边=文字色(深 c_wash);深色皮肤反之 */
    uint16_t c_wash = MT.is_dark ? MT.bg : MT.fg;
    uint16_t c_hi   = MT.is_dark ? MT.fg : MT.bg;
    uint16_t c_lo   = gw_mix(c_hi, c_wash, 62, 100);
    uint16_t c_cur  = MT.accent, c_dim = c_lo, c_main = c_hi;

    if (full_lyrics) {
        if (g_full_cover_has && g_full_cover && g_full_cover_sz > 0) {
            full_cover_fill();                          /* 原图铺满，不罩任何颜色 */
        } else {
            full_gradient(c_wash);
            int side = chrome_hidden ? 224 : 130;
            int cyc  = chrome_hidden ? SCR_H / 2 : 76;
            draw_disc(SCR_W / 2, cyc, side / 2, MT.accent, c_wash);
        }

        int fh = rgn_big_font_height();
        int cy = chrome_hidden ? SCR_H - 42 : 78;      /* 当前行中心 y */
        if (!ly || ly->n == 0) {
            big_text_center(cy - fh / 2, rgn_tr("\xE6\x9A\x82\xE6\x97\xA0\xE6\xAD\x8C\xE8\xAF\x8D"), c_dim, c_wash, 0);
        } else if (!ly->synced) {
            ui_ellipsize(buf, sizeof buf, ly->line[0] ? ly->line[0] : "", SCR_W - 16);
            big_text_center(cy - fh - 8, buf, c_dim, c_wash, 0);
            if (ly->n > 1 && ly->line[1]) {
                ui_ellipsize(buf, sizeof buf, ly->line[1], SCR_W - 16);
                big_text_center(cy - 4, buf, c_cur, c_wash, 1);
            }
        } else if (active < 0) {
            ui_ellipsize(buf, sizeof buf, ly->line[0] ? ly->line[0] : "", SCR_W - 16);
            big_text_center(cy - fh / 2, buf, c_dim, c_wash, 0);
        } else {
            if (chrome_hidden) {
                ui_ellipsize(buf, sizeof buf, ly->line[active], SCR_W - 16);
                big_text_center(cy - fh / 2, buf, c_cur, c_wash, 1);
                if (active + 1 < ly->n && ly->line[active + 1]) {
                    ui_ellipsize(buf, sizeof buf, ly->line[active + 1], SCR_W - 16);
                    full_text_center(cy + fh / 2 + 4, buf, c_dim, c_wash);
                }
            } else {
                if (active > 0 && ly->line[active - 1]) {
                    ui_ellipsize(buf, sizeof buf, ly->line[active - 1], SCR_W - 16);
                    big_text_center(cy - (fh + 4) - fh / 2, buf, c_dim, c_wash, 0);
                }
                ui_ellipsize(buf, sizeof buf, ly->line[active], SCR_W - 16);
                big_text_center(cy - fh / 2, buf, c_cur, c_wash, 1);
                if (active + 1 < ly->n && ly->line[active + 1]) {
                    ui_ellipsize(buf, sizeof buf, ly->line[active + 1], SCR_W - 16);
                    big_text_center(cy + (fh + 4) - fh / 2, buf, c_dim, c_wash, 0);
                }
            }
        }
    } else {
        if (g_full_cover_has && g_full_cover && g_full_cover_sz > 0) {
            full_cover_fill();
        } else {
            ui_fill(0, 0, SCR_W, SCR_H, c_wash);
            int side = chrome_hidden ? 224 : 150;
            int cyc  = chrome_hidden ? SCR_H / 2 : 84;
            draw_disc(SCR_W / 2, cyc, side / 2, MT.accent, c_wash);
        }
    }

    if (chrome_hidden) return;

    /* ---- 控件显示时:底部控件区垫一块圆角半透明底框(收起时整块撤掉,画面还是纯封面) ---- */
    full_panel(8, 131, SCR_W - 16, 101, 12, c_wash, 28);

    /* ---- 顶部状态行(无底遮罩,靠描边) ---- */
    {
        char hdr[64];
        snprintf(hdr, sizeof hdr, rgn_tr("\xE5\x85\xA8\xE5\xB1\x8F \xC2\xB7 %s"),
                 rgn_tr(full_lyrics ? "\xE6\xAD\x8C\xE8\xAF\x8D\xE5\xB1\x82" : "\xE5\xB0\x81\xE9\x9D\xA2\xE5\x9B\xBE"));
        full_text(6, 1, hdr, c_hi, c_wash);
        const char *rt = rgn_tr("B \xE9\x80\x80\xE5\x87\xBA  START \xE5\x88\x87\xE6\x8D\xA2");
        int rw = i18n_get_text_width(rt);
        full_text(SCR_W - rw - 6, 1, rt, c_hi, c_wash);
    }

    /* ---- 歌名 / 进度 / 按钮(不铺底部遮罩,直接叠在封面上) ---- */
    ui_ellipsize(buf, sizeof buf, (ps->title && ps->title[0]) ? ps->title : "", SCR_W - 24);
    {
        int tw = i18n_get_text_width(buf);
        int tx = (SCR_W - tw) / 2; if (tx < 4) tx = 4;
        ui_text_t(tx + 1, 136, tw + 2, buf, c_wash);      /* 描边 */
        ui_text_t(tx - 1, 136, tw + 2, buf, c_wash);
        ui_text_t(tx, 137, tw + 2, buf, c_wash);
        ui_text_t(tx, 135, tw + 2, buf, c_wash);
        ui_text_t(tx, 136, tw + 2, buf, c_main);
        ui_text_t(tx + 1, 136, tw + 2, buf, c_main);      /* 伪粗体 */
    }
    if (ps->artist && ps->artist[0]) {
        ui_ellipsize(buf, sizeof buf, ps->artist, SCR_W - 24);
        full_text_center(152, buf, c_dim, c_wash);
    }

    {
        float frac = (ps->scrub >= 0.0f) ? ps->scrub
                   : (ps->total > 0 ? (float)ps->sec / (float)ps->total : 0.0f);
        if (frac < 0) frac = 0;
        if (frac > 1) frac = 1;
        int x0 = 24, x1 = SCR_W - 24;
        int px = x0 + (int)((x1 - x0) * frac);
        ui_fill(x0, 175, x1 - x0, 2, c_wash);                  /* 轨道阴影 */
        ui_fill(x0, 174, x1 - x0, 2, gw_mix(c_hi, c_wash, 45, 100));
        if (px > x0) ui_fill(x0, 174, px - x0, 2, MT.accent);
        sh_disc_aa(px + 1, 176, 4, c_wash);                    /* 圆钮阴影 */
        sh_disc_aa(px, 175, 4, c_hi);
    }

    {
        char tb[16];
        int shown = (ps->scrub >= 0.0f) ? (int)(ps->scrub * ps->total) : ps->sec;
        snprintf(tb, sizeof tb, "%d:%02d", shown / 60, shown % 60);
        full_text(24, 182, tb, c_dim, c_wash);
        if (!GSET.simplified) {
            snprintf(tb, sizeof tb, "%d/%d", ps->track_index + 1, ps->track_count);
            int mw = i18n_get_text_width(tb);
            full_text((SCR_W - mw) / 2, 182, tb, c_dim, c_wash);
        }
        snprintf(tb, sizeof tb, "%d:%02d", ps->total / 60, ps->total % 60);
        int tw = i18n_get_text_width(tb);
        full_text(SCR_W - tw - 24, 182, tb, c_dim, c_wash);
    }

    draw_button_bar(ps, 213, c_hi, c_lo, c_wash);   /* 亮色图标 + 描边阴影 */
}

static void draw_player_hints(const player_state_t *ps)
{
    // each key shows what it does via its function icon; arrows are spaced so
    // they don't read as one cramped glyph.
    static const chip_t chips[] = {
        { "A", ICN_PLAY },                              // play / pause
        { "L R", ICN_TRACK },                           // L/R 双击:prev / next track
        { "\xE2\x96\xB2 \xE2\x96\xBC", ICN_SPEAKER },   // ▲ ▼  volume
        { "SEL", ICN_MENU },                            // options menu
        { "B", ICN_NONE },                              // exit
    };
    (void)ps;   // deck footer is full with the hint keys; no room for the count
    draw_footer(chips, 5, NULL);
}

// --- browser list -----------------------------------------------------------

static void blit_thumb(const uint16_t *art, int sz, int x, int y)
{
    uint16_t *fb = lcd_get_active_buffer();
    for (int j = 0; j < sz; j++) {
        int dy = y + j; if (dy < 0 || dy >= SCR_H) continue;
        for (int i = 0; i < sz; i++) {
            int dx = x + i; if (dx < 0 || dx >= SCR_W) continue;
            fb[dy * SCR_W + dx] = art[j * sz + i];
        }
    }
}

void ui_list_draw(const list_view_t *v, void (*item_at)(int i, list_item_t *out))
{
    uint16_t bg = curr_colors->bg_c, fg = curr_colors->main_c;
    uint16_t accent = curr_colors->sel_c, dim = curr_colors->dis_c;
    uint16_t soft = MT.text_sub;
    const int H = LIST_HEADER_H, HB = LIST_HEADER_H + LIST_BANNER_H, RH = v->row_h, TH = 34;
    bool has_bar = v->count > v->visible_rows;
    int right = SCR_W - (has_bar ? 8 : 4);                      // content right edge
    const int RPAD = 10;     // keep text/time clear of the rounded pill border

    ui_fill(0, 0, SCR_W, SCR_H, bg);

    // top bar: the shared system chrome ONLY (logo + clock + battery) — never a
    // title, so it can't crowd the wide G&W logo. The section name lives in a
    // banner just below it, exactly like the launcher's header.
    char buf[256];
    const char *hints[] = {
        "A", rgn_tr("\xE8\xBF\x9B\xE5\x85\xA5"),        /* 进入 */
        "B", rgn_tr("\xE8\xBF\x94\xE5\x9B\x9E"),        /* 返回 */
        "L R", rgn_tr("\xE5\x88\x87\xE9\xA1\xB5"),      /* 切页 */
        "START", rgn_tr("\xE8\x8F\x9C\xE5\x8D\x95"),   /* 菜单 */
    };
    sh_titlebar(v->header, hints, 4);      /* 顶栏:提示开→页名+提示;关→页名+时间+电量 */

    if (v->count == 0) {
        const char *hint = (v->empty_hint && v->empty_hint[0]) ? v->empty_hint
                                                               : "(empty)";
        ui_text_center_t(HB + 28, hint, fg);
        if (v->empty_sub && v->empty_sub[0]) {
            ui_ellipsize(buf, sizeof(buf), v->empty_sub, SCR_W - 16);
            ui_text_center_t(HB + 28 + 22, buf, soft);
        }
    }

    for (int r = 0; r < v->visible_rows; r++) {
        int idx = v->scroll + r;
        if (idx >= v->count) break;
        list_item_t it; memset(&it, 0, sizeof(it));
        item_at(idx, &it);

        int y = HB + r * RH;
        bool sel = (idx == v->cursor);
        const int PAD = 6, GAP = 4, BODY_H = RH - GAP;
        uint16_t rbg = sel ? ui_mix(bg, accent, 2) : bg;      /* 选中:accent 约 12% */
        uint16_t txt = fg;
        uint16_t sub = MT.text_sub;

        ui_fill(0, y, SCR_W, RH, bg);
        if (sel) {
            /* H700 选中态:圆角块 + 左侧 4px 竖条(上下各缩 5) */
            ui_fill(PAD, y + GAP / 2, SCR_W - 2 * PAD, BODY_H, rbg);
            round_corners(PAD, y + GAP / 2, SCR_W - 2 * PAD, BODY_H, 6, bg);
            ui_fill(PAD + 1, y + GAP / 2 + 5, 3, BODY_H - 10, accent);
        }
        const int box = 26;                                    /* 图标/缩略图 26x26 */
        int tx = PAD + 10;
        int ty = y + (RH - box) / 2;

        if (it.kind == LIST_SPECIAL) {
            ui_fill(tx, ty, box, box, ui_mix(rbg, accent, 3));
            icon_star(tx + box / 2, ty + box / 2, 8, accent);   /* ★(几何图形,字体里没这个字符) */
            ui_text_t(tx + box + 8, y + (RH - 12) / 2, right - (tx + box + 8), it.title, accent);
            continue;
        }
        if (it.kind == LIST_DIR) {
            /* H700 文件夹行:圆角图标块 + 名称 + 曲目数 + 右侧箭头(›) */
            ui_fill(tx, ty, box, box, ui_mix(rbg, fg, 2));
            icon_folder(tx + 3, ty + 3, box - 6, sel ? accent : ui_mix(accent, fg, 8));
            int tw2 = right - (tx + box + 8) - 12;
            ui_ellipsize(buf, sizeof(buf), it.title, tw2);
            ui_text_t(tx + box + 8, y + 4, tw2, buf, txt);
            if (it.subtitle && it.subtitle[0]) {
                ui_ellipsize(buf, sizeof(buf), it.subtitle, tw2);
                ui_text_t(tx + box + 8, y + 18, tw2, buf, sub);
            }
            ui_text_t(right - 12, y + (RH - 12) / 2, 10, "\xE2\x80\xBA", MT.text_sub);
            continue;
        }

        /* 歌曲行:序号(或 ▶) + 缩略图 + 标题 + “歌手 · 时长” + 右侧心形 */
        if (it.playing) {
            sh_tri_aa(PAD + 7, y + RH / 2, 9, 5, +1, accent);      /* ▶(AA 三角) */
        } else if (!GSET.simplified) {
            char nb[8];
            snprintf(nb, sizeof(nb), "%d", idx + 1);
            int nw = i18n_get_text_width(nb);
            ui_text_t(PAD + 5 + (18 - nw) / 2, y + (RH - 12) / 2, nw + 2, nb, sub);
        }
        tx += 22;

        if (it.art && it.art_sz > 0) {
            blit_thumb(it.art, it.art_sz, tx, ty);
        } else {
            ui_fill(tx, ty, box, box, ui_mix(rbg, fg, 2));
            if (it.placeholder && it.placeholder[0]) {
                int nw = i18n_get_text_width(it.placeholder);
                ui_text_t(tx + (box - nw) / 2, ty + (box - 12) / 2, nw + 2, it.placeholder, sub);
            } else {
                icon_note(tx + box / 2, ty + box / 2, sub);   /* ♪ 用几何图形画 */
            }
        }
        if (it.playing) {
            /* 正在放的那首:缩略图上盖一层暗幕 + 中央播放/暂停符 */
            uint16_t *fbp = lcd_get_active_buffer();
            for (int j = 0; j < box; j++) {
                int dy = ty + j; if (dy < 0 || dy >= SCR_H) continue;
                for (int i = 0; i < box; i++) {
                    int dx = tx + i; if (dx < 0 || dx >= SCR_W) continue;
                    fbp[dy * SCR_W + dx] = ui_mix(fbp[dy * SCR_W + dx], 0x0000, 9);
                }
            }
            const int iw = 12, ih = 14, ix = tx + (box - iw) / 2, iy = ty + (box - ih) / 2;
            if (it.paused) icon_pause(ix, iy, iw, ih, 0xFFFF);
            else           icon_play (ix, iy, iw, ih, 0xFFFF);
        }
        round_corners(tx, ty, box, box, 4, rbg);

        int textx = tx + box + 8;
        int textw = right - textx - (it.fav ? 16 : 0) - 8;
        ui_ellipsize(buf, sizeof(buf), it.title ? it.title : "", textw);
        ui_text_t(textx, y + 5, textw, buf, it.playing ? accent : txt);
        {
            char sbuf[128];
            const char *subtitle = it.subtitle ? it.subtitle : "";
            if (it.duration && it.duration[0])
                snprintf(sbuf, sizeof(sbuf), "%s%s%s", subtitle, subtitle[0] ? " \xC2\xB7 " : "", it.duration);
            else
                snprintf(sbuf, sizeof(sbuf), "%s", subtitle);
            if (sbuf[0]) {
                ui_ellipsize(buf, sizeof(buf), sbuf, textw);
                ui_text_t(textx, y + 19, textw, buf, sub);
            }
        }
        if (it.fav)
            icon_heart(right - 8, y + RH / 2, 14, MT.heart);   /* ♥(几何图形) */
    }

    // scrollbar (spans the row area, below the banner)
    if (has_bar) {
        int top = HB, h = SCR_H - HB - LIST_FOOTER_H;
        ui_fill(SCR_W - 4, top, 3, h, ui_dim(dim, 1, 2));
        int th = h * v->visible_rows / v->count; if (th < 14) th = 14;
        int ty = top + (h - th) * v->scroll / (v->count - v->visible_rows > 0 ? v->count - v->visible_rows : 1);
        if (ty + th > top + h) ty = top + h - th;
        ui_fill(SCR_W - 4, ty, 3, th, accent);
    }

    // 底部:按键提示条 + 三页导航栏(H700 骨架)
    sh_navbar(SH_PAGE_LIB);
}

// --- info screen ------------------------------------------------------------

static void info_row(int *y, const char *label, const char *value)
{
    if (!value || !value[0]) return;
    uint16_t dim = curr_colors->dis_c, main_c = curr_colors->main_c;
    char buf[256];
    ui_text_t(16, *y, 122, label, dim);
    ui_ellipsize(buf, sizeof(buf), value, SCR_W - 140 - 12);
    ui_text_t(140, *y, SCR_W - 140 - 12, buf, main_c);
    *y += 14;
}

void ui_info_draw(const player_state_t *ps)
{
    uint16_t bg = curr_colors->bg_c;
    draw_vbg();
    // clean system top bar (logo + clock + battery); the Title row below carries
    // the song name, so nothing crowds the header.
    // 顶栏(提示开→页名+提示;关→页名+时间+电量)
    const char *ih[] = { "B", rgn_tr("\xE8\xBF\x94\xE5\x9B\x9E") };   /* 返回 */
    sh_titlebar(rgn_tr("\xE4\xBF\xA1\xE6\x81\xAF"), ih, 1);   /* 信息 */

    const music_tags_t *g = &ps->tags;
    int y = LIST_HEADER_H + 7;
    info_row(&y, "Title",   ps->title);
    info_row(&y, "Artist",  g->artist);
    info_row(&y, "Album",   g->album);
    info_row(&y, "Album Artist", g->album_artist);
    info_row(&y, "Composer", g->composer);
    info_row(&y, "Genre",   g->genre);
    info_row(&y, "Year",    g->year);
    info_row(&y, "Track",   g->track);
    info_row(&y, "Comment", g->comment);

    y += 4;
    ui_fill(16, y, SCR_W - 32, 1, ui_mix(curr_colors->dis_c, bg, 8));
    y += 6;

    char v[40];
    if (ps->total > 0) {
        snprintf(v, sizeof(v), "%d:%02d", ps->total / 60, ps->total % 60);
        info_row(&y, "Duration", v);
    }
    if (ps->bitrate > 0) { snprintf(v, sizeof(v), "%d kbps", ps->bitrate); info_row(&y, "Bitrate", v); }
    if (ps->hz > 0)      { snprintf(v, sizeof(v), "%d Hz", ps->hz); info_row(&y, "Sample rate", v); }
    if (ps->channels > 0) info_row(&y, "Channels", ps->channels >= 2 ? "Stereo" : "Mono");
    if (ps->file_size > 0) {
        if (ps->file_size >= 1024 * 1024)
            snprintf(v, sizeof(v), "%ld.%ld MB", ps->file_size / (1024 * 1024),
                     (ps->file_size % (1024 * 1024)) * 10 / (1024 * 1024));
        else
            snprintf(v, sizeof(v), "%ld KB", ps->file_size / 1024);
        info_row(&y, "File size", v);
    }

    sh_navbar(SH_PAGE_PLAYER);
}

// --- lyrics (parser in music_lyrics.c) --------------------------------------

// 歌词页(H700 风格):中间是当前行(强调色 + 伪粗体),上下各两行按距离逐渐变淡;
// 顶部歌名/艺术家,底部统一按键条。
void ui_lyrics_draw(const player_state_t *ps, const lyrics_t *ly, int top_line, int active)
{
    uint16_t bg = curr_colors->bg_c, main_c = curr_colors->main_c;
    uint16_t accent = curr_colors->sel_c, dim = curr_colors->dis_c;
    char buf[256];

    draw_vbg();
    const char *lh[] = {
        "\xE2\x96\xB2\xE2\x96\xBC", rgn_tr("\xE6\xBB\x9A\xE5\x8A\xA8"),   /* ▲▼ 滚动 */
        "B", rgn_tr("\xE8\xBF\x94\xE5\x9B\x9E"),                       /* 返回 */
    };
    sh_titlebar(rgn_tr("\xE6\xAD\x8C\xE8\xAF\x8D"), lh, 2);   /* 歌词 */

    if (ps->title && ps->title[0]) {
        ui_ellipsize(buf, sizeof(buf), ps->title, SCR_W - 24);
        ui_text_center_t(LIST_HEADER_H + 3, buf, main_c);
    }
    if (ps->artist && ps->artist[0]) {
        ui_ellipsize(buf, sizeof(buf), ps->artist, SCR_W - 24);
        ui_text_center_t(LIST_HEADER_H + 17, buf, dim);
    }

    const int TOP = LIST_HEADER_H + 28, BOTTOM = SH_NAV_Y - 6, ROW = 24;
    int rows = (BOTTOM - TOP) / ROW;                 // 6 行(顶栏合层 + 提示并入后内容区变高)
    int mid = rows / 2;
    if (ly->n == 0) {
        ui_text_center_t(TOP + mid * ROW, rgn_tr("\xE6\x9A\x82\xE6\x97\xA0\xE6\xAD\x8C\xE8\xAF\x8D"), dim);
    }

    // 以当前行为中心排版:没同步时退化为 top_line 顺序滚动
    int center = (active >= 0) ? active : (top_line + mid);
    for (int r = 0; r < rows; r++) {
        int li = center - mid + r;
        if (li < 0 || li >= ly->n) continue;
        const char *txt = ly->line[li];
        if (!txt || !txt[0]) continue;
        int y = TOP + r * ROW;
        int dist = r - mid;
        if (dist < 0) dist = -dist;
        if (dist == 0) {
            ui_ellipsize(buf, sizeof(buf), txt, SCR_W - 24);
            ui_text_center_t(y, buf, accent);
        } else {
            /* 离中心越远越淡:以次文字色(已保证 4.5:1)为底,越远再掺一点底色 */
            int w = (dist == 1) ? 0 : (dist == 2 ? 4 : 7);
            uint16_t c = ui_mix(MT.text_sub, bg, w);
            ui_ellipsize(buf, sizeof(buf), txt, SCR_W - 24);
            ui_text_center_t(y, buf, c);
        }
    }

    sh_navbar(SH_PAGE_PLAYER);
}

