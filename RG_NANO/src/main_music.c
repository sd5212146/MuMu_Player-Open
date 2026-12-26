// Music — a themed, native-feeling MP3 player for the Game & Watch.
//
// Browse /music on the SD card, play with a Winamp-style now-playing
// "deck" (7-seg LCD time, scrolling title marquee, live spectrum analyzer,
// position slider and volume), full tag info and lyrics views, favourites
// (persisted to SD), repeat/shuffle, seek, volume and screen-off. Controls are
// always shown on a hint bar. Album-art thumbnails appear in the browser list.
//
// Rendering lives in music_ui.c; ID3 metadata in music_id3.c; the streaming MP3
// engine in music_audio.c; album-art decode in music_cover.c.

#include <odroid_system.h>
#include <string.h>
#include <strings.h>
#include <stdio.h>
#include <stdbool.h>

#include "main.h"
#include "gw_lcd.h"
#include "gw_buttons.h"
#include "appid.h"
#include "rg_storage.h"
#include "odroid_overlay.h"
#include "bitmaps.h"
#include "rg_i18n.h"
#include "rgn_i18n.h"
#include "gw_audio.h"
#include "common.h"
#include "gui.h"
#include "gw_theme.h"
#include "gw_settings.h"
#include "main_music.h"
#include "rg_alarm.h"   /* all-state alarm: ring while the music app is open */
#include "music_id3.h"
#include "music_audio.h"
#include "music_cover.h"
#include "music_ui.h"
#include "rg_rtc.h"
#include "rgn_platform.h"

#include "gw_core_bridge.h"
#include "gw_theme_override.h"   /* 必须在 bridge 之后:覆盖 curr_colors */

#define MAX_ENTRIES   512   // per-folder cap; shares the MUSIC RAM region with code
#define NAME_MAX_LEN  128
#define PATH_MAX_LEN  256
#define ROW_HEIGHT    40
#define HEADER_HEIGHT 18
#define FOOTER_HEIGHT 14
#define LIST_TOP      HEADER_HEIGHT
#define VISIBLE_ROWS  ((GW_LCD_HEIGHT - HEADER_HEIGHT - FOOTER_HEIGHT) / ROW_HEIGHT)
#define THUMB_SZ      34
#define META_N        16   // list thumbnail/meta cache (~2.4KB each) —— 从 24 降到 16 省 19KB
                           // cached so scrolling back doesn't re-decode covers
                           // (capped by the MUSIC overlay BSS budget)
#define FAV_MAX       64

enum { MODE_FOLDER = 0, MODE_FAV = 1, MODE_ALL = 2 };
enum { VIEW_PLAY = 0, VIEW_INFO = 1, VIEW_LYRICS = 2, VIEW_FULL = 3 };
// Activation ids returned by the menu — kept clear of the slider/toggle row ids
// (Brightness=0, Volume=1, Favorite=10, Repeat=11, Shuffle=12, Language=14).
enum { MENU_INFO = 20, MENU_LYRICS = 21, MENU_QUIT = 22, MENU_PREV = 23, MENU_NEXT = 24 };

#define HOLD_MS      300        // 按住超过这个时长 => 左右=快进/快退,上下=连续调音量
#define DOUBLE_MS    350        // 左右同方向两次按下间隔小于此值 = 双击切歌
#define FF_TICK_MS   150        // 快进/快退每步间隔(按住越久每步跳得越多)
#define VOL_TICK_MS  160        // 长按连续调音量的间隔
#define SPIN_DIV    2          // redraw the deck every Nth loop (~30fps analyzer)

// i18n string with an English fallback when a language lacks the key.
#define TR(field, fallback) ((curr_lang && curr_lang->field) ? curr_lang->field : (fallback))

// 顶栏已改由 gw_shell.c 的 sh_titlebar 画(单层:页名 + 时间 + 电量),
// 不再沿用启动器那条 "Retro Game & Watch" 黑色 chrome(用户要求)。

typedef struct {
    char name[NAME_MAX_LEN];
    bool is_dir;
    bool is_special;           // 根页快捷入口行(★收藏夹 / ≡全部音乐)
    unsigned char skind;       // 快捷入口种类:1=收藏夹 2=全部音乐
    uint32_t size;             // 文件大小(排序用)
} music_entry_t;

static music_entry_t entries[MAX_ENTRIES];
static int  entry_count, cursor, scroll;
static char cur_path[PATH_MAX_LEN];
static char g_root[PATH_MAX_LEN] = "/mnt/Music";   /* RG Nano:卡挂在 /mnt */
static int  g_mode = MODE_FOLDER;

// Background playback state at file scope: persists across the browser and
// now-playing views so music keeps playing while you browse the list.
static player_state_t ps;            // the now-playing state
static lyrics_t       ly;
static char           fallback[NAME_MAX_LEN];
static int            g_play_pi = -1;   // playing playlist index (-1 = nothing playing)
static bool           g_playing;        // a track is loaded and playing
static bool           g_audio_on;       // the audio DMA has been started

// favourites (absolute track paths, persisted to "<root>/.favourites")
static char g_fav[FAV_MAX][PATH_MAX_LEN];
static int  g_fav_count;
static char g_fav_file[PATH_MAX_LEN];

// per-track list metadata (title/artist + duration + 26x26 封面缩略图), cached lazily.
// 封面缩略图:与 ui_list_draw 的图标格 box=26 等大(blit_thumb 是 1:1 拷贝不缩放)。
// 内存:META_N×~1.4KB ≈ 22KB(之前为了滚动更顺把 art 去掉了,用户要求音乐库显示封面又接回来)。
#define LIST_ART_SZ 26
typedef struct {
    int  idx;
    bool valid;
    bool has_art;
    int  dur;
    char title[64], artist[48];
    uint16_t art[LIST_ART_SZ * LIST_ART_SZ];
} track_meta_t;
static track_meta_t g_meta[META_N];
static int g_meta_clock;
static music_tags_t g_scan_tags;     // scratch for list metadata

// Decode at most one row per repaint so a settled list fills in top-to-bottom
// (covers pop in ~a frame apart) instead of freezing while all decode at once.
static int  g_decode_budget;
static bool g_decode_pending;        // set when a row was deferred -> repaint again

static bool has_ext(const char *name, const char *ext);
static void apply_sort(void);
static const track_meta_t *meta_get(int entry_idx);
static void playback_feed(void);

// ---------------------------------------------------------------------------
// directory / favourites scanning
// ---------------------------------------------------------------------------

// 根页是否只列文件夹(H700 逻辑:根目录散落的 mp3 只在“全部音乐”里出现)
static bool g_scan_root;

static int scandir_cb(const rg_scandir_t *file, void *arg)
{
    (void)arg;
    if (entry_count >= MAX_ENTRIES) return RG_SCANDIR_STOP;
    // hide hidden/system entries: the thumbnail cache (.mthumb), .favourites,
    // macOS AppleDouble (._*) / .DS_Store, etc. — only music + real folders show.
    if (file->basename[0] == '.') return RG_SCANDIR_CONTINUE;
    if (g_scan_root && !file->is_dir) return RG_SCANDIR_CONTINUE;   /* 根页只显示文件夹 */
    if (!file->is_dir && !has_ext(file->basename, ".mp3")
                      && !has_ext(file->basename, ".wav")) return RG_SCANDIR_CONTINUE;
    music_entry_t *e = &entries[entry_count++];
    strncpy(e->name, file->basename, NAME_MAX_LEN - 1);
    e->name[NAME_MAX_LEN - 1] = '\0';
    e->is_dir = file->is_dir;
    e->is_special = false;
    e->skind = 0;
    e->size = (uint32_t)file->size;
    return RG_SCANDIR_CONTINUE;
}

static void meta_invalidate(void)
{
    for (int i = 0; i < META_N; i++) g_meta[i].valid = false;
}

/* 全部曲目总数(递归计数,带缓存;第一次进根页或重新扫描后刷新) */
static int g_all_count = -1;
static int count_cb(const rg_scandir_t *file, void *arg)
{
    int *c = (int *)arg;
    if (file->basename[0] == '.') return RG_SCANDIR_CONTINUE;
    if (!file->is_dir && (has_ext(file->basename, ".mp3") || has_ext(file->basename, ".wav")))
        (*c)++;
    return RG_SCANDIR_CONTINUE;
}
static int all_track_count(void)
{
    if (g_all_count < 0) {
        int c = 0;
        rg_storage_scandir(g_root, count_cb, &c, RG_SCANDIR_FILES | RG_SCANDIR_DIRS | RG_SCANDIR_RECURSIVE);
        g_all_count = c;
    }
    return g_all_count;
}
/* 给设置-关于页用 */
int music_all_track_count(void)
{
    return g_all_count < 0 ? all_track_count() : g_all_count;
}

/* 文件夹里有多少首歌(非递归,带 32 项小缓存):根页每张文件夹行显示 “N 首” */
static struct { char name[48]; int count; } g_fc[32];
static int g_fc_next;
static int fc_count_cb(const rg_scandir_t *file, void *arg)
{
    int *c = (int *)arg;
    if (file->basename[0] == '.') return RG_SCANDIR_CONTINUE;
    if (!file->is_dir && (has_ext(file->basename, ".mp3") || has_ext(file->basename, ".wav")))
        (*c)++;
    return RG_SCANDIR_CONTINUE;
}
static int folder_track_count(const char *name)
{
    for (int i = 0; i < 32; i++)
        if (g_fc[i].name[0] && strcmp(g_fc[i].name, name) == 0) return g_fc[i].count;
    char path[PATH_MAX_LEN];
    snprintf(path, sizeof(path), "%s/%s", cur_path, name);
    int c = 0;
    rg_storage_scandir(path, fc_count_cb, &c, RG_SCANDIR_FILES | RG_SCANDIR_DIRS);
    strncpy(g_fc[g_fc_next].name, name, sizeof(g_fc[0].name) - 1);
    g_fc[g_fc_next].name[sizeof(g_fc[0].name) - 1] = '\0';
    g_fc[g_fc_next].count = c;
    g_fc_next = (g_fc_next + 1) % 32;
    return c;
}

static bool scan_folder(void)
{
    entry_count = cursor = scroll = 0;
    meta_invalidate();
    g_scan_root = (strcmp(cur_path, g_root) == 0);
    bool ok = rg_storage_scandir(cur_path, scandir_cb, NULL,
        RG_SCANDIR_FILES | RG_SCANDIR_DIRS | RG_SCANDIR_SORT);

    // 根页前置两个快捷入口:★ 收藏夹(N)、≡ 全部音乐
    if (strcmp(cur_path, g_root) == 0 && entry_count <= MAX_ENTRIES - 2) {
        for (int i = entry_count - 1; i >= 0; i--) entries[i + 2] = entries[i];
        entry_count += 2;
        music_entry_t *e = &entries[0];
        snprintf(e->name, NAME_MAX_LEN, "%s (%d)", TR(s_favorite, "Favorites"), g_fav_count);
        e->is_dir = false; e->is_special = true; e->skind = 1;
        e = &entries[1];
        snprintf(e->name, NAME_MAX_LEN, rgn_tr("\xE5\x85\xA8\xE9\x83\xA8\xE9\x9F\xB3\xE4\xB9\x90 (%d)"), all_track_count());
        e->is_dir = false; e->is_special = true; e->skind = 2;
    }
    apply_sort();
    return ok;
}

/* 全部音乐:递归扫描整个 g_root,name 存相对路径(entry_track_path 拼上 g_root 即可用) */
static int scandir_all_cb(const rg_scandir_t *file, void *arg)
{
    (void)arg;
    if (entry_count >= MAX_ENTRIES) return RG_SCANDIR_STOP;
    if (file->basename[0] == '.') return RG_SCANDIR_CONTINUE;
    if (file->is_dir) return RG_SCANDIR_CONTINUE;      /* 递归交给 RG_SCANDIR_RECURSIVE */
    if (!has_ext(file->basename, ".mp3") && !has_ext(file->basename, ".wav"))
        return RG_SCANDIR_CONTINUE;
    const char *rel = file->path;
    size_t rl = strlen(g_root);
    if (strncmp(rel, g_root, rl) == 0 && rel[rl] == '/') rel += rl + 1;
    music_entry_t *e = &entries[entry_count++];
    strncpy(e->name, rel, NAME_MAX_LEN - 1);
    e->name[NAME_MAX_LEN - 1] = '\0';
    e->is_dir = false; e->is_special = false; e->skind = 0;
    e->size = (uint32_t)file->size;
    return RG_SCANDIR_CONTINUE;
}

/* 排序(GSET.sort):0 名称↑(扫描器已排) / 1 名称↓ / 2 大小↓
 * 目录与快捷入口保持在前(比较器里保证),排序结果作用在 entries[] 上。 */
static int g_sort_mode;
static int cmp_entry(const void *pa, const void *pb)
{
    const music_entry_t *a = pa, *b = pb;
    if (a->is_special != b->is_special) return b->is_special - a->is_special;
    if (a->is_dir != b->is_dir) return (int)b->is_dir - (int)a->is_dir;
    if (g_sort_mode == 2 && a->size != b->size) return (a->size < b->size) ? 1 : -1;
    int c = strcasecmp(a->name, b->name);
    if (g_sort_mode == 1) c = -c;
    return c;
}
static void apply_sort(void)
{
    if (entry_count < 2 || g_mode == MODE_FAV) return;
    g_sort_mode = GSET.sort;
    /* 注意:不能对 mode 0 提前 return——从“大小↓/名称↓”切回“名称↑”时也要重新排,
     * 否则列表还按上一次的序排着。cmp_entry 对 mode 0 就是 名称升序 ✓ */
    qsort(entries, entry_count, sizeof(entries[0]), cmp_entry);
}

static void scan_all(void)
{
    entry_count = cursor = scroll = 0;
    meta_invalidate();
    rg_storage_scandir(g_root, scandir_all_cb, NULL,
        RG_SCANDIR_FILES | RG_SCANDIR_DIRS | RG_SCANDIR_RECURSIVE | RG_SCANDIR_SORT);
    apply_sort();
}

static const char *base_name(const char *p)
{
    const char *s = strrchr(p, '/');
    return s ? s + 1 : p;
}

static void scan_favourites(void)
{
    entry_count = cursor = scroll = 0;
    meta_invalidate();
    for (int i = 0; i < g_fav_count && entry_count < MAX_ENTRIES; i++) {
        music_entry_t *e = &entries[entry_count++];
        strncpy(e->name, base_name(g_fav[i]), NAME_MAX_LEN - 1);
        e->name[NAME_MAX_LEN - 1] = '\0';
        e->is_dir = false; e->is_special = false; e->skind = 0; e->size = 0;
    }
}

// --- 记住上次目录 / 曲目 / 进度 / 皮肤 -------------------------------------
// 存在 <root>/.mumu(以 . 开头,目录扫描会自动跳过)。只存四行 key=value,
// 退出时写一次,不每曲都写(减少 SD 磨损)。
static char g_state_file[PATH_MAX_LEN];
static char g_last_dir[PATH_MAX_LEN];
static char g_last_track[PATH_MAX_LEN];
static int  g_last_sec;
static int  g_theme_idx;
static bool g_resume_pending;

static void seek_to(float frac);      /* 定义在后面,这里先声明 */

static void state_load(void)
{
    g_last_dir[0] = g_last_track[0] = '\0';
    g_last_sec = 0;
    g_resume_pending = false;
    gw_settings_defaults();
    snprintf(g_state_file, sizeof(g_state_file), "%s/.mumu", g_root);

    FILE *f = fopen(g_state_file, "r");
    if (!f) { gw_theme_apply(GSET.theme); return; }
    char line[PATH_MAX_LEN + 32];
    while (fgets(line, sizeof(line), f)) {
        /* 剔行尾 CR/LF —— 不用 strcspn(裸机桥接层没映射这个 libc 函数) */
        for (char *q = line + strlen(line); q > line; )
            if (q[-1] == '\r' || q[-1] == '\n') *--q = '\0';
            else break;
        char *eq = strchr(line, '=');
        if (!eq) continue;
        *eq++ = '\0';
        if      (!strcmp(line, "dir"))   strncpy(g_last_dir, eq, sizeof(g_last_dir) - 1);
        else if (!strcmp(line, "track")) strncpy(g_last_track, eq, sizeof(g_last_track) - 1);
        else if (!strcmp(line, "sec"))   sscanf(eq, "%d", &g_last_sec);
        else                             gw_settings_set(line, eq);
    }
    fclose(f);
    gw_theme_apply(GSET.theme);
    if (g_last_track[0] && GSET.resume)
        g_resume_pending = true;
}

static void state_save(const char *dir, const char *track, int sec, int theme)
{
    FILE *f = fopen(g_state_file, "w");
    if (!f) return;
    char v[32];
    fprintf(f, "dir=%s\ntrack=%s\nsec=%d\n", dir ? dir : "", track ? track : "", sec);
    fprintf(f, "vol=%d\n", odroid_audio_volume_get());   /* 音量也记住(下次开机恢复) */
    static const char *keys[] = { "theme", "hints", "loop", "shuffle", "resume",
                                  "lyr", "remember", "smallart", "lyroff", "simpl", "sort" };
    for (unsigned i = 0; i < sizeof(keys) / sizeof(keys[0]); i++) {
        gw_settings_get(keys[i], v, sizeof(v));
        fprintf(f, "%s=%s\n", keys[i], v);
    }
    fclose(f);
    (void)theme;
}

/* 立即写盘(改完音量/退出前用) */
static void save_state_now(void)
{
    state_save(cur_path, g_playing ? ps.path : g_last_track, ps.sec, GSET.theme);
}

/* 设置页等独立循环用:保持 PCM 环有数据(音乐不能断) */
void music_keep_alive(void)
{
    if (g_playing) { playback_feed(); common_emu_sound_sync(false); }
    else lcd_wait_for_vblank();
}

static void enter_dir(const char *name)
{
    size_t len = strlen(cur_path);
    if (len + 1 + strlen(name) + 1 >= PATH_MAX_LEN) return;
    if (strcmp(cur_path, "/") != 0) strcat(cur_path, "/");
    strcat(cur_path, name);
    scan_folder();
}

// false => already at root (caller exits the app)
static bool go_parent(void)
{
    if (strcmp(cur_path, g_root) == 0) return false;
    char *slash = strrchr(cur_path, '/');
    if (!slash || slash == cur_path) strcpy(cur_path, g_root);
    else *slash = '\0';
    scan_folder();
    return true;
}

static void move_cursor(int delta)
{
    if (entry_count == 0) return;
    cursor += delta;
    if (cursor < 0) cursor = 0;
    if (cursor >= entry_count) cursor = entry_count - 1;
    if (cursor < scroll) scroll = cursor;
    if (cursor >= scroll + LIST_VISIBLE_ROWS) scroll = cursor - LIST_VISIBLE_ROWS + 1;
}

// ---------------------------------------------------------------------------
// favourites persistence
// ---------------------------------------------------------------------------

static void fav_load(void)
{
    g_fav_count = 0;
    snprintf(g_fav_file, sizeof(g_fav_file), "%s/.favourites", g_root);
    FILE *f = fopen(g_fav_file, "r");
    if (!f) return;
    char line[PATH_MAX_LEN];
    while (g_fav_count < FAV_MAX && fgets(line, sizeof(line), f)) {
        size_t n = strlen(line);
        while (n && (line[n - 1] == '\n' || line[n - 1] == '\r')) line[--n] = '\0';
        if (n > 0) { strncpy(g_fav[g_fav_count], line, PATH_MAX_LEN - 1);
                     g_fav[g_fav_count][PATH_MAX_LEN - 1] = '\0'; g_fav_count++; }
    }
    fclose(f);
}

static void fav_save(void)
{
    FILE *f = fopen(g_fav_file, "w");
    if (!f) return;
    for (int i = 0; i < g_fav_count; i++) fprintf(f, "%s\n", g_fav[i]);
    fclose(f);
}

static int fav_find(const char *p)
{
    for (int i = 0; i < g_fav_count; i++)
        if (strcmp(g_fav[i], p) == 0) return i;
    return -1;
}
static bool fav_is(const char *p) { return fav_find(p) >= 0; }

static bool g_fav_dirty;   // favourites changed -> the list needs a rescan

// --- toast 提示(置顶圆角胶囊,帧计数到 0 消失)------------------------------
static char g_toast_msg[48];
static int  g_toast_frames;
void music_toast(const char *msg)
{
    if (!msg) return;
    strncpy(g_toast_msg, msg, sizeof(g_toast_msg) - 1);
    g_toast_msg[sizeof(g_toast_msg) - 1] = '\0';
    g_toast_frames = 80;
}
bool music_toast_active(void) { return g_toast_frames > 0; }

/* 画当前 toast 并把倒计时减一。
 * 返回 true 表示这一帧刚好把它用完(下一帧得重画底图/补画一帧,否则屏幕上
 * 会留半截胶囊:动态层只清自己的区域,盖在封面色块上的部分没人管)。 */
bool music_toast_draw(void)
{
    if (g_toast_frames <= 0) return false;
    sh_toast(g_toast_msg, 1);
    if (--g_toast_frames == 0) { g_toast_msg[0] = '\0'; return true; }
    return false;
}

static void fav_toggle(const char *p)
{
    int i = fav_find(p);
    if (i >= 0) {
        for (int j = i; j < g_fav_count - 1; j++) strcpy(g_fav[j], g_fav[j + 1]);
        g_fav_count--;
        music_toast(rgn_tr("\xE5\xB7\xB2\xE5\x8F\x96\xE6\xB6\x88\xE6\x94\xB6\xE8\x97\x8F"));      /* 已取消收藏 */
    } else if (g_fav_count < FAV_MAX) {
        strncpy(g_fav[g_fav_count], p, PATH_MAX_LEN - 1);
        g_fav[g_fav_count][PATH_MAX_LEN - 1] = '\0';
        g_fav_count++;
        music_toast(rgn_tr("\xE5\xB7\xB2\xE6\x94\xB6\xE8\x97\x8F"));                              /* 已收藏 */
    }
    fav_save();
    g_fav_dirty = true;
}

// ---------------------------------------------------------------------------
// playlist mapping (folder mp3s or favourites)
// ---------------------------------------------------------------------------

static bool has_ext(const char *name, const char *ext)
{
    size_t ln = strlen(name), le = strlen(ext);
    if (ln < le) return false;
    const char *s = name + ln - le;
    for (size_t i = 0; i < le; i++) {
        char a = s[i], b = ext[i];
        if (a >= 'A' && a <= 'Z') a += 32;
        if (b >= 'A' && b <= 'Z') b += 32;
        if (a != b) return false;
    }
    return true;
}

static bool is_track(int i) { return !entries[i].is_dir && !entries[i].is_special; }

static int nth_track(int n)
{
    for (int i = 0; i < entry_count; i++)
        if (is_track(i) && n-- == 0) return i;
    return -1;
}

static int pl_count(void)
{
    if (g_mode == MODE_FAV || g_mode == MODE_ALL) return entry_count;
    int c = 0;
    for (int i = 0; i < entry_count; i++) if (is_track(i)) c++;
    return c;
}

static void entry_track_path(int entry_idx, char *out, size_t outsz)
{
    if (g_mode == MODE_FAV) { snprintf(out, outsz, "%s", g_fav[entry_idx]); return; }
    if (strcmp(cur_path, "/") == 0) snprintf(out, outsz, "/%s", entries[entry_idx].name);
    else snprintf(out, outsz, "%s/%s", cur_path, entries[entry_idx].name);
}

static void pl_path(int pi, char *out, size_t outsz)
{
    int e = (g_mode == MODE_FAV || g_mode == MODE_ALL) ? pi : nth_track(pi);
    if (e < 0) { out[0] = '\0'; return; }
    entry_track_path(e, out, outsz);
}

// Re-scan the current view (so a freshly added/removed ★ favourites shortcut row
// shows up immediately) while keeping the cursor on the same track.
static void rescan_preserve(void)
{
    char keep[PATH_MAX_LEN] = "";
    if (entry_count > 0 && cursor < entry_count && is_track(cursor))
        entry_track_path(cursor, keep, sizeof(keep));
    if (g_mode == MODE_FAV) scan_favourites(); else if (g_mode == MODE_ALL) scan_all(); else scan_folder();
    if (keep[0]) {
        for (int i = 0; i < entry_count; i++) {
            if (!is_track(i)) continue;
            char p[PATH_MAX_LEN]; entry_track_path(i, p, sizeof(p));
            if (strcmp(p, keep) == 0) { cursor = i; break; }
        }
    }
    if (cursor < scroll) scroll = cursor;
    else if (cursor >= scroll + LIST_VISIBLE_ROWS) scroll = cursor - LIST_VISIBLE_ROWS + 1;
}

static int cursor_to_pl(int cur)
{
    if (g_mode == MODE_FAV || g_mode == MODE_ALL) return cur;
    int pi = 0;
    for (int i = 0; i < cur; i++) if (is_track(i)) pi++;
    return pi;
}

static uint32_t g_rng = 0x9e3779b9u;
static uint32_t rng(void) { g_rng ^= g_rng << 13; g_rng ^= g_rng >> 17; g_rng ^= g_rng << 5; return g_rng; }

static int pick_next(int pi, bool shuffle, int repeat)
{
    int n = pl_count();
    if (n <= 0) return -1;
    if (repeat == REPEAT_ONE) return pi;
    if (shuffle) return (int)(rng() % (uint32_t)n);
    if (pi + 1 < n) return pi + 1;
    return (repeat == REPEAT_ALL) ? 0 : -1;
}

static int pick_prev(int pi, int repeat)
{
    int n = pl_count();
    if (n <= 0) return -1;
    if (pi - 1 >= 0) return pi - 1;
    return (repeat == REPEAT_ALL) ? n - 1 : 0;
}

// X 键:播放模式循环。列表循环 → 单曲循环 → 随机 → 列表循环
// (和设置页里的 循环模式 / 随机播放 两项双向同步)。
static void cycle_play_mode(player_state_t *p)
{
    if (!p->shuffle && p->repeat != REPEAT_ONE)      { p->repeat = REPEAT_ONE; p->shuffle = false; music_toast(rgn_tr("\xE5\x8D\x95\xE6\x9B\xB2\xE5\xBE\xAA\xE7\x8E\xAF")); } /* 单曲循环 */
    else if (!p->shuffle)                            { p->repeat = REPEAT_ALL; p->shuffle = true;  music_toast(rgn_tr("\xE9\x9A\x8F\xE6\x9C\xBA\xE6\x92\xAD\xE6\x94\xBE")); } /* 随机播放 */
    else                                             { p->repeat = REPEAT_ALL; p->shuffle = false; music_toast(rgn_tr("\xE5\x88\x97\xE8\xA1\xA8\xE5\xBE\xAA\xE7\x8E\xAF")); } /* 列表循环 */
    GSET.loop = p->repeat; GSET.shuffle = p->shuffle;
}

/* 音乐库 Y 键:切换排序(名称↑ / 名称↓ / 大小↓),并跟住当前高亮的那一项 */
static void cycle_sort_mode(void)
{
    char keep[NAME_MAX_LEN]; bool keep_track = false;
    keep[0] = '\0';
    if (entry_count > 0 && cursor >= 0 && cursor < entry_count) {
        strncpy(keep, entries[cursor].name, sizeof(keep) - 1);
        keep[sizeof(keep) - 1] = '\0';
        keep_track = is_track(cursor);
    }
    GSET.sort = (GSET.sort + 1) % 3;
    apply_sort();
    if (keep[0]) {
        for (int i = 0; i < entry_count; i++) {
            if (is_track(i) == keep_track && strcmp(entries[i].name, keep) == 0) {
                cursor = i;
                if (cursor < scroll) scroll = cursor;
                if (cursor >= scroll + LIST_VISIBLE_ROWS) scroll = cursor - LIST_VISIBLE_ROWS + 1;
                break;
            }
        }
    }
    static const char *names[3] = { "\xE5\x90\x8D\xE7\xA7\xB0\xE2\x86\x91", "\xE5\x90\x8D\xE7\xA7\xB0\xE2\x86\x93", "\xE5\xA4\xA7\xE5\xB0\x8F\xE2\x86\x93" };   /* 名称↑/名称↓/大小↓ */
    music_toast(rgn_tr(names[GSET.sort]));
}

// ---------------------------------------------------------------------------
// browser list rendering
// ---------------------------------------------------------------------------

static long file_size(const char *p)
{
    FILE *f = fopen(p, "rb");
    if (!f) return 0;
    fseek(f, 0, SEEK_END);
    long s = ftell(f);
    fclose(f);
    return s;
}

// Cache-only lookup (no decode/evict). Lets the list keep showing full detail
// for already-seen rows while scrolling, instead of blanking to the file name.
static const track_meta_t *meta_peek(int entry_idx)
{
    for (int i = 0; i < META_N; i++)
        if (g_meta[i].valid && g_meta[i].idx == entry_idx) return &g_meta[i];
    return NULL;
}

static const track_meta_t *meta_get(int entry_idx)
{
    const track_meta_t *cached = meta_peek(entry_idx);
    if (cached) return cached;

    if (g_decode_budget <= 0) { g_decode_pending = true; return NULL; }  // defer to next repaint
    g_decode_budget--;

    track_meta_t *m = &g_meta[g_meta_clock];
    g_meta_clock = (g_meta_clock + 1) % META_N;
    m->idx = entry_idx; m->valid = true; m->dur = 0; m->has_art = false;
    m->title[0] = '\0'; m->artist[0] = '\0';

    char path[PATH_MAX_LEN];
    entry_track_path(entry_idx, path, sizeof(path));

    /* Re-feed the PCM ring between the SD-heavy reads: one uncached row costs
     * id3 + duration-probe + thumbnail (each an SD open/read, the thumb maybe
     * a JPEG decode) — together they can outlast what the ring holds and
     * hiccup the playing track. */
    id3_read_tags(path, &g_scan_tags);
    if (g_scan_tags.title[0]) { strncpy(m->title, g_scan_tags.title, sizeof(m->title) - 1); m->title[sizeof(m->title) - 1] = '\0'; }
    if (g_scan_tags.artist[0]) { strncpy(m->artist, g_scan_tags.artist, sizeof(m->artist) - 1); m->artist[sizeof(m->artist) - 1] = '\0'; }
    playback_feed();
    m->dur = audio_quick_duration(path);
    playback_feed();
    /* 封面缩略图(26x26):内嵌 APIC 优先,再找同目录图;解不出就保持 has_art=false(画音符占位) */
    m->has_art = cover_thumb(path, m->art, LIST_ART_SZ);
    playback_feed();
    return m;
}

// When fast-scrolling we skip the (file-I/O heavy) metadata decode and show the
// bare file name, so the list stays smooth; metadata fills in once movement
// settles. Set by the app loop.
static bool g_list_busy;

static const char *strip_ext(const char *name, char *buf, size_t cap)
{
    snprintf(buf, cap, "%s", name);
    char *d = strrchr(buf, '.');
    if (d) *d = '\0';
    return buf;
}

// Fill one visible row for ui_list_draw (called only for on-screen rows).
static void list_item_at(int idx, list_item_t *out)
{
    static char title[NAME_MAX_LEN], dur[16];
    music_entry_t *e = &entries[idx];

    if (e->is_special) { out->kind = LIST_SPECIAL; out->title = e->name; return; }
    if (e->is_dir) {
        static char dcnt[24];
        snprintf(dcnt, sizeof(dcnt), "%d \xE9\xA6\x96", folder_track_count(e->name));   /* N 首 */
        out->kind = LIST_DIR; out->title = e->name; out->subtitle = dcnt;
        return;
    }

    out->kind = LIST_TRACK;
    char p[PATH_MAX_LEN];
    entry_track_path(idx, p, sizeof(p));
    out->fav = fav_is(p);
    out->playing = g_playing && strcmp(p, ps.path) == 0;   // center overlay on the live track
    out->paused  = out->playing && ps.paused;              // overlay shows ▶ (paused) vs ❚❚ (playing)

    // While fast-scrolling, use only already-cached metadata (no decode) so the
    // list stays smooth AND cached rows keep their detail instead of blinking;
    // uncached rows show the bare name and fill in once movement settles.
    const track_meta_t *m = g_list_busy ? meta_peek(idx) : meta_get(idx);
    if (!m) { out->title = strip_ext(e->name, title, sizeof(title)); return; }

    out->title = m->title[0] ? m->title : strip_ext(e->name, title, sizeof(title));
    out->subtitle = m->artist;
    if (m->dur > 0) { snprintf(dur, sizeof(dur), "%d:%02d", m->dur / 60, m->dur % 60); out->duration = dur; }
    if (m->has_art) { out->art = m->art; out->art_sz = LIST_ART_SZ; }   /* 音乐库行显示封面缩略图 */
}

static void draw_list(void)
{
    static char favhead[64];
    snprintf(favhead, sizeof(favhead), "\xE2\x98\x85 %s", TR(s_favorite, "Favorites"));

    // Section banner (drawn below the clean top bar, launcher-style): the app
    // name at the root, the folder name in a subfolder. This no longer sits in
    // the system top bar, so it can't crowd the wide G&W logo.
    const char *folder_head;
    if (strcmp(cur_path, g_root) == 0) {
        folder_head = TR(s_music, "Music");
    } else {
        const char *slash = strrchr(cur_path, '/');
        folder_head = (slash && slash[1]) ? slash + 1 : cur_path;
    }
    const char *head = (g_mode == MODE_FAV) ? favhead
                     : (g_mode == MODE_ALL ? rgn_tr("\xE5\x85\xA8\xE9\x83\xA8\xE9\x9F\xB3\xE4\xB9\x90") : folder_head);

    // Empty-state guidance: favourites view tells the user the list is empty;
    // folder view points them at the current folder to drop music files into.
    const char *empty_hint = NULL, *empty_sub = NULL;
    if (entry_count == 0) {
        if (g_mode == MODE_FAV) {
            empty_hint = TR(s_no_favorite, "No favorites yet");
        } else if (g_mode == MODE_ALL) {
            empty_hint = TR(s_empty_music, "Add music files to:");
            empty_sub  = cur_path;
        } else {
            empty_hint = TR(s_empty_music, "Add music files to:");
            empty_sub  = cur_path;
        }
    }

    list_view_t v = {
        .header = head, .count = entry_count, .cursor = cursor, .scroll = scroll,
        .visible_rows = LIST_VISIBLE_ROWS, .row_h = LIST_ROW_H, .busy = g_list_busy,
        .empty_hint = empty_hint, .empty_sub = empty_sub,
    };
    ui_list_draw(&v, list_item_at);
    music_toast_draw();
}

// ---------------------------------------------------------------------------
// player menu (favourite / repeat / shuffle / brightness + info / lyrics)
// ---------------------------------------------------------------------------

static player_state_t *g_ps;
static uint32_t g_played;   // total samples played; shared so the menu keeps playback going

static void playback_feed(void);
static bool playback_autoadvance(void);

// Small album-art thumbnail for the Winamp deck — decoded once per track into
// this static buffer (list-sized, cheap) and lent to music_ui via set_cover.
#define DECK_COVER_SZ 88
static uint16_t g_deck_cover[DECK_COVER_SZ * DECK_COVER_SZ];
static bool     g_deck_has_cover;
/* 全屏播放的背景封面(240x240,按曲懒解码,见 ui_full_set_cover) */
#define FULL_COVER_SZ 240
static uint16_t g_full_cover[FULL_COVER_SZ * FULL_COVER_SZ];
static bool     g_full_has;
// Toggle values use language-neutral symbols: ● on / ○ off, ●1 = repeat-one.
#define SYM_ON   "\xE2\x97\x8F"   // ●
#define SYM_OFF  "\xE2\x97\x8B"   // ○

static char fav_v[20], rep_v[20], shf_v[20];

static void set_fav_v(void)  { snprintf(fav_v, sizeof(fav_v), "%s", g_ps->favorite ? SYM_ON : SYM_OFF); }
static void set_rep_v(void)  { snprintf(rep_v, sizeof(rep_v), "%s", g_ps->repeat == REPEAT_ALL ? SYM_ON : g_ps->repeat == REPEAT_ONE ? SYM_ON "1" : SYM_OFF); }
static void set_shf_v(void)  { snprintf(shf_v, sizeof(shf_v), "%s", g_ps->shuffle ? SYM_ON : SYM_OFF); }

static bool fav_cb(odroid_dialog_choice_t *o, odroid_dialog_event_t ev, uint32_t r)
{
    (void)o; (void)r;
    if (ev == ODROID_DIALOG_PREV || ev == ODROID_DIALOG_NEXT || ev == ODROID_DIALOG_ENTER) {
        fav_toggle(g_ps->path);
        g_ps->favorite = fav_is(g_ps->path);
        set_fav_v();
    }
    return false;
}
static bool rep_cb(odroid_dialog_choice_t *o, odroid_dialog_event_t ev, uint32_t r)
{
    (void)o; (void)r;
    if (ev == ODROID_DIALOG_NEXT || ev == ODROID_DIALOG_ENTER) g_ps->repeat = (g_ps->repeat + 1) % 3;
    else if (ev == ODROID_DIALOG_PREV) g_ps->repeat = (g_ps->repeat + 2) % 3;
    set_rep_v();
    return false;
}
static bool shf_cb(odroid_dialog_choice_t *o, odroid_dialog_event_t ev, uint32_t r)
{
    (void)o; (void)r;
    if (ev == ODROID_DIALOG_PREV || ev == ODROID_DIALOG_NEXT || ev == ODROID_DIALOG_ENTER) g_ps->shuffle = !g_ps->shuffle;
    set_shf_v();
    return false;
}

// Launcher-identical Brightness + Volume sliders (bar graph using the font's
// s_Full / s_Fill block glyphs), WITHOUT the Turbo row the system settings menu
// would force in. Both use the 0..9 scale.
#define SLIDER_MAX 9
static char bri_bar[20], vol_bar[20];

static char bar_full(void) { return (curr_lang && curr_lang->s_Full) ? curr_lang->s_Full[0] : '|'; }
static char bar_fill(void) { return (curr_lang && curr_lang->s_Fill) ? curr_lang->s_Fill[0] : '.'; }

static void set_bri_bar(void)
{
    int lvl = odroid_display_get_backlight();
    char full = bar_full(), fill = bar_fill();
    int k = 0;
    for (int i = 0; i <= SLIDER_MAX; i++) bri_bar[k++] = (i <= lvl) ? full : fill;
    bri_bar[k] = '\0';
}
static void set_vol_bar(void)
{
    int lvl = odroid_audio_volume_get();
    char full = bar_full(), fill = bar_fill();
    int k = 0;
    for (int i = ODROID_AUDIO_VOLUME_MIN; i <= ODROID_AUDIO_VOLUME_MAX; i++)
        vol_bar[k++] = ((i - ODROID_AUDIO_VOLUME_MIN) <= lvl) ? full : fill;
    vol_bar[k] = '\0';
}
static bool bri_cb(odroid_dialog_choice_t *o, odroid_dialog_event_t ev, uint32_t r)
{
    (void)o; (void)r;
    int lvl = odroid_display_get_backlight();
    if (ev == ODROID_DIALOG_PREV && lvl > 1) odroid_display_set_backlight(lvl - 1);
    else if (ev == ODROID_DIALOG_NEXT && lvl < 11) odroid_display_set_backlight(lvl + 1);   /* 本机背光 1..11 档 */
    set_bri_bar();
    return ev == ODROID_DIALOG_ENTER;
}
static bool vol_cb(odroid_dialog_choice_t *o, odroid_dialog_event_t ev, uint32_t r)
{
    (void)o; (void)r;
    int lvl = odroid_audio_volume_get();
    if (ev == ODROID_DIALOG_PREV && lvl > ODROID_AUDIO_VOLUME_MIN) { odroid_audio_volume_set(lvl - 1); GSET.vol = lvl - 1; save_state_now(); }
    else if (ev == ODROID_DIALOG_NEXT && lvl < ODROID_AUDIO_VOLUME_MAX) { odroid_audio_volume_set(lvl + 1); GSET.vol = lvl + 1; save_state_now(); }
    set_vol_bar();
    return ev == ODROID_DIALOG_ENTER;
}

/* 快进/快退期间静音(松手 seek 后由 playback_feed 自动解除) */
static bool g_ff_muted;

/* 播放页上下键:音量 ±1 档(固件音量共 0..9 档,显示成百分比) */
static void vol_nudge(int dir)
{
    int lvl = odroid_audio_volume_get();
    int nv = lvl + dir;
    if (nv < ODROID_AUDIO_VOLUME_MIN) nv = ODROID_AUDIO_VOLUME_MIN;
    if (nv > ODROID_AUDIO_VOLUME_MAX) nv = ODROID_AUDIO_VOLUME_MAX;
    if (nv == lvl) {
        /* 顶格/归零时再按:给个反馈,不动值 */
        music_toast(dir > 0 ? rgn_tr("\xE5\xB7\xB2\xE6\x98\xAF\xE6\x9C\x80\xE5\xA4\xA7\xE9\x9F\xB3\xE9\x87\x8F")   /* 已是最大音量 */
                            : rgn_tr("\xE5\xB7\xB2\xE9\x9D\x99\xE9\x9F\xB3"));                                    /* 已静音 */
        return;
    }
    odroid_audio_volume_set(nv);
    GSET.vol = nv;
    ps.volume = nv;
    set_vol_bar();
    char msg[28];
    int span = ODROID_AUDIO_VOLUME_MAX - ODROID_AUDIO_VOLUME_MIN;
    snprintf(msg, sizeof(msg), rgn_tr("\xE9\x9F\xB3\xE9\x87\x8F %d%%"), (nv - ODROID_AUDIO_VOLUME_MIN) * 100 / span);   /* 音量 N% */
    music_toast(msg);
}

// Feed the audio DMA from the decoded ring and advance the play position. Used
// by the menu's repaint callback so music keeps playing (and the analyzer keeps
// dancing) while the blocking dialog is open. One DMA half (~22ms at 48kHz) is
// longer than a menu frame, so filling one half per repaint never underruns.
static void player_audio_service(void)
{
    playback_feed();                // top up the ring + hand the ISR vol/play state
    common_emu_sound_sync(false);   // pace to the DMA (advanced by the ISR)
}

static void player_repaint(void)
{
    player_audio_service();        // keep the music playing while the menu is open
    ui_player_static(g_ps);
    ui_player_dynamic(g_ps);
}

// The deck's options menu: launcher-style Brightness + Volume sliders (no Turbo)
// plus the track actions.
static int open_menu(player_state_t *ps)
{
    g_ps = ps;
    set_fav_v(); set_rep_v(); set_shf_v(); set_bri_bar(); set_vol_bar();
    odroid_dialog_choice_t choices[] = {
        { 0, TR(s_Brightness, "Brightness"), bri_bar, 1, bri_cb },
        { 1, TR(s_Volume,     "Volume"),     vol_bar, 1, vol_cb },
        ODROID_DIALOG_CHOICE_SEPARATOR,
        /* 上下键改成音量后,切歌的快捷入口放这里(快进冲到结尾/开头也能切) */
        { MENU_PREV, rgn_tr("\xE4\xB8\x8A\xE4\xB8\x80\xE9\xA6\x96"), (char *)"", 1, NULL },   /* 上一首 */
        { MENU_NEXT, rgn_tr("\xE4\xB8\x8B\xE4\xB8\x80\xE9\xA6\x96"), (char *)"", 1, NULL },   /* 下一首 */
        ODROID_DIALOG_CHOICE_SEPARATOR,
        { 10, TR(s_favorite, "Favorite"), fav_v, 1, fav_cb },
        { 11, TR(s_repeat,   "Repeat"),   rep_v, 1, rep_cb },
        { 12, TR(s_shuffle,  "Shuffle"),  shf_v, 1, shf_cb },
        ODROID_DIALOG_CHOICE_SEPARATOR,
        { MENU_INFO,   TR(s_info,   "Info"),   (char *)"", 1, NULL },
        { MENU_LYRICS, TR(s_lyrics, "Lyrics"), (char *)"", 1, NULL },
        ODROID_DIALOG_CHOICE_SEPARATOR,
        { MENU_QUIT,   TR(s_Quit_to_menu, "Quit to menu"), (char *)"", 1, NULL },
        ODROID_DIALOG_CHOICE_LAST,
    };
    return odroid_overlay_dialog(TR(s_music, "Music"), choices, 0, player_repaint, 0);
}

// The browser list's options menu: same system settings menu (so Volume +
// Brightness look and behave exactly like the launcher) plus Quit to menu.
// Track-specific items only make sense on the deck, so they're omitted.
static void browser_repaint(void)
{
    if (g_playing) { playback_feed(); common_emu_sound_sync(false); }   // keep music playing
    else lcd_wait_for_vblank();                                          // pace when idle
    draw_list();
}

// selected-track state for the list's "Info / Lyrics / Favorite" items (built
// from tags only — never opens the audio decoder, so background playback is
// untouched).
static player_state_t sel_ps;
static lyrics_t       sel_ly;
static char           sel_fallback[NAME_MAX_LEN];
static char           g_sel_path[PATH_MAX_LEN];
static char           sel_fav_v[20];

static void set_sel_fav_v(void) { snprintf(sel_fav_v, sizeof(sel_fav_v), "%s", fav_is(g_sel_path) ? SYM_ON : SYM_OFF); }
static bool sel_fav_cb(odroid_dialog_choice_t *o, odroid_dialog_event_t ev, uint32_t r)
{
    (void)o; (void)r;
    if (ev == ODROID_DIALOG_PREV || ev == ODROID_DIALOG_NEXT || ev == ODROID_DIALOG_ENTER) {
        fav_toggle(g_sel_path); set_sel_fav_v();
    }
    return false;
}

// The browser list's options menu: launcher-style Brightness + Volume (no Turbo),
// the selected track's Favorite/Info/Lyrics (when a track is highlighted), and
// Quit to menu. Returns MENU_INFO / MENU_LYRICS / MENU_QUIT when chosen.
static int open_browser_menu(void)
{
    g_ps = &ps;                 // repeat/shuffle act on the (background) playback state
    set_bri_bar(); set_vol_bar(); set_rep_v(); set_shf_v();
    bool is_track = entry_count > 0 && !entries[cursor].is_dir && !entries[cursor].is_special;
    if (is_track) { entry_track_path(cursor, g_sel_path, sizeof(g_sel_path)); set_sel_fav_v(); }

    odroid_dialog_choice_t c[14]; int n = 0;
    c[n++] = (odroid_dialog_choice_t){ 0, TR(s_Brightness, "Brightness"), bri_bar, 1, bri_cb };
    c[n++] = (odroid_dialog_choice_t){ 1, TR(s_Volume,     "Volume"),     vol_bar, 1, vol_cb };
    // same playback options as the now-playing deck when a track is highlighted.
    if (is_track) {
        c[n++] = (odroid_dialog_choice_t)ODROID_DIALOG_CHOICE_SEPARATOR;
        c[n++] = (odroid_dialog_choice_t){ 10, TR(s_favorite, "Favorite"), sel_fav_v, 1, sel_fav_cb };
        c[n++] = (odroid_dialog_choice_t){ 11, TR(s_repeat,   "Repeat"),   rep_v, 1, rep_cb };
        c[n++] = (odroid_dialog_choice_t){ 12, TR(s_shuffle,  "Shuffle"),  shf_v, 1, shf_cb };
        c[n++] = (odroid_dialog_choice_t){ MENU_INFO,   TR(s_info,   "Info"),   (char *)"", 1, NULL };
        c[n++] = (odroid_dialog_choice_t){ MENU_LYRICS, TR(s_lyrics, "Lyrics"), (char *)"", 1, NULL };
    }
    c[n++] = (odroid_dialog_choice_t)ODROID_DIALOG_CHOICE_SEPARATOR;
    c[n++] = (odroid_dialog_choice_t){ MENU_QUIT, TR(s_Quit_to_menu, "Quit to menu"), (char *)"", 1, NULL };
    c[n++] = (odroid_dialog_choice_t)ODROID_DIALOG_CHOICE_LAST;
    return odroid_overlay_dialog(TR(s_music, "Music"), c, 0, browser_repaint, 0);
}

// Load the highlighted track's tags/lyrics (no audio_open) for the list's Info /
// Lyrics views, then show them until B/A. Background music keeps playing.
static void load_sel_state(void)
{
    memset(&sel_ps, 0, sizeof(sel_ps));
    snprintf(sel_ps.path, sizeof(sel_ps.path), "%s", g_sel_path);
    id3_read_tags(sel_ps.path, &sel_ps.tags);
    strncpy(sel_fallback, base_name(sel_ps.path), sizeof(sel_fallback) - 1);
    sel_fallback[sizeof(sel_fallback) - 1] = '\0';
    { char *d = strrchr(sel_fallback, '.'); if (d) *d = '\0'; }
    sel_ps.title  = sel_ps.tags.title[0] ? sel_ps.tags.title : sel_fallback;
    sel_ps.artist = sel_ps.tags.artist;
    sel_ps.album  = sel_ps.tags.album;
    sel_ps.favorite = fav_is(sel_ps.path);
    sel_ps.file_size = file_size(sel_ps.path);
    sel_ps.scrub = -1.0f;
    if (!sel_ps.tags.has_lyrics) id3_read_lrc(sel_ps.path, sel_ps.tags.lyrics, ID3_LYRICS_MAX);
    lyrics_parse(sel_ps.tags.lyrics, &sel_ly);
}

static void view_selected_track(bool show_lyrics)
{
    load_sel_state();
    int top = 0;
    odroid_gamepad_state_t joy, prev;
    odroid_input_read_gamepad(&prev);
    for (;;) {
        wdog_refresh();
        odroid_input_read_gamepad(&joy);
        #define P(b) (joy.values[b] && !prev.values[b])
        bool quit = P(ODROID_INPUT_B) || P(ODROID_INPUT_A);
        if (show_lyrics && sel_ly.n > 0) {
            if (P(ODROID_INPUT_UP)   && top > 0)              top--;
            if (P(ODROID_INPUT_DOWN) && top < sel_ly.n - 1)   top++;
        }
        #undef P
        prev = joy;
        if (quit) break;
        if (g_playing) playback_feed();
        if (show_lyrics) ui_lyrics_draw(&sel_ps, &sel_ly, top, -1);
        else             ui_info_draw(&sel_ps);
        lcd_swap();
        if (g_playing) common_emu_sound_sync(false); else lcd_wait_for_vblank();
    }
}

// ---------------------------------------------------------------------------
// now-playing player loop
// ---------------------------------------------------------------------------

static void compose_static(player_state_t *p)
{
    for (int i = 0; i < 2; i++) {
        ui_player_static(p);
        ui_player_dynamic(p);
        lcd_swap();
    }
}

// Load track `pi` (tags, audio, cover, lyrics) into the shared playback state.
// Used both when entering the deck and when auto-advancing from the list.
static void playback_load(int pi)
{
    rgn_trace("playback_load pi=%d enter", pi);
    g_play_pi = pi;
    g_playing = true;
    ps.paused = false; g_played = 0; ps.scrub = -1.0f;
    ps.app_name = TR(s_music, "Music");
    pcm_audio_set(0, 0);   // mute the ISR while we reset/reopen the ring (avoids a reset race)
    pcm_audio_setpos(0);   // new track starts at 0 (the ISR advances from here)

    pl_path(pi, ps.path, sizeof(ps.path));
    rgn_trace("  path=%s", ps.path);
    id3_read_tags(ps.path, &ps.tags);
    rgn_trace("  tags ok (title=%s)", ps.tags.title);
    strncpy(fallback, base_name(ps.path), sizeof(fallback) - 1);
    fallback[sizeof(fallback) - 1] = '\0';
    { char *d = strrchr(fallback, '.'); if (d) *d = '\0'; }
    ps.title  = ps.tags.title[0] ? ps.tags.title : fallback;
    ps.artist = ps.tags.artist;
    ps.album  = ps.tags.album;
    ps.track_index = pi; ps.track_count = pl_count();
    ps.favorite = fav_is(ps.path);
    ps.file_size = file_size(ps.path);

    if (!ps.tags.has_lyrics) id3_read_lrc(ps.path, ps.tags.lyrics, ID3_LYRICS_MAX);
    lyrics_parse(ps.tags.lyrics, &ly);
    rgn_trace("  lrc ok");

    audio_open(ps.path);
    rgn_trace("  audio_open ret=%d", g_playing ? 1 : 0);
    audio_pump(AUDIO_PUMP_TARGET);
    rgn_trace("  pump ok ring=%d", audio_ring_count());
    ps.total = audio_duration_sec();
    ps.bitrate = audio_bitrate_kbps(); ps.hz = audio_src_hz(); ps.channels = audio_channels();
    ps.sec = 0;
    int csz = GSET.small_art ? 48 : DECK_COVER_SZ;   /* 小图模式:48x48 */
    rgn_trace("  cover begin csz=%d", csz);
    g_deck_has_cover = cover_thumb(ps.path, g_deck_cover, csz);
    rgn_trace("  cover done=%d", g_deck_has_cover);
    if (!g_deck_has_cover && csz > 48) { csz = 48; g_deck_has_cover = cover_thumb(ps.path, g_deck_cover, csz); }
    if (!g_deck_has_cover && csz > 34) { csz = 34; g_deck_has_cover = cover_thumb(ps.path, g_deck_cover, csz); }
    ui_player_set_cover(g_deck_cover, csz, g_deck_has_cover);

    /* 断点续播:上次正常退出时播到哪就接回哪 */
    if (g_resume_pending) {
        g_resume_pending = false;
        if (g_last_sec > 3 && ps.total > g_last_sec + 5 &&
            g_last_track[0] && !strcmp(ps.path, g_last_track))
            seek_to((float)g_last_sec / (float)ps.total);
    }
}

// Keep the (core, gw_audio) ring topped up and hand the SAI ISR the current
// volume / play state + read back the position. The ISR (music_fill) does the
// actual DMA fill, decoupled from rendering, so a slow frame can't starve the
// ~22ms DMA buffer (no more ticks) — and it lives in the main firmware, so the
// audio interrupt never calls into this overlay (no brick).
static void playback_feed(void)
{
    pcm_audio_set(common_emu_sound_get_volume(), g_playing && !ps.paused && !g_ff_muted);
    if (g_playing && !ps.paused && !g_ff_muted) audio_pump(AUDIO_PUMP_TARGET);
    g_played = pcm_audio_pos();
    ps.sec = (int)(g_played / AUDIO_SAMPLE_RATE);
}

// Seek to a fraction of the track, muting the ISR while the ring is reset (so
// the core consumer can't race the reset); the next playback_feed un-mutes.
static void seek_to(float frac)
{
    pcm_audio_set(0, 0);
    audio_seek(frac);
    uint32_t pos = (uint32_t)(frac * ps.total * AUDIO_SAMPLE_RATE);
    pcm_audio_setpos(pos);
    g_played = pos;
}

// At end of track advance to the next (per shuffle/repeat), or stop at the end
// of the playlist. Returns true when a track change happened.
static bool playback_autoadvance(void)
{
    if (!g_playing || ps.paused) return false;
    if (!(audio_eof() && audio_ring_count() == 0)) return false;
    int n = pick_next(g_play_pi, ps.shuffle, ps.repeat);
    if (n >= 0) { playback_load(n); return true; }
    g_playing = false;
    pcm_audio_set(0, 0);          // playlist ended -> ISR outputs silence
    return true;
}

/* 从列表“翻页”进播放页但还没在播时:先载入高亮的歌(没高亮就第一首)并以暂停态进入。 */
static bool g_open_paused;
/* 从列表按 SELECT 直接进播放页的全屏模式(H700:SELECT = 全屏) */
static bool g_open_full;

static int deck_pick_pi(void)
{
    if (entry_count <= 0 || cursor < 0 || cursor >= entry_count) return -1;
    if (is_track(cursor)) return cursor_to_pl(cursor);
    for (int i = 0; i < entry_count; i++) if (is_track(i)) return cursor_to_pl(i);
    return -1;
}

static void music_player(int start_pi)
{
    int count = pl_count();
    rgn_trace("music_player start_pi=%d count=%d", start_pi, count);
    if (count <= 0) return;
    int pi = start_pi < 0 ? g_play_pi : (start_pi >= count ? count - 1 : start_pi);
    if (pi < 0) pi = 0;

    if (!g_audio_on) {                       // start the DMA once; it runs while the app lives
        g_rng ^= dma_counter + (uint32_t)pi + 1u;
        common_emu_state.skip_frames = 0;
        common_emu_state.pause_frames = 0;
        audio_start_playing(AUDIO_BUFFER_LENGTH);
        pcm_audio_enable(1);   // Music app now owns the DMA buffer; the ISR feeds it
        g_audio_on = true;
        ps.shuffle = false; ps.repeat = REPEAT_ALL;   // loop the playlist by default; GAME cycles repeat
    }
    ps.volume = odroid_audio_volume_get();

    // Re-opening the deck for the already-playing track just resumes the view;
    // a different (or freshly picked) track is loaded.
    bool resume = (g_playing && pi == g_play_pi);
    if (resume) pi = g_play_pi;

    bool reload = !resume, recompose = true, dirty = true, screen_off = false;
    int  view = VIEW_PLAY, lyr_scroll = 0;
    int  last_sec = -1, last_active = -2, last_top = -999;
    int  spin_div = 0;                  // throttles the deck animation
    bool lr_down = false; int lr_dir = 0; uint32_t lr_press = 0, lr_step = 0; bool scrubbing = false; float scrub = 0;
    uint32_t sh_tap_t = 0; int sh_tap_dir = 0;       /* 肩键 L/R:单击(等双击窗口)/双击 */
    uint32_t lk_tap_t = 0; int lk_tap_dir = 0;       /* 锁屏中 L/R:单击不用,双击切歌 */
    bool ud_down = false; int ud_dir = 0; uint32_t ud_press = 0, ud_last = 0;
    /* 全屏播放(SELECT 进入,H700 风格):默认歌词层;控件 4 秒不动自动收起 */
    bool full_lyrics = true, full_chrome_hidden = false;
    uint32_t full_chrome_t = 0, full_next_draw = 0;
    char full_cover_path[PATH_MAX_LEN]; full_cover_path[0] = '\0';

    odroid_gamepad_state_t joy, prev;
    odroid_input_read_gamepad(&prev);
    if (g_open_full) {                      /* 列表里按 SELECT 直接进全屏 */
        g_open_full = false;
        view = VIEW_FULL;
        full_lyrics = true; full_chrome_hidden = false;
        full_chrome_t = HAL_GetTick();
    }

    while (true) {
        if (reload) {
            reload = false; scrubbing = false; ps.scrub = -1.0f; g_ff_muted = false;
            if (view != VIEW_FULL) view = VIEW_PLAY;   /* 全屏里自动切歌保持全屏 */
            full_chrome_t = HAL_GetTick();
            lyr_scroll = 0; dirty = true;
            playback_load(pi);
            if (g_open_paused) { ps.paused = true; g_open_paused = false; }   /* 翻页进播放页:载入但先不播 */
            last_sec = -1; last_active = -2; last_top = -999;
            recompose = true;
        }
        if (recompose) { recompose = false; if (!screen_off) compose_static(&ps); dirty = true; }

        wdog_refresh();
        /* All-state alarm: ring in place on a due alarm; playback pauses for the
         * ring and the loop's own feed resumes it after dismissal. */
        if (rg_alarm_poll()) { recompose = true; dirty = true; }
        odroid_input_read_gamepad(&joy);
        #define P(b) (joy.values[b] && !prev.values[b])

        /* 锁屏(电源键关背光):音乐照放,还能控制——
         *   A=播放/暂停;L/R 双击=上一曲/下一曲(单击啥也不做*用户 2026-12-26 指定*);
         *   其它任意键(含再按一次电源键)点亮屏幕,这次按键只用来唤醒、不执行功能。
         *   (*锁屏时用户看不见屏,单击切页/切歌都没意义且易误触,所以单击作废、只认双击) */
        if (screen_off) {
            if (P(ODROID_INPUT_A)) { ps.paused = !ps.paused; prev = joy; lk_tap_t = 0; continue; }
            int ldir = P(ODROID_INPUT_L) ? -1 : (P(ODROID_INPUT_R) ? 1 : 0);
            if (ldir) {
                uint32_t nowt = HAL_GetTick();
                if (lk_tap_t && lk_tap_dir == ldir && nowt - lk_tap_t <= DOUBLE_MS) {
                    lk_tap_t = 0;                       /* 双击:上一曲/下一曲 */
                    int n = (ldir > 0) ? pick_next(pi, ps.shuffle, REPEAT_ALL) : pick_prev(pi, REPEAT_ALL);
                    if (n >= 0 && n != pi) { pi = n; reload = true; }
                } else {
                    lk_tap_t = nowt; lk_tap_dir = ldir;  /* 第一下:挂起等看是不是双击(单击就自然过期,啥也不做) */
                }
                prev = joy; continue;
            }
            bool any = false;
            for (int b = 0; b < ODROID_INPUT_MAX; b++) if (P(b)) { any = true; break; }
            if (any) { lk_tap_t = 0; lcd_backlight_on(); screen_off = false; recompose = true; prev = joy; continue; }
        } else {
            /* 全屏沉浸:控件已收起时,任意键先把控件唤回来(本次按键不再执行功能,H700 同) */
            if (view == VIEW_FULL) {
                bool any = false;
                for (int b = 0; b < ODROID_INPUT_MAX; b++) if (P(b)) { any = true; break; }
                if (any) {
                    full_chrome_t = HAL_GetTick();
                    if (full_chrome_hidden) {
                        full_chrome_hidden = false; dirty = true;
                        prev = joy; continue;
                    }
                }
            }
            // B: from info/lyrics back to the deck; from the deck, back to the list
            if (P(ODROID_INPUT_B)) {
                if (view != VIEW_PLAY) { view = VIEW_PLAY; recompose = true; dirty = true; }
                else break;
            }
            /* 物理电源键(Q):锁屏——关背光但音乐继续;任意页面都能按。唤醒在锁屏块里处理 */
            if (P(ODROID_INPUT_POWER)) {
                screen_off = true;
                lcd_backlight_off();
                lk_tap_t = 0;
                prev = joy;
                continue;
            }
            /* SELECT = 全屏播放 开/关(照 H700:播放页按一下进全屏,再按退出)。
             * MENU = 选项菜单;全屏里 MENU 改为切换 歌词层/封面图(H700 同)。 */
            if (P(ODROID_INPUT_SELECT)) {
                if (view == VIEW_FULL) {
                    view = VIEW_PLAY; recompose = true;
                } else {
                    view = VIEW_FULL;
                    full_lyrics = true; full_chrome_hidden = false;
                    full_chrome_t = HAL_GetTick();
                }
                dirty = true;
            }
            if (P(ODROID_INPUT_MENU) && view == VIEW_FULL) {
                full_lyrics = !full_lyrics; dirty = true;
            }
            if (P(ODROID_INPUT_MENU) && view != VIEW_FULL) {
                int r = open_menu(&ps);
                if (r == MENU_INFO) view = VIEW_INFO;
                else if (r == MENU_LYRICS) { view = VIEW_LYRICS; if (ly.n == 0) music_toast(rgn_tr("\xE6\x97\xA0\xE6\xAD\x8C\xE8\xAF\x8D")); }   /* 无歌词 */
                else if (r == MENU_PREV) {
                    int n = pick_prev(pi, REPEAT_ALL);
                    if (n >= 0 && n != pi) { pi = n; reload = true; }
                }
                else if (r == MENU_NEXT) {
                    int n = pick_next(pi, ps.shuffle, REPEAT_ALL);
                    if (n >= 0 && n != pi) { pi = n; reload = true; }
                }
                else if (r == MENU_QUIT) { state_save(cur_path, g_playing ? ps.path : g_last_track, ps.sec, g_theme_idx); pcm_audio_enable(0); odroid_system_switch_app(APPID_LAUNCHER); }  // noreturn
                recompose = (view == VIEW_PLAY); dirty = true;
                odroid_input_read_gamepad(&prev); continue;
            }
            if (view == VIEW_PLAY || view == VIEW_FULL) {
                if (P(ODROID_INPUT_A)) { ps.paused = !ps.paused; dirty = true; }
                /* 上下 = 音量:单击 ±1 档,长按连续调(切歌走菜单或快进/快退到端点) */
                {
                    bool nowU = joy.values[ODROID_INPUT_UP], nowD = joy.values[ODROID_INPUT_DOWN];
                    bool udnow = nowU || nowD;
                    if (udnow && !ud_down) {
                        ud_down = true; ud_dir = nowD ? -1 : 1;
                        ud_press = ud_last = HAL_GetTick();
                        vol_nudge(ud_dir);
                    } else if (ud_down && udnow) {
                        uint32_t t = HAL_GetTick();
                        if (t - ud_press > HOLD_MS && t - ud_last >= VOL_TICK_MS) { ud_last = t; vol_nudge(ud_dir); }
                    } else if (ud_down && !udnow) {
                        ud_down = false;
                        set_vol_bar();
                        save_state_now();        /* 音量改完就存,下次开机恢复 */
                    }
                }
                /* ---- RG Nano 按键(2026-12-26 定) ----------------------------------
                 * A=播放/暂停  B=返回/退出  X=收藏  Y=播放模式(SELECT/MENU=选项菜单)
                 * L/R 肩键:单击 = 切页(等双击窗口);双击 = 上一曲/下一曲
                 * 上下 = 音量;左右 = 单击±5s / 长按快进快退(双击切歌已取消)          */
                if (P(ODROID_INPUT_Y)) { cycle_play_mode(&ps); dirty = true; }
                else if (P(ODROID_INPUT_X)) {
                    fav_toggle(ps.path);
                    ps.favorite = fav_is(ps.path);
                    dirty = true;
                }

                if (P(ODROID_INPUT_POWER)) { /* 已改到外层统一处理(锁屏) */ }

                /* 肩键 L/R:单击切页,双击上/下一曲 */
                {
                    uint32_t nowt = HAL_GetTick();
                    int sdir = P(ODROID_INPUT_L) ? -1 : (P(ODROID_INPUT_R) ? 1 : 0);
                    if (sdir) {
                        if (sh_tap_t && sh_tap_dir == sdir && nowt - sh_tap_t <= DOUBLE_MS) {
                            sh_tap_t = 0;                       /* 双击:切歌 */
                            int n = (sdir > 0) ? pick_next(pi, ps.shuffle, REPEAT_ALL) : pick_prev(pi, REPEAT_ALL);
                            if (n >= 0 && n != pi) { pi = n; reload = true; }
                            dirty = true;
                        } else {
                            sh_tap_t = nowt; sh_tap_dir = sdir;  /* 挂起,等看是不是双击 */
                        }
                    } else if (sh_tap_t && nowt - sh_tap_t > DOUBLE_MS) {
                        int d = sh_tap_dir; sh_tap_t = 0;        /* 确认是单击 */
                        if (view == VIEW_FULL) {
                            /* 全屏里 L/R 单击不切页(只保留双击切歌;要回页先 B/SELECT 退全屏) */
                        } else if (d > 0) {                      /* R:下一页 → 设置页 */
                            int sr = gw_settings_run();
                            /* 设置页里按 L 返回时那颗键还按着:重读一次按键状态,否则同一颗 L 会被当成
                             * 新按键再触发一次(以前会先回播放页、紧接着又退回音乐库)。 */
                            odroid_input_read_gamepad(&joy); prev = joy;
                            ps.repeat = GSET.loop; ps.shuffle = GSET.shuffle;
                            state_save(cur_path, g_playing ? ps.path : g_last_track, ps.sec, GSET.theme);
                            if (sr == 1) { recompose = true; dirty = true; }   /* 设置里按 L 又回到播放页 */
                            else break;                                        /* 回音乐库 */
                        } else {
                            break;                               /* L:上一页 → 音乐库 */
                        }
                    }
                }

                // LEFT/RIGHT: 单击 = ±5s,长按 = 快进/快退 (双击切歌已取消,改用 L/R 双击)
                bool nowL = joy.values[ODROID_INPUT_LEFT], nowR = joy.values[ODROID_INPUT_RIGHT];
                bool now = nowL || nowR;
                if (now && !lr_down) {
                    lr_down = true; lr_dir = nowR ? 1 : -1; lr_press = HAL_GetTick(); scrubbing = false;
                }
                else if (lr_down && now) {
                    if (!scrubbing && HAL_GetTick() - lr_press > HOLD_MS) {
                        scrubbing = true; scrub = ps.total > 0 ? (float)ps.sec / ps.total : 0;
                        lr_step = HAL_GetTick();
                        g_ff_muted = true;          /* 快进期间不出声,像磁带快进 */
                    }
                    if (scrubbing && ps.total > 0) {
                        uint32_t t = HAL_GetTick();
                        if (t - lr_step >= FF_TICK_MS) {
                            lr_step = t;
                            /* 按住越久每步跳得越多:1/2/4/8/16 秒 */
                            int acc = (int)((t - lr_press - HOLD_MS) / 2000);
                            if (acc > 4) acc = 4;
                            scrub += lr_dir * (float)(1 << acc) / (float)ps.total;
                            if (scrub < 0) scrub = 0;
                            if (scrub > 1.0f) scrub = 1.0f;
                            ps.scrub = scrub; dirty = true;
                        }
                    }
                }
                else if (lr_down && !now) {
                    lr_down = false;
                    if (scrubbing) {
                        scrubbing = false; ps.scrub = -1.0f; g_ff_muted = false; dirty = true;
                        if (ps.total > 0 && scrub >= 0.995f) {
                            /* 快进冲到结尾 = 下一首 */
                            int n = pick_next(pi, ps.shuffle, REPEAT_ALL);
                            if (n >= 0 && n != pi) { pi = n; reload = true; } else seek_to(0.999f);
                        } else if (scrub <= 0.003f && ps.sec <= 2) {
                            /* 开头再往回退 = 上一首 */
                            int n = pick_prev(pi, REPEAT_ALL);
                            if (n >= 0 && n != pi) { pi = n; reload = true; } else seek_to(0);
                        } else seek_to(scrub);
                    }
                    else if (ps.total > 0) {
                        /* 单击:±5 秒(全屏照 H700 用 ±10 秒) */
                        int t = ps.sec + lr_dir * (view == VIEW_FULL ? 10 : 5);
                        if (t < 0) t = 0;
                        if (t > ps.total - 1) t = ps.total - 1;
                        seek_to((float)t / (float)ps.total);
                        dirty = true;
                    }
                }
            } else if (view == VIEW_LYRICS && !ly.synced) {
                if (P(ODROID_INPUT_UP) && lyr_scroll > 0) { lyr_scroll--; dirty = true; }
                if (P(ODROID_INPUT_DOWN) && lyr_scroll < ly.n - 1) { lyr_scroll++; dirty = true; }
            }
        }
        #undef P
        prev = joy;
        if (reload) continue;

        /* toast 寿命按“重画的帧数”算:还活着就每帧都重画(暂停时也要),不然它
         * 停在屏上不动、也不倒计时。 */
        if (music_toast_active()) dirty = true;

        playback_feed();   // top up the ring + ISR vol/play state + position
        audio_vis_feed();  // feed the analyzer from the play position (smooth)

        // render the active view
        if (!screen_off) {
            if (view == VIEW_FULL) {
                /* 全屏(H700 render_full):背景封面按曲解码一次(240x240) */
                if (strcmp(full_cover_path, ps.path) != 0) {
                    strncpy(full_cover_path, ps.path, sizeof(full_cover_path) - 1);
                    full_cover_path[sizeof(full_cover_path) - 1] = '\0';
                    g_full_has = cover_thumb(ps.path, g_full_cover, FULL_COVER_SZ);
                    ui_full_set_cover(g_full_cover, FULL_COVER_SZ, g_full_has);
                }
                int act = ly.synced
                        ? lyrics_active_line(&ly, (int)((long long)g_played * 1000 / AUDIO_SAMPLE_RATE) + (GSET.lyr_off - 5) * 100)
                        : -1;
                uint32_t nowf = HAL_GetTick();
                if (!full_chrome_hidden && nowf - full_chrome_t > 4000) { full_chrome_hidden = true; dirty = true; }
                if (dirty || nowf >= full_next_draw) {
                    full_next_draw = nowf + 150;      /* 进度条不用每帧重画,~6fps 够了 */
                    ui_full_draw(&ps, &ly, full_lyrics, full_chrome_hidden, act);
                    bool toast_ended = music_toast_draw();
                    lcd_swap();
                    if (toast_ended) dirty = true;    /* 下一帧重画去掉 toast 残影 */
                }
            } else if (view == VIEW_PLAY) {
                /* 把当前歌词三行推到播放页右侧列(上一行/当前行/下一行) */
                {
                    const char *lp = NULL, *lc = NULL, *ln = NULL;
                    if (GSET.lyr_show && ly.synced) {
                        int pact = lyrics_active_line(&ly, (int)((long long)g_played * 1000 / AUDIO_SAMPLE_RATE) + (GSET.lyr_off - 5) * 100);
                        if (pact >= 0) {
                            lc = ly.line[pact];
                            if (pact > 0) lp = ly.line[pact - 1];
                            if (pact + 1 < ly.n) ln = ly.line[pact + 1];
                        }
                    }
                    ui_player_set_lyric(lp, lc, ln);
                }
                // The Winamp deck animates continuously while playing (spectrum +
                // marquee scroll), so redraw the dynamic layer on each tick and,
                // between ticks, every SPIN_DIV frames to keep the analyzer alive.
                bool tick = (ps.sec != last_sec || dirty || scrubbing);
                if (tick) { last_sec = ps.sec; spin_div = 0; }
                if (tick || (!ps.paused && ++spin_div >= SPIN_DIV)) {
                    spin_div = 0;
                    ui_player_dynamic(&ps);
                    bool toast_ended = music_toast_draw();
                    lcd_swap();
                    /* toast 刚消失:静态层(封面底块)被它盖过一块,重画一遍清掉残影 */
                    if (toast_ended) recompose = true;
                }
            } else if (view == VIEW_INFO) {
                // render every frame so BOTH framebuffers stay on the info screen
                // (otherwise the idle buffer keeps a stale list/deck image that
                // shows through as a "broken" background).
                ui_info_draw(&ps); lcd_swap();
            } else { // VIEW_LYRICS
                int act = ly.synced ? lyrics_active_line(&ly, (int)((long long)g_played * 1000 / AUDIO_SAMPLE_RATE) + (GSET.lyr_off - 5) * 100) : -1;
                int top = ly.synced ? (act > 3 ? act - 3 : 0) : lyr_scroll;
                ui_lyrics_draw(&ps, &ly, top, act); lcd_swap(); last_active = act; last_top = top;
            }
        }
        dirty = false;
        common_emu_sound_sync(false);

        // auto-advance at end of track
        if (!ps.paused && audio_eof() && audio_ring_count() == 0) {
            int n = pick_next(pi, ps.shuffle, ps.repeat);
            if (n >= 0) { pi = n; reload = true; } else break;
        }
    }

    // NB: audio is NOT stopped here — playback keeps going in the background and
    // the browser loop keeps feeding it (stopped only at end of the playlist).
    if (screen_off) lcd_backlight_on();
}

/* 没在播时从列表开播放页:优先当前高亮/当前文件夹里的歌(暂停态载入)。
 * 当前目录里一首歌都没有(音乐库根页全是文件夹,默认就是这个页面)→ 退一步切到
 * 「全部音乐」取第一首,这样「设置页按 L」和「列表按 R」都能真的进到播放页。
 * 返回 false 表示整个曲库没有歌。 */
static bool deck_open_paused_any(void)
{
    int pi = deck_pick_pi();
    if (pi < 0) {
        g_mode = MODE_ALL;
        scan_all();
        cursor = scroll = 0;
        pi = (entry_count > 0) ? 0 : -1;
    }
    if (pi < 0)
        return false;
    g_open_paused = true;
    music_player(pi);
    return true;
}

// ---------------------------------------------------------------------------
// app entry + browser loop
// ---------------------------------------------------------------------------

void app_main_music(uint8_t load_state, uint8_t start_paused, int8_t save_slot)
{
    (void)load_state; (void)start_paused; (void)save_slot;

    odroid_system_init(APPID_HOMEBREW, 48000);

    /* Streamed cover/tag reads re-feed the PCM ring as they go (see
     * music_cover.h) — playback_feed no-ops safely while nothing plays. */
    cover_set_io_idle(playback_feed);

    /* RG Nano 上卡挂在 /mnt,曲库默认 /mnt/Music;MU_ROOT 可覆盖。
     * 目录不存在时退回 /mnt(整张卡)再试一次。 */
    {
        const char *root = getenv("MU_ROOT");
        if (!root || !*root)
            root = "/mnt/Music";
        snprintf(g_root, sizeof(g_root), "%s", root);
        if (!rg_storage_exists(g_root) && strcmp(g_root, "/mnt") != 0)
            strcpy(g_root, "/mnt");
    }
    strcpy(cur_path, g_root);
    g_mode = MODE_FOLDER;
    gw_theme_apply(gw_theme_find(NULL));
    state_load();                 /* 读回上次目录/曲目/进度/皮肤 */
    fav_load();
    if (g_last_dir[0] && GSET.remember_dir && !strncmp(g_last_dir, g_root, strlen(g_root)))
        strncpy(cur_path, g_last_dir, sizeof(cur_path) - 1);
    scan_folder();
    if (entry_count == 0 && strcmp(cur_path, g_root) != 0) {
        strcpy(cur_path, g_root);     /* 上次的目录被删/改名,回落根 */
        scan_folder();
    }

    odroid_gamepad_state_t joy, prev;
    memset(&prev, 0, sizeof(prev));
    lcd_clear_buffers();

    /* 记住最后一首歌:开机直接进播放页——在「全部音乐」里找到上次那首,以暂停态载入
     * (若开了断点续播,playback_load 会跳到上次进度);按 B 退出就到「全部音乐」列表。 */
    if (g_last_track[0]) {
        strcpy(cur_path, g_root);            /* MODE_ALL 的条目名是相对 g_root 的,cur_path 必须是 g_root */
        g_mode = MODE_ALL;
        scan_all();
        int boot_pi = -1;
        for (int i = 0; i < entry_count; i++) {
            if (!is_track(i)) continue;
            char tp[PATH_MAX_LEN];
            entry_track_path(i, tp, sizeof(tp));
            if (strcmp(tp, g_last_track) == 0) { boot_pi = i; break; }
        }
        if (boot_pi >= 0) {
            cursor = boot_pi;
            scroll = 0;
            while (cursor >= scroll + LIST_VISIBLE_ROWS) scroll++;
            g_open_paused = true;
            music_player(boot_pi);
            odroid_input_read_gamepad(&prev);   /* 防止把退出时还按着的键当成新按键 */
        }
    }

    bool dirty = true, screen_off = false, toast_prev = false;
    int  settle = 0, held_dir = 0;
    uint32_t held_t0 = 0, held_last = 0;
    uint32_t sh_tap_t = 0; int sh_tap_dir = 0;     /* 肩键 L/R 单击挂起(等双击窗口) */
    uint32_t lk_tap_t = 0; int lk_tap_dir = 0;     /* 锁屏中 L/R:单击不用,双击切歌 */

    while (true) {
        wdog_refresh();
        if (rg_alarm_poll()) dirty = true;   /* all-state alarm: ring from the browser too */
        odroid_input_read_gamepad(&joy);
        #define PRESSED(b) (joy.values[b] && !prev.values[b])

        // screen-off (POWER): blank the backlight; media keys still work, any other key wakes it.
        if (screen_off) {
            /* 锁屏时:A=暂停/播放;L/R 双击=上/下一曲(单击啥也不做);其它键只唤醒 */
            if (PRESSED(ODROID_INPUT_A)) {
                if (g_playing) ps.paused = !ps.paused;
                lk_tap_t = 0;
                prev = joy;
            } else if (PRESSED(ODROID_INPUT_L) || PRESSED(ODROID_INPUT_R)) {
                int sdir = PRESSED(ODROID_INPUT_R) ? 1 : -1;
                uint32_t nowt = HAL_GetTick();
                if (lk_tap_t && lk_tap_dir == sdir && nowt - lk_tap_t <= DOUBLE_MS) {
                    lk_tap_t = 0;                       /* 双击:切歌 */
                    if (g_playing) {
                        int n = (sdir > 0) ? pick_next(g_play_pi, ps.shuffle, REPEAT_ALL) : pick_prev(g_play_pi, REPEAT_ALL);
                        if (n >= 0 && n != g_play_pi) { playback_load(n); dirty = true; }
                    }
                } else {
                    lk_tap_t = nowt; lk_tap_dir = sdir;  /* 第一下:挂起等双击,单击就过期不作任何事 */
                }
                prev = joy;
            } else {
                bool any = false;
                for (int b = 0; b < ODROID_INPUT_MAX; b++) if (PRESSED(b)) { any = true; break; }
                if (any) { lk_tap_t = 0; lcd_backlight_on(); screen_off = false; dirty = true; }
                prev = joy;
            }
            if (g_playing) { playback_autoadvance(); playback_feed(); common_emu_sound_sync(false); }
            else lcd_wait_for_vblank();
            continue;
        }
        bool moved = false;

        // vertical navigation with hold-to-repeat (accelerating)
        int vdir = joy.values[ODROID_INPUT_UP] ? -1 : joy.values[ODROID_INPUT_DOWN] ? 1 : 0;
        if (vdir) {
            uint32_t now = HAL_GetTick();
            if (held_dir != vdir) {                 // new press
                move_cursor(vdir); moved = true; held_dir = vdir; held_t0 = held_last = now;
            } else {
                uint32_t since = now - held_t0;
                uint32_t iv = since > 1500 ? 30 : since > 350 ? 75 : 0xFFFFFFFFu;  // delay, then accelerate
                if (now - held_last >= iv) { move_cursor(vdir); moved = true; held_last = now; }
            }
        } else {
            held_dir = 0;
        }
        if (PRESSED(ODROID_INPUT_LEFT))  { move_cursor(-LIST_VISIBLE_ROWS); moved = true; }
        if (PRESSED(ODROID_INPUT_RIGHT)) { move_cursor(LIST_VISIBLE_ROWS);  moved = true; }
        if (moved) { dirty = true; settle = 8; }

        if (PRESSED(ODROID_INPUT_A) && entry_count > 0) {
            music_entry_t *e = &entries[cursor];
            if (e->is_special) {
                if (e->skind == 2) { g_mode = MODE_ALL; scan_all(); }
                else { g_mode = MODE_FAV; scan_favourites(); }
                dirty = true;
            } else if (e->is_dir) {
                enter_dir(e->name); dirty = true;
            } else {
                music_player(cursor_to_pl(cursor));
                if (g_fav_dirty) { rescan_preserve(); g_fav_dirty = false; }   // ★ added on the deck
                odroid_input_read_gamepad(&joy); prev = joy; dirty = true; held_dir = 0; continue;
            }
        }

        if (PRESSED(ODROID_INPUT_B)) {
            if (g_mode == MODE_FAV || g_mode == MODE_ALL) { g_mode = MODE_FOLDER; strcpy(cur_path, g_root); scan_folder(); }
            else if (!go_parent()) { state_save(cur_path, g_playing ? ps.path : g_last_track, ps.sec, g_theme_idx); pcm_audio_enable(0); odroid_system_switch_app(APPID_LAUNCHER); }  // noreturn; hand audio back
            dirty = true;
        }

        // TIME cycles the play mode (repeat / repeat+shuffle / off), matching the
        // now-playing deck. PAUSE/SET opens the shared options menu (volume +
        // brightness, plus the selected track's Favorite / Info / Lyrics).
        /* RG Nano 肩键 L/R:单击切页(等双击窗口);双击 = 上一曲/下一曲 */
        {
            uint32_t nowt = HAL_GetTick();
            int sdir = PRESSED(ODROID_INPUT_L) ? -1 : (PRESSED(ODROID_INPUT_R) ? 1 : 0);
            if (sdir) {
                if (sh_tap_t && sh_tap_dir == sdir && nowt - sh_tap_t <= DOUBLE_MS) {
                    sh_tap_t = 0;                        /* 双击:切歌(后台切换) */
                    if (g_playing) {
                        int n = (sdir > 0) ? pick_next(g_play_pi, ps.shuffle, REPEAT_ALL) : pick_prev(g_play_pi, REPEAT_ALL);
                        if (n >= 0 && n != g_play_pi) { playback_load(n); dirty = true; }
                    }
                } else {
                    sh_tap_t = nowt; sh_tap_dir = sdir;  /* 挂起,等看是不是双击 */
                }
            } else if (sh_tap_t && nowt - sh_tap_t > DOUBLE_MS) {
                int d = sh_tap_dir; sh_tap_t = 0;        /* 确认是单击:切页 */
                if (d > 0) {                             /* R:下一页 → 播放页 */
                    if (g_playing) music_player(g_play_pi);
                    else if (!deck_open_paused_any()) gw_settings_run();   /* 曲库空:没人可设,退而开设置 */
                } else {                                 /* L:上一页 → 设置页 */
                    if (gw_settings_run() == 1) {        /* 设置页里按 L → 播放页 */
                        if (g_playing) music_player(g_play_pi);
                        else if (!deck_open_paused_any()) music_toast(rgn_tr("\xE6\x97\xA0\xE6\xAD\x8C\xE6\x9B\xB2"));
                    }
                }
                state_save(cur_path, g_playing ? ps.path : g_last_track, ps.sec, GSET.theme);
                odroid_input_read_gamepad(&joy); prev = joy; dirty = true; held_dir = 0;
                continue;
            }
        }
        /* 音乐库:Y = 排序(名称↑ / 名称↓ / 大小↓，循环切换);X = 收藏 */
        if (PRESSED(ODROID_INPUT_Y)) { cycle_sort_mode(); dirty = true; }
        else if (PRESSED(ODROID_INPUT_X)) {
            /* X = 收藏 */
            if (entry_count > 0 && cursor < entry_count) {
                if (g_mode == MODE_FAV) {
                    fav_toggle(g_fav[cursor]);
                } else if (is_track(cursor)) {
                    char fp[PATH_MAX_LEN];
                    entry_track_path(cursor, fp, sizeof(fp));
                    fav_toggle(fp);
                }
                rescan_preserve();
                g_fav_dirty = false;
            }
            dirty = true;
        }        /* 物理 START = 收藏 */
        /* SELECT = 全屏播放(H700:列表里按 SELECT 直接进当前曲目全屏;未在播则无效) */
        if (PRESSED(ODROID_INPUT_SELECT)) {
            if (g_playing) {
                g_open_full = true;
                music_player(g_play_pi);
                odroid_input_read_gamepad(&joy); prev = joy; dirty = true; held_dir = 0; continue;
            }
        }
        /* MENU = 选项菜单(上曲/下曲/信息/歌词/退出) */
        if (PRESSED(ODROID_INPUT_MENU)) {
            int r = open_browser_menu();
            if (r == MENU_INFO)        view_selected_track(false);
            else if (r == MENU_LYRICS) view_selected_track(true);
            else if (r == MENU_QUIT)   { state_save(cur_path, ps.path, ps.sec, g_theme_idx); pcm_audio_enable(0); odroid_system_switch_app(APPID_LAUNCHER); }  // noreturn
            if (g_fav_dirty) { rescan_preserve(); g_fav_dirty = false; }   // show the ★ row at once
            odroid_input_read_gamepad(&joy); prev = joy; dirty = true; held_dir = 0; continue;
        }

        if (PRESSED(ODROID_INPUT_POWER)) {           // blank the screen until any key
            screen_off = true; lcd_backlight_off(); lk_tap_t = 0;
            prev = joy; lcd_wait_for_vblank(); continue;
        }
        #undef PRESSED

        prev = joy;
        if (settle > 0 && --settle == 0) dirty = true;   // settled -> decode any new rows
        // Only fast-scroll (settle) blocks decode outright, for smoothness. A playing
        // track NO LONGER blocks it — that left covers blank past the first cached page
        // whenever music was playing. Instead the decode is THROTTLED while playing
        // (see g_decode_budget below) so the SD-heavy JPEG decode can't starve the audio.
        g_list_busy = (settle > 0);

        // tick the header clock once a minute even while idle
        { static int lastmin = -1; int m = GW_GetCurrentMinute(); if (m != lastmin) { lastmin = m; dirty = true; } }

        // background playback: auto-advance + keep feeding the DMA, and repaint so
        // the now-playing row's ▶ marker tracks the current track.
        if (g_playing) { if (playback_autoadvance()) dirty = true; playback_feed(); }

        /* toast 按帧倒计时:只要还活着(或刚在本帧消失)就重画,让它按时消失不留残影 */
        if (music_toast_active() || toast_prev) dirty = true;
        toast_prev = false;

        if (dirty) {
            // idle: decode 1 cover per repaint. Playing: 1 every 4th repaint so the audio
            // ring (fed above + paced by sound_sync below) has time to recover between the
            // SD-heavy JPEG decodes — covers still fill in on every page, just gradually.
            static uint8_t play_gate = 0;
            bool decoding_while_play = g_playing && !ps.paused;
            g_decode_budget  = (!decoding_while_play || (++play_gate & 3) == 0) ? 1 : 0;
            g_decode_pending = false;
            bool toast_alive = music_toast_active();
            draw_list(); lcd_swap();
            toast_prev = toast_alive;                         // 本帧还画了 toast → 下一帧再补画一帧清掉
            dirty = g_decode_pending;                         // more rows? repaint again
        }

        if (g_playing) common_emu_sound_sync(false);   // pace by audio while playing
        else lcd_wait_for_vblank();
    }
}

