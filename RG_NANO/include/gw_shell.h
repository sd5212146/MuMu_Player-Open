#pragma once
#include <stdint.h>

/* MuMuPlayer 外壳:三页导航栏 + 页标题栏 + 按键提示条 + toast。
 * 版式来自 H700 的 ui/app.py:_topbar / _render_nav / _hint_bar / _render_toast,
 * 按 320x240 重新分配了高度(H700 是 720x480,TOPBAR_H=44 / NAV_H=52 / HINT_H=28)。
 *
 * 纵向布局(顶栏只一行,内容二选一):
 *   0..28    顶栏 sh_titlebar:左页名;右“操作提示开→提示 / 关→时间 + 电量” = SH_SYS_H
 *   28..212  内容区(4 行 x 46)                                              = SH_ROW_H * 4
 *   212..240 底部三页导航栏                                                = SH_NAV_H
 * (这台机器没网络,所以顶栏不像 H700 那样放信号柱,只有时间 + 电量。)
 */

#define SH_SYS_H    28
#define SH_TITLE_H  28
#define SH_NAV_H    28
#define SH_TOP      (SH_SYS_H)                   /* 内容区起点 28 */
#define SH_ROW_H    46
#define SH_NAV_Y    (240 - SH_NAV_H)             /* 212 */

enum { SH_PAGE_LIB = 0, SH_PAGE_PLAYER = 1, SH_PAGE_SET = 2 };

/* 顶栏(唯一一行):左侧页名;右侧按“按键提示”开关二选一——
 *   开 → 紧挨页名排 hints(pairs 是 {按键,功能} 交替数组,n 对,放不下自动丢)
 *   关 → 时间 + 电量% + 电池图标
 * 顶栏不再显示计数器(曲序/项数),播放页的曲序在下方时间行里已有。 */
void sh_titlebar(const char *title, const char *const *hints, int n);

/* 底部三页导航:音乐库 / 播放 / 设置;cur 高亮胶囊 */
void sh_navbar(int cur);

/* 居中置顶圆角胶囊提示;ttl_ms<=0 不画 */
void sh_toast(const char *msg, int ttl_ms);

/* 画整页底色(淡渐变,和播放页一致) */
void sh_background(void);

/* 圆角矩形填充(供设置页卡片、播放页圆钮等复用) */
void sh_rrect(int x, int y, int w, int h, int r, uint16_t c);

/* 抗锯齿几何图形(边缘按像素覆盖率混合,消除控件图标的锢齿) */
void sh_disc_aa(int cx, int cy, int r, uint16_t c);
/* 实心三角形:dir=+1 向右、-1 向左;尖点在 x0,底边在 x0+dir*len,半高 halfh */
void sh_tri_aa(int x0, int cy, int len, int halfh, int dir, uint16_t c);
