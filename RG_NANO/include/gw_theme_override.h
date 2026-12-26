/* MuMuPlayer:覆盖上游的 curr_colors。
 *
 * 上游把 curr_colors 定义成启动器全局主题的引用:
 *   gw_core_bridge.h: #define curr_colors (*(colors_t **)(gw_firmware_abi()->curr_colors_ptr))
 * 于是界面永远跟着启动器配色(默认那套绿),而且给它赋值会写穿固件内存、
 * 影响别的程序。这里保留全部 `curr_colors->xxx` 写法不改(23 处),只把名字
 * 换成我们自己的 colors_t —— 换皮肤只动 gw_theme.c,上游代码零改写,
 * 将来跟作者更新合并时冲突面最小。
 *
 * 必须在 gw_core_bridge.h 之后包含(它才是定义 curr_colors 的地方);
 * gui.h 里的 `extern colors_t *curr_colors;` 声明发生在宏定义之前,不受影响。
 */
#pragma once
#include "gui.h"
#include "gw_theme.h"

#ifdef curr_colors
#undef curr_colors
#endif
#define curr_colors (&MU_COLORS)
