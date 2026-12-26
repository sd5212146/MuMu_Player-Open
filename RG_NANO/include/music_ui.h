// Drawing layer for the Music app: shared primitives, the Winamp-style now-playing
// deck, the info screen, the lyrics view and the always-on button-hint bar.
// Rendering only — input loops live in main_music.c.
#pragma once

#include <stdint.h>
#include <stdbool.h>
#include "music_id3.h"
#include "music_lyrics.h"
#include "gw_shell.h"

// repeat modes
enum { REPEAT_OFF = 0, REPEAT_ALL = 1, REPEAT_ONE = 2 };

typedef struct {
    char        path[256];
    music_tags_t tags;
    const char *app_name;       // localized "Music" for the top bar (-> TR(s_music))
    const char *title;          // -> tags.title or the file name
    const char *artist;         // -> tags.artist or ""
    const char *album;          // -> tags.album or ""
    int   sec, total;           // elapsed / total seconds
    int   track_index;          // 0-based position in the playlist
    int   track_count;
    bool  paused, shuffle, favorite;
    int   repeat;               // REPEAT_*
    int   volume;               // 0..9
    long  file_size;            // bytes (info screen)
    int   bitrate, hz, channels; // info screen (0 = unknown -> row hidden)
    float scrub;                // >=0 while seek-scrubbing (preview), else -1
} player_state_t;

// --- shared primitives (also used by the browser list) ---
void ui_fill(int x, int y, int w, int h, uint16_t c);
int  ui_text(int x, int y, int w, const char *t, uint16_t fg, uint16_t bg);
int  ui_text_t(int x, int y, int w, const char *t, uint16_t fg);   // transparent bg
void ui_text_center(int y, const char *t, uint16_t fg);            // over solid bg=current
void ui_text_center_t(int y, const char *t, uint16_t fg);          // transparent
void ui_text_bold_center_t(int y, const char *t, uint16_t fg);     // faux-bold, transparent
uint16_t ui_dim(uint16_t c, int num, int den);                     // c * num/den toward black

// --- now-playing (Winamp-style deck) ---
// Static layer (title bar + LCD/control panels + album-art + hint bar): draw
// once per track into BOTH framebuffers. The cover is set via ui_player_set_cover.
void ui_player_static(const player_state_t *ps);
// Dynamic layer (LCD time, spectrum analyzer, marquee, slider, volume): redraw
// every frame; the deck animates continuously while playing.
void ui_player_dynamic(const player_state_t *ps);
// True while the deck should keep animating (always, so the analyzer dances).
bool ui_player_has_spin(void);
// Feed one mono PCM sample to the spectrum analyzer (called from the audio loop).
void ui_vis_push(int16_t sample);
// Hand the deck a small album-art thumbnail (sz×sz RGB565) decoded once per
// track; pass has=false (any pointer) to show the record stand-in instead. The
// buffer must outlive the now-playing screen (the player keeps it static).
void ui_player_set_cover(const uint16_t *thumb, int sz, bool has);
// 播放页右侧三行歌词(main_music 在活跃行变化时推过来;NULL = 不显示)。
void ui_player_set_lyric(const char *prev, const char *cur, const char *next);

// --- 全屏播放(H700 render_full 风格;SELECT 进入/退出) -----------------------
// 全屏背景用的封面图(240x240 RGB565,由 main_music 按曲解码后借进来)。
void ui_full_set_cover(const uint16_t *art, int sz, bool has);
// full_lyrics: 1=歌词层 0=封面图;chrome_hidden: 1=沉浸(只留封面/歌词);
// active: 当前歌词行下标(-1=前奏/无)。
void ui_full_draw(const player_state_t *ps, const lyrics_t *ly, int full_lyrics,
                  int chrome_hidden, int active);

// --- browser list (handles large libraries: scrollbar, position, ellipsis) ---
enum { LIST_TRACK = 0, LIST_DIR = 1, LIST_SPECIAL = 2 };

typedef struct {
    const char     *title;       // primary line (id3 title or file name)
    const char     *subtitle;    // artist, or ""
    const char     *duration;    // "3:45", or ""
    const uint16_t *art;         // thumbnail pixels (art_sz×art_sz) or NULL
    int             art_sz;
    const char     *placeholder; // glyph/label drawn when art==NULL (NULL → ♪)
    int             kind;        // LIST_*
    bool            fav;
    bool            playing;     // this track is the one currently playing (center overlay)
    bool            paused;      // ...and playback is currently paused (overlay shows ▶ vs ❚❚)
} list_item_t;

typedef struct {
    const char *header;          // folder path or "★ 즐겨찾기"
    int  count;                  // total entries
    int  cursor, scroll;         // selection + first visible row
    int  visible_rows, row_h;
    bool busy;                   // true while fast-scrolling (skip art/sub)
    const char *empty_hint;      // headline shown when count==0 (NULL = default)
    const char *empty_sub;       // optional 2nd line below the hint (e.g. folder path)
} list_view_t;

/* MuMuPlayer 外壳布局(H700 三页骨架按 320x240 重排,顶栏只一行):
 * 0..28 顶栏(页名 + “提示 或 时间/电量”) / 28..212 四行卡片 / 212..240 导航栏 */
#define LIST_HEADER_H SH_TOP      // 内容区起点(28)
#define LIST_BANNER_H 0           // 标题已并入顶栏,不再单独画横幅
#define LIST_FOOTER_H SH_NAV_H    // 底部 28px(只有三页导航;提示已并入顶栏)
#define LIST_ROW_H    SH_ROW_H    // 46
#define LIST_VISIBLE_ROWS ((240 - SH_TOP - LIST_FOOTER_H) / SH_ROW_H)   // 4 行

// Draw the browser list. `item_at(i, out)` fills a row's data lazily (called
// only for visible rows) so the caller can keep its metadata cache.
void ui_list_draw(const list_view_t *v, void (*item_at)(int i, list_item_t *out));

// --- info screen (full tags + technical table) ---
void ui_info_draw(const player_state_t *ps);

// --- lyrics (model + parser in music_lyrics.h) ---
// Draw the lyrics view; top_line is the first visible line.
void ui_lyrics_draw(const player_state_t *ps, const lyrics_t *ly, int top_line, int active);
