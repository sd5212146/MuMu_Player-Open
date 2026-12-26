/* RG Nano 双语翻译表(见 rgn_i18n.h)。
 *
 * 翻译表是「中文原文 -> English」。中文原文直接写 UTF-8(工具链对 UTF-8 字符串
 * 按字节透传,与 \xNN 写法等价);调用点沿用原来的 \xNN 或中文都行,strcmp 比的是
 * 解出来的字节,两边一致就能命中。
 */
#include "rgn_i18n.h"
#include <string.h>

/* hb_compat.c 里的旧 TR() 语言表切换 */
void rgn_lang_apply(int lang);

int g_rgn_lang = 0;

typedef struct { const char *zh; const char *en; } tr_ent_t;

static const tr_ent_t kTbl[] = {
    /* ---- 设置页:分组 / 项目 ---- */
    {"外观",                "Appearance"},
    {"播放",                "Play"},
    {"歌词",                "Lyrics"},
    {"系统",                "System"},
    {"皮肤",                "Theme"},
    {"按键提示",            "Key hints"},
    {"循环模式",            "Loop mode"},
    {"随机播放",            "Shuffle"},
    {"断点续播",            "Resume"},
    {"歌词显示",            "Show lyrics"},
    {"记住目录",            "Remember dir"},
    {"小图模式",            "Small cover"},
    {"开",                  "On"},
    {"关",                  "Off"},
    {"简化显示",            "Simple UI"},
    {"歌词偏移",            "Lyric offset"},
    {"歌词字号",            "Lyric size"},
    {"小",                  "Small"},
    {"默认",                "Default"},
    {"大",                  "Large"},
    {"按键说明",            "Key guide"},
    {"退出程序",            "Quit"},
    {"排序",                "Sort"},
    {"关于",                "About"},
    {"不循环",              "No repeat"},
    {"列表循环",            "Repeat all"},
    {"单曲循环",            "Repeat one"},
    {"名称↑",               "Name ↑"},
    {"名称↓",               "Name ↓"},
    {"大小↓",               "Size ↓"},

    /* ---- 按键说明页 ---- */
    {"A        播放/暂停 · 进入",           "A        Play/Pause · Open"},
    {"B        返回 / 退出",                "B        Back / Quit"},
    {"X        收藏(红心)",                 "X        Favorite (heart)"},
    {"Y        模式 / 音乐库排序",        "Y        Mode / library sort"},
    {"L / R    单击 翻页 · 双击 切歌",      "L / R    Tap: page · Dbl: track"},
    {"SELECT   全屏播放 / 退出全屏",        "SELECT   Fullscreen on/off"},
    {"START    选项菜单(歌词/信息)",        "START    Options (lyrics/info)"},
    {"电源键   锁屏(关背光) / 亮屏",         "POWER    Lock (screen off) / wake"},
    {"上下     选曲 · 播放页调音量",        "Up/Down  List · Volume in play"},
    {"左右     播放页 ±5秒(长按快进)",      "Left/Right  ±5s (hold: FF)"},
    {"锁屏时   A 暂停 · L/R 双击切歌",     "Locked   A pause · L/R dbl: track"},

    /* ---- 设置页按键提示 / 选项页 ---- */
    {"选择",    "Select"},
    {"进入",    "Open"},
    {"直接改",  "Change"},
    {"返回",    "Back"},

    /* ---- 关于页 ---- */
    {"作者",                "Author"},
    {"歌词来源",            "Lyrics"},
    {"本地 .lrc / 内嵌",    "Local .lrc / embedded"},
    {"封面来源",            "Cover"},
    {"内嵌 / 同目录图片",    "Embedded / folder"},
    {"运行环境",            "Runtime"},
    {"曲库",                "Library"},
    {"%d 首",               "%d songs"},
    {"感谢使用",            "Thank you for using"},

    /* ---- 列表 / 播放页 / 歌词页 ---- */
    {"全部音乐",            "All Music"},
    {"全部音乐 (%d)",       "All Music (%d)"},
    {"暂无歌词",            "No lyrics"},
    {"无歌词",              "No lyrics"},
    {"无歌曲",              "No songs"},
    {"暂停",                "Pause"},
    {"音量",                "Volume"},
    {"进度",                "Seek"},
    {"菜单",                "Menu"},
    {"切页",                "Page"},
    {"随机",                "Shuffle"},
    {"单曲",                "One"},
    {"循环",                "Loop"},
    {"信息",                "Info"},
    {"滚动",                "Scroll"},

    /* ---- 全屏播放 ---- */
    {"锁屏",                "Lock"},
    {"全屏",                "Fullscreen"},
    {"全屏 · %s",           "Fullscreen · %s"},
    {"歌词层",              "Lyrics"},
    {"封面图",              "Cover"},
    {"B 退出  START 切换",  "B Exit  START Switch"},

    /* ---- 提示(toast) / 菜单 ---- */
    {"已收藏",              "Favorited"},
    {"已取消收藏",          "Unfavorited"},
    {"已是最大音量",        "Max volume"},
    {"已静音",              "Muted"},
    {"音量 %d%%",           "Volume %d%%"},
    {"上一首",              "Previous"},
    {"下一首",              "Next"},
};

const char *rgn_tr(const char *zh)
{
    if (!zh) return "";
    if (g_rgn_lang != 1) return zh;
    for (unsigned i = 0; i < sizeof(kTbl) / sizeof(kTbl[0]); i++)
        if (strcmp(kTbl[i].zh, zh) == 0)
            return kTbl[i].en;
    return zh;
}

void rgn_i18n_set_lang(int lang)
{
    g_rgn_lang = (lang == 1) ? 1 : 0;
    rgn_lang_apply(g_rgn_lang);
}
