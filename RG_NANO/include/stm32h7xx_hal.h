/* RG Nano 移植用的替身头:顶掉 STM32 的 HAL 头。
 *
 * 背景:GW 版从 Retro-Go SDK 抄来的 gw_lcd.h / porting.h / main.h 都会
 * `#include "stm32h7xx_hal.h"`。实测 GW 业务代码只用到其中的 HAL_GetTick()
 * 与 true/false(其余是寄存器、CMSIS、时钟配置),所以这里只补这两样,
 * 不把 ST 那 60 多个 HAL 头搬过来。
 *
 * 文件名必须保持 stm32h7xx_hal.h,这样 SDK 头不用改就能编。
 */
#ifndef _RGN_STM32H7XX_HAL_STUB_H
#define _RGN_STM32H7XX_HAL_STUB_H

#include <stdint.h>
#include <stddef.h>
#include <stdbool.h>

/* 单调毫秒(rgn_system.c 用 clock_gettime 实现) */
uint32_t HAL_GetTick(void);

/* SDK 头里偶有引用的类型,给个最小定义,避免连锁改文件 */
typedef enum { HAL_OK = 0, HAL_ERROR, HAL_BUSY, HAL_TIMEOUT } HAL_StatusTypeDef;

/* musl/glibc 不 typedef uint(Retro-Go 用的 newlib 会),而 SDK 头里直接写 uint */
#ifndef __uint_defined
typedef unsigned int uint;
#define __uint_defined 1
#endif

/* gw_lcd.h / main.h 的函数声明里引用了这些外设句柄类型;我们不用它们,
 * 只需要名字能过编译(给空结构体占位)。 */
typedef struct { int _unused; } SPI_HandleTypeDef;
typedef struct { int _unused; } LTDC_HandleTypeDef;
typedef struct { int _unused; } DMA_HandleTypeDef;
typedef struct { int _unused; } GPIO_InitTypeDef;
typedef struct { int _unused; } RTC_HandleTypeDef;
typedef struct { int _unused; } OSPI_HandleTypeDef;
typedef struct { int _unused; } FLASH_TimingConfigTypeDef;
typedef struct { int _unused; } SDRAM_HandleTypeDef;
typedef struct { int _unused; } SAI_HandleTypeDef;
typedef struct { int _unused; } I2C_HandleTypeDef;
typedef struct { int _unused; } UART_HandleTypeDef;
typedef struct { int _unused; } SD_HandleTypeDef;
typedef struct { int _unused; } JPEG_HandleTypeDef;
typedef struct { int _unused; } DMA2D_HandleTypeDef;

#endif /* _RGN_STM32H7XX_HAL_STUB_H */
