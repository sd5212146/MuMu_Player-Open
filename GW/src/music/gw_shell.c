/* MuMuPlayer 外壳绘制 —— 见 gw_shell.h。版式来自 H700 的
 * ui/app.py:_topbar / _render_nav / _hint_bar / _render_toast,
 * 高度按 320x240 重排。取色一律走 MT(自己的皮肤表)。
 */
#include "gw_shell.h"
#include "gw_theme.h"
#include "gw_settings.h"
#include "music_ui.h"
#include "gw_lcd.h"
#include "rg_i18n.h"
#include <odroid_system.h>
#include <odroid_input.h>
#include <math.h>
#include <string.h>
#include <stdio.h>
#include <time.h>

#define W  GW_LCD_WIDTH
#define H  GW_LCD_HEIGHT

/* 圆角矩形填充:逐行按圆方程收边(M7 有 FPU,sqrtf 不贵) */
static void rrect_fill(int x, int y, int w, int h, int r, uint16_t c)
{
    if (r <= 0 || w < 2 * r || h < 2 * r) { ui_fill(x, y, w, h, c); return; }
    for (int j = 0; j < h; j++) {
        int inset = 0;
        int dist = (j < r) ? j : (j >= h - r ? h - 1 - j : r);
        if (dist < r) {
            int dy = r - dist;
            int in = r - (int)sqrtf((float)(r * r - dy * dy + dy));
            if (in < 0) in = 0;
            inset = in;
        }
        ui_fill(x + inset, y + j, w - 2 * inset, 1, c);
    }
}

void sh_rrect(int x, int y, int w, int h, int r, uint16_t c)
{
    rrect_fill(x, y, w, h, r, c);
}

/* 按覆盖率混合一个像素(抗锢齿用) */
static void px_blend(int x, int y, uint16_t c, int a)
{
    if (x < 0 || y < 0 || x >= W || y >= H || a <= 0) return;
    uint16_t *fb = lcd_get_active_buffer();
    uint16_t b = fb[(unsigned)y * W + x];
    /* gw_mix(a,b,num): a 占 num 份 → 前景色 c 占覆盖度 a 份 */
    fb[(unsigned)y * W + x] = gw_mix(c, b, a, 255);
}

void sh_disc_aa(int cx, int cy, int r, uint16_t c)
{
    for (int y = -r; y <= r; y++)
        for (int x = -r; x <= r; x++) {
            float d = sqrtf((float)(x * x + y * y));
            int cov = (int)((r + 0.5f - d) * 255.0f);
            if (cov <= 0) continue;
            if (cov > 255) cov = 255;
            px_blend(cx + x, cy + y, c, cov);
        }
}

void sh_tri_aa(int x0, int cy, int len, int halfh, int dir, uint16_t c)
{
    for (int y = -halfh; y <= halfh; y++) {
        float t = 1.0f - fabsf((float)y) / (float)(halfh + 1);
        float w = (float)(len + 1) * t;
        for (int i = 0; i <= len; i++) {
            float cov = w - (float)i;
            if (cov <= 0.0f) break;
            if (cov > 1.0f) cov = 1.0f;
            px_blend(x0 + dir * i, cy + y, c, (int)(cov * 255.0f));
        }
    }
}

void sh_background(void)
{
    /* H700 是纯色底(浅色皮肤下接近白),不是渐层——之前那层粉渐变把字压浑了 */
    uint16_t *fb = lcd_get_active_buffer();
    for (int y = 0; y < H; y++) {
        uint16_t *row = fb + (unsigned)y * W;
        for (int x = 0; x < W; x++) row[x] = MT.bg;
    }
}

/* 电池图标:外框 + 正极凸起 + 填充(≤15% 用红心色) */
static void draw_battery(int bx, int by, int bw, int bh, int pct, uint16_t fg)
{
    ui_fill(bx, by, bw, 1, fg);
    ui_fill(bx, by + bh - 1, bw, 1, fg);
    ui_fill(bx, by, 1, bh, fg);
    ui_fill(bx + bw - 1, by, 1, bh, fg);
    ui_fill(bx + bw, by + 2, 2, bh - 4, fg);
    int fw = (bw - 4) * pct / 100;
    if (fw < 1) fw = 1;
    ui_fill(bx + 2, by + 2, fw, bh - 4, pct <= 15 ? MT.heart : MT.accent);
}

/* 顶栏(唯一一行):左侧页名;右侧按“按键提示”开关二选一——
 *   开 → 页名右边排提示(时间/电量不显示)
 *   关 → 时间 + 电量% + 电池(这台机器没网络,所以不放信号柱)
 * 启动器那条 "Retro Game & Watch" 黑色 chrome 不再画(用户要求)。 */
void sh_titlebar(const char *title, const char *const *hints, int n)
{
    uint16_t surface = gw_mix(MT.bg, 0xFFFF, 200, 255);
    const int ty = (SH_SYS_H - 12) / 2;                       /* 8 */
    ui_fill(0, 0, W, SH_SYS_H, surface);
    ui_fill(0, 0, 3, SH_SYS_H, MT.accent);                    /* 左侧强调色条 */
    ui_fill(0, SH_SYS_H - 1, W, 1, MT.bar_bg);                /* 底部分隔线 */
    int titlew = 0;
    if (title && title[0]) {
        titlew = i18n_get_text_width(title);
        ui_text(10, ty, titlew + 2, title, MT.fg, surface);
    }

    if (GSET.hints && hints && n > 0) {
        /* 提示开:整行只给页名 + 提示,放不下的组丢弃 */
        int x = 10 + titlew + 16;
        for (int i = 0; i < n; i++) {
            const char *k = hints[i * 2], *v = hints[i * 2 + 1];
            int kw = i18n_get_text_width(k), vw = i18n_get_text_width(v);
            if (x + kw + vw + 6 > W - 8) break;
            ui_text(x, ty, kw + 2, k, MT.accent, surface);
            x += kw + 1;
            ui_text(x, ty, vw + 2, v, MT.text_sub, surface);
            x += vw + 7;
        }
        return;
    }

    /* 提示关:从右往左排 电池 / 电量% / 时间(不再显示计数器) */
    int x = W - 8;
    odroid_battery_state_t b = odroid_input_read_battery();
    int pct = b.percentage;
    if (pct < 0) pct = 0;
    if (pct > 100) pct = 100;
    draw_battery(x - 18, ty + 1, 18, 10, pct, MT.text_sub);
    x -= 22;

    char pb[8];
    snprintf(pb, sizeof(pb), "%d%%", pct);
    int pw = i18n_get_text_width(pb);
    ui_text(x - pw, ty, pw + 2, pb, MT.text_sub, surface);
    x -= pw + 12;

    time_t t = time(NULL);
    struct tm *tm = localtime(&t);
    char tb[8];
    if (tm) snprintf(tb, sizeof(tb), "%02d:%02d", tm->tm_hour, tm->tm_min);
    else    snprintf(tb, sizeof(tb), "--:--");
    int tw = i18n_get_text_width(tb);
    ui_text(x - tw, ty, tw + 2, tb, MT.fg, surface);
}

/* 三个页签的图形符号:列表条 / 音符 / 滑杆 */
static void tab_icon(int cx, int cy, int page, uint16_t c)
{
    if (page == SH_PAGE_LIB) {
        for (int i = 0; i < 3; i++) {
            int yy = cy - 6 + i * 6;
            ui_fill(cx - 7, yy, 14, 2, c);
            ui_fill(cx - 7 + (i == 1 ? 9 : 5), yy, 3, 2, c);
        }
    } else if (page == SH_PAGE_PLAYER) {
        const char *n = "\xE2\x99\xAA";                       /* ♪(程序里已在用) */
        int nw = i18n_get_text_width(n);
        ui_text_t(cx - nw / 2, cy - 6, nw + 2, n, c);
    } else {
        for (int i = 0; i < 2; i++) {
            int yy = cy - 5 + i * 10;
            ui_fill(cx - 8, yy, 16, 2, c);
            ui_fill(cx - 8 + (i ? 4 : 9), yy - 2, 4, 6, c);   /* 滑块 */
        }
    }
}

void sh_navbar(int cur)
{
    static const char *labels[3] = {
        "\xE9\x9F\xB3\xE4\xB9\x90\xE5\xBA\x93",   /* 音乐库 */
        "\xE6\x92\xAD\xE6\x94\xBE",               /* 播放 */
        "\xE8\xAE\xBE\xE7\xBD\xAE",               /* 设置 */
    };
    uint16_t surface = gw_mix(MT.bg, 0xFFFF, 200, 255);
    ui_fill(0, SH_NAV_Y, W, SH_NAV_H, surface);
    ui_fill(0, SH_NAV_Y, W, 1, MT.bar_bg);

    int step = W / 3;
    for (int i = 0; i < 3; i++) {
        int cx = step * i + step / 2;
        int cy = SH_NAV_Y + SH_NAV_H / 2;
        int sel = (i == cur);
        int lw = i18n_get_text_width(labels[i]);
        int gw_ = 16 + 6 + lw;                     /* 图标 + 间距 + 文字 */
        int x0 = cx - gw_ / 2;
        if (sel) {
            int pw = gw_ + 16;
            rrect_fill(cx - pw / 2, cy - 10, pw, 20, 9, MT.accent);   /* 实心胶囊,对比够强 */
        }
        uint16_t col = sel ? MT.bg : MT.text_sub;
        tab_icon(x0 + 8, cy, i, col);
        /* 用透明写法:带底色的 ui_text 会在胶囊上露出一个浅色矩形(白框) */
        ui_text_t(x0 + 22, cy - 6, lw + 2, labels[i], col);
    }
}

void sh_toast(const char *msg, int ttl_ms)
{
    if (!msg || !msg[0] || ttl_ms <= 0) return;
    int tw = i18n_get_text_width(msg);
    int bw = tw + 24, bh = 18;
    int x = (W - bw) / 2; if (x < 4) x = 4;
    rrect_fill(x, SH_SYS_H + 6, bw, bh, 8, gw_mix(MT.fg, MT.bg, 40, 255));
    ui_text(x + 12, SH_SYS_H + 9, tw + 2, msg, MT.bg, gw_mix(MT.fg, MT.bg, 40, 255));
}
