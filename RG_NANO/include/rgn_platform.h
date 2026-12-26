/* RG Nano 移植层的调试接口(只在开发期用,零依赖、零开销)
 *
 * 为什么需要:从 gmenu2x 启动的 opk,stderr 没人接;一崩就是"直接退回菜单",
 * 什么也看不到。所以自己把进度和崩溃现场写到卡上,再用 adb pull 回来。
 */
#pragma once

/* 追加写一行到 /mnt/mumu_trace.log(带毫秒时间戳);MU_TRACE 可改路径 */
void rgn_trace(const char *fmt, ...) __attribute__((format(printf, 1, 2)));

/* 装上 SIGSEGV/SIGBUS/SIGILL/SIGFPE/SIGABRT 处理:记录信号、出错地址、PC/LR/SP */
void rgn_enable_crash_hook(void);

/* 当前 UI 字体的行高像素(TTF_FontHeight);没字体时返回凑底值 16 */
int rgn_font_height(void);

/* 全屏歌词的“大字号”字体(照 H700 全屏歌词用大字):
 * idx 0=小(14px) / 1=默认(16px) / 2=大(20px)。切换立即生效。 */
void rgn_set_lyric_size(int idx);
int  rgn_big_text_width(const char *text);
int  rgn_big_font_height(void);
/* 用大字号画一行;width 是“可用宽度”(与 i18n_draw_text_line 同义) */
int  rgn_draw_text_big(uint16_t x_pos, uint16_t y_pos, uint16_t width,
                       const char *text, uint16_t color, char transparent);
