/* RG Nano 版替身:GW 的 gw_core_bridge.h 把这些名字定义成
 *   #define common_emu_state (*(common_emu_state_t *)(gw_firmware_abi()->common_emu_state_ptr))
 * 之类的"透过启动器 ABI 函数表取指针"的宏 —— 那是 G&W 专用机制(固件把表放在
 * 固定 flash 地址)。RG Nano 上跑的是普通 Linux 进程,没有这张表,
 * 一碰就 SIGSEGV(实测:进播放页第一句 dma_counter 就崩,地址 0xe000ed08)。
 *
 * 所以这里保留同名头文件但**不再定义任何 ABI 宏**,改用真正的普通变量,
 * 变量本体在 src/rgn_platform.c 里定义。
 *
 * 注意:curr_colors 仍由 gw_theme_override.h 覆盖成我们自己的 MU_COLORS,
 * 那个机制不受影响(23 处 curr_colors->xxx 写法照旧可用)。
 */
#ifndef _RGN_CORE_BRIDGE_H
#define _RGN_CORE_BRIDGE_H

#include <stdint.h>
#include "common.h"          /* common_emu_state_t + extern common_emu_state */

#ifdef __cplusplus
extern "C" {
#endif

/* 原 ABI 表里的几个全局量,在 Linux 上就是普通变量(定义见 rgn_platform.c)。
 * 类型必须与 common.h / gw_audio.h / gw_lcd.h 里的 extern 声明逐字一致。 */
extern uint32_t dma_counter;               /* 已消费的音频帧计数 */
extern uint32_t frame_counter;             /* 视频帧计数 */
extern uint32_t common_emu_sound_dma_marker;

#ifdef __cplusplus
}
#endif

#endif /* _RGN_CORE_BRIDGE_H */
