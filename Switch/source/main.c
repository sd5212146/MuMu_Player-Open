// MuMuPlayer - Nintendo Switch port of the H700 music player.
// The whole UI is a 1:1 port of h700/ui/app.py: the same layout constants,
// the same coordinates, font pixel sizes and spacing. Drawing goes through the
// logical 960x540 space in gfx.c (scaled 4/3 to 1280x720), so no numbers below
// need scaling relative to the H700 code.
#include <switch.h>
#include <stdio.h>
#include <stdlib.h>
#include <stdarg.h>
#include <string.h>
#include <strings.h>
#include <ctype.h>
#include <math.h>
#include <time.h>
#include <unistd.h>
#include <dirent.h>
#include <errno.h>
#include <sys/stat.h>
#include <pthread.h>

#include "gfx.h"
#include "theme.h"
#include "log.h"
#include "cmd.h"
#include "util.h"
#include "net.h"
#include "audio.h"
#include "image.h"
#include "assets.h"
#include "settings.h"
#include "tags.h"
#include "library.h"
#include "player.h"
#include "lyrics.h"
#include "cover.h"
#include "i18n.h"
#include "pinyin_tab.h"

/* ---------------- layout constants, identical to h700/ui/app.py ---------------- */
#define TOPBAR_H   44
#define NAV_H      52
#define HINT_H     28
#define ROW_H      56
#define SONG_ROW_H 52
#define SET_ROW_H  58
#define SET_GAP    6
#define OPT_ROW_H  52
#define GROUP_ROW_H 50
#define LYRIC_HEAD 56

#define PAGE_LIBRARY 0
#define PAGE_PLAYER  1
#define PAGE_SETTINGS 2

#define SCR_NORMAL  0
#define SCR_SPLASH  1
#define SCR_FULL    2

#define FOCUS_LIST  0
#define FOCUS_CTRL  1
#define FOCUS_NAV   2

#define LEVEL_ROOT   0
#define LEVEL_FOLDER 1

// turntable geometry, must match Dev/tools/gen_deck.py (same as H700)
#define DECK_DISK_CX 0.500
#define DECK_DISK_CY 0.500
#define DECK_DISK_R  0.420
#define DECK_PIVOT_X 0.900
#define DECK_PIVOT_Y 0.130
#define DECK_ARM     0.460
#define DECK_RHO_A   0.95
#define DECK_RHO_B   0.36
#define DECK_LIFT    20.0

#define VINYL_SPEED  45.0
#define VINYL_STEP   3.0
#define SLIDE_S      0.45
#define CHROME_HIDE  3.5
#define SEEK_HOLD_DELAY 0.45
#define SEEK_REPEAT     0.18
#define TRIG_DBL_WINDOW 1.0
#define KICK_DELAY      3.0
#define FADE_IN         0.35

static const char* PAGE_LABELS[3] = { "\u97f3\u4e50\u5e93", "\u64ad\u653e", "\u8bbe\u7f6e" };
static const char* LANG_NAMES[2]  = { "\u4e2d\u6587", "English" };
static const char* PAGE_ICONS[3]  = { "library", "note", "sliders" };

static const char* SORT_NAMES[5]  = { "\u66f2\u540d", "\u827a\u672f\u5bb6", "\u4e13\u8f91",
                                      "\u6587\u4ef6\u540d", "\u65f6\u957f" };
static const char* MODE_NAMES[4]  = { "\u987a\u5e8f\u64ad\u653e", "\u6587\u4ef6\u5939\u5faa\u73af",
                                      "\u5355\u66f2\u5faa\u73af", "\u968f\u673a\u64ad\u653e" };
static const int   LYRIC_SIZES[5] = { 18, 21, 24, 28, 34 };
static const double OFFSETS[7] = { -3, -2, -1, 0, 1, 2, 3 };
static const int   MIN_SONGS[5]  = { 1, 2, 3, 5, 10 };
static const int   SLEEP_MIN[6]  = { 0, 15, 30, 45, 60, 90 };

static const char* KEY_ROWS[4] = {
    "ABCDEFGHIJ", "KLMNOPQRST", "UVWXYZ0123", "456789 .-_"
};

static const char* EQ_PRESET_NAMES[11] = {
    "\u5173\u95ed", "\u5e73\u5766", "\u4f4e\u97f3\u589e\u5f3a", "\u6447\u6eda",
    "\u6d41\u884c", "\u7235\u58eb", "\u53e4\u5178", "\u4eba\u58f0",
    "\u9ad8\u97f3", "\u7535\u5b50", "\u81ea\u5b9a\u4e49"
};
static const int EQ_PRESETS[10][10] = {
    { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 },
    { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 },
    { 9, 8, 6, 3, 0, 0, 0, 0, 0, 0 },
    { 5, 4, 2, 0, -1, -1, 1, 3, 4, 5 },
    { -1, 1, 4, 5, 3, 0, -1, 0, 2, 3 },
    { 4, 3, 1, 0, -1, 0, 1, 3, 4, 4 },
    { 5, 4, 2, 0, -1, -1, 0, 2, 4, 5 },
    { -3, -1, 0, 3, 5, 4, 2, 0, -1, -2 },
    { 0, 0, 0, -1, -1, 1, 3, 6, 8, 9 },
    { 6, 5, 1, 0, -1, 2, 1, 0, 4, 6 },
};
#define EQ_CUSTOM_IDX 10

/* ---------------- state ---------------- */
static PadState g_pad;
static Settings g_set;
static Player   g_player;
static Playlist g_pl;
static Lyrics   g_lyrics;

static int  g_screen = SCR_SPLASH;
static int  g_page = PAGE_PLAYER;
static int  g_focus = FOCUS_LIST;
static int  g_level = LEVEL_ROOT;
static int  g_nav_sel = PAGE_PLAYER;
static int  g_ctrl_sel = 2;
static int  g_root_sel = 0, g_root_scroll = 0;
static int  g_song_sel = 0, g_song_scroll = 0;
static int  g_set_level = 0, g_set_sel = 0, g_set_tab = 0;
static int  g_row_sel = 0, g_opt_sel = 0;
static int  g_eq_band = 4;
static int  g_eq_backup[10];

static int  g_folder_idx = -1;
static Song* g_fold_list[LIB_MAX];
static int  g_fold_n = 0;

static int  g_playing = 0;
static int  g_paused = 0;
static double g_pos = 0, g_dur = 0;
static double g_cover_angle = 0;
static double g_arm_lift = 0;
static double g_fade_t = 0;
static int    g_fading = 0;
static double g_loaded_at = 0;
static double g_kick_at = 0;
static double g_boot_t = 0;
static double g_next_autoscan = 0;
static double g_last_state_save = 0;
static double g_chrome_t = 0;
static int    g_chrome_hidden = 0;
static int    g_full_lyrics = 1;

// cover slide animation (old snapshot kept in g_slide_img)
static double g_slide_t = 0;
static int    g_slide_dir = 1;
static unsigned char* g_slide_buf = NULL;
static int    g_slide_cap = 0;
static Img    g_slide_img;
static const Img* g_slide_old = NULL;

// search page (H700 on-screen keyboard)
static int    g_searching = 0;
static int    g_search_view = 0;          // 0 = kbd, 1 = list
static char   g_query[64] = { 0 };
static Song*  g_results[LIB_MAX];
static int    g_nres = 0;
static int    g_res_sel = 0, g_res_scroll = 0;
static int    g_sk_row = 0, g_sk_col = 0;

static char   g_toast[200] = { 0 };
static double g_toast_until = 0;

static char   g_panel[16] = { 0 };        // "", "guide", "about"
static int    g_guide_sel = 0;

static int    g_scanning = 0;
static int    g_scan_dirty = 0;
static int    g_should_exit = 0;
static double g_exit_at = 0;
static double g_trig_at[2] = { 0, 0 };
static double g_prev_at = 0;
static double g_seek_dir = 0, g_seek_t0 = 0, g_seek_last = 0;
static int    g_battery = -1;
static double g_battery_t = 0;
static int    g_net_ok = -1;
static double g_net_t = 0;
static double g_resume_pos = 0;
static char   g_resume_path[SONG_PATH] = { 0 };
static int    g_stall_stage = 0;
static double g_stall_t = 0, g_last_pos = 0;
static int    g_lyr_state = 0;            // 0 idle, 1 pending, 2 found, 3 none
static double g_lyr_t = 0;
static int    g_lyr_retry = 0;
static double g_progress = 0;             // fade/progress scratch

static const Theme* T = NULL;

enum { LYR_IDLE = 0, LYR_PENDING, LYR_FOUND, LYR_NONE };

/* ---------------- graphic.py equivalents ---------------- */
static double now_s(void) { return gfx_now(); }

static void T_txt(int x, int y, const char* s, int size, uint32_t col, const char* anchor, int bold)
{
    int ha = HA_L, va = VA_TOP;
    char h = anchor[0], v = anchor[1];
    if (h == 'm' || h == 'c') ha = HA_C;
    else if (h == 'r') ha = HA_R;
    if (v == 'm') va = VA_MID;
    else if (v == 's') va = VA_BASE;
    else if (v == 'd') va = VA_BOT;
    gfx_text(x, y, s, col, size, ha, va, bold);
}
#define TX(x, y, s, size, col, anchor) T_txt(x, y, s, size, col, anchor, 0)

static int measure(const char* s, int size) { return gfx_text_w(s, size); }

static const char* clip_fit(const char* s, int size, int maxw, char* buf, int cap)
{
    gfx_text_fit(s, maxw, size, buf, cap);
    return buf;
}

static void text_centered(int cx, int cy, const char* s, int size, uint32_t col, int maxw, int bold)
{
    char fit[512];
    if (maxw > 0) s = clip_fit(s, size, maxw, fit, sizeof(fit));
    T_txt(cx, cy, s, size, col, "mm", bold);
}

// PIL-style inclusive box helpers: [x0,y0,x1,y1]
static inline void rect_b(int x0, int y0, int x1, int y1, uint32_t fill)
{
    gfx_rect(x0, y0, x1 - x0 + 1, y1 - y0 + 1, fill);
}
static inline void rr_b(int x0, int y0, int x1, int y1, int r, uint32_t fill)
{
    gfx_rr(x0, y0, x1 - x0 + 1, y1 - y0 + 1, r, fill);
}
static inline void rr_b_stroke(int x0, int y0, int x1, int y1, int r, int width, uint32_t col)
{
    gfx_rr_stroke(x0, y0, x1 - x0 + 1, y1 - y0 + 1, r, width, col);
}
static inline void overlay_b(int x0, int y0, int x1, int y1, uint32_t rgb, double alpha)
{
    int a = (int)(alpha * 255.0 + 0.5);
    if (a < 0) a = 0;
    if (a > 255) a = 255;
    gfx_rect_a(x0, y0, x1 - x0 + 1, y1 - y0 + 1, rgb, a);
}
static inline void overlay_rr(int x0, int y0, int x1, int y1, int r, uint32_t rgb, double alpha)
{
    int a = (int)(alpha * 255.0 + 0.5);
    gfx_rr_a(x0, y0, x1 - x0 + 1, y1 - y0 + 1, r, rgb, a);
}
static inline uint32_t tint(uint32_t c, double alpha)
{
    int pa = (int)lround(alpha * 100.0);
    return gfx_mix(c, T->bg, pa);
}
static inline uint32_t blend_hex(uint32_t a, uint32_t b, double t)
{
    int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
    int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
    int r = (int)(ar + (br - ar) * t);
    int g = (int)(ag + (bg - ag) * t);
    int u = (int)(ab + (bb - ab) * t);
    return ((uint32_t)r << 16) | ((uint32_t)g << 8) | (uint32_t)u;
}

static void fmt_time(char* out, int cap, double sec)
{
    int s = (int)(sec > 0 ? sec : 0);
    snprintf(out, cap, "%d:%02d", s / 60, s % 60);
}

static void toast(const char* fmt, ...)
{
    va_list va;
    va_start(va, fmt);
    vsnprintf(g_toast, sizeof(g_toast), TR(fmt), va);
    va_end(va);
    g_toast_until = now_s() + 2.0;
}

static int hint_off(void) { return HINT_H; }         // H700: always reserved
static int chrome_top(void) { return hint_off() + TOPBAR_H; }

static int page_rows(int row_h)
{
    int h = LH;
    int n = (h - chrome_top() - NAV_H - 14) / row_h;
    return n < 3 ? 3 : n;
}

static int list_page(int row_step, int nav_top)
{
    int top = chrome_top() + (nav_top ? TOPBAR_H : 0) + 8;
    int bottom = LH - NAV_H - 6;
    int n = (bottom - top) / (row_step > 0 ? row_step : 1);
    return n < 3 ? 3 : n;
}

static void list_view(int n, int sel, int page, int* start, int* end)
{
    if (page < 1) page = 1;
    if (sel < 0) sel = 0;
    *start = (sel / page) * page;
    *end = *start + page;
    if (*end > n) *end = n;
}

/* ---------------- icons (ported vector shapes) ---------------- */
struct Pt { double x, y; };

static void poly(const struct Pt* p, int n, uint32_t col)
{
    double pts[64][2];
    if (n > 64) n = 64;
    for (int i = 0; i < n; i++) { pts[i][0] = p[i].x; pts[i][1] = p[i].y; }
    gfx_poly(pts, n, col);
}

static void icon_heart(double cx, double cy, double r, uint32_t col, int filled)
{
    double pts[64][2];
    double raw[64][2];
    double minx = 1e9, maxx = -1e9, miny = 1e9, maxy = -1e9;
    for (int i = 0; i < 64; i++) {
        double t = 2 * M_PI * i / 64.0;
        double hx = 16 * pow(sin(t), 3);
        double hy = 13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t);
        raw[i][0] = hx; raw[i][1] = hy;
        if (hx < minx) minx = hx; if (hx > maxx) maxx = hx;
        if (hy < miny) miny = hy; if (hy > maxy) maxy = hy;
    }
    double ox = (minx + maxx) / 2.0, oy = (miny + maxy) / 2.0;
    double sc = (2.0 * r) / (maxx - minx > maxy - miny ? maxx - minx : maxy - miny);
    for (int i = 0; i < 64; i++) {
        pts[i][0] = cx + (raw[i][0] - ox) * sc;
        pts[i][1] = cy - (raw[i][1] - oy) * sc;
    }
    if (filled) gfx_poly(pts, 64, col);
    else {
        int lw = r > 12 ? 2 : 1;
        for (int i = 0; i < 64; i++) {
            int j = (i + 1) % 64;
            gfx_line((int)pts[i][0], (int)pts[i][1], (int)pts[j][0], (int)pts[j][1], col, lw);
        }
    }
}

static void draw_icon(double cx, double cy, const char* kind, uint32_t col, double r)
{
    if (!kind) kind = "info";
    if (!strcmp(kind, "play")) {
        struct Pt p[3] = { { cx - r * 0.6, cy - r }, { cx - r * 0.6, cy + r }, { cx + r, cy } };
        poly(p, 3, col);
    } else if (!strcmp(kind, "pause")) {
        double w = r * 0.34;
        gfx_rect((int)(cx - r * 0.7), (int)(cy - r), (int)w, (int)(2 * r), col);
        gfx_rect((int)(cx + r * 0.7 - w), (int)(cy - r), (int)w, (int)(2 * r), col);
    } else if (!strcmp(kind, "prev")) {
        int bw = r * 0.20 < 1 ? 1 : (int)(r * 0.20 + 0.5);
        gfx_rect((int)(cx - r * 0.92), (int)(cy - r * 0.82), bw, (int)(r * 1.64), col);
        struct Pt p[3] = { { cx + r * 0.80, cy - r * 0.78 }, { cx + r * 0.80, cy + r * 0.78 },
                           { cx - r * 0.52, cy } };
        poly(p, 3, col);
    } else if (!strcmp(kind, "next")) {
        int bw = r * 0.20 < 1 ? 1 : (int)(r * 0.20 + 0.5);
        gfx_rect((int)(cx + r * 0.92 - bw), (int)(cy - r * 0.82), bw, (int)(r * 1.64), col);
        struct Pt p[3] = { { cx - r * 0.80, cy - r * 0.78 }, { cx - r * 0.80, cy + r * 0.78 },
                           { cx + r * 0.52, cy } };
        poly(p, 3, col);
    } else if (!strcmp(kind, "heart")) {
        icon_heart(cx, cy, r, col, 1);
    } else if (!strcmp(kind, "heart_o")) {
        icon_heart(cx, cy, r, col, 0);
    } else if (!strcmp(kind, "note")) {
        int lw = r * 0.14 < 1 ? 1 : (int)(r * 0.14 + 0.5);
        gfx_circle((int)(cx - r * 0.55), (int)(cy + r * 0.55), (int)(r * 0.36), col);
        gfx_circle((int)(cx + r * 0.52), (int)(cy + r * 0.25), (int)(r * 0.34), col);
        gfx_line((int)(cx - r * 0.22), (int)(cy + r * 0.5), (int)(cx - r * 0.22),
                 (int)(cy - r * 0.8), col, lw);
        gfx_line((int)(cx + r * 0.85), (int)(cy + r * 0.2), (int)(cx + r * 0.85),
                 (int)(cy - r * 0.65), col, lw);
        gfx_line((int)(cx - r * 0.22), (int)(cy - r * 0.8), (int)(cx + r * 0.85),
                 (int)(cy - r * 0.65), col, lw * 2);
    } else if (!strcmp(kind, "folder")) {
        gfx_rr((int)(cx - r), (int)(cy - r * 0.6), (int)(2 * r), (int)(r * 1.35),
               (int)(r * 0.22), col);
        gfx_rr((int)(cx - r), (int)(cy - r * 0.92), (int)(r * 0.85), (int)(r * 0.55),
               (int)(r * 0.2), col);
    } else if (!strcmp(kind, "queue")) {
        int lw = r * 0.16 < 1 ? 1 : (int)(r * 0.16 + 0.5);
        for (int i = 0; i < 3; i++) {
            double yy = (-0.55 + 0.55 * i) * r;
            gfx_line((int)(cx - r), (int)(cy + yy), (int)(cx + r * 0.35), (int)(cy + yy), col, lw);
        }
        struct Pt p[3] = { { cx + r * 0.35, cy - r * 0.75 }, { cx + r, cy - r * 0.35 },
                           { cx + r * 0.35, cy + r * 0.05 } };
        poly(p, 3, col);
    } else if (!strcmp(kind, "library")) {
        int lw = (int)(r * 0.15) < 1 ? 1 : (int)(r * 0.15);
        rr_b_stroke((int)(cx - r * 0.92), (int)(cy - r * 0.82), (int)(cx + r * 0.92),
                    (int)(cy + r * 0.82), (int)(r * 0.28), lw, col);
        double sx = cx + r * 0.30;
        gfx_line((int)sx, (int)(cy - r * 0.42), (int)sx, (int)(cy + r * 0.24), col, lw);
        gfx_circle((int)(sx - r * 0.24), (int)(cy + r * 0.30), (int)(r * 0.24), col);
        gfx_line((int)sx, (int)(cy - r * 0.42), (int)(sx + r * 0.28), (int)(cy - r * 0.56), col, lw);
    } else if (!strcmp(kind, "chevron")) {
        int lw = r * 0.18 < 2 ? 2 : (int)(r * 0.18 + 0.5);
        gfx_line((int)(cx - r * 0.4), (int)(cy - r * 0.8), (int)(cx + r * 0.5), (int)cy, col, lw);
        gfx_line((int)(cx + r * 0.5), (int)cy, (int)(cx - r * 0.4), (int)(cy + r * 0.8), col, lw);
    } else if (!strcmp(kind, "back")) {
        int lw = r * 0.18 < 2 ? 2 : (int)(r * 0.18 + 0.5);
        gfx_line((int)(cx + r * 0.4), (int)(cy - r * 0.8), (int)(cx - r * 0.5), (int)cy, col, lw);
        gfx_line((int)(cx - r * 0.5), (int)cy, (int)(cx + r * 0.4), (int)(cy + r * 0.8), col, lw);
    } else if (!strcmp(kind, "exit")) {
        int lw = r * 0.16 < 2 ? 2 : (int)(r * 0.16 + 0.5);
        gfx_line((int)(cx - r * 0.85), (int)(cy - r * 0.78), (int)(cx - r * 0.85), (int)(cy + r * 0.78), col, lw);
        gfx_line((int)(cx - r * 0.85), (int)(cy - r * 0.78), (int)(cx - r * 0.10), (int)(cy - r * 0.78), col, lw);
        gfx_line((int)(cx - r * 0.85), (int)(cy + r * 0.78), (int)(cx - r * 0.10), (int)(cy + r * 0.78), col, lw);
        gfx_line((int)(cx - r * 0.05), (int)cy, (int)(cx + r * 0.88), (int)cy, col, lw);
        gfx_line((int)(cx + r * 0.44), (int)(cy - r * 0.42), (int)(cx + r * 0.88), (int)cy, col, lw);
        gfx_line((int)(cx + r * 0.88), (int)cy, (int)(cx + r * 0.44), (int)(cy + r * 0.42), col, lw);
    } else if (!strcmp(kind, "search")) {
        int lw = r * 0.16 < 2 ? 2 : (int)(r * 0.16 + 0.5);
        gfx_ring((int)(cx - r * 0.3), (int)(cy - r * 0.3), (int)(r * 0.55), lw, col);
        gfx_line((int)(cx + r * 0.15), (int)(cy + r * 0.15), (int)(cx + r * 0.85),
                 (int)(cy + r * 0.85), col, lw);
    } else if (!strcmp(kind, "refresh")) {
        int lw = r * 0.17 < 2 ? 2 : (int)(r * 0.17 + 0.5);
        gfx_arc((int)cx, (int)cy, (int)(r * 0.72), lw, 40, 300, col);
        struct Pt p[3] = { { cx + r * 0.95, cy - r * 0.20 }, { cx + r * 0.30, cy - r * 0.35 },
                           { cx + r * 0.75, cy + r * 0.45 } };
        poly(p, 3, col);
    } else if (!strcmp(kind, "sliders")) {
        int lw = r * 0.15 < 2 ? 2 : (int)(r * 0.15 + 0.5);
        for (int i = 0; i < 3; i++) {
            double yy = (-0.6 + 0.6 * i) * r;
            gfx_line((int)(cx - r), (int)(cy + yy), (int)(cx + r), (int)(cy + yy), col, lw);
            double kx = cx + (i != 1 ? r * 0.45 : -r * 0.4);
            gfx_circle((int)kx, (int)(cy + yy), (int)(r * 0.26), T ? T->bg : 0);
            gfx_ring((int)kx, (int)(cy + yy), (int)(r * 0.26), 2, col);
        }
    } else if (!strcmp(kind, "info")) {
        int lw = r * 0.15 < 2 ? 2 : (int)(r * 0.15 + 0.5);
        gfx_ring((int)cx, (int)cy, (int)(r * 0.85), lw, col);
        gfx_circle((int)cx, (int)(cy - r * 0.45), (int)(r * 0.11), col);
        gfx_rect((int)(cx - lw / 2), (int)(cy - r * 0.18), lw, (int)(r * 0.72), col);
    } else if (!strcmp(kind, "palette")) {
        int lw = r * 0.13 < 2 ? 2 : (int)(r * 0.13 + 0.5);
        gfx_ring((int)cx, (int)cy, (int)(r * 0.85), lw, col);
        double pr = r * 0.18;
        const double fd[3][2] = { { -0.5, -0.25 }, { -0.05, -0.55 }, { 0.42, -0.35 } };
        for (int i = 0; i < 3; i++)
            gfx_circle((int)(cx + fd[i][0] * r), (int)(cy + fd[i][1] * r), (int)pr, col);
    } else if (!strcmp(kind, "timer")) {
        int lw = r * 0.14 < 2 ? 2 : (int)(r * 0.14 + 0.5);
        gfx_ring((int)cx, (int)(cy + r * 0.1), (int)(r * 0.75), lw, col);
        gfx_line((int)cx, (int)(cy + r * 0.1), (int)(cx + r * 0.35), (int)(cy - r * 0.2), col, lw);
        gfx_line((int)(cx - r * 0.3), (int)(cy - r * 0.8), (int)(cx + r * 0.3),
                 (int)(cy - r * 0.8), col, lw);
    } else if (!strcmp(kind, "cloud")) {
        int lw = r * 0.14 < 2 ? 2 : (int)(r * 0.14 + 0.5);
        gfx_arc((int)(cx - r * 0.4), (int)cy, (int)(r * 0.4), lw, 90, 270, col);
        gfx_arc((int)cx, (int)(cy - r * 0.25), (int)(r * 0.5), lw, 180, 360, col);
        gfx_arc((int)(cx + r * 0.45), (int)cy, (int)(r * 0.38), lw, 270, 90, col);
        gfx_line((int)(cx - r * 0.75), (int)(cy + r * 0.4), (int)(cx + r * 0.75),
                 (int)(cy + r * 0.4), col, lw);
    } else if (!strcmp(kind, "image")) {
        int lw = r * 0.13 < 2 ? 2 : (int)(r * 0.13 + 0.5);
        rr_b_stroke((int)(cx - r * 0.9), (int)(cy - r * 0.7), (int)(cx + r * 0.9),
                    (int)(cy + r * 0.7), (int)(r * 0.2), lw, col);
        gfx_circle((int)(cx - r * 0.4), (int)(cy - r * 0.25), (int)(r * 0.18), col);
        struct Pt p[3] = { { cx - r * 0.75, cy + r * 0.55 }, { cx - r * 0.1, cy - r * 0.05 },
                           { cx + r * 0.75, cy + r * 0.55 } };
        poly(p, 3, col);
    } else if (!strcmp(kind, "volume")) {
        struct Pt p[6] = {
            { cx - r * 0.85, cy - r * 0.3 }, { cx - r * 0.4, cy - r * 0.3 },
            { cx + r * 0.05, cy - r * 0.8 }, { cx + r * 0.05, cy + r * 0.8 },
            { cx - r * 0.4, cy + r * 0.3 },  { cx - r * 0.85, cy + r * 0.3 },
        };
        poly(p, 6, col);
        int lw = r * 0.14 < 2 ? 2 : (int)(r * 0.14 + 0.5);
        gfx_arc((int)(cx + r * 0.1), (int)cy, (int)(r * 0.5), lw, -45, 45, col);
        gfx_arc((int)(cx + r * 0.1), (int)cy, (int)(r * 0.8), lw, -40, 40, col);
    } else if (!strcmp(kind, "text_size")) {
        gfx_text((int)(cx - r * 0.35), (int)cy, "A", col, (int)(r * 1.4), HA_C, VA_MID, 0);
        gfx_text((int)(cx + r * 0.62), (int)(cy + r * 0.3), "a", col, (int)(r * 0.9), HA_C, VA_MID, 0);
    } else if (!strcmp(kind, "disc")) {
        int lw = (int)(r * 0.15) < 1 ? 1 : (int)(r * 0.15);
        gfx_ring((int)cx, (int)cy, (int)(r * 0.9), lw, col);
        gfx_ring((int)cx, (int)cy, (int)(r * 0.46), lw, col);
        gfx_circle((int)cx, (int)cy, (int)(r * 0.14), col);
    } else if (!strcmp(kind, "fullscreen")) {
        int lw = r * 0.16 < 2 ? 2 : (int)(r * 0.16 + 0.5);
        double q = r * 0.85;
        const int sg[4][2] = { { -1, -1 }, { 1, -1 }, { -1, 1 }, { 1, 1 } };
        for (int i = 0; i < 4; i++) {
            int sxx = sg[i][0], syy = sg[i][1];
            gfx_line((int)(cx + sxx * q), (int)(cy + syy * q), (int)(cx + sxx * q),
                     (int)(cy + syy * q * 0.45), col, lw);
            gfx_line((int)(cx + sxx * q), (int)(cy + syy * q), (int)(cx + sxx * q * 0.45),
                     (int)(cy + syy * q), col, lw);
        }
    } else if (!strcmp(kind, "order") || !strcmp(kind, "repeat") ||
               !strcmp(kind, "repeat_one") || !strcmp(kind, "shuffle")) {
        int lw = (int)(r * 0.16) < 2 ? 2 : (int)(r * 0.16 + 0.5);
        if (!strcmp(kind, "order")) {
            const double ys[3] = { -0.6, 0.05, 0.7 };
            for (int i = 0; i < 3; i++)
                gfx_line((int)(cx - r), (int)(cy + r * ys[i]), (int)(cx + r * 0.3),
                         (int)(cy + r * ys[i]), col, lw);
            struct Pt p[3] = { { cx + r * 0.3, cy + r * (ys[0] - 0.3) },
                               { cx + r, cy + r * ys[0] },
                               { cx + r * 0.3, cy + r * (ys[0] + 0.3) } };
            poly(p, 3, col);
        } else if (!strcmp(kind, "shuffle")) {
            gfx_line((int)(cx - r * 0.9), (int)(cy - r * 0.5), (int)(cx - r * 0.2),
                     (int)(cy - r * 0.5), col, lw);
            gfx_line((int)(cx - r * 0.9), (int)(cy + r * 0.5), (int)(cx - r * 0.3),
                     (int)(cy + r * 0.5), col, lw);
            gfx_line((int)(cx - r * 0.3), (int)(cy - r * 0.5), (int)(cx + r * 0.55),
                     (int)(cy + r * 0.5), col, lw);
            gfx_line((int)(cx - r * 0.3), (int)(cy + r * 0.5), (int)(cx + r * 0.55),
                     (int)(cy - r * 0.5), col, lw);
            struct Pt a[3] = { { cx + r * 0.9, cy - r * 0.55 }, { cx + r * 0.42, cy - r * 0.8 },
                               { cx + r * 0.42, cy - r * 0.2 } };
            struct Pt b[3] = { { cx + r * 0.9, cy + r * 0.55 }, { cx + r * 0.42, cy + r * 0.8 },
                               { cx + r * 0.42, cy + r * 0.2 } };
            poly(a, 3, col);
            poly(b, 3, col);
        } else {
            gfx_line((int)(cx - r * 0.75), (int)(cy - r * 0.55), (int)(cx + r * 0.45),
                     (int)(cy - r * 0.55), col, lw);
            gfx_line((int)(cx - r * 0.45), (int)(cy + r * 0.55), (int)(cx + r * 0.75),
                     (int)(cy + r * 0.55), col, lw);
            gfx_arc((int)(cx + r * 0.45), (int)cy, (int)(r * 0.55), lw, -90, 90, col);
            gfx_arc((int)(cx - r * 0.45), (int)cy, (int)(r * 0.55), lw, 90, 270, col);
            struct Pt a[3] = { { cx - r * 0.75, cy - r * 0.95 }, { cx - r * 0.75, cy - r * 0.15 },
                               { cx - r * 0.25, cy - r * 0.55 } };
            poly(a, 3, col);
            if (!strcmp(kind, "repeat_one"))
                gfx_text((int)cx, (int)(cy + r * 0.05), "1", col, (int)(r * 0.8), HA_C, VA_MID, 0);
        }
    } else {
        gfx_circle((int)cx, (int)cy, (int)(r * 0.4), col);
    }
}

static void icon_aa(double cx, double cy, const char* kind, uint32_t col, int r)
{
    draw_icon(cx, cy, kind, col, r);
}

static const char* mode_icon(void)
{
    switch (g_pl.mode) {
        case MODE_FOLDER:  return "repeat";
        case MODE_ONE:     return "repeat_one";
        case MODE_SHUFFLE: return "shuffle";
        default:           return "order";
    }
}

static int g_psm_ok = -1;

static int psm_ready(void)
{
    if (g_psm_ok < 0) g_psm_ok = R_SUCCEEDED(psmInitialize()) ? 1 : 0;
    return g_psm_ok;
}

/* ---------------- top strip: status bar / hints ---------------- */
static void render_status_bar(void)
{
    if (g_panel[0]) return;
    static char tbuf[16];
    time_t now = time(NULL);
    struct tm* lt = localtime(&now);
    if (lt) strftime(tbuf, sizeof(tbuf), "%H:%M", lt);
    else snprintf(tbuf, sizeof(tbuf), "--:--");

    int w = LW;
    uint32_t col = tint(T->fg, 0.75);
    int cy = HINT_H / 2 + 1;
    TX(14, cy, tbuf, 18, col, "lm");

    int rx = w - 14;
    double t = now_s();
    if (g_battery < 0 || t - g_battery_t > 20.0) {
        g_battery_t = t;
        u32 pct = 0;
        if (psm_ready() && R_SUCCEEDED(psmGetBatteryChargePercentage(&pct))) g_battery = (int)pct;
        else g_battery = -1;
    }
    int bw = 28, bh = 15;
    int bx = rx - bw;
    int by = cy - bh / 2;
    rr_b_stroke(bx, by, bx + bw, by + bh, 3, 2, col);
    rect_b(bx + bw + 2, cy - 3, bx + bw + 5, cy + 3, col);
    if (g_battery >= 0) {
        int inner_w = bw - 6;
        int fill_w = inner_w * g_battery / 100;
        if (fill_w < 2) fill_w = 2;
        uint32_t fill_col = g_battery <= 15 ? 0xE57373 : col;
        rect_b(bx + 3, by + 3, bx + 3 + fill_w, by + bh - 3, fill_col);
        char lbl[12];
        snprintf(lbl, sizeof(lbl), "%d%%", g_battery);
        int lw = measure(lbl, 17);
        TX(bx - 7, cy, lbl, 17, col, "rm");
        rx = bx - 7 - lw - 12;
    } else {
        rx = bx - 12;
    }
    if (g_net_ok < 0 || t - g_net_t > 10.0) {
        g_net_t = t;
        g_net_ok = net_is_up() ? 1 : 0;
    }
    int n = 5, bar_w = 4, gap = 3, step = bar_w + gap;
    int total_w = n * step - gap;
    int left = rx - total_w;
    int base = by + bh;
    int max_h = bh + 3;
    for (int i = 0; i < n; i++) {
        int hh = (int)lround(max_h * (i + 1) / (double)n);
        if (hh < 3) hh = 3;
        uint32_t c = g_net_ok ? col : tint(T->fg, 0.22);
        rect_b(left + i * step, base - hh, left + i * step + bar_w, base, c);
    }
}

static void help_bar(const char* const* btns, const char* const* labels, int n, int y)
{
    int x = 10;
    for (int i = 0; i < n; i++) {
        int bw = measure(btns[i], 15) + 12;
        if (bw < 24) bw = 24;
        rr_b(x, y - 11, x + bw, y + 11, 5, T->panel_d);
        TX(x + bw / 2, y, btns[i], 15, T->highlight, "mm");
        int lw = measure(TR(labels[i]), 15) + 10;
        TX(x + bw + 4, y, TR(labels[i]), 15, T->text_sub, "lm");
        x += bw + lw + 14;
    }
}

static int hint_items_width(const char* const* btns, const char* const* labels, int n)
{
    int t = 0;
    for (int i = 0; i < n; i++) {
        int bw = measure(btns[i], 15) + 12;
        if (bw < 24) bw = 24;
        t += bw + measure(TR(labels[i]), 15) + 10 + 14;
    }
    return t;
}

static void render_hints(void)
{
    if (!g_set.hints) return;
    if (g_panel[0]) return;
    if (g_toast[0] && now_s() < g_toast_until) return;

    const char* btns[8];
    const char* labels[8];
    int n = 0;
    const char* trig_lbl = g_set.trig_double ? "\u53cc\u51fb\u5207\u6b4c" : "\u5207\u6b4c";
    if (g_screen == SCR_FULL) {
        btns[n] = "B"; labels[n++] = "\u9000\u51fa";
        btns[n] = "Y"; labels[n++] = "\u6b4c\u8bcd\u5c42";
        btns[n] = "ZL/ZR"; labels[n++] = trig_lbl;
        btns[n] = "+"; labels[n++] = "\u6682\u505c";
    } else if (g_searching) {
        if (g_search_view == 1) {
            btns[n] = "A"; labels[n++] = "\u64ad\u653e";
            btns[n] = "B"; labels[n++] = "\u952e\u76d8";
            btns[n] = "\u2191\u2193"; labels[n++] = "\u9009\u62e9";
        } else {
            btns[n] = "A"; labels[n++] = "\u8f93\u5165";
            btns[n] = "B"; labels[n++] = "\u9000\u683c/\u9000\u51fa";
            btns[n] = "X"; labels[n++] = "\u6e05\u7a7a";
            btns[n] = "Y"; labels[n++] = "\u7ed3\u679c";
        }
    } else if (g_page == PAGE_LIBRARY && g_level == LEVEL_ROOT) {
        btns[n] = "\u2191\u2193"; labels[n++] = "\u9009\u62e9";
        btns[n] = "\u2190\u2192"; labels[n++] = "\u7ffb\u9875";
        btns[n] = "A"; labels[n++] = "\u8fdb\u5165";
        btns[n] = "X"; labels[n++] = "\u6392\u5e8f";
        btns[n] = "Y"; labels[n++] = "\u641c\u7d22";
        btns[n] = "B\u00d72"; labels[n++] = "\u9000\u51fa";
    } else if (g_page == PAGE_LIBRARY) {
        btns[n] = "\u2191\u2193"; labels[n++] = "\u9009\u62e9";
        btns[n] = "\u2190\u2192"; labels[n++] = "\u7ffb\u9875";
        btns[n] = "A"; labels[n++] = "\u64ad\u653e";
        btns[n] = "X"; labels[n++] = "\u6392\u5e8f";
        btns[n] = "Y"; labels[n++] = "\u641c\u7d22";
        btns[n] = "B"; labels[n++] = "\u8fd4\u56de";
    } else if (g_page == PAGE_PLAYER) {
        btns[n] = "ZL/ZR"; labels[n++] = trig_lbl;
        btns[n] = "+"; labels[n++] = "\u6682\u505c";
        btns[n] = "X"; labels[n++] = "\u7ea2\u5fc3";
        btns[n] = "Y"; labels[n++] = "\u6a21\u5f0f";
        btns[n] = "-"; labels[n++] = "\u5168\u5c4f";
        btns[n] = "B"; labels[n++] = "\u8fd4\u56de";
    } else if (g_page == PAGE_SETTINGS && g_set_level == 0) {
        btns[n] = "\u2191\u2193"; labels[n++] = "\u9009\u5206\u7ec4";
        btns[n] = "A"; labels[n++] = "\u8fdb\u5165";
        btns[n] = "\u2190\u2192"; labels[n++] = "\u7ffb\u9875";
        btns[n] = "L/R"; labels[n++] = "\u5207\u9875";
        btns[n] = "B"; labels[n++] = "\u9000\u51fa\u8bbe\u7f6e";
    } else if (g_page == PAGE_SETTINGS && g_set_level == 1) {
        btns[n] = "\u2191\u2193"; labels[n++] = "\u9009\u9879";
        btns[n] = "A"; labels[n++] = "\u4fee\u6539";
        btns[n] = "\u2190\u2192"; labels[n++] = "\u7ffb\u9875";
        btns[n] = "B"; labels[n++] = "\u56de\u5206\u7ec4";
    } else if (g_page == PAGE_SETTINGS) {
        btns[n] = "\u2191\u2193"; labels[n++] = "\u9009\u9879";
        btns[n] = "A"; labels[n++] = "\u786e\u5b9a";
        btns[n] = "\u2190\u2192"; labels[n++] = "\u7ffb\u9875";
        btns[n] = "B"; labels[n++] = "\u8fd4\u56de";
    } else {
        btns[n] = "\u2191\u2193"; labels[n++] = "\u9009\u62e9";
        btns[n] = "A"; labels[n++] = "\u786e\u8ba4";
        btns[n] = "B"; labels[n++] = "\u8fd4\u56de";
    }
    while (n > 3 && hint_items_width(btns, labels, n) > LW - 20) n--;
    help_bar(btns, labels, n, 14);
}

static void render_top_strip(void)
{
    if (g_set.hints) { render_hints(); return; }
    render_status_bar();
}

static void topbar(const char* title, const char* right, int back, const char* icon)
{
    int w = LW;
    int y = hint_off() + TOPBAR_H / 2 + 2;
    int x = 14;
    char fit[160];
    if (back) {
        icon_aa(x + 8, y, "back", T->highlight, 11);
        x += 28;
    }
    TX(x, y, clip_fit(TR(title), 24, w - x - 150, fit, sizeof(fit)), 24, T->fg, "lm");
    int rx = w - 14;
    if (icon) {
        icon_aa(rx - 10, y, icon, T->text_sub, 10);
        rx -= 34;
    }
    if (right && *right) TX(rx, y, TR(right), 17, T->text_sub, "rm");
    gfx_line(0, hint_off() + TOPBAR_H + 2, w, hint_off() + TOPBAR_H + 2, tint(T->fg, 0.10), 1);
}

static void render_nav(void)
{
    int w = LW, h = LH;
    int top = h - NAV_H;
    rect_b(0, top, w, h, T->bg);
    gfx_line(0, top, w, top, tint(T->fg, 0.10), 1);
    double step = w / 3.0;
    for (int i = 0; i < 3; i++) {
        int cx = (int)(step * (i + 0.5));
        int cy = top + NAV_H / 2;
        int sel = (i == g_page);
        int focused = (g_focus == FOCUS_NAV && i == g_nav_sel);
        const char* label = TR(PAGE_LABELS[i]);
        int ir = 11, gap = 11;
        int tw = measure(label, 16);
        int gw = ir * 2 + gap + tw;
        int x0 = cx - gw / 2;
        int pad = 16;
        if (sel || focused) {
            int pw = gw + pad * 2;
            int ph = 20;
            if (sel) rr_b(cx - pw / 2, cy - ph, cx + pw / 2, cy + ph, ph, tint(T->highlight, 0.12));
            if (focused) rr_b_stroke(cx - pw / 2, cy - ph, cx + pw / 2, cy + ph, ph, 2, T->accent);
        }
        uint32_t col = sel ? T->highlight : tint(T->fg, 0.55);
        icon_aa(x0 + ir, cy, PAGE_ICONS[i], col, ir);
        TX(x0 + ir * 2 + gap, cy, label, 16, col, "lm");
    }
    render_top_strip();
}

static void render_toast(void)
{
    if (!g_toast[0] || now_s() >= g_toast_until) { g_toast[0] = 0; return; }
    int w = LW;
    int tw = measure(g_toast, 18) + 48;
    int x0 = (w - tw) / 2;
    if (x0 < 6) x0 = 6;
    int y0 = 6, y1 = y0 + 36;
    overlay_rr(x0, y0, x0 + tw, y1, 18, 0x0e1016, 0.62);
    rr_b_stroke(x0, y0, x0 + tw, y1, 18, 2, tint(T->highlight, 0.55));
    text_centered(x0 + tw / 2, y0 + 18, g_toast, 18, 0xFFFFFF, 0, 0);
}

/* ---------------- deferred cover prefetch ---------------- */
#define DEFER_N 16
static char g_defer[DEFER_N][SONG_PATH];
static int  g_defer_n = 0;

static void defer_prefetch(const char* song_path)
{
    for (int i = 0; i < g_defer_n; i++)
        if (!strcmp(g_defer[i], song_path)) return;
    if (g_defer_n >= DEFER_N) return;
    snprintf(g_defer[g_defer_n++], sizeof(g_defer[0]), "%s", song_path);
}

static void flush_defer(void)
{
    for (int i = 0; i < g_defer_n; i++) cov_request(g_defer[i]);
    g_defer_n = 0;
}

/* ---------------- music library views ---------------- */
// group list = [favourites][all songs] + folders (same as H700)
static int group_total(void) { return 2 + lib_folder_count(); }

static const char* group_name(int gi)
{
    if (gi == 0) return "\u7ea2\u5fc3\u6536\u85cf";
    if (gi == 1) return "\u5168\u90e8\u6b4c\u66f2";
    Folder* f = lib_folder(gi - 2);
    return f ? f->name : "?";
}

static const char* group_key(int gi)
{
    if (gi == 0) return GRP_FAV;
    if (gi == 1) return GRP_ALL;
    Folder* f = lib_folder(gi - 2);
    return f ? f->path : "";
}

static int group_count(int gi)
{
    if (gi == 0) return fav_count();
    if (gi == 1) return lib_count();
    Folder* f = lib_folder(gi - 2);
    return f ? f->count : 0;
}

static int group_songs(int gi, Song** out, int max)
{
    if (gi == 0) return lib_fav_songs(out, max, g_set.sort_idx);
    if (gi == 1) return lib_all_songs(out, max, g_set.sort_idx);
    return lib_folder_songs(gi - 2, out, max);
}

static int group_visible(void)
{
    int min_songs = MIN_SONGS[g_set.min_songs_idx % 5];
    int n = 0;
    for (int i = 0; i < group_total(); i++) {
        if (i >= 2 && group_count(i) < min_songs) continue;
        n++;
    }
    return n;
}

static int group_at(int vis)
{
    int min_songs = MIN_SONGS[g_set.min_songs_idx % 5];
    int k = 0;
    for (int i = 0; i < group_total(); i++) {
        if (i >= 2 && group_count(i) < min_songs) continue;
        if (k == vis) return i;
        k++;
    }
    return -1;
}

static int current_song_index(Song** list, int n)
{
    Song* cur = pl_cur(&g_pl);
    if (!cur) return 0;
    for (int i = 0; i < n; i++)
        if (list[i] == cur || !strcmp(list[i]->path, cur->path)) return i;
    return 0;
}

static void open_folder(int gi)
{
    g_folder_idx = gi;
    g_fold_n = group_songs(gi, g_fold_list, LIB_MAX);
    g_level = LEVEL_FOLDER;
    g_song_sel = current_song_index(g_fold_list, g_fold_n);
    g_song_scroll = 0;
}

static void folder_row(int x, int y, int w, int hh, int gi, int selected, int has_current)
{
    if (selected) {
        rr_b(x, y, x + w, y + hh, 10, tint(T->highlight, 0.12));
        rr_b(x, y + 8, x + 4, y + hh - 8, 2, T->highlight);
    }
    int box = 40;
    int iy = y + (hh - box) / 2;
    const char* key = group_key(gi);
    const char* icon = "folder";
    uint32_t ibg, ifg;
    if (!strcmp(key, GRP_FAV)) { icon = "heart"; ibg = tint(T->heart, 0.16); ifg = T->heart; }
    else if (!strcmp(key, GRP_ALL)) { icon = "queue"; ibg = tint(T->highlight, 0.16); ifg = T->highlight; }
    else { ibg = tint(T->fg, 0.10); ifg = tint(T->fg, 0.62); }
    rr_b(x + 12, iy, x + 12 + box, iy + box, 8, ibg);
    icon_aa(x + 12 + box / 2, iy + box / 2, icon, ifg, 13);
    int tx = x + 12 + box + 14;
    char fit[160];
    TX(tx, y + hh / 2 - 9, clip_fit(TR(group_name(gi)), 22, w - 150, fit, sizeof(fit)),
       22, T->fg, "lm");
    char cnt[48];
    snprintf(cnt, sizeof(cnt), TR("%d \u9996"), group_count(gi));
    TX(tx, y + hh / 2 + 12, cnt, 15, T->text_sub, "lm");
    int rx = x + w - 16;
    if (has_current) icon_aa(rx - 8, y + hh / 2, "play", T->highlight, 9);
    else icon_aa(rx, y + hh / 2, "chevron", tint(T->fg, 0.35), 9);
}

static void song_row(int x, int y, int w, int hh, int i, Song* s, int selected, int playing)
{
    if (selected) {
        rr_b(x, y, x + w, y + hh, 10, tint(T->highlight, 0.12));
        rr_b(x, y + 6, x + 4, y + hh - 6, 2, T->highlight);
    }
    int tx = x + 14;
    if (!g_set.simplified) {
        char mark[16];
        if (playing) snprintf(mark, sizeof(mark), "\u25b6");
        else snprintf(mark, sizeof(mark), "%d", i + 1);
        TX(tx + 12, y + hh / 2, mark, 15, playing ? T->highlight : T->text_sub, "mm");
        tx += 28;
    }
    int ts = 40;
    int ty = y + (hh - ts) / 2;
    rr_b(tx, ty, tx + ts, ty + ts, 6, T->button);
    const Img* im = cov_peek(s->path);
    if (im) {
        gfx_img(tx, ty, ts + 1, ts + 1, im, 1, 6);
    } else {
        // H700 fallback: the static turntable thumbnail
        const Img* df = as_deckfull();
        if (df && df->rgba) gfx_img(tx, ty, ts + 1, ts + 1, df, 1, 6);
        else icon_aa(tx + ts / 2, ty + ts / 2, "note", tint(T->fg, 0.40), 11);
        defer_prefetch(s->path);
    }
    tx += ts + 14;
    uint32_t col = playing ? T->highlight : T->fg;
    char sub[220], fit[220];
    const char* a = s->artist[0] ? s->artist : s->folder;
    if (s->duration > 0) {
        char t1[24];
        fmt_time(t1, sizeof(t1), s->duration);
        snprintf(sub, sizeof(sub), "%s \u00b7 %s", a, t1);
    } else {
        snprintf(sub, sizeof(sub), "%s", a);
    }
    int maxw = w - (tx - x) - 60;
    if (maxw < 40) maxw = 40;
    TX(tx, y + hh / 2 - 9, clip_fit(s->title, 21, maxw, fit, sizeof(fit)), 21, col, "lm");
    TX(tx, y + hh / 2 + 12, clip_fit(sub, 14, maxw, fit, sizeof(fit)), 14, T->text_sub, "lm");
    if (fav_has(s->path)) icon_aa(x + w - 22, y + hh / 2, "heart", T->heart, 9);
}

static void empty_hint(int top, int bottom, const char* msg)
{
    int w = LW;
    int cy = (top + bottom) / 2;
    icon_aa(w / 2, cy - 46, "note", tint(T->fg, 0.35), 30);
    text_centered(w / 2, cy + 6, TR(msg && *msg ? msg : "\u6ca1\u6709\u627e\u5230\u97f3\u4e50\u6587\u4ef6"),
                  22, T->text_sub, 0, 0);
    text_centered(w / 2, cy + 34, TR("\u628a\u6b4c\u66f2\u653e\u8fdb SD \u5361 music \u76ee\u5f55\u540e\u91cd\u65b0\u626b\u63cf"),
                  15, tint(T->fg, 0.45), 0, 0);
}

static void render_lib_root(int w, int h)
{
    int n = group_visible();
    Song* cur = pl_cur(&g_pl);
    char right[48];
    snprintf(right, sizeof(right), "%d \u4e2a\u6587\u4ef6\u5939", n > 2 ? n - 2 : 0);
    topbar("\u97f3\u4e50\u5e93", right, 0, "search");
    int top = chrome_top() + 6;
    int rows = page_rows(ROW_H);
    if (g_root_sel >= g_root_scroll + rows) g_root_scroll = g_root_sel - rows + 1;
    else if (g_root_sel < g_root_scroll) g_root_scroll = g_root_sel;
    if (g_root_scroll < 0) g_root_scroll = 0;
    if (!n) {
        empty_hint(top, h - NAV_H - 8, NULL);
        return;
    }
    for (int i = g_root_scroll; i < n && i < g_root_scroll + rows; i++) {
        int gi = group_at(i);
        if (gi < 0) continue;
        int hc = 0;
        if (cur) {
            Song* tmp[80];
            int tn = group_songs(gi, tmp, 80);
            for (int k = 0; k < tn; k++)
                if (tmp[k] == cur) { hc = 1; break; }
        }
        int y = top + (i - g_root_scroll) * ROW_H;
        folder_row(12, y, w - 24, ROW_H - 6, gi, i == g_root_sel, hc);
    }
    /* Few songs found -> this Switch hides non-ASCII file names (pitfall 31).
     * Tell the user to rename to pinyin / English on a PC. */
    if (!g_scanning && lib_count() < 10) {
        int ny = h - NAV_H - 66;
        rr_b(12, ny, w - 12, ny + 58, 10, tint(T->heart, 0.14));
        rr_b_stroke(12, ny, w - 12, ny + 58, 10, 2, tint(T->heart, 0.5));
        TX(24, ny + 16, TR("\u26a0 \u53ea\u627e\u5230 \u5f88\u5c11\u7684\u6b4c\u66f2"), 17, T->heart, "lm");
        TX(24, ny + 38, TR("\u8fd9\u53f0 Switch \u8bfb\u4e0d\u4e86\u4e2d/\u65e5\u6587\u6587\u4ef6\u540d;\u8bf7\u5728\u7535\u8111\u4e0a\u6539\u4e3a\u62fc\u97f3/\u82f1\u6587\u540d\u518d\u626b\u63cf"), 14, T->fg, "lm");
    }
}

static void render_lib_folder(int w, int h)
{
    int n = g_fold_n;
    Song* cur = pl_cur(&g_pl);
    int idx = cur ? current_song_index(g_fold_list, n) : 0;
    char right[32];
    if (n) snprintf(right, sizeof(right), "%d/%d", idx + 1 < 1 ? 1 : idx + 1, n);
    else snprintf(right, sizeof(right), "0/0");
    topbar(group_name(g_folder_idx), right, 1, "refresh");
    int top = chrome_top() + 6;
    int rows = page_rows(SONG_ROW_H);
    int bottom = h - NAV_H - 8;
    if (g_song_sel >= g_song_scroll + rows) g_song_scroll = g_song_sel - rows + 1;
    else if (g_song_sel < g_song_scroll) g_song_scroll = g_song_sel;
    if (g_song_scroll < 0) g_song_scroll = 0;
    if (!n) {
        empty_hint(top, bottom, "\u8fd9\u4e2a\u6587\u4ef6\u5939\u6ca1\u6709\u6b4c\u66f2");
        return;
    }
    for (int i = g_song_scroll; i < n && i < g_song_scroll + rows; i++) {
        int y = top + (i - g_song_scroll) * SONG_ROW_H;
        song_row(12, y, w - 24, SONG_ROW_H - 4, i, g_fold_list[i], i == g_song_sel,
                 cur && g_fold_list[i] == cur);
    }
}

static void render_library(void)
{
    if (g_level == LEVEL_ROOT) render_lib_root(LW, LH);
    else render_lib_folder(LW, LH);
}

/* ---------------- search (H700 on-screen keyboard + tiered matching) ---------------- */
static char _py_letter(uint32_t cp)
{
    if (cp < 0x4E00 || cp > 0x9FFF) return 0;
    int lo = 0, hi = PY_N - 1;
    while (lo <= hi) {
        int mid = (lo + hi) / 2;
        if (PY_CP[mid] == cp) return PY_CH[mid];
        if (PY_CP[mid] < cp) lo = mid + 1;
        else hi = mid - 1;
    }
    return 0;
}

// H700 _initials(): ascii word initials + GB2312 pinyin initials
static void initials_of(const char* text, char* out, int cap)
{
    int o = 0;
    int new_word = 1;
    const uint8_t* p = (const uint8_t*)text;
    uint32_t cp;
    while (*p && o + 1 < cap) {
        ssize_t n = decode_utf8(&cp, p);
        if (n <= 0) break;
        p += n;
        if (cp >= 0x4E00 && cp <= 0x9FFF) {
            char l = _py_letter(cp);
            if (l) out[o++] = l;
            new_word = 1;
        } else if (cp < 128 && isalnum((int)cp)) {
            if (isalpha((int)cp)) {
                if (new_word) { out[o++] = (char)tolower((int)cp); new_word = 0; }
            } else {
                out[o++] = (char)cp;
                new_word = 1;
            }
        } else {
            new_word = 1;
        }
    }
    out[o] = 0;
}

static int contains_ic2(const char* hay, const char* q)
{
    return hay && q && *q && str_icontains(hay, q);
}

static void str_lower_into(const char* s, char* out, int cap)
{
    int i = 0;
    for (; s[i] && i + 1 < cap; i++) out[i] = (char)tolower((unsigned char)s[i]);
    out[i] = 0;
}

static int match_tier(Song* s, const char* q)
{
    char lo[SONG_TXT];
    char base[SONG_PATH];
    str_lower_into(s->title, lo, sizeof(lo));
    path_base(s->path, base, sizeof(base));
    char base_l[SONG_PATH];
    str_lower_into(base, base_l, sizeof(base_l));
    if (contains_ic2(lo, q) || contains_ic2(base_l, q)) return 0;
    char ini[SONG_TXT], ini2[SONG_PATH];
    initials_of(s->title, ini, sizeof(ini));
    initials_of(base, ini2, sizeof(ini2));
    if (contains_ic2(ini, q) || contains_ic2(ini2, q)) return 1;
    char la[128], lb[128], ia[128], ib[128];
    str_lower_into(s->artist, la, sizeof(la));
    str_lower_into(s->album, lb, sizeof(lb));
    initials_of(s->artist, ia, sizeof(ia));
    initials_of(s->album, ib, sizeof(ib));
    if (contains_ic2(la, q) || contains_ic2(lb, q) || contains_ic2(ia, q) || contains_ic2(ib, q))
        return 2;
    char lf[160];
    str_lower_into(s->folder, lf, sizeof(lf));
    if (contains_ic2(lf, q)) return 3;
    return -1;
}

static void run_search(void)
{
    char q[96];
    snprintf(q, sizeof(q), "%s", g_query);
    char* tq = str_trim(q);
    str_lower_into(tq, q, sizeof(q));
    g_nres = 0;
    if (!q[0]) { g_res_sel = 0; g_res_scroll = 0; return; }

    static int tier[LIB_MAX], prefix[LIB_MAX];
    static Song* tmp[LIB_MAX];
    int n = 0;
    for (int i = 0; i < lib_count() && n < LIB_MAX; i++) {
        Song* s = lib_song(i);
        int t = match_tier(s, q);
        if (t < 0) continue;
        char lo[SONG_TXT], base[SONG_PATH];
        str_lower_into(s->title, lo, sizeof(lo));
        path_base(s->path, base, sizeof(base));
        char base_l[SONG_PATH];
        str_lower_into(base, base_l, sizeof(base_l));
        char ini[SONG_TXT];
        initials_of(s->title, ini, sizeof(ini));
        int pre = (!strncmp(lo, q, strlen(q)) || !strncmp(base_l, q, strlen(q)) ||
                   !strncmp(ini, q, strlen(q))) ? 0 : 1;
        tier[n] = t; prefix[n] = pre; tmp[n] = s; n++;
    }
    // secondary: current sort mode, primary: tier then prefix (stable insertion passes)
    lib_sort(tmp, n, g_set.sort_idx);
    for (int i = 1; i < n; i++) {
        Song* ks = tmp[i]; int kt = tier[i], kp = prefix[i];
        int j = i - 1;
        while (j >= 0 && (tier[j] > kt || (tier[j] == kt && prefix[j] > kp))) {
            tmp[j + 1] = tmp[j]; tier[j + 1] = tier[j]; prefix[j + 1] = prefix[j]; j--;
        }
        tmp[j + 1] = ks; tier[j + 1] = kt; prefix[j + 1] = kp;
    }
    for (int i = 0; i < n; i++) g_results[i] = tmp[i];
    g_nres = n;
    g_res_sel = 0;
    g_res_scroll = 0;
}

static void enter_search(void)
{
    g_searching = 1;
    g_search_view = 0;
    g_query[0] = 0;
    g_sk_row = 0;
    g_sk_col = 0;
    g_nres = 0;
    g_res_sel = 0;
    g_res_scroll = 0;
    mlog("enter search");
}

static void exit_search(void)
{
    g_searching = 0;
    g_search_view = 0;
    g_query[0] = 0;
    g_nres = 0;
}

static void refresh_results(void)
{
    run_search();
    g_res_sel = 0;
    g_res_scroll = 0;
    g_search_view = 0;
}

static void render_keyboard(int w, int y)
{
    int ncol = 10;
    int pad = 6;
    int kw = (w - 24 - pad * (ncol - 1)) / ncol;
    int kh = 40;
    for (int r = 0; r < 4; r++) {
        const char* row = KEY_ROWS[r];
        for (int c = 0; row[c]; c++) {
            int x0 = 12 + c * (kw + pad);
            int y0 = y + r * (kh + pad);
            int sel = (r == g_sk_row && c == g_sk_col);
            uint32_t bg = sel ? tint(T->highlight, 0.22) : tint(T->fg, 0.08);
            rr_b(x0, y0, x0 + kw, y0 + kh, 8, bg);
            if (sel) rr_b_stroke(x0, y0, x0 + kw, y0 + kh, 8, 2, T->highlight);
            char ch[8];
            if (row[c] == ' ') snprintf(ch, sizeof(ch), "\u2423");
            else snprintf(ch, sizeof(ch), "%c", row[c]);
            text_centered(x0 + kw / 2, y0 + kh / 2, ch, 22, T->fg, 0, 0);
        }
    }
}

static void render_search_results(int w, int h, int top)
{
    int n = g_nres;
    if (!g_query[0]) {
        text_centered(w / 2, top + 40, TR("\u8f93\u5165\u5173\u952e\u8bcd\u2026"), 20, T->text_sub, 0, 0);
        return;
    }
    if (!n) {
        text_centered(w / 2, top + 40, TR("\u65e0\u5339\u914d\u6b4c\u66f2"), 20, T->text_sub, 0, 0);
        return;
    }
    int rh = SONG_ROW_H;
    int page = page_rows(rh);
    if (g_res_sel >= g_res_scroll + page) g_res_scroll = g_res_sel - page + 1;
    else if (g_res_sel < g_res_scroll) g_res_scroll = g_res_sel;
    if (g_res_scroll < 0) g_res_scroll = 0;
    for (int i = g_res_scroll; i < n && i < g_res_scroll + page; i++) {
        int y = top + (i - g_res_scroll) * rh;
        song_row(12, y, w - 24, rh - 4, i, g_results[i], i == g_res_sel, 0);
    }
}

static void render_search(void)
{
    int w = LW, h = LH;
    char right[40];
    snprintf(right, sizeof(right), "%d \u9996", g_nres);
    topbar("\u641c\u7d22", right, 0, NULL);
    int top = chrome_top() + 6;
    rr_b(12, top, w - 12, top + 44, 10, tint(T->fg, 0.08));
    rr_b_stroke(12, top, w - 12, top + 44, 10, 2, tint(T->highlight, 0.5));
    const char* shown = g_query[0] ? g_query : TR("\u8f93\u5165\u5173\u952e\u8bcd\u2026");
    char fit[128];
    TX(24, top + 22, clip_fit(shown, 24, w - 60, fit, sizeof(fit)), 24,
       g_query[0] ? T->fg : T->text_sub, "lm");
    int y = top + 52;
    if (g_search_view == 1) {
        render_search_results(w, h, y);
        const char* b[] = { "A", "B", "\u2191\u2193" };
        const char* l[] = { "\u64ad\u653e", "\u952e\u76d8", "\u9009\u62e9" };
        help_bar(b, l, 3, h - 22);
        return;
    }
    render_keyboard(w, y);
    const char* b[] = { "A", "B", "X", "Y" };
    const char* l[] = { "\u8f93\u5165", "\u9000\u683c/\u9000\u51fa", "\u6e05\u7a7a", "\u7ed3\u679c" };
    help_bar(b, l, 4, h - 22);
}

/* ---------------- turntable (no-cover artwork) ---------------- */
#define SCL(v) ((int)lroundf((float)(v) * 1.3333333f))

static unsigned char* g_vbuf = NULL;
static int g_vbuf_cap = 0, g_vside = 0, g_vang = -9999;
static Img g_vimg;

static void vinyl_frame(int side_logical, double angle)
{
    const Img* base = as_disk();
    int S = SCL(side_logical);
    if (!base->rgba || S < 16) return;
    int need = S * S * 4;
    if (need > g_vbuf_cap) {
        free(g_vbuf);
        g_vbuf = (unsigned char*)malloc((size_t)need);
        g_vbuf_cap = g_vbuf ? need : 0;
        g_vside = 0;
        if (!g_vbuf) return;
    }
    int steps = (int)lround(360.0 / VINYL_STEP);
    int q = (int)lround(angle / VINYL_STEP) % steps;
    if (q < 0) q += steps;
    if (g_vside == S && g_vang == q) return;
    g_vside = S;
    g_vang = q;

    double rad = q * VINYL_STEP * M_PI / 180.0;
    double ca = cos(rad), sa = sin(rad);
    double sc = (double)base->w / (double)S;
    double cb = (base->w - 1) / 2.0;
    double cd = (S - 1) / 2.0;
    for (int j = 0; j < S; j++) {
        unsigned char* dst = g_vbuf + (size_t)j * S * 4;
        double dy = j - cd;
        for (int i = 0; i < S; i++) {
            double dx = i - cd;
            double sxf = (dx * ca - dy * sa) * sc + cb;
            double syf = (dx * sa + dy * ca) * sc + cb;
            int x0 = (int)floor(sxf), y0 = (int)floor(syf);
            if (x0 < 0) x0 = 0;
            if (x0 > base->w - 1) x0 = base->w - 1;
            int x1 = x0 + 1; if (x1 > base->w - 1) x1 = base->w - 1;
            int yy0 = y0 < 0 ? 0 : (y0 > base->h - 1 ? base->h - 1 : y0);
            int yy1 = yy0 + 1; if (yy1 > base->h - 1) yy1 = base->h - 1;
            double wx = sxf - floor(sxf), wy = syf - floor(syf);
            const unsigned char* p00 = base->rgba + ((size_t)yy0 * base->w + x0) * 4;
            const unsigned char* p10 = base->rgba + ((size_t)yy0 * base->w + x1) * 4;
            const unsigned char* p01 = base->rgba + ((size_t)yy1 * base->w + x0) * 4;
            const unsigned char* p11 = base->rgba + ((size_t)yy1 * base->w + x1) * 4;
            for (int c = 0; c < 3; c++) {
                double t = p00[c] * (1 - wx) + p10[c] * wx;
                double b = p01[c] * (1 - wx) + p11[c] * wx;
                dst[i * 4 + c] = (unsigned char)(t * (1 - wy) + b * wy);
            }
            // circular alpha mask: sample proportionally so the mask scales with the image
            int mj = (int)((long long)j * base->h / S);
            int mi = (int)((long long)i * base->w / S);
            if (mj >= base->h) mj = base->h - 1;
            if (mi >= base->w) mi = base->w - 1;
            dst[i * 4 + 3] = base->rgba[((size_t)mj * base->w + mi) * 4 + 3];
        }
    }
    g_vimg.rgba = g_vbuf;
    g_vimg.w = S;
    g_vimg.h = S;
}

static void draw_tonearm(int x0, int y0, int x1, int y1, double pos_sec, double dur_sec)
{
    int W = x1 - x0;
    if (W < 60) return;
    double cx = x0 + W * DECK_DISK_CX, cy = y0 + W * DECK_DISK_CY;
    double rd = W * DECK_DISK_R;
    double px = x0 + W * DECK_PIVOT_X, py = y0 + W * DECK_PIVOT_Y;
    double arm = W * DECK_ARM;
    double lift = g_arm_lift;
    double k = (dur_sec > 0) ? pos_sec / dur_sec : 0.0;
    if (k < 0) k = 0;
    if (k > 1) k = 1;
    double rho = rd * (DECK_RHO_A - (DECK_RHO_A - DECK_RHO_B) * k);
    double dx0 = px - cx, dy0 = py - cy;
    double dd = sqrt(dx0 * dx0 + dy0 * dy0);
    if (dd < 1) return;
    double a = (rho * rho + dd * dd - arm * arm) / (2.0 * dd);
    double h2 = rho * rho - a * a;
    double h = h2 > 0 ? sqrt(h2) : 0.0;
    double ux = dx0 / dd, uy = dy0 / dd;
    double tx = cx + a * ux - h * uy;
    double ty = cy + a * uy + h * ux;
    if (lift > 0.001) {
        double ang = -DECK_LIFT * lift * M_PI / 180.0;
        double c = cos(ang), s = sin(ang);
        double ddx = tx - px, ddy = ty - py;
        tx = px + ddx * c - ddy * s;
        ty = py + ddx * s + ddy * c;
    }
    int lw_tube = (int)(rd * 0.030); if (lw_tube < 1) lw_tube = 1;
    int lw_edge = (int)(rd * 0.010); if (lw_edge < 1) lw_edge = 1;
    gfx_line((int)px, (int)(py + rd * 0.016), (int)tx, (int)(ty + rd * 0.016), 0x080604, lw_tube);
    gfx_line((int)px, (int)py, (int)tx, (int)ty, 0x2C2E34, lw_tube);
    // highlight along the tube
    double vx = tx - px, vy = ty - py;
    double ln = sqrt(vx * vx + vy * vy);
    if (ln > 1) {
        double nx = -vy / ln, ny = vx / ln;
        gfx_line((int)(px + nx * rd * 0.006), (int)(py + ny * rd * 0.006),
                 (int)(tx + nx * rd * 0.005), (int)(ty + ny * rd * 0.005), 0x5C616B, lw_edge);
    }
    int tw = (int)(rd * 0.014); if (tw < 1) tw = 1;
    gfx_circle((int)tx, (int)ty, tw, 0xBAC0CA);
    int cw = (int)(rd * 0.030); if (cw < 2) cw = 2;
    gfx_circle((int)px, (int)py, cw, 0x2E3036);
    gfx_ring((int)px, (int)py, cw, 2, 0x969CA6);
    gfx_circle((int)px, (int)py, cw / 3, 0xC8CED8);
}

static const Img* current_cover(void)
{
    Song* cur = pl_cur(&g_pl);
    if (!cur) return NULL;
    return cov_peek(cur->path);
}

static int video_note(void)
{
    Song* cur = pl_cur(&g_pl);
    return cur && is_video_ext(cur->path);
}

static void draw_deck(int x0, int y0, int x1, int y1)
{
    int w = x1 - x0, h = y1 - y0;
    if (w < 40 || h < 40) return;
    const Img* deck = as_deck();
    if (deck->rgba) gfx_img(x0, y0, w, h, deck, 0, 0);
    int rd = (int)(w * DECK_DISK_R);
    vinyl_frame(rd * 2, g_cover_angle);
    if (g_vimg.rgba)
        gfx_img(x0 + (int)(w * DECK_DISK_CX) - rd, y0 + (int)(h * DECK_DISK_CY) - rd,
                rd * 2, rd * 2, &g_vimg, 0, 0);
}

static int draw_slide(int x0, int y0, int x1, int y1, int rounded)
{
    if (!g_slide_t) return 0;
    double k = (now_s() - g_slide_t) / SLIDE_S;
    if (k >= 1.0) { g_slide_t = 0; g_slide_old = NULL; return 0; }
    int w = x1 - x0, h = y1 - y0;
    if (w < 8 || h < 8) return 0;
    const Img* cov = current_cover();
    if (g_slide_old && g_slide_old->rgba)
        gfx_img_a(x0, y0, w, h, g_slide_old, 1, rounded, (int)((1.0 - k) * 255));
    if (cov && cov->rgba)
        gfx_img_a(x0, y0, w, h, cov, 1, rounded, (int)(k * 255));
    return 1;
}

/* ---------------- lyrics ---------------- */
static double lyric_offset(void)
{
    int i = g_set.lyric_offset_idx;
    if (i < 0 || i >= 7) i = 3;
    return OFFSETS[i];
}

static void render_lyrics(int x, int y, int wmax, int hmax)
{
    int offset_i = g_set.lyric_offset_idx;
    if (offset_i < 0 || offset_i >= 7) offset_i = 3;
    (void)offset_i;
    int size = LYRIC_SIZES[g_set.lyric_size % 5];
    int cy = y + (LYRIC_HEAD + size / 2 > hmax / 2 ? LYRIC_HEAD + size / 2 : hmax / 2);

    if (!lyr_usable(&g_lyrics)) {
        if (video_note()) {
            text_centered(x + wmax / 2, cy - 15, TR("\u5f53\u524d\u662f\u89c6\u9891\u6587\u4ef6"),
                          20, T->text_sub, wmax, 0);
            text_centered(x + wmax / 2, cy + 15, TR("\u4e0d\u8054\u7f51\u83b7\u53d6 \u6b4c\u8bcd/\u5c01\u9762 \u4fe1\u606f"),
                          18, tint(T->text_sub, 0.75), wmax, 0);
            return;
        }
        const char* msg;
        if (g_lyr_state == LYR_PENDING) msg = "\u6b63\u5728\u83b7\u53d6\u6b4c\u8bcd\u2026";
        else if (g_lyr_state == LYR_NONE) msg = "\u672a\u627e\u5230\u5339\u914d\u6b4c\u8bcd";
        else if (!g_set.online_lyrics) msg = "\u672a\u5f00\u542f\u5728\u7ebf\u6b4c\u8bcd";
        else msg = "\u6682\u65e0\u6b4c\u8bcd";
        text_centered(x + wmax / 2, cy, TR(msg), 20, T->text_sub, wmax, 0);
        return;
    }
    double pos = g_pos;
    int idx = lyr_active(&g_lyrics, pos, lyric_offset());
    if (g_lyrics.plain) {
        int top = y + LYRIC_HEAD;
        int step = size + 8;
        int maxl = (y + hmax - top) / step;
        if (maxl < 1) maxl = 1;
        char fit[LYR_TEXT];
        for (int k = 0; k < g_lyrics.n && k < maxl; k++) {
            TX(x, top + k * step, clip_fit(g_lyrics.lines[k].text, size, wmax, fit, sizeof(fit)),
               size, T->text_sub, "la");
        }
        return;
    }
    if (idx < 0) {
        text_centered(x + wmax / 2, cy, g_lyrics.lines[0].text, size, tint(T->fg, 0.28), wmax, 0);
        return;
    }
    // Show 5 lines centred on the active line (current +/- 2); outer pair dimmer.
    int step = size + 12;
    for (int d = -2; d <= 2; d++) {
        int li = idx + d;
        if (li < 0 || li >= g_lyrics.n) continue;
        int ly = cy + d * step;
        if (d == 0)
            text_centered(x + wmax / 2, ly, g_lyrics.lines[li].text, size, T->fg, wmax, 1);
        else {
            double a = (d == -1 || d == 1) ? 0.30 : 0.16;
            text_centered(x + wmax / 2, ly, g_lyrics.lines[li].text, size - 3,
                          tint(T->fg, a), wmax, 0);
        }
    }
}

/* ---------------- player page widgets ---------------- */
static void thin_slider(int x0, int y, int x1, double ratio)
{
    if (ratio < 0) ratio = 0;
    if (ratio > 1) ratio = 1;
    gfx_line(x0, y, x1, y, tint(T->fg, 0.15), 2);
    int px = x0 + (int)((x1 - x0) * ratio);
    gfx_line(x0, y, px, y, tint(T->accent, 0.45), 2);
    gfx_circle(px, y, 6, T->accent);
}

static void thin_slider_dark(int x0, int y, int x1, double ratio)
{
    if (ratio < 0) ratio = 0;
    if (ratio > 1) ratio = 1;
    gfx_line(x0, y, x1, y, 0xFFFFFF, 2);
    int px = x0 + (int)((x1 - x0) * ratio);
    gfx_line(x0, y, px, y, T->accent, 3);
    gfx_circle(px, y, 6, 0xFFFFFF);
}

static int is_playing(void) { return g_playing && !g_paused; }

static void button_bar(int x0, int x1, int cy, int on_dark)
{
    Song* cur = pl_cur(&g_pl);
    struct { const char* kind; int r; } slots[5] = {
        { "mode", 13 }, { "prev", 13 }, { "play", 26 }, { "next", 13 }, { "heart", 12 }
    };
    int n = 5;
    double step = (double)(x1 - x0) / n;
    int playing = is_playing();
    int is_fav = cur && fav_has(cur->path);
    uint32_t fg = on_dark ? 0xFFFFFF : T->fg;
    uint32_t dim = on_dark ? 0xCFCFCF : T->text_sub;
    for (int i = 0; i < n; i++) {
        int cx = (int)(x0 + step * (i + 0.5));
        int r = slots[i].r;
        if (g_focus == FOCUS_CTRL && i == g_ctrl_sel % n)
            gfx_ring(cx, cy, r + 9, 2, on_dark ? 0xFFFFFF : T->accent);
        if (slots[i].kind[0] == 'p' && slots[i].kind[1] == 'l') {
            gfx_circle(cx, cy, r, T->accent);
            icon_aa(cx, cy, playing ? "pause" : "play", 0xFFFFFF, (int)(r * 0.54));
        } else if (!strcmp(slots[i].kind, "prev")) {
            icon_aa(cx, cy, "prev", fg, r);
        } else if (!strcmp(slots[i].kind, "next")) {
            icon_aa(cx, cy, "next", fg, r);
        } else if (!strcmp(slots[i].kind, "mode")) {
            icon_aa(cx, cy, mode_icon(), fg, r);
        } else {
            icon_aa(cx, cy, "heart", is_fav ? T->heart : dim, r);
        }
    }
}

static void render_player(void)
{
    int w = LW, h = LH;
    Song* cur = pl_cur(&g_pl);
    int bottom = h - NAV_H;
    int btn_cy = bottom - 38;
    int ty = btn_cy - 46;
    int slider_y = ty - 16;
    int top = hint_off() + 10;
    int ch = slider_y - top - 14;
    int cs = (int)((w < h ? w : h) * 0.5);
    if (ch < cs) cs = ch;
    int pad = 14;
    int cb0 = pad, cb1 = top + (ch - cs) / 2, cb2 = pad + cs, cb3 = cb1 + cs;
    int tx = pad + cs + 12;
    int tw = w - pad - tx;

    if (!cur) {
        /* Player page skeleton when the queue is empty: same layout as H700
         * with a song (deck placeholder, texts, slider, button bar), so the
         * page never collapses to a bare "not playing" line. */
        rr_b(cb0, cb1, cb2, cb3, 12, tint(T->highlight, 0.15));
        draw_deck(cb0, cb1, cb2, cb3);
        draw_tonearm(cb0, cb1, cb2, cb3, 0, 0);
        TX(tx, cb1 + 15, TR("\u672a\u5728\u64ad\u653e"), 26, T->fg, "lm");
        TX(tx, cb1 + 43, TR("\u4ece\u97f3\u4e50\u5e93\u9009\u62e9\u6b4c\u66f2\u5f00\u59cb\u64ad\u653e"), 15, tint(T->fg, 0.6), "lm");
        text_centered(tx + tw / 2, cb1 + cs / 2 + 14, TR("\u64ad\u653e\u6b4c\u66f2\u540e\u663e\u793a\u6b4c\u8bcd"), 18, tint(T->fg, 0.3), tw, 0);
        thin_slider(pad, slider_y, w - pad, 0);
        TX(pad, ty, "0:00", 13, tint(T->fg, 0.5), "lm");
        if (!g_set.simplified) text_centered(w / 2, ty, "0/0", 13, tint(T->fg, 0.4), 0, 0);
        TX(w - pad, ty, "0:00", 13, tint(T->fg, 0.5), "rm");
        button_bar(pad, w - pad, btn_cy, 0);
        return;
    }
    rr_b(cb0, cb1, cb2, cb3, 12, tint(T->highlight, 0.15));
    const Img* cov = current_cover();
    if (!draw_slide(cb0, cb1, cb2, cb3, 12)) {
        if (cov && cov->rgba) gfx_img(cb0, cb1, cb2 - cb0, cb3 - cb1, cov, 1, 12);
        else draw_deck(cb0, cb1, cb2, cb3);
    }
    char fit[220];
    TX(tx, cb1 + 15, clip_fit(cur->title, 26, tw - 60, fit, sizeof(fit)), 26, T->fg, "lm");
    char sub[260];
    snprintf(sub, sizeof(sub), "%s - %s", cur->artist[0] ? cur->artist : "\u672a\u77e5\u6b4c\u624b",
             cur->album[0] ? cur->album : cur->folder);
    TX(tx, cb1 + 43, clip_fit(sub, 15, tw, fit, sizeof(fit)), 15, tint(T->fg, 0.6), "lm");
    render_lyrics(tx, cb1, tw, cs);

    double dur = g_dur > 0 ? g_dur : (cur->duration ? cur->duration : 0);
    double ratio = dur > 0 ? g_pos / dur : 0;
    thin_slider(pad, slider_y, w - pad, ratio);
    if (!(cov && cov->rgba)) draw_tonearm(cb0, cb1, cb2, cb3, g_pos, dur);
    char ts[24], td[24];
    fmt_time(ts, sizeof(ts), g_pos);
    fmt_time(td, sizeof(td), dur);
    TX(pad, ty, ts, 13, tint(T->fg, 0.5), "lm");
    if (!g_set.simplified) {
        char qj[32];
        snprintf(qj, sizeof(qj), "%d/%d", g_pl.index + 1, g_pl.n);
        text_centered(w / 2, ty, qj, 13, tint(T->fg, 0.4), 0, 0);
    }
    TX(w - pad, ty, td, 13, tint(T->fg, 0.5), "rm");
    button_bar(pad, w - pad, btn_cy, 0);
}

/* ---------------- fullscreen ---------------- */
static void render_full_lyrics(int x, int y, int wmax, int hmax)
{
    int w = LW, h = LH;
    if (!lyr_usable(&g_lyrics)) {
        if (g_chrome_hidden)
            text_centered(x + wmax / 2, h - 60, TR("\u6682\u65e0\u6b4c\u8bcd"), 20, 0x9AA3B2, wmax, 0);
        else
            text_centered(x + wmax / 2, y + hmax / 2, TR("\u6682\u65e0\u6b4c\u8bcd"), 24, 0xDDDDDD, wmax, 0);
        return;
    }
    double pos = g_pos;
    int idx = lyr_active(&g_lyrics, pos, lyric_offset());
    int cx = x + wmax / 2;
    int n = g_lyrics.n;
    if (g_chrome_hidden || !(current_cover() && current_cover()->rgba)) {
        int cur_y = g_chrome_hidden ? (h - 74) : 64;
        if (idx < 0) {
            text_centered(cx, cur_y, g_lyrics.lines[0].text, 22, 0xE8E8E8, wmax, 0);
            return;
        }
        text_centered(cx, cur_y, g_lyrics.lines[idx].text, 22, 0xFFFFFF, wmax, 0);
        if (idx + 1 < n)
            text_centered(cx, cur_y + 32, g_lyrics.lines[idx + 1].text, 18, 0x9AA3B2, wmax, 0);
        return;
    }
    if (idx < 0) {
        text_centered(cx, y + hmax / 2, g_lyrics.lines[0].text, 24, 0x8F97A6, wmax, 0);
        return;
    }
    text_centered(cx, y + hmax / 2, g_lyrics.lines[idx].text, 30, 0xFFFFFF, wmax, 1);
    if (idx - 1 >= 0)
        text_centered(cx, y + hmax / 2 - 44, g_lyrics.lines[idx - 1].text, 20, 0x8F97A6, wmax, 0);
    if (idx + 1 < n)
        text_centered(cx, y + hmax / 2 + 44, g_lyrics.lines[idx + 1].text, 20, 0x8F97A6, wmax, 0);
}

static void render_full(void)
{
    int w = LW, h = LH;
    Song* cur = pl_cur(&g_pl);
    if (!cur) { g_screen = SCR_NORMAL; return; }
    const Img* cov = current_cover();
    double dur = g_dur > 0 ? g_dur : (cur->duration ? cur->duration : 0);
    if (g_full_lyrics) {
        if (cov && cov->rgba) {
            gfx_img(0, 0, w, h, cov, 1, 0);
            overlay_b(0, 0, w, h, 0x000000, 0.45);
        } else {
            gfx_gradient(0, 0, w, h, 0x26313F, 0x0A0E14);
            int side, cyc;
            if (g_chrome_hidden) { side = (int)(h * 0.94); cyc = h / 2; }
            else { side = (int)((w < h ? w : h) * 0.56); cyc = (int)(h * 0.355); }
            int d0 = (w - side) / 2, d1 = cyc - side / 2;
            draw_deck(d0, d1, d0 + side, d1 + side);
            draw_tonearm(d0, d1, d0 + side, d1 + side, g_pos, dur);
            overlay_b(0, 0, w, h, 0x000000, 0.22);
        }
        render_full_lyrics(40, 40, w - 80, h - 190);
    } else {
        if (cov && cov->rgba) {
            // Keep the cover square: fit to screen height, centered, black bars L/R.
            rect_b(0, 0, w, h, 0x000000);
            int side = h;
            int cx0 = (w - side) / 2;
            gfx_img(cx0, 0, side, side, cov, 1, 0);
        } else {
            rect_b(0, 0, w, h, 0x000000);
            int side = (w < h ? w : h) - 150;
            int d0 = (w - side) / 2, d1 = (h - side) / 2 - 40;
            draw_deck(d0, d1, d0 + side, d1 + side);
            draw_tonearm(d0, d1, d0 + side, d1 + side, g_pos, dur);
        }
    }
    if (g_chrome_hidden) return;

    overlay_b(0, h - 176, w, h, 0x000000, 0.38);
    overlay_b(0, h - 132, w, h, 0x000000, 0.50);
    overlay_b(0, 0, w, 34, 0x000000, 0.35);
    char line[160];
    snprintf(line, sizeof(line), TR("\u5168\u5c4f \u00b7 %s"),
             TR(g_full_lyrics ? "\u6b4c\u8bcd\u5c42" : "\u5c01\u9762\u56fe"));
    TX(14, 17, line, 14, 0xFFFFFF, "lm");
    TX(w - 14, 17, TR("B \u9000\u51fa   Y \u5207\u6362   \u2190\u2192 \u00b110s"), 14, 0xFFFFFF, "rm");
    char fit[200];
    text_centered(w / 2, h - 158, clip_fit(cur->title, 26, w - 60, fit, sizeof(fit)),
                  26, 0xFFFFFF, 0, 1);
    snprintf(fit, sizeof(fit), "%s - %s", cur->artist[0] ? cur->artist : TR("\u672a\u77e5\u6b4c\u624b"),
             cur->album[0] ? cur->album : cur->folder);
    { char f2[200]; text_centered(w / 2, h - 136, clip_fit(fit, 14, w - 60, f2, sizeof(f2)), 14, 0xD8D8D8, 0, 0); }
    double ratio = dur > 0 ? g_pos / dur : 0;
    thin_slider_dark(24, h - 104, w - 24, ratio);
    char ts[24], td[24];
    fmt_time(ts, sizeof(ts), g_pos);
    fmt_time(td, sizeof(td), dur);
    TX(24, h - 88, ts, 13, 0xDDDDDD, "lm");
    char qj[32];
    snprintf(qj, sizeof(qj), "%d/%d", g_pl.index + 1, g_pl.n);
    text_centered(w / 2, h - 88, qj, 13, 0xBBBBBB, 0, 0);
    TX(w - 24, h - 88, td, 13, 0xDDDDDD, "rm");
    button_bar(24, w - 24, h - 40, 1);
}

/* ---------------- splash ---------------- */
static void render_splash(const char* status)
{
    int w = LW, h = LH;
    uint32_t bot = blend_hex(0x2196F3, 0x0D47A1, (double)(h - 1) / (double)h);
    gfx_gradient(0, 0, w, h, 0x2196F3, bot);
    const Img* logo = as_logo();
    if (logo->rgba) {
        int lw = 200, lh = 200;
        gfx_img(w / 2 - lw / 2, h / 2 - lh / 2 - 30, lw, lh, logo, 0, 0);
    }
    text_centered(w / 2, h / 2 + 96, "MuMuPlayer", 40, 0xFFFFFF, 0, 1);
    text_centered(w / 2, h / 2 + 134, TR("MuMu \u97f3\u4e50 \u00b7 Switch \u7248"), 16, 0xE3F2FD, 0, 0);
    if (status && status[0])
        text_centered(w / 2, h - 44, TR(status), 15, 0xE3F2FD, 0, 0);
    text_centered(w / 2, h - 20, MUMU_VERSION, 13, 0xBBDEFB, 0, 0);
}

/* ================= settings model ================= */
enum { RK_TOGGLE, RK_CYCLE, RK_FLAGS, RK_ACTION, RK_INFO };

typedef struct { const char* label; int* store; } Opt;

typedef struct {
    int kind;
    const char* key;
    const char* icon;
    const char* label;
    const char* sub;
    const char* right;
    int* store;
    const char* const* opts;
    int nopts;
    const Opt* items;
    int nitems;
    int dyn;                       /* 1 = theme names */
} Row;

typedef struct {
    const char* key;
    const char* label;
    const char* icon;
    Row rows[14];
    int nrows;
    int action;
} Group;

static Group g_groups[6];
static int g_ngroups = 0;

static const char* LYRIC_SIZE_OPTS[5] = { "\u5c0f", "\u9ed8\u8ba4", "\u5927",
                                          "\u7279\u5927", "\u8d85\u5927" };
static const char* OFFSET_OPTS[7] = { "-3.0 \u79d2", "-2.0 \u79d2", "-1.0 \u79d2",
                                      "\u4e0d\u540c\u6b65", "+1.0 \u79d2",
                                      "+2.0 \u79d2", "+3.0 \u79d2" };
static const char* MINSONG_OPTS[5] = { "\u4e0d\u8df3\u8fc7", "\u5c11\u4e8e 2 \u9996",
                                       "\u5c11\u4e8e 3 \u9996", "\u5c11\u4e8e 5 \u9996",
                                       "\u5c11\u4e8e 10 \u9996" };
static const char* SLEEP_OPTS[6] = { "\u672a\u542f\u7528", "15 \u5206\u949f", "30 \u5206\u949f",
                                     "45 \u5206\u949f", "60 \u5206\u949f", "90 \u5206\u949f" };
static const char* LYRSRC_OPTS[5] = { "\u7f51\u6613\u4e91\u97f3\u4e50", "QQ\u97f3\u4e50",
                                      "\u9177\u72d7\u97f3\u4e50", "\u54aa\u5495\u97f3\u4e50", "LRCLIB" };

static Opt LYRIC_FLAGS[] = {
    { "\u7f51\u6613\u4e91\u97f3\u4e50", &g_set.src_netease },
    { "QQ\u97f3\u4e50", &g_set.src_qq },
    { "\u9177\u72d7\u97f3\u4e50", &g_set.src_kugou },
    { "\u54aa\u5495\u97f3\u4e50", &g_set.src_migu },
    { "LRCLIB(\u82f1\u6587/\u7eaf\u97f3\u4e50)", &g_set.src_lrclib },
};
static Opt COVER_FLAGS[] = {
    { "iTunes(600x600)", &g_set.src_itunes },
    { "\u7f51\u6613\u4e91(\u4e2d\u6587\u4e13\u8f91\u547d\u4e2d\u597d)", &g_set.src_netease_cover },
    { "Deezer(\u56fd\u5916)\uff0c\u53ef\u80fd\u8f83\u6162", &g_set.src_deezer },
};

#define MKROW(k, ki, ic, lb, sb, rt, st, op, nopt, it, nit, d) \
    ((Row){ k, ki, ic, lb, sb, rt, st, op, nopt, it, nit, d })

static void build_groups(void)
{
    memset(g_groups, 0, sizeof(g_groups));
    Group* g;

    g = &g_groups[g_ngroups++];
    g->key = "ui"; g->label = "\u754c\u9762\u8bbe\u7f6e"; g->icon = "palette";
    g->rows[g->nrows++] = MKROW(RK_CYCLE, "lang_idx", "palette", "\u8bed\u8a00 / Language",
                                "", "", &g_set.lang_idx, (const char* const*)LANG_NAMES, 2, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_CYCLE, "theme", "palette", "\u4e3b\u9898\u8bbe\u7f6e",
                                "", "", &g_set.theme, NULL, 0, NULL, 0, 1);
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "hints", "info", "\u6309\u952e\u63d0\u793a",
        "\u9876\u90e8\u5c45\u4e2d\u663e\u793a\u6309\u952e\u8bf4\u660e;\u5173\u95ed\u540e\u8be5\u884c\u663e\u793a\u65f6\u95f4/\u7535\u91cf/\u7f51\u7edc",
        "", &g_set.hints, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "simplified", "text_size", "\u7b80\u5316\u663e\u793a",
        "\u64ad\u653e\u9875\u9690\u85cf\u961f\u5217\u8ba1\u6570\u7b49\u591a\u4f59\u4fe1\u606f",
        "", &g_set.simplified, NULL, 0, NULL, 0, 0);

    g = &g_groups[g_ngroups++];
    g->key = "audio"; g->label = "\u97f3\u6548\u8bbe\u7f6e"; g->icon = "volume";
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "eq_enabled", "volume", "\u5747\u8861\u5668",
        "\u5f00\u542f\u540e\u6309\u9884\u8bbe\u6216\u81ea\u5b9a\u4e49\u66f2\u7ebf\u8c03\u97f3",
        "", &g_set.eq_enabled, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_CYCLE, "eq_preset_idx", "sliders", "\u5747\u8861\u5668\u9884\u8bbe",
        "\u9009\u4e00\u9879\u5373\u5957\u7528\u8be5\u66f2\u7ebf(10 \u6bb5 \u00b112 dB)", "",
        &g_set.eq_preset_idx, EQ_PRESET_NAMES, 11, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_ACTION, "eq_edit", "note", "\u81ea\u5b9a\u4e49 10 \u6bb5",
        "\u9010\u6bb5\u624b\u52a8\u5fae\u8c03", "\u7f16\u8f91", NULL, NULL, 0, NULL, 0, 0);

    g = &g_groups[g_ngroups++];
    g->key = "func"; g->label = "\u529f\u80fd\u8bbe\u7f6e"; g->icon = "sliders";
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "auto_play", "play", "\u542f\u52a8\u540e\u81ea\u52a8\u64ad\u653e",
        "\u542f\u52a8\u5e94\u7528\u540e\u81ea\u52a8\u7eed\u64ad\u4e0a\u6b21\u7684\u6b4c\u66f2",
        "", &g_set.auto_play, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "prev_double", "prev", "\u4e0a\u4e00\u66f2\u53cc\u51fb\u786e\u8ba4",
        "\u5f00\u542f\u540e\u53cc\u51fb\u624d\u5207\u4e0a\u4e00\u66f2;\u5173\u95ed\u540e\u5355\u51fb\u76f4\u63a5\u5207\u6b4c",
        "", &g_set.prev_double, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "trig_double", "prev", "\u6273\u673a\u53cc\u51fb\u5207\u6b4c",
        "\u5f00\u542f\u540e\u9700\u8fde\u6309\u4e24\u6b21 ZL/ZR \u624d\u5207\u6b4c(\u9632\u8bef\u89e6)",
        "", &g_set.trig_double, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_CYCLE, "sleep_idx", "timer", "\u7761\u7720\u5b9a\u65f6\u5668",
        "", "", &g_set.sleep_idx, SLEEP_OPTS, 6, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "low_perf", "sliders", "\u4f4e\u6027\u80fd\u7701\u7535\u6a21\u5f0f",
        "\u964d\u4f4e\u5237\u65b0\u9891\u7387\u3001\u6682\u505c\u5728\u7ebf\u83b7\u53d6",
        "", &g_set.low_perf, NULL, 0, NULL, 0, 0);

    g = &g_groups[g_ngroups++];
    g->key = "media"; g->label = "\u6b4c\u8bcd\u4e0e\u5c01\u9762"; g->icon = "note";
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "online_lyrics", "cloud", "\u5728\u7ebf\u6b4c\u8bcd",
        "\u672c\u5730\u65e0\u6b4c\u8bcd\u65f6\u8054\u7f51\u641c\u7d22",
        "", &g_set.online_lyrics, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_FLAGS, "src_lyric", "cloud", "\u542f\u7528\u7684\u6b4c\u8bcd\u6e90",
        "", "\u591a\u9009", NULL, NULL, 0, LYRIC_FLAGS, 5, 0);
    g->rows[g->nrows++] = MKROW(RK_CYCLE, "lyric_first_idx", "refresh", "\u4f18\u5148\u5c1d\u8bd5\u7684\u6b4c\u8bcd\u6e90",
        "\u6392\u7b2c\u4e00\u7684\u6e90\u5148\u8bd5,\u4e0d\u884c\u518d\u6309\u9ed8\u8ba4\u987a\u5e8f\u8bd5\u5176\u4f59\u5df2\u542f\u7528\u7684\u6e90",
        "", &g_set.lyric_first_idx, LYRSRC_OPTS, 5, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_CYCLE, "lyric_size", "text_size", "\u6b4c\u8bcd\u5b57\u4f53\u5927\u5c0f",
        "", "", &g_set.lyric_size, LYRIC_SIZE_OPTS, 5, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_CYCLE, "lyric_offset_idx", "timer", "\u6b4c\u8bcd\u65f6\u95f4\u504f\u79fb",
        "\u6b4c\u8bcd\u65e9/\u665a\u4e8e\u4eba\u58f0\u65f6\u8c03", "",
        &g_set.lyric_offset_idx, OFFSET_OPTS, 7, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "write_lrc", "queue", "\u5199\u5165\u6b4c\u8bcd\u5230\u6587\u4ef6",
        "\u83b7\u53d6\u540e\u540c\u65f6\u5199\u540c\u76ee\u5f55 .lrc",
        "", &g_set.write_lrc, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "online_cover", "image", "\u5728\u7ebf\u5c01\u9762",
        "\u672c\u5730\u65e0\u5c01\u9762\u65f6\u8054\u7f51\u83b7\u53d6",
        "", &g_set.online_cover, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_FLAGS, "src_cover", "image", "\u542f\u7528\u7684\u5c01\u9762\u6e90",
        "", "\u591a\u9009", NULL, NULL, 0, COVER_FLAGS, 3, 0);

    g = &g_groups[g_ngroups++];
    g->key = "data"; g->label = "\u6570\u636e\u4e0e\u5173\u4e8e"; g->icon = "info";
    g->rows[g->nrows++] = MKROW(RK_ACTION, "rescan", "refresh", "\u91cd\u65b0\u626b\u63cf\u6b4c\u66f2",
        "", "\u626b\u63cf", NULL, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "auto_scan", "folder", "\u8fdb\u5165\u97f3\u4e50\u5e93\u65f6\u81ea\u52a8\u626b\u63cf",
        "\u6253\u5f00\u97f3\u4e50\u5e93\u65f6\u68c0\u67e5\u5e76\u626b\u63cf\u65b0\u6b4c\u66f2",
        "", &g_set.auto_scan, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_CYCLE, "min_songs_idx", "folder", "\u8df3\u8fc7\u6b4c\u66f2\u8fc7\u5c11\u7684\u76ee\u5f55",
        "", "", &g_set.min_songs_idx, MINSONG_OPTS, 5, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "scan_video", "play", "\u626b\u63cf\u89c6\u9891\u6587\u4ef6(\u542c\u89c6\u9891)",
        "mp4/mkv \u7b49\u4e5f\u626b\u8fdb\u6765,\u53ea\u653e\u58f0\u97f3\u4e14\u4e0d\u8054\u7f51",
        "", &g_set.scan_video, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_TOGGLE, "skip_abnormal", "note", "\u8df3\u8fc7\u5f02\u5e38\u65f6\u957f\u6b4c\u66f2",
        "<15s \u6216 >12min \u4e0d\u5165\u5e93;\u4e0e\u626b\u63cf\u89c6\u9891\u4e92\u65a5",
        "", &g_set.skip_abnormal, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_INFO, "roots", "folder", "\u626b\u63cf\u4f4d\u7f6e",
        "SD:/music  SD:/switch/MuMuPlayer/music  (\u53ef\u7528 roots.txt \u8865\u5145)",
        "", NULL, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_ACTION, "clear_cache", "refresh", "\u6e05\u7a7a\u7f13\u5b58",
        "\u6e05\u9664\u6b4c\u8bcd\u3001\u5c01\u9762\u5e94\u7528\u7f13\u5b58", "\u6e05\u7406",
        NULL, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_ACTION, "factory_reset", "refresh", "\u6062\u590d\u51fa\u5382\u8bbe\u7f6e",
        "\u5220\u9664\u5168\u90e8\u5e94\u7528\u6570\u636e", "\u91cd\u7f6e",
        NULL, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_ACTION, "guide", "info", "\u4f7f\u7528\u8bf4\u660e",
        "\u67e5\u770b\u8f6f\u4ef6\u529f\u80fd\u53ca\u64cd\u4f5c\u65b9\u6cd5", "\u67e5\u770b",
        NULL, NULL, 0, NULL, 0, 0);
    g->rows[g->nrows++] = MKROW(RK_ACTION, "about", "info", "\u5173\u4e8e\u5e94\u7528",
        "\u7248\u672c\u4fe1\u606f\u3001\u6570\u636e\u6e90", "\u67e5\u770b",
        NULL, NULL, 0, NULL, 0, 0);

    g = &g_groups[g_ngroups++];
    g->key = "exit"; g->label = "\u9000\u51fa\u7a0b\u5e8f"; g->icon = "exit"; g->action = 1;
    g->rows[0] = MKROW(RK_ACTION, "exit", "exit", "\u9000\u51fa\u7a0b\u5e8f",
                       "\u8fd4\u56de\u542f\u52a8\u5668(\u4e5f\u53ef\u957f\u6309 ZL+ZR)", "\u9000\u51fa",
                       NULL, NULL, 0, NULL, 0, 0);
    g->nrows = 1;
}

static const char* group_sub(int gi)
{
    static char out[200];
    const Group* g = &g_groups[gi];
    if (!strcmp(g->key, "ui")) {
        snprintf(out, sizeof(out), TR("%s \u00b7 \u63d0\u793a%s \u00b7 \u7b80\u663e%s"),
                 theme_label(g_set.theme), TR(g_set.hints ? "\u5f00" : "\u5173"),
                 TR(g_set.simplified ? "\u5f00" : "\u5173"));
    } else if (!strcmp(g->key, "audio")) {
        snprintf(out, sizeof(out), TR("\u5747\u8861\u5668 %s \u00b7 %s"),
                 TR(g_set.eq_enabled ? "\u5f00" : "\u5173"),
                 TR(EQ_PRESET_NAMES[g_set.eq_preset_idx % 11]));
    } else if (!strcmp(g->key, "func")) {
        snprintf(out, sizeof(out), TR("\u5b9a\u65f6 %s \u00b7 \u53cc\u51fb\u5207\u6b4c %s"),
                 TR(SLEEP_OPTS[g_set.sleep_idx % 6]), TR(g_set.trig_double ? "\u5f00" : "\u5173"));
    } else if (!strcmp(g->key, "media")) {
        snprintf(out, sizeof(out), TR("\u5728\u7ebf\u6b4c\u8bcd %s \u00b7 \u5728\u7ebf\u5c01\u9762 %s"),
                 TR(g_set.online_lyrics ? "\u5f00" : "\u5173"),
                 TR(g_set.online_cover ? "\u5f00" : "\u5173"));
    } else if (!strcmp(g->key, "data")) {
        snprintf(out, sizeof(out), TR("%d \u9996 \u00b7 v%s"), lib_count(), MUMU_VERSION);
    } else {
        snprintf(out, sizeof(out), "%s", TR("\u8fd4\u56de\u542f\u52a8\u5668"));
    }
    return out;
}

// H700 _set_value(): the secondary line of every settings row
static const char* set_value_str(const Row* r, char* buf, int cap)
{
    if (r->kind == RK_CYCLE) {
        if (r->dyn) snprintf(buf, cap, TR("\u5f53\u524d:%s"), theme_label(r->store ? *r->store : 0));
        else {
            int i = r->store && r->nopts ? *r->store % r->nopts : 0;
            snprintf(buf, cap, TR("\u5f53\u524d:%s"), r->nopts ? TR(r->opts[i]) : "");
        }
        return buf;
    }
    if (r->kind == RK_FLAGS) {
        char picked[160] = { 0 };
        for (int i = 0; i < r->nitems; i++) {
            if (*r->items[i].store) {
                if (picked[0]) strncat(picked, " \u00b7 ", sizeof(picked) - strlen(picked) - 1);
                strncat(picked, TR(r->items[i].label), sizeof(picked) - strlen(picked) - 1);
            }
        }
        snprintf(buf, cap, TR("\u5df2\u542f\u7528:%s"), picked[0] ? picked : TR("\u65e0"));
        return buf;
    }
    if (r->kind == RK_TOGGLE && !strcmp(r->key, "rescan")) {
        snprintf(buf, cap, TR("%d \u9996 / %d \u4e2a\u6587\u4ef6\u5939"), lib_count(), lib_folder_count());
        return buf;
    }
    return r->sub ? TR(r->sub) : "";
}

/* ---------------- settings rendering (1:1 with app.py) ---------------- */
static void page_mark(int n, int sel, int page, int top, int h)
{
    if (page >= n) return;
    int w = LW;
    int cur = (sel / page) + 1;
    int total = (n + page - 1) / page;
    char label[24];
    snprintf(label, sizeof(label), "%d/%d", cur, total);
    TX(w - 10, h - NAV_H - 18, label, 13, T->text_sub, "rm");
    int bottom = h - NAV_H - 12;
    int track = bottom - top;
    if (track < 24) track = 24;
    int bar_h = (int)(track * (double)page / n);
    if (bar_h < 18) bar_h = 18;
    double pos = total > 1 ? (double)(sel / page) / (total - 1) : 0;
    int by = top + (int)((track - bar_h) * pos);
    rr_b(w - 7, by, w - 3, by + bar_h, 2, tint(T->fg, 0.28));
}

static void group_card(int x, int y, int w, const Group* g, int selected)
{
    int hh = GROUP_ROW_H;
    uint32_t bg = selected ? tint(T->highlight, 0.20) : T->button;
    rr_b(x, y, x + w, y + hh, 14, bg);
    if (selected) {
        rr_b_stroke(x, y, x + w, y + hh, 14, 2, tint(T->highlight, 0.60));
        rr_b(x + 3, y + 13, x + 7, y + hh - 13, 2, T->highlight);
    }
    int cy = y + hh / 2;
    rr_b(x + 14, cy - 18, x + 50, cy + 18, 12, tint(T->highlight, 0.16));
    icon_aa(x + 32, cy, g->icon, T->highlight, 12);
    int tx = x + 62;
    TX(tx, cy - 9, TR(g->label), 21, T->fg, "lm");
    char fit[200];
    TX(tx, cy + 12, clip_fit(group_sub(g - g_groups), 14, w - 116, fit, sizeof(fit)),
       14, T->text_sub, "lm");
    if (g->action) {
        TX(x + w - 16, cy, TR(g->rows[0].right), 15, T->highlight, "rm");
    } else {
        icon_aa(x + w - 22, cy, "chevron", tint(T->fg, 0.35), 10);
    }
}

static void render_set_home(void)
{
    int w = LW, h = LH;
    int page = list_page(GROUP_ROW_H + SET_GAP, 0);
    int start, end;
    list_view(g_ngroups, g_set_sel, page, &start, &end);
    int top = chrome_top() + 10;
    for (int i = start; i < end; i++)
        group_card(16, top + (i - start) * (GROUP_ROW_H + SET_GAP), w - 32, &g_groups[i],
                   i == g_set_sel);
    page_mark(g_ngroups, g_set_sel, page, top, h);
}

static void set_card(int x, int y, int w, const Row* r, int selected)
{
    int hh = SET_ROW_H;
    rr_b(x, y, x + w, y + hh, 12, selected ? tint(T->highlight, 0.30) : T->button);
    if (selected) rr_b_stroke(x, y, x + w, y + hh, 12, 2, T->highlight);
    int cy = y + hh / 2;
    icon_aa(x + 26, cy, r->icon, T->highlight, 11);
    int rx = x + w - 16;
    int right_w = 0;
    if (r->kind == RK_TOGGLE) {
        int on = r->store && *r->store;
        int bw = 46, bh = 26;
        rr_b(rx - bw, cy - bh / 2, rx, cy + bh / 2, bh / 2, on ? T->accent : tint(T->fg, 0.20));
        int kx = on ? rx - bh / 2 : rx - bw + bh / 2;
        gfx_circle(kx, cy, bh / 2 - 4, 0xFFFFFF);
        right_w = bw + 14;
    } else if (r->kind == RK_INFO) {
        right_w = 10;
    } else if (r->kind == RK_CYCLE || r->kind == RK_FLAGS) {
        const char* word = r->right && r->right[0] ? r->right : "\u9009\u62e9";
        TX(rx, cy, TR(word), 16, T->highlight, "rm");
        int ww = measure(TR(word), 16);
        icon_aa(rx - ww - 12, cy, "chevron", tint(T->fg, 0.40), 8);
        right_w = ww + 34;
    } else {
        const char* right = r->right ? r->right : "";
        TX(rx, cy, TR(right), 16, T->highlight, "rm");
        right_w = measure(TR(right), 16) + 14;
    }
    int avail = w - 48 - right_w - 16;
    if (avail < 40) avail = 40;
    int tx = x + 46;
    char fit[200], vb[220];
    TX(tx, cy - 9, clip_fit(TR(r->label), 19, avail, fit, sizeof(fit)), 19, T->fg, "lm");
    TX(tx, cy + 11, clip_fit(set_value_str(r, vb, sizeof(vb)), 13, avail, fit, sizeof(fit)),
       13, T->text_sub, "lm");
}

static void render_set_rows(void)
{
    int w = LW, h = LH;
    Group* g = &g_groups[g_set_tab];
    int rows = g->nrows;
    if (!rows) return;
    char right[24];
    snprintf(right, sizeof(right), TR("%d \u9879"), rows);
    topbar(g->label, right, 1, NULL);
    int page = list_page(SET_ROW_H + SET_GAP, 1);
    int start, end;
    list_view(rows, g_row_sel, page, &start, &end);
    int top = chrome_top() + TOPBAR_H + 8;
    for (int i = start; i < end; i++)
        set_card(16, top + (i - start) * (SET_ROW_H + SET_GAP), w - 32, &g->rows[i],
                 i == g_row_sel);
    page_mark(rows, g_row_sel, page, top, h);
}

static int row_opt_count(const Row* r)
{
    if (r->kind == RK_FLAGS) return r->nitems;
    if (r->dyn) return 7;
    return r->nopts;
}

static int row_opt_selected(const Row* r, int i)
{
    if (r->kind == RK_FLAGS) return *r->items[i].store ? 1 : 0;
    int n = row_opt_count(r);
    return (r->store && n && (*r->store % n) == i) ? 1 : 0;
}

static const char* row_opt_label(const Row* r, int i)
{
    if (r->kind == RK_FLAGS) return r->items[i].label;
    if (r->dyn) return theme_label(i);
    return r->opts[i];
}

static void opt_card(int x, int y, int w, const Row* row, int i, int cursor)
{
    int hh = OPT_ROW_H;
    int chosen = row_opt_selected(row, i);
    rr_b(x, y, x + w, y + hh, 12, cursor ? tint(T->highlight, 0.30) : T->button);
    if (cursor) rr_b_stroke(x, y, x + w, y + hh, 12, 2, T->highlight);
    int cy = y + hh / 2;
    if (row->kind == RK_FLAGS) {
        int box = 22;
        rr_b(x + 18, cy - box / 2, x + 18 + box, cy + box / 2, 6,
             chosen ? T->accent : tint(T->fg, 0.35));
        if (chosen) {
            gfx_line(x + 23, cy, x + 27, cy + 5, 0xFFFFFF, 3);
            gfx_line(x + 27, cy + 5, x + 35, cy - 6, 0xFFFFFF, 3);
        }
    } else {
        int rad = 11;
        gfx_ring(x + 18 + rad, cy, rad, 2, chosen ? T->accent : tint(T->fg, 0.35));
        if (chosen) gfx_circle(x + 18 + rad, cy, rad - 5, T->accent);
    }
    char fit[200];
    T_txt(x + 58, cy, clip_fit(TR(row_opt_label(row, i)), 20, w - 150, fit, sizeof(fit)), 20,
          chosen ? T->fg : tint(T->fg, 0.7), "lm", chosen);
    if (chosen)
        TX(x + w - 18, cy, row->kind != RK_FLAGS ? TR("\u4f7f\u7528\u4e2d") : TR("\u5df2\u542f\u7528"),
           14, T->accent, "rm");
}

static void render_set_options(void)
{
    int w = LW, h = LH;
    Group* g = &g_groups[g_set_tab];
    const Row* r = &g->rows[g_row_sel];
    int n = row_opt_count(r);
    topbar(r->label, r->kind == RK_FLAGS ? "\u591a\u9009" : "\u5355\u9009", 1, NULL);
    int page = list_page(OPT_ROW_H + SET_GAP, 1);
    int start, end;
    list_view(n, g_opt_sel, page, &start, &end);
    int top = chrome_top() + TOPBAR_H + 8;
    for (int i = start; i < end; i++)
        opt_card(16, top + (i - start) * (OPT_ROW_H + SET_GAP), w - 32, r, i, i == g_opt_sel);
    page_mark(n, g_opt_sel, page, top, h);
}

static void render_eq_editor(void)
{
    int w = LW, h = LH;
    static const char* BAND_LABELS[10] = { "31", "62", "125", "250", "500", "1k",
                                           "2k", "4k", "8k", "16k" };
    int sel = g_eq_band;
    if (sel < 0) sel = 0;
    if (sel > 9) sel = 9;
    topbar("\u5747\u8861\u5668 \u00b7 \u81ea\u5b9a\u4e49", "\u00b112 dB", 1, NULL);
    int top = chrome_top() + TOPBAR_H + 6;
    int bottom = h - NAV_H - 46;
    int area_x = 18;
    int area_w = w - 36;
    int col_w = area_w / 10;
    int bar_w = col_w - 12;
    if (bar_w < 10) bar_w = 10;
    int cy = (top + bottom) / 2;
    int half_h = (bottom - top) / 2 - 22;
    if (half_h > 130) half_h = 130;
    if (half_h < 40) half_h = 40;
    gfx_line(area_x, cy, area_x + area_w, cy, tint(T->fg, 0.18), 1);
    for (int i = 0; i < 10; i++) {
        int cx = area_x + col_w * i + col_w / 2;
        int gv = g_set.eq_gains[i];
        int active = (i == sel);
        uint32_t fill = active ? T->accent : tint(T->fg, 0.35);
        int mag = gv < 0 ? -gv : gv;
        int bar_h = (int)lround(mag / 12.0 * half_h);
        if (bar_h > 0) {
            if (gv >= 0) rr_b(cx - bar_w / 2, cy - bar_h, cx + bar_w / 2, cy, 3, fill);
            else rr_b(cx - bar_w / 2, cy, cx + bar_w / 2, cy + bar_h, 3, fill);
        } else {
            rect_b(cx - bar_w / 2, cy - 1, cx + bar_w / 2, cy + 1, fill);
        }
        rr_b_stroke(cx - bar_w / 2 - 2, cy - half_h - 2, cx + bar_w / 2 + 2, cy + half_h + 2, 5,
                    active ? 2 : 1, active ? T->highlight : tint(T->fg, 0.18));
        text_centered(cx, cy + half_h + 14, BAND_LABELS[i], 13,
                      active ? T->highlight : T->text_sub, 0, 0);
        if (active) {
            char db[12];
            snprintf(db, sizeof(db), "%+d", gv);
            text_centered(cx, cy - half_h - 14, db, 15, T->highlight, 0, 0);
        }
    }
    text_centered(w / 2, h - NAV_H - 20,
                  TR("\u2191\u2193 \u9009\u9891\u6bb5 \u00b7 \u2190\u2192 \u00b11dB \u00b7 X \u5f53\u524d\u5f52\u96f6 \u00b7 Y \u5168\u5f52\u96f6 \u00b7 A \u5e94\u7528 \u00b7 B \u53d6\u6d88"),
                  13, T->text_sub, 0, 0);
}

static void render_settings(void)
{
    if (g_set_level == 3) render_eq_editor();
    else if (g_set_level == 2) render_set_options();
    else if (g_set_level == 1) render_set_rows();
    else render_set_home();
}

/* ---------------- panels: guide / about ---------------- */
static uint32_t contrast_color(uint32_t bg, const uint32_t* cand, int n)
{
    double br = 0.2126 * ((bg >> 16) & 0xFF) + 0.7152 * ((bg >> 8) & 0xFF) + 0.0722 * (bg & 0xFF);
    uint32_t best = cand[0];
    double bestd = -1;
    for (int i = 0; i < n; i++) {
        double l = 0.2126 * ((cand[i] >> 16) & 0xFF) + 0.7152 * ((cand[i] >> 8) & 0xFF) + 0.0722 * (cand[i] & 0xFF);
        double d = fabs(l - br);
        if (d > bestd) { bestd = d; best = cand[i]; }
    }
    return best;
}

struct GuideSec { const char* title; const char* keys[8]; const char* desc[8]; int n; };
static const struct GuideSec GUIDE[] = {
    { "\u9875\u9762\u5207\u6362",
      { "\u542f\u52a8", "L / R", "\u2191 / \u2193", "\u2190 / \u2192", "A / B" },
      { "\u9ed8\u8ba4\u843d\u5728\u64ad\u653e\u9875", "\u97f3\u4e50\u5e93 / \u64ad\u653e / \u8bbe\u7f6e",
        "\u9009\u62e9;\u5230\u5e95\u540e \u2193 \u8fdb\u5165\u5e95\u90e8\u9009\u9875\u680f",
        "\u8fd4\u56de / \u8fdb\u5165;\u64ad\u653e\u9875\u4e3a \u00b110 \u79d2",
        "\u786e\u5b9a / \u8fd4\u56de" }, 5 },
    { "\u64ad\u653e\u63a7\u5236",
      { "+", "ZL / ZR", "\u53cc\u51fb ZL/ZR", "X", "Y", "-" },
      { "\u64ad\u653e / \u6682\u505c", "\u4e0a\u4e00\u66f2 / \u4e0b\u4e00\u9996",
        "\u9ed8\u8ba4\u9632\u8bef\u89e6;\u529f\u80fd\u8bbe\u7f6e\u53ef\u6539\u56de\u5355\u51fb",
        "\u6536\u85cf", "\u5207\u6362\u64ad\u653e\u6a21\u5f0f", "\u5168\u5c4f / \u9000\u51fa\u5168\u5c4f" }, 6 },
    { "\u9000\u51fa\u7a0b\u5e8f",
      { "B \u00d72", "ZL+ZR", "\u8bbe\u7f6e\u2192\u9000\u51fa\u7a0b\u5e8f" },
      { "\u97f3\u4e50\u5e93\u9996\u9875\u8fde\u6309\u4e24\u6b21", "\u4e24\u8005\u540c\u6309\u7ea6 1 \u79d2\u76f4\u63a5\u9000\u51fa",
        "\u8bbe\u7f6e\u9875\u6700\u540e\u4e00\u9879" }, 3 },
    { "\u9876\u680f\u4e0e\u72b6\u6001",
      { "\u6309\u952e\u63d0\u793a \u5f00", "\u6309\u952e\u63d0\u793a \u5173" },
      { "\u9876\u90e8\u5c45\u4e2d\u663e\u793a\u6309\u952e\u8bf4\u660e",
        "\u8be5\u884c\u81ea\u52a8\u663e\u793a\u65f6\u95f4/\u7535\u91cf/\u7f51\u7edc" }, 2 },
    { "\u5747\u8861\u5668",
      { "\u9884\u8bbe", "\u81ea\u5b9a\u4e49", "\u7f16\u8f91\u9875" },
      { "\u8bbe\u7f6e \u2192 \u97f3\u6548\u8bbe\u7f6e \u2192 \u5747\u8861\u5668\u9884\u8bbe",
        "\u8fdb\u201c\u81ea\u5b9a\u4e49 10 \u6bb5\u201d\u9010\u6bb5\u8c03",
        "\u2191\u2193 \u9009\u6bb5 \u00b7 \u2190\u2192 \u00b11dB \u00b7 A \u5e94\u7528" }, 3 },
    { "\u6b4c\u8bcd\u4e0e\u5c01\u9762",
      { "\u81ea\u52a8", "\u6279\u91cf", "\u542c\u89c6\u9891", "\u5f02\u5e38\u65f6\u957f" },
      { "\u8fde\u4e0a WiFi \u540e\u64ad\u653e\u65f6\u81ea\u52a8\u83b7\u53d6",
        "\u8bbe\u7f6e \u2192 \u6b4c\u8bcd\u4e0e\u5c01\u9762",
        "\u8bbe\u7f6e\u2192\u6570\u636e\u4e0e\u5173\u4e8e:\u626b\u63cf\u89c6\u9891\u6587\u4ef6,\u53ea\u653e\u58f0\u97f3\u4e14\u4e0d\u8054\u7f51",
        "<15s \u6216 >12min \u4e0d\u5165\u5e93\u4e5f\u4e0d\u8054\u7f51;\u4e0e\u626b\u63cf\u89c6\u9891\u4e92\u65a5" }, 4 },
};
#define GUIDE_N ((int)(sizeof(GUIDE) / sizeof(GUIDE[0])))

static void render_guide(void)
{
    int w = LW, h = LH;
    overlay_b(0, 0, w, h, 0x000000, 0.55);
    const int HEAD = 30, ROW = 30, PAD = 16, GAP = 10;
    int heights[16], content = 0;
    for (int i = 0; i < GUIDE_N; i++) {
        heights[i] = HEAD + PAD * 2 + (GUIDE[i].n > 0 ? GUIDE[i].n - 1 : 0) * ROW;
        content += heights[i] + GAP;
    }
    int top = chrome_top() + 6;
    int bottom = h - NAV_H - 34;
    int vis = bottom - top;
    if (vis < 80) vis = 80;
    int sel = g_guide_sel < GUIDE_N ? g_guide_sel : GUIDE_N - 1;
    int off = 0, y = 0;
    for (int i = 0; i < GUIDE_N; i++) {
        if (i == sel && y < off) off = y;
        if (i == sel && y + heights[i] > off + vis) off = y + heights[i] - vis;
        y += heights[i] + GAP;
    }
    if (off > content - vis) off = content - vis;
    if (off < 0) off = 0;
    uint32_t cand[3] = { T->highlight, T->accent, T->fg };
    uint32_t col_k = contrast_color(T->bg, cand, 3);
    text_centered(w / 2, off == 0 ? top - 22 : top + 2, TR("\u4f7f\u7528\u8bf4\u660e"), 22, col_k, 0, 0);
    int yy = top + 4 - off;
    for (int i = 0; i < GUIDE_N; i++) {
        if (yy > bottom) break;
        int hh = heights[i];
        int yb = yy + hh;
        if (yb > bottom) yb = bottom;
        if (yb - yy < 20) break;
        int active = (i == sel);
        rr_b(16, yy, w - 16, yb, 14, tint(T->highlight, active ? 0.20 : 0.10));
        if (active) rr_b_stroke(16, yy, w - 16, yb, 14, 2, T->highlight);
        int ty = yy + HEAD + PAD;
        for (int k = 0; k < GUIDE[i].n; k++) {
            if (ty > yb - 10) break;
            const char* key = TR(GUIDE[i].keys[k]);
            int kw = measure(key, 15) + 22;
            if (kw < 54) kw = 54;
            if (kw > 150) kw = 150;
            rr_b(30, ty - 13, 30 + kw, ty + 13, 8, tint(T->highlight, 0.22));
            text_centered(30 + kw / 2, ty, key, 15, col_k, 0, 0);
            char fit[200];
            TX(40 + kw, ty, clip_fit(TR(GUIDE[i].desc[k]), 17, w - 96 - kw, fit, sizeof(fit)),
               17, T->fg, "lm");
            ty += ROW;
        }
        TX(32, yy + 15, TR(GUIDE[i].title), 15, tint(T->highlight, 0.85), "lm");
        yy += hh + GAP;
    }
    const char* foot = TR("\u2191\u2193 \u7ffb\u9875  B \u5173\u95ed");
    int fw = measure(foot, 14) + 28;
    overlay_rr((w - fw) / 2, h - NAV_H - 28, (w + fw) / 2, h - NAV_H + 2, 13, 0x0e1016, 0.62);
    text_centered(w / 2, h - NAV_H - 13, foot, 14, 0xFFFFFF, 0, 0);
    if (content > vis) {
        int bar_h = (int)(vis * (double)vis / content);
        if (bar_h < 20) bar_h = 20;
        int by = top + (int)((vis - bar_h) * (off / (double)(content - vis)));
        rr_b(w - 7, by, w - 3, by + bar_h, 2, tint(T->fg, 0.28));
    }
}

static void render_about(void)
{
    int w = LW, h = LH;
    struct { const char* label; char value[96]; } rows[6];
    int nr = 0;
    snprintf(rows[nr].value, sizeof(rows[0].value), "\u6c90\u6728SD (Hua Miller)");
    rows[nr++].label = "\u4f5c\u8005";
    snprintf(rows[nr].value, sizeof(rows[0].value), "%s", TR("\u7f51\u6613\u4e91/LRCLIB"));
    rows[nr++].label = "\u6b4c\u8bcd\u6765\u6e90";
    snprintf(rows[nr].value, sizeof(rows[0].value), "iTunes / %s", TR("\u7f51\u6613\u4e91"));
    rows[nr++].label = "\u5c01\u9762\u6765\u6e90";
    snprintf(rows[nr].value, sizeof(rows[0].value), "Nintendo Switch \u00b7 libnx");
    rows[nr++].label = "\u8fd0\u884c\u73af\u5883";
    snprintf(rows[nr].value, sizeof(rows[0].value), TR("%d \u9996 / %d \u4e2a\u6587\u4ef6\u5939"),
             lib_count(), lib_folder_count());
    rows[nr++].label = "\u66f2\u5e93";
    snprintf(rows[nr].value, sizeof(rows[0].value), "%d%%", g_battery >= 0 ? g_battery : 0);
    rows[nr++].label = "\u7535\u91cf";

    const int lh = 26, rh = 46;
    int head = 34;
    int ph = 44 + head + lh + nr * rh + 28 + 20 + 24;
    int pw = w - 60 < 580 ? w - 60 : 580;
    int py = (h - ph) / 2;
    if (py < 8) py = 8;
    int px = (w - pw) / 2;
    overlay_b(0, 0, w, h, 0x000000, 0.40);
    rr_b(px, py, px + pw, py + ph, 16, T->bg);
    rr_b_stroke(px, py, px + pw, py + ph, 16, 2, tint(T->highlight, 0.5));
    int y = py + 10;
    const Img* logo = as_logo();
    if (logo->rgba) gfx_img(px + (pw - head) / 2, y, head, head, logo, 0, 20);
    y += head + 6;
    text_centered(px + pw / 2, y + 12, "MuMuPlayer", 24, T->fg, 0, 1);
    y += 30;
    char sub[48];
    snprintf(sub, sizeof(sub), "v%s", MUMU_VERSION);
    text_centered(px + pw / 2, y + 8, sub, 16, T->text_sub, 0, 0);
    y += 24;
    for (int i = 0; i < nr; i++) {
        rr_b(px + 18, y, px + pw - 18, y + rh - 8, 12, T->button);
        TX(px + 32, y + (rh - 8) / 2, TR(rows[i].label), 16, T->text_sub, "lm");
        char fit[110];
        T_txt(px + pw - 32, y + (rh - 8) / 2,
              clip_fit(rows[i].value, 16, pw - 190, fit, sizeof(fit)), 16, T->fg, "rm", 1);
        y += rh;
    }
    y += 6;
    text_centered(px + pw / 2, y + 8, TR("\u611f\u8c22\u4f7f\u7528"), 14, tint(T->fg, 0.5), 0, 0);
    text_centered(px + pw / 2, py + ph - 12, TR("B / A \u5173\u95ed"), 13, T->text_sub, 0, 0);
}

/* ================= playback logic ================= */
static int g_play_started = 0;

static void apply_eq(void)
{
    player_set_eq(g_set.eq_enabled, g_set.eq_gains);
}

static void snapshot_cover(void)
{
    const Img* cov = current_cover();
    g_slide_img.rgba = NULL;
    g_slide_img.w = g_slide_img.h = 0;
    g_slide_old = NULL;
    if (!cov || !cov->rgba) return;
    int need = cov->w * cov->h * 4;
    if (need > g_slide_cap) {
        free(g_slide_buf);
        g_slide_buf = (unsigned char*)malloc((size_t)need);
        g_slide_cap = g_slide_buf ? need : 0;
        if (!g_slide_buf) return;
    }
    memcpy(g_slide_buf, cov->rgba, (size_t)need);
    g_slide_img.rgba = g_slide_buf;
    g_slide_img.w = cov->w;
    g_slide_img.h = cov->h;
    g_slide_old = &g_slide_img;
}

static void load_local_meta(void)
{
    Song* cur = pl_cur(&g_pl);
    lyr_free(&g_lyrics);
    g_lyr_state = LYR_IDLE;
    g_lyr_retry = 0;
    if (!cur) return;
    cov_request(cur->path);
    if (lyr_load_local(&g_lyrics, cur->path))
        g_lyr_state = lyr_usable(&g_lyrics) ? LYR_FOUND : LYR_IDLE;
}

static int online_blocked(const Song* s, char* why, int cap)
{
    if (!s) { snprintf(why, cap, "no track"); return 1; }
    if (is_video_ext(s->path)) { snprintf(why, cap, "video file"); return 1; }
    if (g_set.skip_abnormal && s->duration > 0 &&
        (s->duration < 15.0f || s->duration > 720.0f)) {
        snprintf(why, cap, "abnormal duration %ds", (int)s->duration);
        return 1;
    }
    return 0;
}

static void kick_online(void)
{
    Song* cur = pl_cur(&g_pl);
    if (!cur || g_set.low_perf) return;
    char why[64];
    if (online_blocked(cur, why, sizeof(why))) {
        mlog("skip online (%s) %s", why, cur->title);
        return;
    }
    if (!current_cover() && g_set.online_cover)
        cov_online_async(cur->path, cur->title, cur->artist, &g_set);
    if (g_set.online_lyrics && !lyr_usable(&g_lyrics)) {
        g_lyr_state = LYR_PENDING;
        g_lyr_t = now_s();
        lyr_online_async(cur->path, cur->title, cur->artist, cur->duration, &g_set);
    }
}

static void play_current(int dir, int play)
{
    Song* cur = pl_cur(&g_pl);
    if (!cur) return;
    double start = 0;
    if (g_resume_pos > 3.0 && g_resume_path[0] && !strcmp(g_resume_path, cur->path))
        start = g_resume_pos;
    g_resume_pos = 0;
    g_resume_path[0] = 0;
    mlog("play: %s | %s | idx=%d/%d start=%.1f", cur->title, cur->artist,
         g_pl.index + 1, g_pl.n, start);
    if (dir) {
        snapshot_cover();
        g_slide_t = now_s();
        g_slide_dir = dir;
    } else {
        g_slide_t = 0;
        g_slide_old = NULL;
    }
    load_local_meta();
    g_playing = 1;
    g_paused = 0;
    g_play_started = 0;
    player_play(&g_player, cur->path, start);
    if (!play) player_set_paused(&g_player, 1);
    g_pos = start;
    g_dur = cur->duration > 0 ? (double)cur->duration : 0;
    g_loaded_at = now_s();
    g_last_pos = start;
    g_stall_t = now_s();
    g_stall_stage = 0;
    g_fading = play ? 1 : 0;
    g_fade_t = now_s();
    audio_set_volume(play ? 0.0f : 1.0f);
    g_chrome_t = now_s();
    g_chrome_hidden = 0;
    g_kick_at = now_s() + KICK_DELAY;
    state_save(&g_pl, start);
}

static void play_song(Song* s, Song** list, int n, int idx)
{
    if (!s) return;
    if (list && n > 0) pl_set(&g_pl, list, n, idx);
    else { Song* one[1] = { s }; pl_set(&g_pl, one, 1, 0); }
    play_current(1, 1);
}

static void do_seek(double sec)
{
    if (sec < 0) sec = 0;
    if (g_dur > 0 && sec > g_dur) sec = g_dur;
    if (!g_playing) {
        g_resume_pos = sec;
        Song* cur = pl_cur(&g_pl);
        if (cur) snprintf(g_resume_path, sizeof(g_resume_path), "%s", cur->path);
        play_current(0, 1);
        return;
    }
    player_seek(&g_player, sec);
    g_pos = sec;
    g_last_pos = sec;
    g_stall_t = now_s();
    g_stall_stage = 0;
}

static void seek_rel(double delta)
{
    double dur = g_dur > 0 ? g_dur : (pl_cur(&g_pl) ? pl_cur(&g_pl)->duration : 0);
    double to = g_pos + delta;
    if (to < 0) to = 0;
    if (dur > 0 && to > dur) to = dur;
    do_seek(to);
}

static Song** song_list_now(int* n)
{
    if (g_page == PAGE_LIBRARY && g_level == LEVEL_FOLDER && g_folder_idx >= 0) {
        *n = g_fold_n;
        return g_fold_list;
    }
    static Song* all[LIB_MAX];
    *n = lib_all_songs(all, LIB_MAX, g_set.sort_idx);
    return all;
}

static void toggle_play(void)
{
    if (!pl_cur(&g_pl)) {
        int n = 0;
        Song** songs = song_list_now(&n);
        if (n > 0) {
            play_song(songs[0], songs, n, 0);
            g_page = PAGE_PLAYER;
        }
        return;
    }
    if (!g_playing) { play_current(0, 1); return; }
    g_paused = !g_paused;
    player_set_paused(&g_player, g_paused);
    if (!g_paused) g_fading = 0;
    g_chrome_t = now_s();
    g_chrome_hidden = 0;
}

static void next_track(int auto_)
{
    if (pl_cur(&g_pl)) state_save(&g_pl, g_pos);
    if (auto_ && g_pl.mode == MODE_ONE) { do_seek(0); return; }
    if (pl_next(&g_pl, auto_ ? 0 : 1)) play_current(1, 1);
    else {
        toast("\u5df2\u5230\u5217\u8868\u672b\u5c3e");
        player_set_paused(&g_player, 1);
        g_paused = 1;
    }
}

static void prev_track(int direct)
{
    if (!direct) {
        if (g_set.prev_double) {
            double t = now_s();
            int first = (t - g_prev_at) > 1.2;
            g_prev_at = t;
            do_seek(0);
            if (first) { toast("\u518d\u6309\u4e00\u6b21\u5207\u4e0a\u4e00\u66f2"); return; }
        } else if (g_pos > 3.0) {
            do_seek(0);
            return;
        }
    }
    if (pl_prev(&g_pl)) play_current(-1, 1);
}

static void ltrig(int which)
{
    if (!g_set.trig_double) {
        if (which) next_track(0); else prev_track(0);
        return;
    }
    double t = now_s();
    if (t - g_trig_at[which] > TRIG_DBL_WINDOW) {
        g_trig_at[which] = t;
        toast(which ? "\u518d\u6309\u4e00\u6b21 ZR \u5207\u4e0b\u4e00\u66f2"
                    : "\u518d\u6309\u4e00\u6b21 ZL \u5207\u4e0a\u4e00\u66f2");
        return;
    }
    g_trig_at[which] = 0;
    if (which) next_track(0); else prev_track(1);
}

static void cycle_mode(void)
{
    int m = pl_cycle_mode(&g_pl);
    toast("\u64ad\u653e\u6a21\u5f0f:%s", MODE_NAMES[m]);
    state_save(&g_pl, g_pos);
}

static void toggle_fav(void)
{
    Song* cur = pl_cur(&g_pl);
    if (!cur) return;
    int on = fav_toggle(cur->path);
    toast(on ? "\u5df2\u6536\u85cf \u2665" : "\u53d6\u6d88\u6536\u85cf");
}

static void cycle_sort(void)
{
    g_set.sort_idx = (g_set.sort_idx + 1) % 5;
    settings_save(&g_set);
    if (g_level == LEVEL_FOLDER && g_folder_idx >= 0) {
        Song* cur = pl_cur(&g_pl);
        g_fold_n = group_songs(g_folder_idx, g_fold_list, LIB_MAX);
        if (cur) {
            for (int i = 0; i < g_fold_n; i++)
                if (g_fold_list[i] == cur) { g_song_sel = i; break; }
        }
    }
    if (g_searching) refresh_results();
    toast("\u6392\u5e8f: %s", SORT_NAMES[g_set.sort_idx]);
    mlog("sort -> %s", SORT_NAMES[g_set.sort_idx]);
}

static void enter_full(void)
{
    if (g_screen == SCR_FULL) {
        g_screen = SCR_NORMAL;
        g_full_lyrics = 0;
        g_focus = FOCUS_CTRL;
        return;
    }
    if (!pl_cur(&g_pl)) return;
    g_page = PAGE_PLAYER;
    g_screen = SCR_FULL;
    g_full_lyrics = 1;
    g_chrome_t = now_s();
    g_chrome_hidden = 0;
    mlog("fullscreen on");
}

static void clear_cache(void)
{
    const char* dirs[3] = { DIR_ART, DIR_LYR, DIR_COV };
    for (int k = 0; k < 3; k++) {
        DIR* d = opendir(dirs[k]);
        if (!d) continue;
        struct dirent* de;
        while ((de = readdir(d)) != NULL) {
            if (de->d_name[0] == '.') continue;
            char p[SONG_PATH];
            snprintf(p, sizeof(p), "%s/%s", dirs[k], de->d_name);
            unlink(p);
        }
        closedir(d);
    }
    img_cache_clear();
    toast("\u5df2\u6e05\u7a7a\u7f13\u5b58");
    mlog("cache cleared");
}

static void factory_reset(void)
{
    remove(F_SETTINGS);
    remove(F_STATE);
    remove(F_FAV);
    remove(F_LIB);
    clear_cache();
    toast("\u5df2\u6062\u590d\u51fa\u5382\u8bbe\u7f6e,\u4e0b\u6b21\u542f\u52a8\u751f\u6548");
    mlog("factory reset done");
}

/* ---------------- background scan (thread lives for the whole app) ---------------- */
static pthread_t g_scan_th;
static pthread_mutex_t g_scanm = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t g_scan_c = PTHREAD_COND_INITIALIZER;
static int g_scan_run = 0, g_scan_want = 0;

static int g_state_restored = 0;

static void scan_apply(void)
{
    pl_relink(&g_pl);
    if (g_level == LEVEL_FOLDER && g_folder_idx >= 0)
        g_fold_n = group_songs(g_folder_idx, g_fold_list, LIB_MAX);
    if (!g_state_restored) {
        g_state_restored = 1;
        double sp = 0;
        char path[SONG_PATH] = { 0 };
        if (state_load(&g_pl, &sp, path, sizeof(path))) {
            if (path[0]) {
                snprintf(g_resume_path, sizeof(g_resume_path), "%s", path);
                g_resume_pos = sp;
            }
            g_pos = sp;
            if (g_set.auto_play && pl_cur(&g_pl)) {
                play_current(0, 1);
                g_focus = FOCUS_CTRL;
            }
        }
    }
    toast("\u626b\u63cf\u5b8c\u6210: %d \u9996", lib_count());
}

static void* scan_thread(void* arg)
{
    (void)arg;
    for (;;) {
        pthread_mutex_lock(&g_scanm);
        while (g_scan_run && !g_scan_want)
            pthread_cond_wait(&g_scan_c, &g_scanm);
        if (!g_scan_run) { pthread_mutex_unlock(&g_scanm); break; }
        g_scan_want = 0;
        pthread_mutex_unlock(&g_scanm);
        lib_scan(&g_set, NULL);
        g_scan_dirty = 1;
    }
    return NULL;
}

static void scan_start(void)
{
    if (g_scanning) return;
    g_scanning = 1;
    g_scan_dirty = 0;
    pthread_mutex_lock(&g_scanm);
    g_scan_want = 1;
    pthread_cond_broadcast(&g_scan_c);
    pthread_mutex_unlock(&g_scanm);
    mlog("scan started");
}

static void scan_stop_thread(void)
{
    if (!g_scan_run) return;
    pthread_mutex_lock(&g_scanm);
    g_scan_run = 0;
    pthread_cond_broadcast(&g_scan_c);
    pthread_mutex_unlock(&g_scanm);
    pthread_join(g_scan_th, NULL);
}

static void maybe_autoscan(void)
{
    if (g_page != PAGE_LIBRARY || !g_set.auto_scan) return;
    double t = now_s();
    if (g_next_autoscan > t) return;
    g_next_autoscan = t + 300.0;
    if (lib_count() == 0) return;
    scan_start();
}

/* ---------------- per-frame update ---------------- */
static void tick(double dt)
{
    double t = now_s();
    if (g_set.sleep_idx > 0 && g_set.sleep_idx < 6 &&
        t - g_boot_t > SLEEP_MIN[g_set.sleep_idx] * 60.0) {
        mlog("sleep timer -> exit");
        g_should_exit = 1;
    }
    if (g_lyr_state == LYR_PENDING) {
        int r = lyr_online_take(&g_lyrics, pl_cur(&g_pl) ? pl_cur(&g_pl)->path : "");
        if (r == 1) g_lyr_state = lyr_usable(&g_lyrics) ? LYR_FOUND : LYR_IDLE;
        else if (r < 0) { g_lyr_state = LYR_NONE; mlog("lyrics miss"); }
        else if (t - g_lyr_t > 20.0) { g_lyr_state = LYR_NONE; mlog("lyrics timeout"); }
    }
    if (g_kick_at && t >= g_kick_at) { g_kick_at = 0; kick_online(); }
    if (g_scanning && g_scan_dirty) { g_scanning = 0; scan_apply(); }

    if (g_playing) {
        if (player_active(&g_player)) g_play_started = 1;
        double p = player_pos(&g_player);
        double d = player_dur(&g_player);
        if (d > 0) g_dur = d;
        Song* cur = pl_cur(&g_pl);
        if (cur && g_dur <= 0 && cur->duration > 0) g_dur = cur->duration;
        if (!g_paused) {
            if (p > 0 || g_pos > 0) g_pos = p;
            if (g_dur > 0 && p + 0.5 < g_last_pos && t - g_stall_t > 8.0 && t - g_loaded_at > 4.0) {
                g_stall_stage++;
                g_stall_t = t;
                if (g_stall_stage == 1) { do_seek(g_pos); mlog("stall -> seek"); }
                else { play_current(0, 1); g_stall_stage = 0; mlog("stall -> reload"); }
            } else if (p > g_last_pos + 0.2) {
                g_last_pos = p;
                g_stall_t = t;
                g_stall_stage = 0;
            }
            if (!g_lyr_retry && cur && cur->duration > 1.0 && g_dur > 1.0 &&
                g_set.online_lyrics && !lyr_usable(&g_lyrics) &&
                (g_lyr_state == LYR_NONE || g_lyr_state == LYR_IDLE)) {
                g_lyr_retry = 1;
                char why[64];
                if (!online_blocked(cur, why, sizeof(why)) && !g_set.low_perf) {
                    g_lyr_state = LYR_PENDING;
                    g_lyr_t = t;
                    lyr_online_async(cur->path, cur->title, cur->artist, g_dur, &g_set);
                }
            }
        }
        if (player_ended(&g_player) && !g_paused && t - g_loaded_at > 0.8) {
            int started = g_play_started;
            player_stop(&g_player);
            g_playing = 0;
            if (started) next_track(1);
            else {
                toast("\u65e0\u6cd5\u64ad\u653e\u8be5\u683c\u5f0f");
                mlog("play failed: %s", cur ? cur->title : "?");
            }
        }
    }
    if (!g_paused && g_playing) g_cover_angle = fmod(g_cover_angle + dt * VINYL_SPEED, 360.0);
    double tgt = g_paused ? 1.0 : 0.0;
    double stp = dt * 4.0;
    if (g_arm_lift < tgt) g_arm_lift = (g_arm_lift + stp < tgt) ? g_arm_lift + stp : tgt;
    else if (g_arm_lift > tgt) g_arm_lift = (g_arm_lift - stp > tgt) ? g_arm_lift - stp : tgt;
    if (g_fading) {
        double k = (t - g_fade_t) / FADE_IN;
        if (k >= 1.0) { audio_set_volume(1.0f); g_fading = 0; }
        else audio_set_volume((float)k);
    }
    if (g_toast[0] && t > g_toast_until) g_toast[0] = 0;
    if (g_screen == SCR_FULL && !g_chrome_hidden && t - g_chrome_t > CHROME_HIDE)
        g_chrome_hidden = 1;
    if (g_playing && t - g_last_state_save > 10.0) {
        g_last_state_save = t;
        state_save(&g_pl, g_pos);
    }
}

/* ================= settings actions ================= */
static void preset_gains(int idx)
{
    if (idx < 0 || idx >= 11) return;
    if (idx == EQ_CUSTOM_IDX) return;
    for (int i = 0; i < EQ_BANDS; i++) g_set.eq_gains[i] = EQ_PRESETS[idx][i];
    if (idx == 0) g_set.eq_enabled = 0;
    else {
        int any = 0;
        for (int i = 0; i < EQ_BANDS; i++) if (g_set.eq_gains[i]) any = 1;
        if (any) g_set.eq_enabled = 1;
    }
    apply_eq();
    mlog("eq preset -> %s", EQ_PRESET_NAMES[idx]);
}

static void set_cycle(Row* r, int idx)
{
    int n = row_opt_count(r);
    if (n <= 0) return;
    if (idx < 0) idx = 0;
    if (idx >= n) idx = n - 1;
    if (r->dyn) {
        g_set.theme = idx;
        theme_apply(idx);
        T = theme_cur();
    } else if (r->store) {
        *r->store = idx;
    }
    if (!strcmp(r->key, "eq_preset_idx")) preset_gains(idx);
    if (!strcmp(r->key, "lang_idx")) i18n_set_lang(idx);
    settings_save(&g_set);
    state_save(&g_pl, g_pos);
}

static void row_toggle(Row* r)
{
    if (!r->store) return;
    *r->store = !*r->store;
    const char* k = r->key;
    if (!strcmp(k, "eq_enabled")) apply_eq();
    else if (!strcmp(k, "scan_video") || !strcmp(k, "skip_abnormal")) {
        if (*r->store) {
            Row* other = NULL;
            Group* g = &g_groups[4];
            for (int i = 0; i < g->nrows && !other; i++) {
                if (!strcmp(g->rows[i].key, "scan_video") && strcmp(k, "scan_video"))
                    other = &g->rows[i];
                if (!strcmp(g->rows[i].key, "skip_abnormal") && strcmp(k, "skip_abnormal"))
                    other = &g->rows[i];
            }
            if (other && other->store && *other->store) {
                *other->store = 0;
                toast("\u5df2\u540c\u65f6\u5173\u95ed:%s", other->label);
            }
        }
        scan_start();
    }
    settings_save(&g_set);
    mlog("setting %s = %d", k, *r->store);
}

static void do_action(const char* key)
{
    if (!strcmp(key, "rescan")) { toast("\u626b\u63cf\u4e2d\u2026"); scan_start(); }
    else if (!strcmp(key, "clear_cache")) clear_cache();
    else if (!strcmp(key, "factory_reset")) factory_reset();
    else if (!strcmp(key, "eq_edit")) {
        memcpy(g_eq_backup, g_set.eq_gains, sizeof(g_eq_backup));
        g_eq_band = 4;
        g_set_level = 3;
    } else if (!strcmp(key, "guide")) snprintf(g_panel, sizeof(g_panel), "guide");
    else if (!strcmp(key, "about")) snprintf(g_panel, sizeof(g_panel), "about");
    else if (!strcmp(key, "exit")) { mlog("exit: settings action"); g_should_exit = 1; }
    settings_save(&g_set);
    state_save(&g_pl, g_pos);
}

static void apply_row(Row* r)
{
    if (r->kind == RK_TOGGLE) row_toggle(r);
    else if (r->kind == RK_CYCLE || r->kind == RK_FLAGS) {
        g_set_level = 2;
        int n = row_opt_count(r);
        g_opt_sel = 0;
        for (int i = 0; i < n; i++)
            if (row_opt_selected(r, i)) { g_opt_sel = i; break; }
    } else if (r->kind == RK_ACTION) do_action(r->key);
}

static void opt_apply(Row* r)
{
    if (r->kind == RK_FLAGS) {
        Opt* it = (Opt*)&r->items[g_opt_sel];
        *it->store = !*it->store;
        settings_save(&g_set);
        return;
    }
    set_cycle(r, g_opt_sel);
    g_set_level = 1;
}

/* ================= key handling ================= */
static void enter_nav(void) { g_focus = FOCUS_NAV; g_nav_sel = g_page; }
static int default_focus(void) { return g_page == PAGE_PLAYER ? FOCUS_CTRL : FOCUS_LIST; }

static void switch_page(int dir)
{
    g_page = (g_page + dir + 3) % 3;
    g_screen = SCR_NORMAL;
    g_focus = g_page == PAGE_PLAYER ? FOCUS_CTRL : FOCUS_LIST;
    if (g_page == PAGE_SETTINGS) g_set_level = 0;
    mlog("page -> %s", PAGE_LABELS[g_page]);
    maybe_autoscan();
    state_save(&g_pl, g_pos);
}

static void exit_request(void)
{
    double t = now_s();
    if (g_exit_at && t - g_exit_at <= 2.0) { g_exit_at = 0; g_should_exit = 1; mlog("exit: B x2"); return; }
    g_exit_at = t;
    toast("\u518d\u6309\u4e00\u6b21 B \u9000\u51fa\u7a0b\u5e8f");
}

static void activate_ctrl(int i)
{
    switch (i) {
        case 0: cycle_mode(); break;
        case 1: prev_track(0); break;
        case 2: toggle_play(); break;
        case 3: next_track(0); break;
        case 4: toggle_fav(); break;
        default: break;
    }
}

static void handle_nav(u64 k)
{
    if (k & HidNpadButton_Left) g_nav_sel = (g_nav_sel + 2) % 3;
    if (k & HidNpadButton_Right) g_nav_sel = (g_nav_sel + 1) % 3;
    if (k & HidNpadButton_Up) g_focus = default_focus();
    if (k & HidNpadButton_Down) g_nav_sel = (g_nav_sel + 1) % 3;
    if (k & (HidNpadButton_A | HidNpadButton_Minus)) {
        g_page = g_nav_sel;
        g_screen = SCR_NORMAL;
        g_focus = default_focus();
        if (g_nav_sel == PAGE_SETTINGS) g_set_level = 0;
        maybe_autoscan();
        state_save(&g_pl, g_pos);
    }
    if (k & (HidNpadButton_B | HidNpadButton_Plus | HidNpadButton_Y))
        g_focus = default_focus();
}

static void handle_ctrl(u64 k)
{
    if (k & HidNpadButton_Left) g_ctrl_sel = (g_ctrl_sel + 5 - 1) % 5;
    if (k & HidNpadButton_Right) g_ctrl_sel = (g_ctrl_sel + 1) % 5;
    if (k & HidNpadButton_Up) g_focus = FOCUS_LIST;
    if (k & HidNpadButton_Down) enter_nav();
    if (k & (HidNpadButton_A | HidNpadButton_Minus)) activate_ctrl(g_ctrl_sel % 5);
    if (k & HidNpadButton_B) g_focus = FOCUS_LIST;
}

static void handle_library(u64 k)
{
    if (g_level == LEVEL_ROOT) {
        int n = group_visible();
        int page = page_rows(ROW_H);
        if (k & HidNpadButton_Up) g_root_sel = g_root_sel > 0 ? g_root_sel - 1 : 0;
        if (k & HidNpadButton_Down) {
            if (g_root_sel >= n - 1) enter_nav();
            else g_root_sel++;
        }
        if (k & HidNpadButton_Left) g_root_sel = g_root_sel - page < 0 ? 0 : g_root_sel - page;
        if (k & HidNpadButton_Right)
            g_root_sel = g_root_sel + page > n - 1 ? (n > 0 ? n - 1 : 0) : g_root_sel + page;
        if (k & HidNpadButton_A) {
            int gi = group_at(g_root_sel);
            if (gi >= 0) { open_folder(gi); mlog("open folder %s (%d)", group_name(gi), g_fold_n); }
        }
        if (k & HidNpadButton_B) exit_request();
        return;
    }
    int n = g_fold_n;
    int page = page_rows(SONG_ROW_H);
    if (k & HidNpadButton_Up) g_song_sel = g_song_sel > 0 ? g_song_sel - 1 : 0;
    if (k & HidNpadButton_Down) {
        if (g_song_sel >= n - 1) enter_nav();
        else g_song_sel++;
    }
    if (k & HidNpadButton_Left) g_song_sel = g_song_sel - page < 0 ? 0 : g_song_sel - page;
    if (k & HidNpadButton_Right)
        g_song_sel = g_song_sel + page > n - 1 ? (n > 0 ? n - 1 : 0) : g_song_sel + page;
    if (k & HidNpadButton_A) {
        if (g_song_sel >= 0 && g_song_sel < n) {
            play_song(g_fold_list[g_song_sel], g_fold_list, g_fold_n, g_song_sel);
            g_page = PAGE_PLAYER;
            g_focus = FOCUS_CTRL;
        }
        return;
    }
    if (k & HidNpadButton_B) { g_level = LEVEL_ROOT; g_song_scroll = 0; }
}

static void handle_player(u64 k)
{
    if (k & HidNpadButton_B) { g_page = PAGE_LIBRARY; g_focus = FOCUS_LIST; }
    else if (k & HidNpadButton_A) toggle_play();
    else if (k & HidNpadButton_Up) prev_track(0);
    else if (k & HidNpadButton_Down) g_focus = FOCUS_CTRL;
}

static void handle_full(u64 k)
{
    if (k & HidNpadButton_B) { g_screen = SCR_NORMAL; g_full_lyrics = 0; g_focus = FOCUS_CTRL; }
    else if (k & HidNpadButton_Y) g_full_lyrics = !g_full_lyrics;
    else if (k & HidNpadButton_A) toggle_play();
    else if (k & HidNpadButton_Up) prev_track(0);
    else if (k & HidNpadButton_Down) next_track(0);
    else if (k & HidNpadButton_Left) seek_rel(-10);
    else if (k & HidNpadButton_Right) seek_rel(10);
    g_chrome_t = now_s();
    g_chrome_hidden = 0;
}

static void handle_search(u64 k)
{
    if (g_search_view == 1) {
        int n = g_nres;
        int page = page_rows(SONG_ROW_H);
        if (k & HidNpadButton_Up) g_res_sel = g_res_sel > 0 ? g_res_sel - 1 : 0;
        if (k & HidNpadButton_Down)
            g_res_sel = g_res_sel + 1 > n - 1 ? (n ? n - 1 : 0) : g_res_sel + 1;
        if (k & HidNpadButton_Left) g_res_sel = g_res_sel - page < 0 ? 0 : g_res_sel - page;
        if (k & HidNpadButton_Right)
            g_res_sel = g_res_sel + page > n - 1 ? (n ? n - 1 : 0) : g_res_sel + page;
        if (k & HidNpadButton_A) {
            if (g_res_sel >= 0 && g_res_sel < n) {
                play_song(g_results[g_res_sel], g_results, n, g_res_sel);
                exit_search();
                g_page = PAGE_PLAYER;
                g_focus = FOCUS_CTRL;
            }
        } else if (k & (HidNpadButton_B | HidNpadButton_Y | HidNpadButton_Plus)) {
            g_search_view = 0;
        }
        return;
    }
    if (k & HidNpadButton_Up) {
        g_sk_row = (g_sk_row + 3) % 4;
        int len = (int)strlen(KEY_ROWS[g_sk_row]);
        if (g_sk_col >= len) g_sk_col = len - 1;
    }
    if (k & HidNpadButton_Down) {
        g_sk_row = (g_sk_row + 1) % 4;
        int len = (int)strlen(KEY_ROWS[g_sk_row]);
        if (g_sk_col >= len) g_sk_col = len - 1;
    }
    if (k & HidNpadButton_Left) g_sk_col = g_sk_col > 0 ? g_sk_col - 1 : 0;
    if (k & HidNpadButton_Right) {
        int len = (int)strlen(KEY_ROWS[g_sk_row]);
        if (g_sk_col < len - 1) g_sk_col++;
    }
    if (k & HidNpadButton_A) {
        if (strlen(g_query) < 24) {
            size_t l = strlen(g_query);
            g_query[l] = KEY_ROWS[g_sk_row][g_sk_col];
            g_query[l + 1] = 0;
            refresh_results();
        }
    } else if (k & HidNpadButton_B) {
        size_t l = strlen(g_query);
        if (l) { g_query[l - 1] = 0; refresh_results(); }
        else exit_search();
    } else if (k & HidNpadButton_X) {
        g_query[0] = 0;
        refresh_results();
    } else if (k & (HidNpadButton_Y | HidNpadButton_Plus)) {
        if (g_query[0]) { g_search_view = 1; g_res_sel = 0; g_res_scroll = 0; }
    }
}

static void handle_eq_editor(u64 k)
{
    int sel = g_eq_band;
    if (k & HidNpadButton_Up) sel = sel > 0 ? sel - 1 : 0;
    if (k & HidNpadButton_Down) sel = sel < EQ_BANDS - 1 ? sel + 1 : EQ_BANDS - 1;
    if (k & HidNpadButton_Left) {
        int v = g_set.eq_gains[sel] - 1;
        if (v < -12) v = -12;
        g_set.eq_gains[sel] = v;
    }
    if (k & HidNpadButton_Right) {
        int v = g_set.eq_gains[sel] + 1;
        if (v > 12) v = 12;
        g_set.eq_gains[sel] = v;
    }
    if (k & HidNpadButton_X) g_set.eq_gains[sel] = 0;
    if (k & HidNpadButton_Y) for (int i = 0; i < EQ_BANDS; i++) g_set.eq_gains[i] = 0;
    g_eq_band = sel;
    if (k & HidNpadButton_A) {
        int any = 0;
        for (int i = 0; i < EQ_BANDS; i++) if (g_set.eq_gains[i]) any = 1;
        g_set.eq_enabled = any;
        int match = -1;
        for (int p = 0; p < 10 && match < 0; p++) {
            int same = 1;
            for (int i = 0; i < EQ_BANDS; i++)
                if (EQ_PRESETS[p][i] != g_set.eq_gains[i]) { same = 0; break; }
            if (same) match = p;
        }
        g_set.eq_preset_idx = match >= 0 ? match : EQ_CUSTOM_IDX;
        apply_eq();
        settings_save(&g_set);
        g_eq_backup[0] = -999;
        g_set_level = 1;
        mlog("eq saved");
    }
    if (k & HidNpadButton_B) {
        memcpy(g_set.eq_gains, g_eq_backup, sizeof(g_set.eq_gains));
        g_set_level = 1;
    }
}

static void handle_settings(u64 k)
{
    if (g_set_level == 3) { handle_eq_editor(k); return; }
    if (g_set_level == 2) {
        Group* g = &g_groups[g_set_tab];
        Row* r = &g->rows[g_row_sel];
        int n = row_opt_count(r);
        if (n <= 0) { g_set_level = 1; return; }
        int page = list_page(OPT_ROW_H + SET_GAP, 1);
        if (k & HidNpadButton_Up) g_opt_sel = g_opt_sel > 0 ? g_opt_sel - 1 : 0;
        if (k & HidNpadButton_Down) g_opt_sel = g_opt_sel < n - 1 ? g_opt_sel + 1 : n - 1;
        if (k & HidNpadButton_Left) g_opt_sel = g_opt_sel - page < 0 ? 0 : g_opt_sel - page;
        if (k & HidNpadButton_Right) g_opt_sel = g_opt_sel + page > n - 1 ? n - 1 : g_opt_sel + page;
        if (k & HidNpadButton_A) opt_apply(r);
        if (k & HidNpadButton_B) g_set_level = 1;
        return;
    }
    if (g_set_level == 0) {
        int n = g_ngroups;
        int page = list_page(GROUP_ROW_H + SET_GAP, 0);
        if (k & HidNpadButton_Up) g_set_sel = g_set_sel > 0 ? g_set_sel - 1 : 0;
        if (k & HidNpadButton_Down) {
            if (g_set_sel >= n - 1) enter_nav();
            else g_set_sel++;
        }
        if (k & HidNpadButton_Left) g_set_sel = g_set_sel - page < 0 ? 0 : g_set_sel - page;
        if (k & HidNpadButton_Right) g_set_sel = g_set_sel + page > n - 1 ? n - 1 : g_set_sel + page;
        if (k & HidNpadButton_A) {
            if (g_groups[g_set_sel].action) { do_action(g_groups[g_set_sel].rows[0].key); return; }
            g_set_tab = g_set_sel;
            g_set_level = 1;
            g_row_sel = 0;
            mlog("settings -> %s", g_groups[g_set_sel].label);
        }
        if (k & HidNpadButton_B) {
            g_page = PAGE_PLAYER;
            g_screen = SCR_NORMAL;
            g_focus = FOCUS_CTRL;
            g_set_level = 0;
            settings_save(&g_set);
            state_save(&g_pl, g_pos);
        }
        return;
    }
    Group* g = &g_groups[g_set_tab];
    int n = g->nrows;
    if (!n) { g_set_level = 0; return; }
    int page = list_page(SET_ROW_H + SET_GAP, 1);
    if (k & HidNpadButton_Up) g_row_sel = g_row_sel > 0 ? g_row_sel - 1 : 0;
    if (k & HidNpadButton_Down) g_row_sel = g_row_sel < n - 1 ? g_row_sel + 1 : n - 1;
    if (k & HidNpadButton_Left) g_row_sel = g_row_sel - page < 0 ? 0 : g_row_sel - page;
    if (k & HidNpadButton_Right) g_row_sel = g_row_sel + page > n - 1 ? n - 1 : g_row_sel + page;
    if (k & HidNpadButton_A) apply_row(&g->rows[g_row_sel]);
    if (k & HidNpadButton_B) {
        g_set_level = 0;
        g_set_sel = g_set_tab;
    }
}

/* ================= touch input =================
 * Tap-to-activate on top of the button UI.  Coordinates come from the Switch
 * touch panel (native 1920x1080) and are mapped into the logical 960x540 space
 * used by every render_* function, then hit-tested against the same geometry.
 * A tap = press and release without dragging, so list scrolling (drag) never
 * fires a spurious activation. */
#define TOUCH_NATIVE_W 1280
#define TOUCH_NATIVE_H 720
static int g_t_down, g_t_moved, g_t_lx, g_t_ly, g_t_sx, g_t_sy, g_t_acc;

static int in_box(int p, int a, int b) { return p >= a && p <= b; }

static void touch_goto_page(int i)
{
    if (i < 0 || i > 2) return;
    g_page = i;
    g_screen = SCR_NORMAL;
    g_focus = default_focus();
    if (i == PAGE_SETTINGS) g_set_level = 0;
    maybe_autoscan();
    state_save(&g_pl, g_pos);
    mlog("touch nav -> %s", PAGE_LABELS[i]);
}

static void touch_back(void)
{
    if (g_searching) { exit_search(); return; }
    if (g_page == PAGE_LIBRARY && g_level == LEVEL_FOLDER) { g_level = LEVEL_ROOT; g_song_scroll = 0; return; }
    if (g_page == PAGE_SETTINGS) {
        if (g_set_level == 3 || g_set_level == 2) { g_set_level = 1; return; }
        if (g_set_level == 1) { g_set_level = 0; g_set_sel = g_set_tab; return; }
    }
}

static void handle_tap(int lx, int ly)
{
    if (g_screen == SCR_SPLASH) return;

    if (g_panel[0]) { g_panel[0] = 0; g_guide_sel = 0; return; }

    if (g_screen == SCR_FULL) {
        if (g_chrome_hidden) { g_chrome_hidden = 0; g_chrome_t = now_s(); return; }
        if (lx < 70 && ly < 70) { g_screen = SCR_NORMAL; g_full_lyrics = 0; g_focus = FOCUS_CTRL; return; }
        toggle_play();
        g_chrome_t = now_s();
        return;
    }

    if (g_searching) {
        int w = LW;
        int top = chrome_top() + 6;
        int ky = top + 52;
        if (g_search_view == 1) {
            if (ly >= ky) {
                int idx = g_res_scroll + (ly - ky) / SONG_ROW_H;
                if (idx >= 0 && idx < g_nres) {
                    g_res_sel = idx;
                    play_song(g_results[idx], g_results, g_nres, idx);
                    exit_search();
                    g_page = PAGE_PLAYER;
                    g_focus = FOCUS_CTRL;
                }
            }
            return;
        }
        if (in_box(ly, top, top + 44)) {                 /* query box -> backspace */
            size_t l = strlen(g_query);
            if (l) { g_query[l - 1] = 0; refresh_results(); }
            else exit_search();
            return;
        }
        int ncol = 10, pad = 6, kh = 40;
        int kw = (w - 24 - pad * (ncol - 1)) / ncol;
        if (ly >= ky) {
            int r = (ly - ky) / (kh + pad);
            int c = (lx - 12) / (kw + pad);
            if (r >= 0 && r < 4 && c >= 0) {
                const char* row = KEY_ROWS[r];
                int len = (int)strlen(row);
                int x0 = 12 + c * (kw + pad), y0 = ky + r * (kh + pad);
                if (c < len && in_box(lx, x0, x0 + kw) && in_box(ly, y0, y0 + kh) &&
                    strlen(g_query) < 24) {
                    size_t l = strlen(g_query);
                    g_query[l] = row[c];
                    g_query[l + 1] = 0;
                    refresh_results();
                }
            }
        }
        return;
    }

    int navtop = LH - NAV_H;
    if (ly >= navtop) { int step = LW / 3; touch_goto_page(step > 0 ? lx / step : 0); return; }

    int tb0 = hint_off(), tb1 = hint_off() + TOPBAR_H + 2;
    if (ly >= tb0 && ly <= tb1) {
        int show_back = (g_page == PAGE_LIBRARY && g_level == LEVEL_FOLDER) ||
                        (g_page == PAGE_SETTINGS && g_set_level >= 1);
        if (show_back && lx <= 46) { touch_back(); return; }
        if (g_page == PAGE_LIBRARY && g_level == LEVEL_ROOT && lx >= LW - 60) { enter_search(); return; }
        return;
    }

    if (g_page == PAGE_LIBRARY) {
        int top = chrome_top() + 6;
        if (ly < top) return;
        if (g_level == LEVEL_ROOT) {
            int idx = g_root_scroll + (ly - top) / ROW_H;
            if (idx >= 0 && idx < group_visible()) {
                g_root_sel = idx;
                int gi = group_at(idx);
                if (gi >= 0) open_folder(gi);
            }
            return;
        }
        int idx = g_song_scroll + (ly - top) / SONG_ROW_H;
        if (idx >= 0 && idx < g_fold_n) {
            g_song_sel = idx;
            play_song(g_fold_list[idx], g_fold_list, g_fold_n, idx);
            g_page = PAGE_PLAYER;
            g_focus = FOCUS_CTRL;
        }
        return;
    }

    if (g_page == PAGE_PLAYER) {
        int bottom = LH - NAV_H;
        int btn_cy = bottom - 38;
        int slider_y = btn_cy - 46 - 16;
        if (in_box(ly, btn_cy - 28, btn_cy + 28)) {
            int pad = 14; double step = (double)(LW - 2 * pad) / 5.0;
            int i = step > 0 ? (int)((lx - pad) / step) : -1;
            if (i >= 0 && i < 5) { g_ctrl_sel = i; activate_ctrl(i); }
            return;
        }
        if (in_box(ly, slider_y - 18, slider_y + 18)) {
            int pad = 14;
            double ratio = (double)(lx - pad) / (LW - 2 * pad);
            if (ratio < 0) ratio = 0; if (ratio > 1) ratio = 1;
            double dur = g_dur > 0 ? g_dur : (pl_cur(&g_pl) ? pl_cur(&g_pl)->duration : 0);
            if (dur > 0) do_seek(ratio * dur);
            return;
        }
        return;
    }

    if (g_page == PAGE_SETTINGS) {
        if (g_set_level == 0) {
            int page = list_page(GROUP_ROW_H + SET_GAP, 0);
            int start, end; list_view(g_ngroups, g_set_sel, page, &start, &end);
            int top = chrome_top() + 10;
            for (int i = start; i < end; i++) {
                int y = top + (i - start) * (GROUP_ROW_H + SET_GAP);
                if (in_box(ly, y, y + GROUP_ROW_H)) {
                    if (g_groups[i].action) do_action(g_groups[i].rows[0].key);
                    else { g_set_tab = i; g_set_level = 1; g_row_sel = 0; }
                    return;
                }
            }
            return;
        }
        if (g_set_level == 1) {
            Group* g = &g_groups[g_set_tab];
            int page = list_page(SET_ROW_H + SET_GAP, 1);
            int start, end; list_view(g->nrows, g_row_sel, page, &start, &end);
            int top = chrome_top() + TOPBAR_H + 8;
            for (int i = start; i < end; i++) {
                int y = top + (i - start) * (SET_ROW_H + SET_GAP);
                if (in_box(ly, y, y + SET_ROW_H)) { g_row_sel = i; apply_row(&g->rows[i]); return; }
            }
            return;
        }
        if (g_set_level == 2) {
            Group* g = &g_groups[g_set_tab];
            Row* r = &g->rows[g_row_sel];
            int n = row_opt_count(r);
            int page = list_page(OPT_ROW_H + SET_GAP, 1);
            int start, end; list_view(n, g_opt_sel, page, &start, &end);
            int top = chrome_top() + TOPBAR_H + 8;
            for (int i = start; i < end; i++) {
                int y = top + (i - start) * (OPT_ROW_H + SET_GAP);
                if (in_box(ly, y, y + OPT_ROW_H)) { g_opt_sel = i; opt_apply(r); return; }
            }
            return;
        }
        return;
    }
}

// Row height of the list under the current screen (0 = no draggable list).
static int touch_row_h(void)
{
    if (g_searching) return g_search_view == 1 ? SONG_ROW_H : 0;
    if (g_page == PAGE_LIBRARY) return g_level == LEVEL_ROOT ? ROW_H : SONG_ROW_H;
    if (g_page == PAGE_SETTINGS) {
        if (g_set_level == 0) return GROUP_ROW_H + SET_GAP;
        if (g_set_level == 1) return SET_ROW_H + SET_GAP;
        if (g_set_level == 2) return OPT_ROW_H + SET_GAP;
    }
    return 0;
}

// Move the active list's selection by dir rows (render auto-scrolls to it).
static void touch_scroll(int dir)
{
    if (g_searching) {
        if (g_search_view == 1 && g_nres > 0) {
            g_res_sel += dir;
            if (g_res_sel < 0) g_res_sel = 0;
            if (g_res_sel > g_nres - 1) g_res_sel = g_nres - 1;
        }
        return;
    }
    if (g_page == PAGE_LIBRARY) {
        if (g_level == LEVEL_ROOT) {
            int n = group_visible();
            g_root_sel += dir;
            if (g_root_sel < 0) g_root_sel = 0;
            if (g_root_sel > n - 1) g_root_sel = n > 0 ? n - 1 : 0;
        } else {
            int n = g_fold_n;
            g_song_sel += dir;
            if (g_song_sel < 0) g_song_sel = 0;
            if (g_song_sel > n - 1) g_song_sel = n > 0 ? n - 1 : 0;
        }
        return;
    }
    if (g_page == PAGE_SETTINGS) {
        if (g_set_level == 0) {
            int n = g_ngroups;
            g_set_sel += dir;
            if (g_set_sel < 0) g_set_sel = 0;
            if (g_set_sel > n - 1) g_set_sel = n - 1;
        } else if (g_set_level == 1) {
            Group* g = &g_groups[g_set_tab]; int n = g->nrows;
            g_row_sel += dir;
            if (g_row_sel < 0) g_row_sel = 0;
            if (g_row_sel > n - 1) g_row_sel = n > 0 ? n - 1 : 0;
        } else if (g_set_level == 2) {
            Group* g = &g_groups[g_set_tab]; Row* r = &g->rows[g_row_sel];
            int n = row_opt_count(r);
            g_opt_sel += dir;
            if (g_opt_sel < 0) g_opt_sel = 0;
            if (g_opt_sel > n - 1) g_opt_sel = n > 0 ? n - 1 : 0;
        }
    }
}

static void poll_touch(void)
{
    HidTouchScreenState st;
    int active = 0, ax = 0, ay = 0;
    if (hidGetTouchScreenStates(&st, 1) > 0 && st.count > 0) {
        HidTouchState* t = &st.touches[0];
        if (!(t->attributes & HidTouchAttribute_End)) { active = 1; ax = (int)t->x; ay = (int)t->y; }
    }
    if (active && !g_t_down) {
        g_t_down = 1; g_t_moved = 0; g_t_acc = 0;
        g_t_sx = ax; g_t_sy = ay; g_t_lx = ax; g_t_ly = ay;
    } else if (active && g_t_down) {
        int dy = ay - g_t_ly;
        g_t_lx = ax; g_t_ly = ay;
        if (!g_t_moved && (abs(ax - g_t_sx) + abs(ay - g_t_sy) > 24)) g_t_moved = 1;
        if (g_t_moved) {
            int step = touch_row_h();
            if (step > 0) {
                g_t_acc += dy;
                while (g_t_acc >= step) { touch_scroll(-1); g_t_acc -= step; }  // finger down -> earlier
                while (g_t_acc <= -step) { touch_scroll(1); g_t_acc += step; }  // finger up   -> later
            }
        }
    } else if (!active && g_t_down) {
        g_t_down = 0;
        if (!g_t_moved) {
            int lx = g_t_lx * LW / TOUCH_NATIVE_W;
            int ly = g_t_ly * LH / TOUCH_NATIVE_H;
            mlog("touch raw=(%d,%d) -> tap=(%d,%d) page=%d scr=%d lvl=%d", g_t_lx, g_t_ly, lx, ly,
                 g_page, g_screen, g_set_level);
            handle_tap(lx, ly);
        }
    }
}

static void handle_key(u64 k, u64 held)
{
    double t = now_s();
    int seek_page = (g_screen == SCR_FULL) ||
        (g_page == PAGE_PLAYER && !g_searching && !g_panel[0] &&
         g_focus != FOCUS_NAV && g_focus != FOCUS_CTRL);
    if (seek_page) {
        if (k & HidNpadButton_Left) {
            seek_rel(-10);
            g_seek_dir = -1; g_seek_t0 = t; g_seek_last = t;
            g_chrome_t = t; g_chrome_hidden = 0;
        } else if (k & HidNpadButton_Right) {
            seek_rel(10);
            g_seek_dir = 1; g_seek_t0 = t; g_seek_last = t;
            g_chrome_t = t; g_chrome_hidden = 0;
        }
        if (g_seek_dir) {
            u64 want = g_seek_dir < 0 ? HidNpadButton_Left : HidNpadButton_Right;
            if (!(held & want)) g_seek_dir = 0;
            else if (t - g_seek_t0 > SEEK_HOLD_DELAY && t - g_seek_last >= SEEK_REPEAT) {
                g_seek_last = t;
                seek_rel(g_seek_dir * 10);
                g_chrome_t = t;
            }
        }
    } else g_seek_dir = 0;

    if (!k) return;

    /* fullscreen: first key brings the chrome back */
    if (g_screen == SCR_FULL && g_chrome_hidden) {
        if (!(k & (HidNpadButton_B | HidNpadButton_Minus))) {
            g_chrome_hidden = 0;
            g_chrome_t = t;
            return;
        }
    }
    if (g_screen == SCR_SPLASH) return;

    /* modal panels */
    if (g_panel[0]) {
        int guide = !strcmp(g_panel, "guide");
        if (guide && (k & HidNpadButton_Up)) g_guide_sel = g_guide_sel > 0 ? g_guide_sel - 1 : 0;
        if (guide && (k & (HidNpadButton_Down | HidNpadButton_A)))
            g_guide_sel = g_guide_sel + 1 < GUIDE_N ? g_guide_sel + 1 : GUIDE_N - 1;
        if (k & (HidNpadButton_B | HidNpadButton_Y | HidNpadButton_Minus)) {
            g_panel[0] = 0;
            g_guide_sel = 0;
        }
        if (!guide && (k & HidNpadButton_A)) g_panel[0] = 0;
        return;
    }

    /* fullscreen owns its own key set (H700: _handle_full) */
    if (g_screen == SCR_FULL) {
        if (k & HidNpadButton_Minus) { enter_full(); return; }
        if (k & HidNpadButton_Plus) { toggle_play(); k &= ~HidNpadButton_Plus; }
        if (k & HidNpadButton_X) { toggle_fav(); k &= ~HidNpadButton_X; }
        if (k & HidNpadButton_ZL) { ltrig(0); k &= ~HidNpadButton_ZL; }
        if (k & HidNpadButton_ZR) { ltrig(1); k &= ~HidNpadButton_ZR; }
        if (k & HidNpadButton_L) { switch_page(-1); return; }
        if (k & HidNpadButton_R) { switch_page(1); return; }
        if (k) handle_full(k);
        return;
    }

    /* search modal */
    if (g_searching) { handle_search(k); return; }

    /* eq editor owns X/Y */
    if (g_page == PAGE_SETTINGS && g_set_level == 3) {
        handle_eq_editor(k);
        return;
    }

    if (k & HidNpadButton_Plus) {
        toggle_play();
        k &= ~HidNpadButton_Plus;
    }
    if (k & HidNpadButton_X) {
        if (g_page == PAGE_LIBRARY) cycle_sort();
        else toggle_fav();
        k &= ~HidNpadButton_X;
    }
    if (k & HidNpadButton_Y) {
        if (g_page == PAGE_LIBRARY) enter_search();
        else cycle_mode();
        k &= ~HidNpadButton_Y;
    }
    if (k & HidNpadButton_ZL) { ltrig(0); k &= ~HidNpadButton_ZL; }
    if (k & HidNpadButton_ZR) { ltrig(1); k &= ~HidNpadButton_ZR; }
    if (k & HidNpadButton_Minus) {
        enter_full();
        return;
    }
    if (k & HidNpadButton_L) { switch_page(-1); return; }
    if (k & HidNpadButton_R) { switch_page(1); return; }
    if (!k) return;

    if (g_focus == FOCUS_NAV) { handle_nav(k); return; }
    if (g_focus == FOCUS_CTRL) { handle_ctrl(k); return; }
    if (g_page == PAGE_LIBRARY) handle_library(k);
    else if (g_page == PAGE_PLAYER) handle_player(k);
    else handle_settings(k);
}

/* ================= debug channel (dev builds) ================= */
#if MUMU_DEBUG_CMD
static u64 g_dbg_keys = 0;

static void dbg_key(const char* name)
{
    u64 b = 0;
    if (!strcasecmp(name, "A")) b = HidNpadButton_A;
    else if (!strcasecmp(name, "B")) b = HidNpadButton_B;
    else if (!strcasecmp(name, "X")) b = HidNpadButton_X;
    else if (!strcasecmp(name, "Y")) b = HidNpadButton_Y;
    else if (!strcasecmp(name, "L")) b = HidNpadButton_L;
    else if (!strcasecmp(name, "R")) b = HidNpadButton_R;
    else if (!strcasecmp(name, "ZL")) b = HidNpadButton_ZL;
    else if (!strcasecmp(name, "ZR")) b = HidNpadButton_ZR;
    else if (!strcasecmp(name, "UP")) b = HidNpadButton_Up;
    else if (!strcasecmp(name, "DOWN")) b = HidNpadButton_Down;
    else if (!strcasecmp(name, "LEFT")) b = HidNpadButton_Left;
    else if (!strcasecmp(name, "RIGHT")) b = HidNpadButton_Right;
    else if (!strcasecmp(name, "PLUS") || !strcasecmp(name, "+")) b = HidNpadButton_Plus;
    else if (!strcasecmp(name, "MINUS") || !strcasecmp(name, "-")) b = HidNpadButton_Minus;
    if (b) g_dbg_keys |= b;
    else mlog("dbg: unknown key '%s'", name);
}

static void dbg_dump(void)
{
    Song* cur = pl_cur(&g_pl);
    mlog("DUMP screen=%d page=%d focus=%d lvl=%d lib=%d/%d scan=%d setlvl=%d sel=%d/%d/%d/%d/%d",
         g_screen, g_page, g_focus, g_level, lib_count(), lib_folder_count(), g_scanning,
         g_set_level, g_root_sel, g_song_sel, g_set_sel, g_row_sel, g_opt_sel);
    mlog("DUMP playing=%d paused=%d pos=%.1f dur=%.1f idx=%d/%d mode=%d cur=%s audio=%d/%dms",
         g_playing, g_paused, g_pos, g_dur, g_pl.index + 1, g_pl.n, g_pl.mode,
         cur ? cur->title : "-", audio_running(), audio_buffered_ms());
    mlog("DUMP lyr=%d lines=%d usable=%d theme=%d hints=%d res=%d q=%s searching=%d",
         g_lyr_state, g_lyrics.n, lyr_usable(&g_lyrics), g_set.theme, g_set.hints,
         g_nres, g_query, g_searching);
}

static void dbg_logfile(const char* arg)
{
    int lines = arg && *arg ? atoi(arg) : 60;
    if (lines < 1) lines = 1;
    if (lines > 200) lines = 200;
    FILE* fp = log_get_fp();
    if (!fp) { mlog("LOGFILE: no log file"); return; }
    static char ring[200][200];
    int w = 0, total = 0;
    fflush(fp);
    fseek(fp, 0, SEEK_SET);
    while (fgets(ring[w], sizeof(ring[0]), fp)) { w = (w + 1) % 200; total++; }
    log_reopen();
    int n = total < lines ? total : lines;
    int start = (w - n + 200) % 200;
    for (int i = 0; i < n; i++) {
        char* ln = ring[(start + i) % 200];
        size_t l = strlen(ln);
        while (l && (ln[l - 1] == '\n' || ln[l - 1] == '\r')) ln[--l] = 0;
        mlog("LOG| %s", ln);
    }
}

static void dbg_ls(const char* path)
{
    DIR* d = opendir(path);
    if (!d) { mlog("LS %s: opendir FAIL errno=%d", path, errno); return; }
    struct dirent* de;
    int n = 0;
    while ((de = readdir(d)) != NULL && n < 80) {
        char child[SONG_PATH];
        path_join(child, sizeof(child), path, de->d_name);
        struct stat st;
        int sr = stat(child, &st);
        mlog("LS [%s] d_type=%d stat=%d dir=%d size=%ld", de->d_name, (int)de->d_type, sr,
             sr == 0 ? (S_ISDIR(st.st_mode) ? 1 : 0) : -1, sr == 0 ? (long)st.st_size : 0);
        n++;
    }
    closedir(d);
    mlog("LS %s: %d entries shown", path, n);
}

static void run_cmds(void)
{
    char cmd[CMD_LINE_MAX];
    while (cmd_poll(cmd, sizeof(cmd))) {
        if (!strncasecmp(cmd, "KEY ", 4)) dbg_key(cmd + 4);
        else if (!strcasecmp(cmd, "DUMP")) dbg_dump();
        else if (!strncasecmp(cmd, "LOGFILE", 7) || !strncasecmp(cmd, "LOG ", 4)) {
            const char* arg = strchr(cmd, ' ');
            dbg_logfile(arg ? arg + 1 : "");
        } else if (!strncasecmp(cmd, "LS ", 3)) dbg_ls(cmd + 3);
        else if (!strcasecmp(cmd, "SCAN")) scan_start();
        else if (!strncasecmp(cmd, "PLAY", 4)) {
            if (pl_cur(&g_pl)) { g_page = PAGE_PLAYER; play_current(0, 1); }
        } else mlog("dbg: unknown cmd '%s'", cmd);
    }
}
#endif

/* ================= frame ================= */
static void render_frame(void)
{
    gfx_begin();
    img_frame_begin();
    gfx_clear(T->bg);
    if (g_screen == SCR_SPLASH) {
        render_splash("");
        render_toast();
    } else if (g_screen == SCR_FULL) {
        render_full();
        render_toast();
    } else if (g_searching) {
        render_search();
        render_toast();
    } else {
        if (g_page == PAGE_LIBRARY) render_library();
        else if (g_page == PAGE_PLAYER) render_player();
        else render_settings();
        render_nav();
        if (g_panel[0]) {
            if (!strcmp(g_panel, "guide")) render_guide();
            else render_about();
        }
        render_toast();
    }
    img_frame_end();
    gfx_present();
    flush_defer();
}

/* ================= main ================= */
int main(void)
{
    padConfigureInput(1, HidNpadStyleSet_NpadStandard);
    padInitializeDefault(&g_pad);
    hidInitializeTouchScreen();
    if (gfx_init() != 0) {
        consoleInit(NULL);
        printf("gfx init failed\nPress + to exit\n");
        while (appletMainLoop()) {
            padUpdate(&g_pad);
            if (padGetButtonsDown(&g_pad) & HidNpadButton_Plus) break;
            consoleUpdate(NULL);
        }
        consoleExit(NULL);
        return 1;
    }
    theme_init();
    assets_init();
    settings_load(&g_set);
    i18n_set_lang(g_set.lang_idx);
    theme_apply(g_set.theme);
    T = theme_cur();
    build_groups();
    g_boot_t = now_s();

    gfx_begin();
    render_splash("\u521d\u59cb\u5316\u7f51\u7edc\u2026");
    gfx_present();

    net_init();
    log_init();
    mlog("MuMuPlayer Switch v%s start", MUMU_VERSION);
    mlog("assets: logo %dx%d deck %dx%d disk %dx%d deckfull %dx%d",
         as_logo()->w, as_logo()->h, as_deck()->w, as_deck()->h,
         as_disk()->w, as_disk()->h, as_deckfull()->w, as_deckfull()->h);
    int lrc = log_net_start(28500);
    mlog("log_net_start rc=%d", lrc);

    img_workers_start();
    lyr_start();
    cov_start();
    fav_load();
    lib_init();

    gfx_begin();
    render_splash("\u52a0\u8f7d\u8bbe\u7f6e\u2026");
    gfx_present();
    g_resume_pos = 0;
    g_resume_path[0] = 0;
    g_pos = 0;

    gfx_begin();
    render_splash("\u521d\u59cb\u5316\u97f3\u9891\u2026");
    gfx_present();
    int arc = audio_start();
    mlog("audio_start rc=%d running=%d", arc, audio_running());
    audio_set_volume(1.0f);
    player_open_system();
    apply_eq();

    /* scan thread: flags must be set BEFORE pthread_create, otherwise the
     * thread can observe g_scan_run==0 and exit right away (first build bug:
     * zero songs ever scanned). */
    pthread_mutex_lock(&g_scanm);
    g_scan_run = 1;
    g_scan_want = 1;
    pthread_mutex_unlock(&g_scanm);
    g_scanning = 1;
    g_scan_dirty = 0;
    pthread_attr_t sat;
    pthread_attr_init(&sat);
    pthread_attr_setstacksize(&sat, 512 * 1024);
    if (pthread_create(&g_scan_th, &sat, scan_thread, NULL) != 0) {
        mlog("scan thread create FAIL");
        g_scanning = 0;
    }
    pthread_attr_destroy(&sat);

    /* splash at least ~1.2s, like H700 */
    {
        double wait_end = g_boot_t + 1.2;
        while (now_s() < wait_end) usleep(50000);
    }

    g_screen = SCR_NORMAL;
    g_page = PAGE_PLAYER;
    g_focus = FOCUS_LIST;
    g_nav_sel = PAGE_PLAYER;
    mlog("enter UI: page=%d songs=%d", g_page, lib_count());

    double last = now_s();
    double combo_t0 = 0;
    double hb_t = now_s();
    while (!g_should_exit) {
        if (!appletMainLoop()) { mlog("exit: appletMainLoop false (HOME/system)"); break; }
        double t0 = now_s();
        double dt = t0 - last;
        last = t0;
        if (t0 - hb_t >= 5.0) {
            hb_t = t0;
            mlog("HB page=%d scr=%d playing=%d paused=%d pos=%.1f audio=%d ring=%dms lib=%d",
                 g_page, g_screen, g_playing, g_paused, g_pos, audio_running(),
                 audio_buffered_ms(), lib_count());
        }

        padUpdate(&g_pad);
        u64 k = padGetButtonsDown(&g_pad);
        u64 held = padGetButtons(&g_pad);
#if MUMU_DEBUG_CMD
        run_cmds();
        k |= g_dbg_keys;
        g_dbg_keys = 0;
#endif
        if (k) mlog("input keys=0x%llx page=%d scr=%d", (unsigned long long)k, g_page, g_screen);

        poll_touch();

        /* ZL+ZR held together ~1s = quit to hbmenu */
        if ((held & (HidNpadButton_ZL | HidNpadButton_ZR)) == (HidNpadButton_ZL | HidNpadButton_ZR)) {
            if (!combo_t0) combo_t0 = t0;
            else if (t0 - combo_t0 > 1.0) { g_should_exit = 1; mlog("quit combo"); }
        } else combo_t0 = 0;

        handle_key(k, held);
        tick(dt);
        render_frame();

        double budget = g_set.low_perf ? 0.10 : 0.04;
        double endt = t0 + budget;
        // Poll touch at ~150Hz during the idle wait so a quick tap is never
        // missed between render frames (fixes "tap feels slow to register").
        while (now_s() < endt) {
            usleep(6000);
            poll_touch();
        }
    }

    mlog("exit: loop left (key=%d)", g_should_exit);
    state_save(&g_pl, g_pos);
    settings_save(&g_set);
    mlog("exit: state saved");
    scan_stop_thread();
    mlog("exit: scan thread joined");
    g_player.active = 0;
    g_playing = 0;
    g_paused = 1;
    player_shutdown();            // sets g_run=0, wakes & joins the decode thread
    mlog("exit: player joined");
    net_abort();                  // stop any in-flight curl transfer so workers join fast
    lyr_stop();
    cov_stop();
    img_workers_stop();
    mlog("exit: workers joined");
    audio_exit();
    mlog("exit: audio closed");
    mlog("exit: closing log/net");
    log_net_stop();
    net_exit();
    gfx_exit();
    if (g_psm_ok == 1) psmExit();
    return 0;
}
