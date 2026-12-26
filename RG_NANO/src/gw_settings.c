/* MuMuPlayer 设置页 —— 三层结构(分组 → 项 → 选项),版式照 H700 的
 * render_settings / _render_set_home / _render_set_rows / _render_set_options,
 * 按 320x240 重排;取色走 MT 皮肤表。
 *
 * 只放这台机器上真能生效的项(联网抓词、EQ、视频那些这里没有)。
 * 中文一律 \xNN 转义,避免源文件编码在工具链之间来回出错。
 */
#include <odroid_system.h>
#include <odroid_audio.h>
#include <string.h>
#include <stdio.h>

#include "gw_settings.h"
#include "gw_shell.h"
#include "gw_theme.h"
#include "music_ui.h"
#include "gw_lcd.h"
#include "main.h"
#include "rg_i18n.h"
#include "rgn_i18n.h"
#include "rgn_platform.h"
#include "appid.h"
#include "music_audio.h"

#include "gw_core_bridge.h"

/* 在 main_music.c 里:“音乐不停”的心跳 */
extern void music_keep_alive(void);

gw_settings_t GSET;

/* --- 文案 --- */
#define S_APPEAR  "\xE5\xA4\x96\xE8\xA7\x82"                       /* 外观 */
#define S_PLAY    "\xE6\x92\xAD\xE6\x94\xBE"                       /* 播放 */
#define S_LYRIC   "\xE6\xAD\x8C\xE8\xAF\x8D"                       /* 歌词 */
#define S_SYS     "\xE7\xB3\xBB\xE7\xBB\x9F"                       /* 系统 */
#define S_THEME   "\xE7\x9A\xAE\xE8\x82\xA4"                       /* 皮肤 */
#define S_HINTS   "\xE6\x8C\x89\xE9\x94\xAE\xE6\x8F\x90\xE7\xA4\xBA" /* 按键提示 */
#define S_LOOP    "\xE5\xBE\xAA\xE7\x8E\xAF\xE6\xA8\xA1\xE5\xBC\x8F" /* 循环模式 */
#define S_SHUF    "\xE9\x9A\x8F\xE6\x9C\xBA\xE6\x92\xAD\xE6\x94\xBE" /* 随机播放 */
#define S_RESUME  "\xE6\x96\xAD\xE7\x82\xB9\xE7\xBB\xAD\xE6\x92\xAD" /* 断点续播 */
#define S_LYRSHOW "\xE6\xAD\x8C\xE8\xAF\x8D\xE6\x98\xBE\xE7\xA4\xBA" /* 歌词显示 */
#define S_MEMDIR  "\xE8\xAE\xB0\xE4\xBD\x8F\xE7\x9B\xAE\xE5\xBD\x95" /* 记住目录 */
#define S_SMALL   "\xE5\xB0\x8F\xE5\x9B\xBE\xE6\xA8\xA1\xE5\xBC\x8F" /* 小图模式 */
#define S_ON      "\xE5\xBC\x80"                                    /* 开 */
#define S_OFF     "\xE5\x85\xB3"                                    /* 关 */
#define S_SIMPL   "\xE7\xAE\x80\xE5\x8C\x96\xE6\x98\xBE\xE7\xA4\xBA"      /* 简化显示 */
#define S_LYROFF  "\xE6\xAD\x8C\xE8\xAF\x8D\xE5\x81\x8F\xE7\xA7\xBB"      /* 歌词偏移 */
#define S_LYRSIZE "\xE6\xAD\x8C\xE8\xAF\x8D\xE5\xAD\x97\xE5\x8F\xB7"      /* 歌词字号 */
#define S_LANG    "\xE8\xAF\xAD\xE8\xA8\x80 / Language"                   /* 语言 / Language */
#define S_GUIDE   "\xE6\x8C\x89\xE9\x94\xAE\xE8\xAF\xB4\xE6\x98\x8E"      /* 按键说明 */
#define S_EXIT    "\xE9\x80\x80\xE5\x87\xBA\xE7\xA8\x8B\xE5\xBA\x8F"      /* 退出程序 */
#define S_SORT    "\xE6\x8E\x92\xE5\xBA\x8F"                            /* 排序 */
#define S_ABOUT   "\xE5\x85\xB3\xE4\xBA\x8E"                            /* 关于 */

static const char *LOOP_OPTS[3] = {
    "\xE4\xB8\x8D\xE5\xBE\xAA\xE7\x8E\xAF",                   /* 不循环 */
    "\xE5\x88\x97\xE8\xA1\xA8\xE5\xBE\xAA\xE7\x8E\xAF",       /* 列表循环 */
    "\xE5\x8D\x95\xE6\x9B\xB2\xE5\xBE\xAA\xE7\x8E\xAF",       /* 单曲循环 */
};
static const char *LYR_OFF_OPTS[11] = {
    "-500", "-400", "-300", "-200", "-100", "0",
    "+100", "+200", "+300", "+400", "+500",
};
static const char *SORT_OPTS[3] = {
    "\xE5\x90\x8D\xE7\xA7\xB0\xE2\x86\x91",                   /* 名称↑ */
    "\xE5\x90\x8D\xE7\xA7\xB0\xE2\x86\x93",                   /* 名称↓ */
    "\xE5\xA4\xA7\xE5\xB0\x8F\xE2\x86\x93",                   /* 大小↓ */
};
static const char *ONOFF[2] = { S_OFF, S_ON };
static const char *LANG_OPTS[2] = { "\xE4\xB8\xAD\xE6\x96\x87", "English" };   /* 中文 / English */
static const char *LYRSIZE_OPTS[3] = {
    "\xE5\xB0\x8F",                 /* 小 */
    "\xE9\xBB\x98\xE8\xAE\xA4",     /* 默认 */
    "\xE5\xA4\xA7",                 /* 大 */
};

typedef struct {
    const char *label;
    int kind;                    /* 0=bool 1=enum 2=只读说明 */
    int  *ip;
    bool *bp;
    const char *const *opts;
    int nopts;
} set_item_t;

typedef struct {
    const char *name;
    const set_item_t *items;
    int n;
} set_group_t;

static set_item_t GRP_APPEAR[] = {
    { S_LANG,  1, &GSET.lang,   NULL, LANG_OPTS, 2 },      /* 语言 / Language */
    { S_THEME, 1, &GSET.theme,  NULL, NULL, 0 },
    { S_HINTS, 0, NULL, &GSET.hints, ONOFF, 2 },
    { S_SMALL, 0, NULL, &GSET.small_art, ONOFF, 2 },
    { S_SIMPL, 0, NULL, &GSET.simplified, ONOFF, 2 },
};
static set_item_t GRP_PLAY[] = {
    { S_LOOP,  1, &GSET.loop,   NULL, LOOP_OPTS, 3 },
    { S_SHUF,  0, NULL, &GSET.shuffle, ONOFF, 2 },
    { S_RESUME,0, NULL, &GSET.resume,  ONOFF, 2 },
    { S_SORT,  1, &GSET.sort,   NULL, SORT_OPTS, 3 },
};
static set_item_t GRP_LYRIC[] = {
    { S_LYRSHOW, 0, NULL, &GSET.lyr_show, ONOFF, 2 },
    { S_LYROFF,  1, &GSET.lyr_off, NULL, LYR_OFF_OPTS, 11 },
    { S_LYRSIZE, 1, &GSET.lyr_size, NULL, LYRSIZE_OPTS, 3 },
};
static set_item_t GRP_SYS[] = {
    { S_MEMDIR, 0, NULL, &GSET.remember_dir, ONOFF, 2 },
    { S_GUIDE,  3, NULL, NULL, NULL, 0 },
    { S_ABOUT,  5, NULL, NULL, NULL, 0 },
    { S_EXIT,   4, NULL, NULL, NULL, 0 },
};

static const set_group_t GROUPS[] = {
    { S_APPEAR, GRP_APPEAR, 5 },
    { S_PLAY,   GRP_PLAY,   4 },
    { S_LYRIC,  GRP_LYRIC,  3 },
    { S_SYS,    GRP_SYS,    4 },
};
#define N_GROUPS ((int)(sizeof(GROUPS) / sizeof(GROUPS[0])))

void gw_settings_defaults(void)
{
    memset(&GSET, 0, sizeof(GSET));
    GSET.lang = 0;              /* 中文 */
    GSET.vol = 3;               /* 默认音量 3 档(与旧 rgn_platform 初值一致) */
    GSET.theme = gw_theme_find(NULL);
    GSET.hints = false;          /* 默认关:顶栏默认显示时间 + 电量 */
    GSET.loop = 1;            /* 列表循环 */
    GSET.resume = true;
    GSET.lyr_show = true;
    GSET.remember_dir = true;
    GSET.small_art = false;
    GSET.lyr_off = 5;          /* 0ms */
    GSET.lyr_size = 1;         /* 默认 20px */
    GSET.simplified = false;
    GSET.sort = 0;
    rgn_i18n_set_lang(GSET.lang);
    rgn_set_lyric_size(GSET.lyr_size);
    odroid_audio_volume_set(GSET.vol);
}

void gw_settings_set(const char *key, const char *val)
{
    int v = 0;
    sscanf(val, "%d", &v);
    if      (!strcmp(key, "lang"))   { GSET.lang = v; rgn_i18n_set_lang(v); }
    else if (!strcmp(key, "vol"))    { GSET.vol = v; odroid_audio_volume_set(v); }
    else if (!strcmp(key, "theme"))   { GSET.theme = v; gw_theme_apply(GSET.theme); }
    else if (!strcmp(key, "hints"))   GSET.hints = v != 0;
    else if (!strcmp(key, "loop"))    GSET.loop = v;
    else if (!strcmp(key, "shuffle")) GSET.shuffle = v != 0;
    else if (!strcmp(key, "resume"))  GSET.resume = v != 0;
    else if (!strcmp(key, "lyr"))     GSET.lyr_show = v != 0;
    else if (!strcmp(key, "remember"))GSET.remember_dir = v != 0;
    else if (!strcmp(key, "smallart"))GSET.small_art = v != 0;
    else if (!strcmp(key, "lyroff"))  GSET.lyr_off = v;
    else if (!strcmp(key, "lyrsize")) { GSET.lyr_size = v; rgn_set_lyric_size(v); }
    else if (!strcmp(key, "simpl"))   GSET.simplified = v != 0;
    else if (!strcmp(key, "sort"))    GSET.sort = v;
}

void gw_settings_get(const char *key, char *out, int cap)
{
    if      (!strcmp(key, "lang"))    snprintf(out, cap, "%d", GSET.lang);
    else if (!strcmp(key, "vol"))     snprintf(out, cap, "%d", GSET.vol);
    else if (!strcmp(key, "theme"))    snprintf(out, cap, "%d", GSET.theme);
    else if (!strcmp(key, "hints"))    snprintf(out, cap, "%d", GSET.hints ? 1 : 0);
    else if (!strcmp(key, "loop"))     snprintf(out, cap, "%d", GSET.loop);
    else if (!strcmp(key, "shuffle"))  snprintf(out, cap, "%d", GSET.shuffle ? 1 : 0);
    else if (!strcmp(key, "resume"))   snprintf(out, cap, "%d", GSET.resume ? 1 : 0);
    else if (!strcmp(key, "lyr"))      snprintf(out, cap, "%d", GSET.lyr_show ? 1 : 0);
    else if (!strcmp(key, "remember")) snprintf(out, cap, "%d", GSET.remember_dir ? 1 : 0);
    else if (!strcmp(key, "smallart")) snprintf(out, cap, "%d", GSET.small_art ? 1 : 0);
    else if (!strcmp(key, "lyroff"))   snprintf(out, cap, "%d", GSET.lyr_off);
    else if (!strcmp(key, "lyrsize"))  snprintf(out, cap, "%d", GSET.lyr_size);
    else if (!strcmp(key, "simpl"))    snprintf(out, cap, "%d", GSET.simplified ? 1 : 0);
    else if (!strcmp(key, "sort"))     snprintf(out, cap, "%d", GSET.sort);
    else out[0] = '\0';
}

/* 当前值的显示文字 */
static const char *item_value(const set_item_t *it)
{
    if (it->kind == 1) {
        if (it->opts)                       /* 皮肤组用皮肤名,不用 opts */
            return it->opts[*it->ip];
        return (g_rgn_lang == 1) ? gw_theme_name_en(*it->ip) : gw_theme_name(*it->ip);
    }
    if (it->kind >= 3) return "";       /* 动作项:无右侧值 */
    return ONOFF[*it->bp ? 1 : 0];
}

/* 选项个数:静态数组项用 nopts;皮肤项(opts==NULL)用皮肤总数 */
static int item_nopts(const set_item_t *it)
{
    if (it->kind != 1) return 0;
    return it->opts ? it->nopts : gw_theme_count();
}

static void row(int i, const char *left, const char *right, bool sel, bool focus_bar, bool mark)
{
    /* H700 _group_card 风格:未选中用按钮底色,选中 = 淡强调底 + 左竖条。
     * 宽度必须用 GW_LCD_WIDTH(240):以前写死 320,GW 的屏宽 → 卡片超出右边,
     * 右半截圆角(和右侧的值文字)全在屏幕外,看上去只剩左边。 */
    int y = SH_TOP + i * SH_ROW_H + 2;
    const int PAD = 8, H = SH_ROW_H - 6;
    uint16_t card = sel ? MT.sel : MT.button;     /* MT.sel=28% accent 轻底(旧公式实际 80% accent,字看不清) */
    sh_rrect(PAD, y, GW_LCD_WIDTH - 2 * PAD, H, 9, card);
    if (sel)
        ui_fill(PAD + 4, y + 6, 3, H - 12, MT.accent);
    ui_text_t(PAD + 16, y + (H - 12) / 2, 150, left, MT.fg);
    if (right && right[0]) {
        int rw = i18n_get_text_width(right);
        ui_text_t(GW_LCD_WIDTH - rw - 16, y + (H - 12) / 2, rw + 2, right, sel ? MT.accent_d : MT.text_sub);
    }
    /* 选项页的“已选中”标记:自己画个实心圆点(字体里不一定有 ● 这个字形) */
    if (mark)
        sh_disc_aa(GW_LCD_WIDTH - 18, y + H / 2, 4, sel ? MT.accent_d : MT.fg);
    (void)focus_bar;
}

/* 按键说明页(按 RG Nano 实机键位写;SELECT=全屏、START=菜单、电源键=锁屏) */
static void settings_guide(void)
{
    static const char *lines[] = {
        "A        播放/暂停 · 进入",
        "B        返回 / 退出",
        "X        收藏(红心)",
        "Y        模式 / 音乐库排序",
        "L / R    单击 翻页 · 双击 切歌",
        "SELECT   全屏播放 / 退出全屏",
        "START    选项菜单(歌词/信息)",
        "电源键   锁屏(关背光) / 亮屏",
        "上下     选曲 · 播放页调音量",
        "左右     播放页 ±5秒(长按快进)",
        "锁屏时   A 暂停 · L/R 双击切歌",
    };
    odroid_gamepad_state_t joy, prev;
    odroid_input_read_gamepad(&prev);
    for (;;) {
        wdog_refresh();
        odroid_input_read_gamepad(&joy);
        if ((joy.values[ODROID_INPUT_B] && !prev.values[ODROID_INPUT_B]) ||
            (joy.values[ODROID_INPUT_A] && !prev.values[ODROID_INPUT_A]))
            break;
        prev = joy;
        sh_background();
        sh_titlebar(rgn_tr("\xE6\x8C\x89\xE9\x94\xAE\xE8\xAF\xB4\xE6\x98\x8E"), NULL, 0);   /* 按键说明 */
        for (int i = 0; i < (int)(sizeof(lines) / sizeof(lines[0])); i++)
            ui_text_t(10, SH_TOP + 4 + i * 16, GW_LCD_WIDTH - 20, rgn_tr(lines[i]), MT.fg);
        sh_navbar(SH_PAGE_SET);
        lcd_swap();
        music_keep_alive();
    }
}

/* 关于页:照 H700 `_panel_about` + `_render_panel`(名称 + 版本 + 五行卡片信息 + 感谢使用) */
extern int music_all_track_count(void);

static void settings_about(void)
{
    char songs[40];
    snprintf(songs, sizeof(songs), rgn_tr("%d \xE9\xA6\x96"), music_all_track_count());   /* N 首 */
    static const char *rows[][2] = {
        {"\xE4\xBD\x9C\xE8\x80\x85", "\xE6\xB2\x90\xE6\x9C\xA8SD (Hua Miller)"},        /* 作者  沐木SD */
        {"\xE6\xAD\x8C\xE8\xAF\x8D\xE6\x9D\xA5\xE6\xBA\x90", "\xE6\x9C\xAC\xE5\x9C\xB0 .lrc / \xE5\x86\x85\xE5\xB5\x8C"},   /* 歌词来源 本地 .lrc / 内嵌 */
        {"\xE5\xB0\x81\xE9\x9D\xA2\xE6\x9D\xA5\xE6\xBA\x90", "\xE5\x86\x85\xE5\xB5\x8C / \xE5\x90\x8C\xE7\x9B\xAE\xE5\xBD\x95\xE5\x9B\xBE\xE7\x89\x87"},   /* 封面来源 内嵌 / 同目录图片 */
        {"\xE8\xBF\x90\xE8\xA1\x8C\xE7\x8E\xAF\xE5\xA2\x83", "RG Nano \xC2\xB7 Linux"},     /* 运行环境 */
        {"\xE6\x9B\xB2\xE5\xBA\x93", NULL},                                                   /* 曲库(动态值) */
    };
    odroid_gamepad_state_t joy, prev;
    odroid_input_read_gamepad(&prev);
    for (;;) {
        wdog_refresh();
        odroid_input_read_gamepad(&joy);
        if ((joy.values[ODROID_INPUT_B] && !prev.values[ODROID_INPUT_B]) ||
            (joy.values[ODROID_INPUT_A] && !prev.values[ODROID_INPUT_A]))
            break;
        prev = joy;
        sh_background();
        const char *ah[] = { "B", rgn_tr("\xE8\xBF\x94\xE5\x9B\x9E") };   /* 返回 */
        sh_titlebar(rgn_tr("\xE5\x85\xB3\xE4\xBA\x8E"), ah, 1);          /* 关于 */
        ui_text_bold_center_t(SH_TOP + 4, "MuMuPlayer", MT.accent);
        ui_text_center_t(SH_TOP + 21, "v" MU_VERSION, MT.text_sub);
        int y = SH_TOP + 40;
        for (int i = 0; i < 5; i++) {
            const char *val = rows[i][1] ? rows[i][1] : songs;
            sh_rrect(10, y, GW_LCD_WIDTH - 20, 20, 6, MT.button);
            ui_text_t(18, y + 4, 76, rgn_tr(rows[i][0]), MT.text_sub);
            int vw = i18n_get_text_width(rgn_tr(val));
            ui_text_t(GW_LCD_WIDTH - vw - 18, y + 4, vw + 2, rgn_tr(val), MT.fg);
            y += 24;
        }
        ui_text_center_t(y + 6, rgn_tr("\xE6\x84\x9F\xE8\xB0\xA2\xE4\xBD\xBF\xE7\x94\xA8"), MT.text_sub);   /* 感谢使用 */
        sh_navbar(SH_PAGE_SET);
        lcd_swap();
        music_keep_alive();
    }
}

int gw_settings_run(void)
{
    int level = 0;            /* 0 分组 / 1 项 / 2 选项 */
    int gi = 0, ii = 0, oi = 0;
    int scroll = 0;           /* 当前层的滚动窗口起点(一屏 4 行) */
    char tmsg[24] = "";
    int  tframes = 0;
    odroid_gamepad_state_t joy, prev;
    memset(&prev, 0, sizeof(prev));
    /* 进入时那颗键还按着:把 prev 初始化成当前状态,否则第一帧就把它当成
     * “刚按下返回键”而立即退出(以前看上去像 SELECT 没反应)。 */
    odroid_input_read_gamepad(&prev);
#define TOAST_SKIN() do { strncpy(tmsg, (g_rgn_lang == 1) ? gw_theme_name_en(GSET.theme) : gw_theme_name(GSET.theme), sizeof(tmsg) - 1); tframes = 60; } while (0)

    for (;;) {
        wdog_refresh();
        odroid_input_read_gamepad(&joy);
#define P(b) (joy.values[b] && !prev.values[b])

        /* 切页(三页循环:音乐库 → 播放 → 设置 → 音乐库):
         * L = 上一页(播放页,返回 1);R = 下一页(音乐库,返回 0)。
         * SELECT/X/Y 仍保留原来的“退出到音乐库”。 */
        if (P(ODROID_INPUT_L))
            return 1;
        if (P(ODROID_INPUT_R) || P(ODROID_INPUT_SELECT) || P(ODROID_INPUT_X) || P(ODROID_INPUT_Y))
            return 0;
        if (P(ODROID_INPUT_B)) {
            if (level == 0) return 0;
            level--;
            if (level == 1) oi = *GROUPS[gi].items[ii].ip;
        }
        if (P(ODROID_INPUT_UP) || P(ODROID_INPUT_DOWN)) {
            int d = P(ODROID_INPUT_DOWN) ? 1 : -1;
            int max = (level == 0) ? N_GROUPS : (level == 1 ? GROUPS[gi].n
                                                            : item_nopts(&GROUPS[gi].items[ii]));
            int *cur = (level == 0) ? &gi : (level == 1 ? &ii : &oi);
            *cur += d;
            if (*cur < 0) *cur = 0;
            if (*cur >= max) *cur = max - 1;
        }
        if (P(ODROID_INPUT_LEFT) || P(ODROID_INPUT_RIGHT)) {
            int d = P(ODROID_INPUT_RIGHT) ? 1 : -1;
            if (level == 2) {
                int n = item_nopts(&GROUPS[gi].items[ii]);
                if (n > 0) oi = (oi + d + n) % n;
            } else if (level == 1) {
                set_item_t *it = (set_item_t *)&GROUPS[gi].items[ii];
                int n = item_nopts(it);
                if (it->kind == 1 && n > 0)
                    *it->ip = (*it->ip + d + n) % n;
                else if (it->kind == 0)
                    *it->bp = !*it->bp;
                if (it->kind == 1 && !strcmp(it->label, S_THEME)) { gw_theme_apply(GSET.theme); TOAST_SKIN(); }
                if (it->kind == 1 && !strcmp(it->label, S_LANG)) rgn_i18n_set_lang(GSET.lang);
                if (it->kind == 1 && !strcmp(it->label, S_LYRSIZE)) rgn_set_lyric_size(GSET.lyr_size);
            }
        }
        if (P(ODROID_INPUT_A)) {
            if (level == 0) { level = 1; ii = 0; }
            else if (level == 1) {
                set_item_t *it = (set_item_t *)&GROUPS[gi].items[ii];
                if (it->kind == 1) { oi = *it->ip; level = 2; }
                else if (it->kind == 0) { *it->bp = !*it->bp;
                    if (!strcmp(it->label, S_HINTS)) { /* 立即生效 */ } }
                else if (it->kind == 3) {
                    settings_guide();
                    odroid_input_read_gamepad(&joy); prev = joy;
                }
                else if (it->kind == 5) {
                    settings_about();
                    odroid_input_read_gamepad(&joy); prev = joy;
                }
                else if (it->kind == 4) {          /* 退出程序 */
                    pcm_audio_enable(0);
                    odroid_system_switch_app(APPID_LAUNCHER);   /* noreturn */
                }
            } else {
                set_item_t *it = (set_item_t *)&GROUPS[gi].items[ii];
                *it->ip = oi;
                if (!strcmp(it->label, S_THEME)) { gw_theme_apply(GSET.theme); TOAST_SKIN(); }
                if (!strcmp(it->label, S_LANG)) rgn_i18n_set_lang(GSET.lang);
                if (!strcmp(it->label, S_LYRSIZE)) rgn_set_lyric_size(GSET.lyr_size);
                level = 1;
            }
        }

        /* --- 绘制 --- */
        sh_background();
        const char *title = (level == 0) ? rgn_tr(S_SYS) : (level == 1 ? rgn_tr(GROUPS[gi].name)
                                                               : rgn_tr(GROUPS[gi].items[ii].label));
        const char *hints[] = {
            "\xE2\x96\xB2\xE2\x96\xBC", rgn_tr("\xE9\x80\x89\xE6\x8B\xA9"),   /* ▲▼ 选择 */
            "A",       rgn_tr("\xE8\xBF\x9B\xE5\x85\xA5"),                   /* 进入 */
            "\xE2\x97\x80\xE2\x96\xB6", rgn_tr("\xE7\x9B\xB4\xE6\x8E\xA5\xE6\x94\xB9"), /* ←→ 直接改 */
            "B",       rgn_tr("\xE8\xBF\x94\xE5\x9B\x9E"),                   /* 返回 */
        };
        sh_titlebar(title, hints, 4);

        if (level == 0) {
            int sel0 = gi, n0 = N_GROUPS;
            if (sel0 < scroll) scroll = sel0;
            if (sel0 >= scroll + 4) scroll = sel0 - 3;
            for (int r = 0; r < 4; r++) {
                int i = scroll + r;
                if (i >= n0) break;
                row(r, rgn_tr(GROUPS[i].name), "", i == gi, true, false);   /* 分组页右侧不显示值 */
            }
        } else if (level == 1) {
            int sel1 = ii, n1 = GROUPS[gi].n;
            if (sel1 < scroll) scroll = sel1;
            if (sel1 >= scroll + 4) scroll = sel1 - 3;
            for (int r = 0; r < 4; r++) {
                int i = scroll + r;
                if (i >= n1) break;
                row(r, rgn_tr(GROUPS[gi].items[i].label), rgn_tr(item_value(&GROUPS[gi].items[i])), i == ii, true, false);
            }
        } else {
            const set_item_t *it = &GROUPS[gi].items[ii];
            int sel2 = oi, n2 = item_nopts(it);
            if (sel2 < scroll) scroll = sel2;
            if (sel2 >= scroll + 4) scroll = sel2 - 3;
            for (int r = 0; r < 4; r++) {
                int i = scroll + r;
                if (i >= n2) break;
                row(r, it->opts ? rgn_tr(it->opts[i])
                                : ((g_rgn_lang == 1) ? gw_theme_name_en(i) : gw_theme_name(i)),
                    "", i == oi, false, i == oi);
            }
        }

        sh_navbar(SH_PAGE_SET);
        if (tframes > 0) { sh_toast(tmsg, 1); tframes--; }   /* 改皮肤时弹名字 */
        lcd_swap();
        prev = joy;
        music_keep_alive();          /* 进设置页也不能断音 */
#undef TOAST_SKIN
#undef P
    }
}
