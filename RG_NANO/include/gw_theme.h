#pragma once
#include <stdint.h>
#include "gui.h"

/* MuMuPlayer 皮肤层。
 *
 * 上游 Music 只有 4 个颜色(curr_colors,直接借用启动器全局主题,所以界面是
 * 启动器那套绿色),而 H700 版 ui/theme.py 是一套 6 原色 + 派生色的皮肤表。
 * 这里按 theme.py 的算法 1:1 还原，默认皮肤用「赛博蓝」(cyber_blue)。
 *
 * 注意:不要去写 curr_colors —— 它展开成 *(colors_t **)abi->curr_colors_ptr,
 * 赋值等于改启动器的全局主题(会影响别的程序)。本模块自带 TH,绘制层统一取 TH。
 */

typedef struct {
    uint16_t bg;         /* background */
    uint16_t panel;      /* secondary,卡片/面板底 */
    uint16_t panel_d;    /* blend(fg,bg,0.06) 面板微暗 */
    uint16_t fg;         /* text */
    uint16_t text_sub;   /* 次要文字(对比度兑底后,保证对底/卡片 >= 4.5:1) */
    uint16_t accent;     /* 强调色(进度条/选中;对比度兑底后,对底 >= 4.5:1) */
    uint16_t accent_d;   /* 选中卡片(MT.sel)上用的强调色文字(对 sel >= 4.5:1) */
    uint16_t sel;        /* 设置页选中卡片底:28% accent 轻底 */
    uint16_t highlight;  /* primary,标题栏/焦点 */
    uint16_t heart;      /* 收藏红心 */
    uint16_t bar_bg;     /* blend(fg,bg,0.15) 滑槽/分隔 */
    uint16_t button;     /* 按钮底 */
    uint8_t  is_dark;    /* sum(bg)<300 */
} gw_theme_t;

extern gw_theme_t MT;   /* MuMu Theme */

/* 旧代码用的 4 色结构,由 gw_theme_apply() 从 TH 刷新;
 * 配合 gw_theme_override.h 把 curr_colors 指到这里。 */
extern colors_t MU_COLORS;

int         gw_theme_count(void);
const char *gw_theme_name(int i);     /* UTF-8 中文名 */
const char *gw_theme_name_en(int i);
void        gw_theme_apply(int i);    /* 载入到 TH;i 越界则回落默认 */
int         gw_theme_find(const char *id);

/* 取色工具:与 theme.py 的 _blend/_darken 同语义 */
uint16_t gw_rgb565(int r, int g, int b);
uint16_t gw_mix(uint16_t a, uint16_t b, int num, int den);  /* a*num + b*(den-num) */
uint16_t gw_darken(uint16_t c, int num, int den);
