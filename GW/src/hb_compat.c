/*
 * Local helpers for the MuMuPlayer GWHB.
 *
 * 这里原本还带两份本地实现:`odroid_overlay_draw_fill_rect`(像素循环)和
 * `rg_storage_scandir`(直接走 FatFs)。SDK 同步到 v2.0.0-rc2 之后,桥接层
 * (sdk/src/gw_core_bridge.c)已经提供 core_rg_storage_scandir 与
 * core_odroid_overlay_draw_fill_rect,再留本地版就是 multiple definition,
 * 所以删掉,统一用桥接层的。
 *
 * 剩下的英文兜底语言表仍然需要:TR() 在 curr_lang 字段为空时回退到它。
 */
#include <stdbool.h>
#include <stdint.h>

#include "gw_firmware_abi.h"
#include "rg_i18n.h"

/* --- English lang (TR() falls back when curr_lang fields are set) -------- */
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
lang_t *curr_lang = &g_lang_en;
