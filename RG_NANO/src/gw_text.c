/* 文本编码工具 —— 见 gw_text.h。
 * 场景:卡上的 .lrc 常见 GBK/GB2312,而设备字库(unicode_cjk.bin 等)只吃
 * UTF-8;H700 版在 Python 里用 codecs 转,这里用 GB2312 常量表等价实现。 */
#include "gw_text.h"
#include <string.h>

extern const uint16_t gw_gb2312_tab[];   /* gw_gb2312_tab.c 自动生成 */
#define GB2312_COLS 94

static int put_cp(char *d, int cap, int used, uint32_t cp)
{
    char tmp[4];
    int n = 0;
    if (cp < 0x80) {
        tmp[n++] = (char)cp;
    } else if (cp < 0x800) {
        tmp[n++] = (char)(0xC0 | (cp >> 6));
        tmp[n++] = (char)(0x80 | (cp & 0x3F));
    } else {
        tmp[n++] = (char)(0xE0 | (cp >> 12));
        tmp[n++] = (char)(0x80 | ((cp >> 6) & 0x3F));
        tmp[n++] = (char)(0x80 | (cp & 0x3F));
    }
    if (used + n >= cap)
        return used;
    memcpy(d + used, tmp, (size_t)n);
    return used + n;
}

bool gw_utf8_valid(const char *s, int len)
{
    int i = 0;
    while (i < len) {
        unsigned char c = (unsigned char)s[i];
        int extra;
        if (c < 0x80) { i++; continue; }
        else if ((c & 0xE0) == 0xC0) { extra = 1; if (c < 0xC2) return false; }
        else if ((c & 0xF0) == 0xE0) extra = 2;
        else if ((c & 0xF8) == 0xF0) extra = 3;
        else return false;
        if (i + extra >= len) return false;
        for (int k = 1; k <= extra; k++)
            if (((unsigned char)s[i + k] & 0xC0) != 0x80) return false;
        i += extra + 1;
    }
    return true;
}

int gw_gbk_to_utf8(const char *src, int srclen, char *dst, int dstcap)
{
    int used = 0;
    for (int i = 0; i < srclen; ) {
        unsigned char c = (unsigned char)src[i];
        if (c < 0x80) {
            if (used + 1 >= dstcap) break;
            dst[used++] = (char)c;
            i++;
            continue;
        }
        if (i + 1 >= srclen) break;
        unsigned char lo = (unsigned char)src[i + 1];
        uint32_t cp = 0xFFFD;
        if (c >= 0xA1 && c <= 0xA1 + 93 && lo >= 0xA1 && lo <= 0xA1 + 93) {
            uint16_t v = gw_gb2312_tab[(c - 0xA1) * GB2312_COLS + (lo - 0xA1)];
            if (v) cp = v;
        }
        used = put_cp(dst, dstcap, used, cp);
        i += 2;
    }
    if (used < dstcap)
        dst[used] = '\0';
    return used;
}

char *gw_strip_bom(char *s)
{
    if (s && (unsigned char)s[0] == 0xEF &&
             (unsigned char)s[1] == 0xBB &&
             (unsigned char)s[2] == 0xBF)
        return s + 3;
    return s;
}
