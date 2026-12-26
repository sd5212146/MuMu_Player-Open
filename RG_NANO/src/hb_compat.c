/*
 * Local helpers for the MuMuPlayer RG Nano port.
 *
 * 这里原本还带两份本地实现:`odroid_overlay_draw_fill_rect`(像素循环)和
 * `rg_storage_scandir`(直接走 FatFs)。SDK 同步到 v2.0.0-rc2 之后,桥接层
 * (sdk/src/gw_core_bridge.c)已经提供 core_rg_storage_scandir 与
 * core_odroid_overlay_draw_fill_rect,再留本地版就是 multiple definition,
 * 所以删掉,统一用桥接层的。
 *
 * 这个文件现在只剩旧 TR() 用的语言表(curr_lang):
 *   - 原先只有英文表(GW 固件把中文表放在固件里);
 *   - RG Nano 改成自己拥有中/英两张,由设置项的 lang 切换
 *     (rgn_i18n.c 的 rgn_i18n_set_lang() 会调 rgn_lang_apply())。
 */
#include <stdbool.h>
#include <stdint.h>

#include "gw_firmware_abi.h"
#include "rg_i18n.h"

/* --- Chinese (默认) ------------------------------------------------------- */
static lang_t g_lang_zh = {
    .s_Full = "|",
    .s_Fill = ".",
    .s_Brightness = "亮度",
    .s_Volume = "音量",
    .s_Quit_to_menu = "退出到菜单",
    .s_favorite = "收藏夹",
    .s_music = "音乐",
    .s_repeat = "循环",
    .s_shuffle = "随机",
    .s_info = "信息",
    .s_lyrics = "歌词",
    .s_empty_music = "把音乐文件放到:",
    .s_no_favorite = "还没有收藏",
};

/* --- English ------------------------------------------------------------- */
static lang_t g_lang_en = {
    .s_Full = "|",
    .s_Fill = ".",
    .s_Brightness = "Brightness",
    .s_Volume = "Volume",
    .s_Quit_to_menu = "Quit to menu",
    .s_favorite = "Favorites",
    .s_music = "Music",
    .s_repeat = "Repeat",
    .s_shuffle = "Shuffle",
    .s_info = "Info",
    .s_lyrics = "Lyrics",
    .s_empty_music = "Add music files to:",
    .s_no_favorite = "No favorites yet",
};

lang_t *curr_lang = &g_lang_zh;

void rgn_lang_apply(int lang)
{
    curr_lang = (lang == 1) ? &g_lang_en : &g_lang_zh;
}
