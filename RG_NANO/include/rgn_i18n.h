#pragma once
/* RG Nano 双语(照 H700 core/i18n.py 的思路):
 * 中文原文就是 key,英文模式下 rgn_tr("中文") 查表换成英文;
 * 表里没有的条目原样返回中文 —— 新增文案忘了翻译也只会退回中文,不会显示空白。
 *
 * 语言由设置项 lang 控制(0=中文, 1=English),存 <root>/.mumu。
 * 带参数的文案必须整体包 tr,例如:
 *     snprintf(buf, n, rgn_tr("音量 %d%%"), pct);   ← 正确(先查表再格式化)
 * 不要写成 rgn_tr 拼好的成品串(那样查不到表)。 */
#include <stdint.h>

extern int g_rgn_lang;                  /* 0 = 中文, 1 = English */

/* 中文 -> 当前语言(仅英文模式查表) */
const char *rgn_tr(const char *zh);

/* 切换语言:同时更新 g_rgn_lang 和旧的 curr_lang(TR() 用的那张表) */
void rgn_i18n_set_lang(int lang);
