#pragma once
#include <stdint.h>
#include <stdbool.h>

/* 文本编码工具:歌词/标签可能是 GBK/GB2312,而设备字库只吃 UTF-8。 */

/* 整段是否为合法 UTF-8(允许 ASCII)。 */
bool gw_utf8_valid(const char *s, int len);

/* GB2312/GBK → UTF-8;dst 以 NUL 结尾,返回写入字节数(不含 NUL)。
 * 表里没有的双字节组合按原样丢 ASCII 占位('?'),不会越界写。 */
int  gw_gbk_to_utf8(const char *src, int srclen, char *dst, int dstcap);

/* 去掉 UTF-8 BOM(就地返回新起点)。 */
char *gw_strip_bom(char *s);
