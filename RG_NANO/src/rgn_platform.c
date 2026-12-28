/* MuMuPlayer · RG Nano 平台层(Retro-Go SDK 接口的 Linux/SDL 实现)。
 *
 * GW 版业务代码只通过下面这组函数碰硬件,所以整份文件就是"转接头":
 *   显示   lcd_get_active_buffer / lcd_swap / lcd_wait_for_vblank / lcd_clear_buffers
 *          lcd_backlight_on|off / odroid_display_get|set_backlight
 *   输入   odroid_input_read_gamepad / odroid_input_read_battery
 *   文字   i18n_get_text_width / i18n_draw_text_line   (GW 版这是固件提供的,这里用 SDL_ttf 重做)
 *   文件   rg_storage_scandir                          (GW 版走 FatFs,这里走 POSIX)
 *   系统   odroid_system_init / odroid_system_switch_app / HAL_GetTick / wdog_refresh
 *   声音   pcm_* / audio_start_playing / odroid_audio_volume_*
 *
 * 编译要求:全静态(musl),所以不许 dlopen 系统库;字体用系统里现成的
 * /usr/share/fonts/droid/DroidSansFallback.ttf(读不到再退回随包字体)。
 */
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <math.h>
#include <pthread.h>
#include <signal.h>
#include <stdarg.h>
#include <ucontext.h>
#include <SDL/SDL.h>
#include <SDL/SDL_ttf.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>
#include <sound/asound.h>

#include "common.h"
#include "gw_audio.h"
#include "gw_buttons.h"
#include "gw_lcd.h"
#include "main.h"
#include "odroid_input.h"
#include "odroid_overlay.h"
#include "odroid_system.h"
#include "rg_i18n.h"
#include "rg_storage.h"
#include "rgn_platform.h"

#define RGN_W 240
#define RGN_H 240

#define BACKLIGHT_DIR  "/sys/class/backlight/backlight"
#define BACKLIGHT_PATH BACKLIGHT_DIR "/brightness"
#define BACKLIGHT_MAX_PATH BACKLIGHT_DIR "/max_brightness"
#define BACKLIGHT_PWR_PATH BACKLIGHT_DIR "/bl_power"
/* ⚠ 千万别用 /sys/class/graphics/fb0/blank：这台屏的驱动 fb_st7789v 写 1 后写 0 恢复不了,
 *   屏幕会一直黑到重启(实测 2026-12-26)。关屏改成“画面刷全黑 + 背光关”。 */
#define BATT_CAP_PATH  "/sys/class/power_supply/axp20x-battery/capacity"
#define BATT_ST_PATH   "/sys/class/power_supply/axp20x-battery/status"

static SDL_Surface *g_screen;
static Uint16 *g_fb;
static TTF_Font *g_font;
static TTF_Font *g_font_big;        /* 全屏歌词用的大字号(见 rgn_set_lyric_size) */
static char g_font_path[256];
static int g_lyric_px = 16;         /* 全屏歌词默认字号(用户反馈 20px 大一号 → 16) */
static int g_font_h = 13;            /* GW 版式是按 12px 排的;240 宽屏上 15px 太高,歌词会叠 */
static int g_bl_level = 11;          /* 用户亮度档 1..max(机器实测 max=11;0 档专用于关屏,不当用户亮度用) */
static int g_bl_max   = 11;
static uint32_t g_boot_ms;

/* ------------------------------------------------------------------ 时间 --- */

uint32_t HAL_GetTick(void)
{
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint32_t)(ts.tv_sec * 1000u + ts.tv_nsec / 1000000u);
}

void wdog_refresh(void) { }           /* RG Nano 没有看门狗 */

/* ------------------------------------------------------------------ 显示 --- */

static int read_int(const char *path, int fallback)
{
    FILE *f = fopen(path, "r");
    char buf[64];
    int v = fallback;
    if (!f)
        return fallback;
    if (fgets(buf, sizeof(buf), f))
        v = (int)strtol(buf, NULL, 10);
    fclose(f);
    return v;
}

static void write_sys(const char *path, int v)
{
    FILE *f = fopen(path, "w");
    if (!f)
        return;
    fprintf(f, "%d\n", v);
    fclose(f);
}

int rgn_video_init(void)
{
    const char *env;

    /* 这台机器没有 /dev/input/mice(只有一个键盘设备),SDL1.2 默认要开鼠标会直接
     * 报 "Unable to open mouse" 起不来 —— 必须在 SDL_Init 之前关掉。 */
    setenv("SDL_NOMOUSE", "1", 1);

    if (SDL_Init(SDL_INIT_VIDEO | SDL_INIT_JOYSTICK | SDL_INIT_NOPARACHUTE) < 0) {
        fprintf(stderr, "SDL_Init failed: %s\n", SDL_GetError());
        return -1;
    }
    g_screen = SDL_SetVideoMode(RGN_W, RGN_H, 16, SDL_HWSURFACE | SDL_DOUBLEBUF | SDL_FULLSCREEN);
    if (!g_screen)
        g_screen = SDL_SetVideoMode(RGN_W, RGN_H, 16, SDL_SWSURFACE);
    if (!g_screen) {
        fprintf(stderr, "SetVideoMode failed: %s\n", SDL_GetError());
        return -2;
    }
    g_fb = (Uint16 *)g_screen->pixels;
    fprintf(stderr, "[rgn] screen %dx%d bpp=%d pitch=%d flags=0x%x\n",
            g_screen->w, g_screen->h, g_screen->format->BitsPerPixel,
            g_screen->pitch, (unsigned)g_screen->flags);
    SDL_ShowCursor(0);
    SDL_JoystickEventState(SDL_DISABLE);
    g_boot_ms = HAL_GetTick();
    /* 背光:读硬件当前档位作为“用户亮度”,不动它(以前读 max 并会把系统设的亮度冲掉)。
     * DT: brightness-levels=<0 1 2 3 8 14 21 32 46 60 80 100>,0 档=PWM 0=背光灭。 */
    g_bl_max = read_int(BACKLIGHT_MAX_PATH, 11);
    if (g_bl_max < 1) g_bl_max = 11;
    g_bl_level = read_int(BACKLIGHT_PATH, g_bl_max);
    if (g_bl_level < 3) {
        /* 0/1/2 可能是上次锁屏残留的极暗档(或异常退出):恢复默认亮度,否则一启动屏就暗得看不见 */
        g_bl_level = g_bl_max;
        write_sys(BACKLIGHT_PATH, g_bl_level);
    }
    if (g_bl_level > g_bl_max) g_bl_level = g_bl_max;
    write_sys(BACKLIGHT_PWR_PATH, 0);    /* 上次锁屏被强杀会留 bl_power=4(背光电源关着),启动时拉回 0 */

    if (TTF_Init() != 0)
        fprintf(stderr, "TTF_Init: %s\n", TTF_GetError());
    env = getenv("MU_FONT");
    if (!env || !*env)
        env = "/usr/share/fonts/droid/DroidSansFallback.ttf";
    {
        const char *fp = env;
        g_font = TTF_OpenFont(fp, g_font_h);
        if (!g_font) {
            fp = "/usr/share/fonts/droid/DroidSansFallbackFull.ttf";
            g_font = TTF_OpenFont(fp, g_font_h);
        }
        if (!g_font)
            fprintf(stderr, "[rgn] no CJK font loaded\n");
        else {
            snprintf(g_font_path, sizeof(g_font_path), "%s", fp);
            fprintf(stderr, "[rgn] font ok (%s, %dpx, height=%d)\n", g_font_path, g_font_h, TTF_FontHeight(g_font));
            g_font_big = TTF_OpenFont(g_font_path, g_lyric_px);   /* 全屏歌词大字号 */
            if (g_font_big)
                fprintf(stderr, "[rgn] big font ok (%dpx, height=%d)\n", g_lyric_px, TTF_FontHeight(g_font_big));
        }
    }
    return 0;
}

int rgn_font_height(void)
{
    if (g_font) {
        int h = TTF_FontHeight(g_font);
        if (h > 0)
            return h;
    }
    return 16;
}

void rgn_video_quit(void)
{
    if (g_font_big)
        TTF_CloseFont(g_font_big);
    g_font_big = NULL;
    if (g_font)
        TTF_CloseFont(g_font);
    g_font = NULL;
    TTF_Quit();
    SDL_Quit();
}

void *lcd_get_active_buffer(void) { return g_fb; }
void *lcd_get_inactive_buffer(void) { return g_fb; }

/* 调试钩子:收到 SIGUSR1 就把当前帧缓冲存成 BMP。
 * 机器自带的 fbgrab 只能抓“正在显示的那一页”,而 SDL 双缓冲会翻页,
 * 抓回来常常是菜单旧画面;自己存才靠得住。
 * 路径由 MU_DUMP 指定,默认 /tmp/mumu_dump.bmp。 */
static void dump_framebuffer(int sig)
{
    const char *path = getenv("MU_DUMP");
    (void)sig;
    if (!path || !*path)
        path = "/tmp/mumu_dump.bmp";
    if (g_screen)
        SDL_SaveBMP(g_screen, path);
}

void rgn_enable_dump_signal(void)
{
    signal(SIGUSR1, dump_framebuffer);
}

void lcd_swap(void)
{
    static long swaps = 0;
    static long dump_at = -1;
    static int dumped = 0;

    if (dump_at < 0) {
        const char *e = getenv("MU_DUMP_FRAMES");
        dump_at = (e && *e) ? atol(e) : 0;
        /* 卡上放个开关文件就自动存图:开发时 adb touch 一下就行,
         * 不用环境变量(gmenu2x 启动 opk 时没法给我们设 env)。 */
        if (dump_at == 0 && access("/mnt/mumu_dump_on", F_OK) == 0)
            dump_at = 12;
    }
    if (g_screen) {
        SDL_Flip(g_screen);
        swaps++;
        if (!dumped && dump_at > 0 && swaps >= dump_at) {
            const char *p = getenv("MU_DUMP");
            dumped = 1;
            if (!p || !*p)
                p = access("/mnt/mumu_dump_on", F_OK) == 0 ? "/mnt/mumu_dump.bmp"
                                                            : "/tmp/mumu_dump.bmp";
            fprintf(stderr, "[rgn] dump after %ld swaps -> %s\n", swaps, p);
            SDL_SaveBMP(g_screen, p);
        }
    }
}

void lcd_wait_for_vblank(void)
{
    /* fbcon 下 SDL_Flip 已经等过同步;这里留 6ms 避免空转烧 CPU */
    SDL_Delay(6);
}

void lcd_clear_buffers(void)
{
    if (g_fb)
        memset(g_fb, 0, (size_t)RGN_W * RGN_H * sizeof(Uint16));
}

/* 关屏幕(锁屏):
 *   1) 把帧缓冲内容刷成全黑并 Flip 上去 —— 这台屏单靠背光 0 立时只有余辉、看起来像“只是变暗”;
 *      画面全黑后即使背光还有一点漏光,看上去也是全黑;
 *   2) brightness=0(DT levels[0]=0 → PWM 占空比 0) + bl_power=4(背光电源关)。
 * ⚠ 不要用 /sys/class/graphics/fb0/blank:fb_st7789v 驱动 blank 后 unblank 不回(永久黑屏到重启)。
 * ⚠ 不能把 g_bl_level 清零——之前就是这一步把保存的亮度扬了,唤醒时只恢复成 1 档(最暗)。 */
void lcd_backlight_off(void)
{
    write_sys(BACKLIGHT_PATH, 0);
    write_sys(BACKLIGHT_PWR_PATH, 4);
    if (g_fb) {
        memset(g_fb, 0, (size_t)RGN_W * RGN_H * sizeof(Uint16));
        if (g_screen)
            SDL_Flip(g_screen);     /* 把全黑页翻到屏幕上 */
    }
}

void lcd_backlight_on(void)
{
    write_sys(BACKLIGHT_PWR_PATH, 0);
    write_sys(BACKLIGHT_PATH, g_bl_level);
    /* 画面由调用方重置重画(播放页 recompose / 列表 dirty=true) */
}

/* 设置用户亮度:限制 1..max;0 不发(get 到的档位最低 1,滑块拉到最低也只是最暗不会全黑回不来) */
void odroid_display_set_backlight(odroid_display_backlight_t level)
{
    int lv = (int)level;
    if (lv < 1) lv = 1;
    if (lv > g_bl_max) lv = g_bl_max;
    g_bl_level = lv;
    write_sys(BACKLIGHT_PWR_PATH, 0);
    write_sys(BACKLIGHT_PATH, lv);
}

odroid_display_backlight_t odroid_display_get_backlight(void) { return (odroid_display_backlight_t)g_bl_level; }
uint8_t odroid_display_get_backlight_raw(void) { return (uint8_t)g_bl_level; }

/* ------------------------------------------------------------------ 文字 --- */

static Uint16 rgb888_to_565(int r, int g, int b)
{
    return (Uint16)(((r >> 3) << 11) | ((g >> 2) << 5) | (b >> 3));
}

static void unpack565(Uint16 c, int *r, int *g, int *b)
{
    *r = (c >> 11) & 31;
    *g = (c >> 5) & 63;
    *b = c & 31;
}

/* 把 SDL_ttf 渲染出的 32bit 表面按 alpha 混进帧缓冲;超出 width 的列裁掉。 */
static void blit_glyphs(int x, int y, SDL_Surface *s, int maxw, Uint16 bg, int transparent)
{
    int w = s->w, h = s->h;
    Uint8 *src = (Uint8 *)s->pixels;
    int pitch = s->pitch;

    if (x + w > maxw)
        w = maxw - x;
    if (w <= 0)
        return;

    for (int j = 0; j < h; j++) {
        int yy = y + j;
        if (yy < 0 || yy >= RGN_H)
            continue;
        Uint8 *row = src + (size_t)j * pitch;
        Uint16 *dst = g_fb + (size_t)yy * RGN_W;
        for (int i = 0; i < w; i++) {
            int xx = x + i;
            if (xx < 0 || xx >= RGN_W)
                continue;
            Uint8 a = row[i * 4 + 3];
            if (a == 0) {
                if (!transparent)
                    dst[xx] = bg;
                continue;
            }
            int fr, fg, fb;
            unpack565(rgb888_to_565(row[i * 4 + 2], row[i * 4 + 1], row[i * 4 + 0]), &fr, &fg, &fb);
            if (a == 255) {
                dst[xx] = rgb888_to_565(fr * 8, fg * 4, fb * 8);
            } else {
                int dr, dg, db;
                unpack565(dst[xx], &dr, &dg, &db);
                dst[xx] = rgb888_to_565(
                    (dr * 8 * (255 - a) + fr * 8 * a) / 255,
                    (dg * 4 * (255 - a) + fg * 4 * a) / 255,
                    (db * 8 * (255 - a) + fb * 8 * a) / 255);
            }
        }
    }
}

static SDL_Color to_sdlcolor(Uint16 c)
{
    int r, g, b;
    unpack565(c, &r, &g, &b);
    return (SDL_Color){ (Uint8)(r * 8), (Uint8)(g * 4), (Uint8)(b * 8), 255 };
}

static int font_width(TTF_Font *font, const char *text)
{
    int w = 0;
    if (!font || !text)
        return (int)strlen(text ? text : "") * 7;
    if (TTF_SizeUTF8(font, text, &w, NULL) != 0)
        return 0;
    return w;
}

int i18n_get_text_width(const char *text) { return font_width(g_font, text); }
int rgn_big_text_width(const char *text) { return font_width(g_font_big ? g_font_big : g_font, text); }

int rgn_big_font_height(void)
{
    TTF_Font *f = g_font_big ? g_font_big : g_font;
    if (f) {
        int h = TTF_FontHeight(f);
        if (h > 0)
            return h;
    }
    return 22;
}

/* 切全屏歌词字号:0 小(14px) / 1 默认(16px) / 2 大(20px) */
void rgn_set_lyric_size(int idx)
{
    static const int px[3] = { 14, 16, 20 };
    if (idx < 0 || idx > 2) idx = 1;
    if (!g_font_path[0]) return;
    if (g_font_big && g_lyric_px == px[idx]) return;
    if (g_font_big) { TTF_CloseFont(g_font_big); g_font_big = NULL; }
    g_lyric_px = px[idx];
    g_font_big = TTF_OpenFont(g_font_path, g_lyric_px);
}

/* 用指定字体画一行。width 是“可用宽度”(同 i18n_draw_text_line 语义)。 */
static int draw_line_font(TTF_Font *font, uint16_t x_pos, uint16_t y_pos, uint16_t width,
                          const char *text, uint16_t color, uint16_t color_bg,
                          char transparent)
{
    SDL_Surface *s;
    int used;

    if (!font || !g_fb || !text || !*text)
        return 0;

    /* 先按可用宽度截断,避免画到屏幕外(SDL_ttf 没有原生 maxwidth)。
     * ⚠ 只能往自己的 cut[] 里拷,绝不能改 text 本体——调用方传的往往是
     * 字符串常量(在只读段),写它会 SIGSEGV(实测就是这样崩的)。 */
    used = font_width(font, text);
    if (used > (int)width && width > 16) {
        char cut[512];
        int n = 0;
        const char *p = text;
        cut[0] = '\0';
        while (*p) {
            int step = 1;
            unsigned char ch = (unsigned char)*p;
            if (ch >= 0xF0) step = 4;
            else if (ch >= 0xE0) step = 3;
            else if (ch >= 0xC0) step = 2;
            if (n + step + 3 > (int)sizeof(cut))
                break;
            memcpy(cut + n, p, step);
            cut[n + step] = '\0';
            if (font_width(font, cut) > (int)width - 12) {
                cut[n] = '\0';
                break;
            }
            n += step;
            p += step;
        }
        if (n > 0) {
            cut[n] = '.'; cut[n + 1] = '.'; cut[n + 2] = '\0';
        }
        s = TTF_RenderUTF8_Blended(font, cut, to_sdlcolor(color));
    } else {
        s = TTF_RenderUTF8_Blended(font, text, to_sdlcolor(color));
    }
    if (!s)
        return 0;
    /* ⚠ blit_glyphs 的 maxw 是“屏幕绝对右边界”，而调用方传进来的 width 是“可用宽度”
     * （ui_text(x, y, w, ...) 全是这个语义）。以前直接传 width → 右边界实际落在 x=width，
     * 文字在 x>width 的位置起始时整段被裁掉（体积提示、歌词、顶栏时间全看不见；标题被截成半字）。 */
    blit_glyphs(x_pos, y_pos, s, (int)x_pos + (width ? width : RGN_W), color_bg, transparent);
    used = s->w;
    SDL_FreeSurface(s);
    return used;
}

int i18n_draw_text_line(uint16_t x_pos, uint16_t y_pos, uint16_t width,
                        const char *text, uint16_t color, uint16_t color_bg,
                        char transparent)
{
    return draw_line_font(g_font, x_pos, y_pos, width, text, color, color_bg, transparent);
}

int rgn_draw_text_big(uint16_t x_pos, uint16_t y_pos, uint16_t width,
                      const char *text, uint16_t color, char transparent)
{
    return draw_line_font(g_font_big ? g_font_big : g_font, x_pos, y_pos, width,
                          text, color, 0, transparent);
}

/* ------------------------------------------------------------------ 输入 --- */

/* 实测(2026-12-26):按键是键盘矩阵(fkgpiod 映射:FN→K START→S MENU→Q …)。
 * 上=U 下=D 左=L 右=R A=A B=B X=Y键 Y=X键 L=M R=N SELECT(FN)=K START=S。
 * ⚠ MENU(Q) 就是机身上的物理电源键(用户 2026-12-26 确认:按它目前弹的是选项菜单)
 *   → 映射成 ODROID_INPUT_POWER(锁屏/亮屏);选项菜单改到 START(S)。
 * 见 Dev/notes/device-rgnano.md 第 8.3 节与第 21 轮记录。 */
static int key_to_index(SDLKey sym)
{
    switch (sym) {
    case SDLK_UP:    case SDLK_u: return ODROID_INPUT_UP;
    case SDLK_DOWN:  case SDLK_d: return ODROID_INPUT_DOWN;
    case SDLK_LEFT:  case SDLK_l: return ODROID_INPUT_LEFT;
    case SDLK_RIGHT: case SDLK_r: return ODROID_INPUT_RIGHT;
    case SDLK_a:                  return ODROID_INPUT_A;
    case SDLK_b:                  return ODROID_INPUT_B;
    case SDLK_x:                  return ODROID_INPUT_X;   /* 物理 X(用户实测:按 X 以前触发的是模式→X 就是 SDLK_x) */
    case SDLK_y:                  return ODROID_INPUT_Y;
    case SDLK_m:                  return ODROID_INPUT_L;      /* 面板 L */
    case SDLK_n:                  return ODROID_INPUT_R;      /* 面板 R */
    case SDLK_k:                  return ODROID_INPUT_SELECT;
    case SDLK_s:                  return ODROID_INPUT_MENU;   /* START 键 = 选项菜单 */
    case SDLK_q:                  return ODROID_INPUT_POWER;  /* 物理电源键 = 锁屏/亮屏 */
    case SDLK_ESCAPE:             return ODROID_INPUT_POWER;
    default:                      return -1;
    }
}

/* 面板 L/R 的真实码:实测 L=KEY_M(50)、R=KEY_N(49)。上面 SDLK_m/SDLK_n 只能各归一个,
 * 所以这里再用原始 scancode 区分:直接按 evdev 码更稳,先由 main 层喂 SDL_Event。 */
void odroid_input_read_gamepad(odroid_gamepad_state_t *out_state)
{
    Uint8 *ks;
    static const struct { SDLKey sym; int idx; } tbl[] = {
        { SDLK_u, ODROID_INPUT_UP },    { SDLK_d, ODROID_INPUT_DOWN },
        { SDLK_l, ODROID_INPUT_LEFT },  { SDLK_r, ODROID_INPUT_RIGHT },
        { SDLK_a, ODROID_INPUT_A },     { SDLK_b, ODROID_INPUT_B },
        { SDLK_x, ODROID_INPUT_X },     { SDLK_y, ODROID_INPUT_Y },
        { SDLK_k, ODROID_INPUT_SELECT },{ SDLK_s, ODROID_INPUT_MENU },
        { SDLK_q, ODROID_INPUT_POWER }, { SDLK_ESCAPE, ODROID_INPUT_POWER },
    };
    int i;

    memset(out_state, 0, sizeof(*out_state));
    SDL_PumpEvents();
    ks = SDL_GetKeyState(NULL);
    if (!ks)
        return;
    for (i = 0; i < (int)(sizeof(tbl) / sizeof(tbl[0])); i++) {
        if (ks[tbl[i].sym]) {
            out_state->values[tbl[i].idx] = 1;
            out_state->bitmask |= (1u << tbl[i].idx);
        }
    }
    if (ks[SDLK_m]) { out_state->values[ODROID_INPUT_L] = 1; out_state->bitmask |= 1u << ODROID_INPUT_L; }
    if (ks[SDLK_n]) { out_state->values[ODROID_INPUT_R] = 1; out_state->bitmask |= 1u << ODROID_INPUT_R; }
}

odroid_gamepad_state_t odroid_input_read_gamepad_(void)
{
    odroid_gamepad_state_t s;
    odroid_input_read_gamepad(&s);
    return s;
}

bool odroid_input_key_is_pressed(odroid_gamepad_key_t key)
{
    odroid_gamepad_state_t s;
    odroid_input_read_gamepad(&s);
    return key < ODROID_INPUT_MAX && s.values[key] != 0;
}

odroid_battery_state_t odroid_input_read_battery(void)
{
    odroid_battery_state_t b = { 0, 0, ODROID_BATTERY_CHARGE_STATE_BATTERY_MISSING };
    char buf[32];
    FILE *f;

    b.percentage = read_int(BATT_CAP_PATH, -1);
    if (b.percentage < 0)
        return b;
    f = fopen(BATT_ST_PATH, "r");
    if (f) {
        if (fgets(buf, sizeof(buf), f)) {
            if (strstr(buf, "Charg"))
                b.state = ODROID_BATTERY_CHARGE_STATE_CHARGING;
            else if (strstr(buf, "Full"))
                b.state = ODROID_BATTERY_CHARGE_STATE_FULL;
            else
                b.state = ODROID_BATTERY_CHARGE_STATE_DISCHARGING;
        }
        fclose(f);
    } else {
        b.state = ODROID_BATTERY_CHARGE_STATE_DISCHARGING;
    }
    return b;
}

/* ------------------------------------------------------------------ 文件 --- */

typedef struct {
    rg_scandir_t *items;
    int count, cap;
} scan_list_t;

static int cmp_entry(const void *a, const void *b)
{
    const rg_scandir_t *x = a, *y = b;
    if (x->is_dir != y->is_dir)
        return y->is_dir - x->is_dir;          /* 目录在前,和 H700 版一致 */
    return strcasecmp(x->basename, y->basename);
}

static int scan_walk(const char *dir, uint32_t flags, scan_list_t *list, int depth)
{
    DIR *d = opendir(dir);
    struct dirent *de;

    if (!d)
        return 0;
    while ((de = readdir(d)) != NULL) {
        char full[RG_PATH_MAX];
        struct stat st;
        rg_scandir_t e;

        if (!strcmp(de->d_name, ".") || !strcmp(de->d_name, ".."))
            continue;
        if (de->d_name[0] == '.')
            continue;                            /* 隐藏文件一律不列 */
        if ((int)strlen(dir) + 1 + (int)strlen(de->d_name) >= (int)sizeof(full))
            continue;
        snprintf(full, sizeof(full), "%s/%s", dir, de->d_name);
        if (stat(full, &st) != 0)
            continue;

        if (S_ISDIR(st.st_mode)) {
            if (flags & RG_SCANDIR_RECURSIVE)
                scan_walk(full, flags, list, depth + 1);
            if (!(flags & RG_SCANDIR_DIRS))
                continue;
        } else if (!(flags & RG_SCANDIR_FILES)) {
            continue;
        }

        if (list->count >= list->cap) {
            int nc = list->cap ? list->cap * 2 : 128;
            rg_scandir_t *ni = realloc(list->items, (size_t)nc * sizeof(*ni));
            if (!ni)
                break;
            list->items = ni;
            list->cap = nc;
        }
        memset(&e, 0, sizeof(e));
        strncpy(e.path, full, sizeof(e.path) - 1);
        e.basename = strrchr(e.path, '/') ? strrchr(e.path, '/') + 1 : e.path;
        e.dirname = e.path;                       /* 回调里只用 basename */
        e.size = (size_t)st.st_size;
        e.mtime = st.st_mtime;
        e.is_dir = S_ISDIR(st.st_mode);
        e.is_file = !e.is_dir;
        list->items[list->count++] = e;
    }
    closedir(d);
    return list->count;
}

bool rg_storage_scandir(const char *path, rg_scandir_cb_t *callback, void *arg, uint32_t flags)
{
    scan_list_t list = { NULL, 0, 0 };
    bool ok = true;
    int i;

    if (flags & RG_SCANDIR_SORT)
        flags |= RG_SCANDIR_STAT;

    scan_walk(path, flags, &list, 0);
    if (flags & RG_SCANDIR_SORT)
        qsort(list.items, (size_t)list.count, sizeof(*list.items), cmp_entry);

    for (i = 0; i < list.count; i++) {
        /* basename 指向上一次 items[];realloc 后可能失效,每次重算 */
        char *slash = strrchr(list.items[i].path, '/');
        list.items[i].basename = slash ? slash + 1 : list.items[i].path;
        int r = callback(&list.items[i], arg);
        if (r == RG_SCANDIR_STOP)
            break;
    }
    free(list.items);
    return ok;
}

rg_stat_t rg_storage_stat(const char *path)
{
    rg_stat_t s;
    struct stat st;

    memset(&s, 0, sizeof(s));
    if (stat(path, &st) == 0) {
        s.size = (size_t)st.st_size;
        s.mtime = st.st_mtime;
        s.is_dir = S_ISDIR(st.st_mode);
        s.is_file = S_ISREG(st.st_mode);
        s.exists = true;
    }
    const char *base = strrchr(path, '/');
    s.basename = base ? base + 1 : path;
    return s;
}

bool rg_storage_exists(const char *path) { struct stat st; return path && stat(path, &st) == 0; }
bool rg_storage_mkdir(const char *dir) { return mkdir(dir, 0755) == 0 || errno == EEXIST; }
bool rg_storage_delete(const char *path) { return path && (remove(path) == 0); }
void rg_storage_init(void) { }
void rg_storage_deinit(void) { }
void rg_storage_commit(void) { sync(); }
bool rg_storage_ready(void) { return rg_storage_exists("/mnt"); }
void rg_storage_set_activity_led(bool e) { (void)e; }
bool rg_storage_get_activity_led(void) { return false; }

/* ------------------------------------------------------------------ 系统 --- */

void odroid_system_init(int app_id, int sample_rate)
{
    (void)app_id;
    (void)sample_rate;
}

void odroid_system_sleep(void) { SDL_Delay(10); }
uint32_t odroid_system_let_sleep(bool allow) { (void)allow; return 0; }

void odroid_system_switch_app(int app)
{
    /* GW 版用它跳回启动器;RG Nano 上直接退出进程,由 gmenu2x 接管 */
    (void)app;
    fprintf(stderr, "switch_app(%d) -> quit\n", app);
    exit(0);
}

/* 原先由 G&W 固件提供的几个全局量,现在自己拥有(详见 gw_core_bridge.h 的说明) */
common_emu_state_t common_emu_state;
uint32_t dma_counter = 0;
uint32_t frame_counter = 0;
uint32_t common_emu_sound_dma_marker = 0;
uint32_t audio_mute = 0;

/* ---------------------------------------------------------------- 声音 --- */
/* 真声卡输出:直接对 /dev/snd/pcmC0D0p 做 ALSA ioctl(不用 alsa-lib / tinyalsa,
 * 我们是静态 musl 进程,不能混 glibc 库;内核 uapi 头在 sysroot 的 sound/asound.h)。
 *
 * 环形缓冲的消费方(原 GW 里是 SAI DMA 中断)就是下面这个线程:
 *   - 每写一帧 = 从 ring 取 1 个 mono 采样,复制成 L/R 两声道(S16_LE / 48k);
 *   - 软件音量 0..255(g_audio_vol)乘在采样上;
 *   - play=0 时只写静音、不消耗 ring、也不推进播放位置(与 GW 的 ISR 语义一致);
 *   - 声卡打不开时退回“按真实时间消费 ring”的静音模式,保证 audio_pump 不会死等。 */

static int16_t *g_ring;
static int g_ring_size;
static volatile uint16_t *g_head, *g_tail;
static volatile int g_audio_on, g_audio_play;
static int g_sys_vol = 85;                      /* 系统音量 0..255(common_emu_sound_get_volume 返回值) */
static int g_vol_level = 3;                     /* 系统音量档位 0..ODROID_AUDIO_VOLUME_MAX(默认 3 = 33%) */
static int g_audio_vol = 85;                    /* 输出增益 0..255(pcm_audio_set 传的;0 表示本帧静音) */
static volatile uint32_t g_audio_pos;
static pthread_t g_audio_th;
static int g_audio_thread_started;
static int g_pcm_fd = -1;

/* 声卡选择:插 USB-C 耳机(USB 声卡)时内核多出 card1,原厂 /usr/local/sbin/audio
 * 守护也是看 /proc/asound/card1 来认耳机的(并把 /mnt/Anbernic/.asoundrc 指过去)。
 * 我们不走 alsa-lib,只能自己挑,而且必须支持热插拔:
 *   - USB 声卡 = sysfs 设备路径带 /usb 的卡(或 /proc/asound/cardN/usbid 存在),
 *     不写死 card1;播放节点也从 /dev/snd 里按 pcmC<N>D<d>p 找,不写死 D0;
 *   - 没插耳机时用内置 codec(card0 的 pcmC0D0p);
 *   - 音频线程每 300ms 复查一次:USB 声卡出现/消失/换设备 → 关旧节点重开。
 * 2026-12-26:用户报 CX31993+97220 小尾巴“开机后再插上还是喇叭出声”,根因是旧实现
 * 只在第一次打开声卡时挑一次,之后一直写 card0,热插拔后当然不会切。 */
#define PCM_DEV_BUILTIN "/dev/snd/pcmC0D0p"
#define PCM_RATE    48000
#define PCM_PERIOD  1024                         /* 每块帧数(21.3ms) */
#define PCM_PERIODS 4                            /* buffer = 4 个 period */

/* 输出 PCM 格式:先试 S16_LE,不行再用 S32_LE / S24_3LE / S24_LE ——
 * 有些 USB 声卡只挂 24/32bit 格式,写死 S16_LE 会 hw_params 失败打不开。 */
enum { PCM_FMT_S16 = 0, PCM_FMT_S32, PCM_FMT_S24_3, PCM_FMT_S24 };
static int g_out_fmt = PCM_FMT_S16;
static int g_out_ch = 2;

static struct snd_mask *hw_mask(struct snd_pcm_hw_params *p, int c)
{ return &p->masks[c - SNDRV_PCM_HW_PARAM_FIRST_MASK]; }
static struct snd_interval *hw_ival(struct snd_pcm_hw_params *p, int c)
{ return &p->intervals[c - SNDRV_PCM_HW_PARAM_FIRST_INTERVAL]; }
static void m_any(struct snd_mask *m) { memset(m, 0xff, sizeof(*m)); }
static void m_set(struct snd_mask *m, unsigned v)
{ memset(m, 0, sizeof(*m)); m->bits[v / 32] |= 1u << (v % 32); }
static int m_has(const struct snd_mask *m, unsigned v)
{ return (m->bits[v / 32] >> (v % 32)) & 1u; }
static void i_any(struct snd_interval *i)
{ i->min = 0; i->max = ~0u; i->openmin = i->openmax = i->integer = i->empty = 0; }
static void i_set(struct snd_interval *i, unsigned v)
{ i->min = i->max = v; i->openmin = i->openmax = 0; i->integer = 1; i->empty = 0; }
static int i_has(const struct snd_interval *i, unsigned v)
{ return !i->empty && v >= i->min && v <= i->max &&
         !(v == i->min && i->openmin) && !(v == i->max && i->openmax); }

static int read_text(const char *path, char *buf, int n)
{
    int f = open(path, O_RDONLY | O_CLOEXEC), len;
    if (f < 0) return -1;
    len = read(f, buf, n - 1);
    close(f);
    if (len < 0) len = 0;
    buf[len] = 0;
    return len;
}

static int card_is_usb(int card)
{
    char p[96], link[256];
    ssize_t l;
    snprintf(p, sizeof p, "/proc/asound/card%d/usbid", card);
    if (access(p, F_OK) == 0) return 1;
    snprintf(p, sizeof p, "/sys/class/sound/card%d/device", card);
    l = readlink(p, link, sizeof link - 1);
    if (l > 0) { link[l] = 0; if (strstr(link, "/usb")) return 1; }
    return 0;
}

/* 在 /dev/snd 里找属于 card 的播放节点(pcmC<card>D<d>p),返回最小设备号那个 */
static int find_card_playback(int card, char *out, size_t outsz)
{
    DIR *d = opendir("/dev/snd");
    struct dirent *e;
    int best = -1;
    char bestname[64] = "";
    if (!d) return 0;
    while ((e = readdir(d)) != NULL) {
        int c, dev;
        char dir;
        if (sscanf(e->d_name, "pcmC%dD%d%c", &c, &dev, &dir) != 3 || dir != 'p') continue;
        if (c != card) continue;
        if (best < 0 || dev < best) {
            best = dev;
            snprintf(bestname, sizeof bestname, "/dev/snd/%s", e->d_name);
        }
    }
    closedir(d);
    if (best < 0) return 0;
    snprintf(out, outsz, "%s", bestname);
    return 1;
}

/* 找当前插着的 USB 声卡播放节点;key 判断“是不是换了张卡”(cardN:usbid) */
static int find_usb_playback(char *out, size_t outsz, char *key, size_t keysz)
{
    int n;
    for (n = 0; n < 8; n++) {
        char p[96], id[40] = "?", dev[64];
        if (!card_is_usb(n)) continue;
        if (!find_card_playback(n, dev, sizeof dev)) continue;
        snprintf(p, sizeof p, "/proc/asound/card%d/usbid", n);
        if (read_text(p, id, sizeof id) <= 0) {
            char v[16] = "", w[16] = "";
            snprintf(p, sizeof p, "/sys/class/sound/card%d/device/../idVendor", n);
            read_text(p, v, sizeof v);
            snprintf(p, sizeof p, "/sys/class/sound/card%d/device/../idProduct", n);
            read_text(p, w, sizeof w);
            snprintf(id, sizeof id, "%s:%s", v, w);
        }
        {
            int i = (int)strlen(id);
            while (i > 0 && (id[i - 1] == '\n' || id[i - 1] == '\r' || id[i - 1] == ' ')) id[--i] = 0;
        }
        snprintf(out, outsz, "%s", dev);
        snprintf(key, keysz, "card%d:%s", n, id);
        return 1;
    }
    return 0;
}

/* 诊断快照(只在启动/声卡变化/打开失败时写,不按帧刷盘):
 * 卡列表、extcon/UDC 角色状态、USB 声卡支持的格式(stream0)、/dev/snd、dmesg 尾部。
 * 用途:热插拔没反应时能分清是“内核没枚举出 USB 声卡”还是“应用没切过去”。 */
static void diag_dump_file(FILE *f, const char *path)
{
    char buf[1024];
    int fd = open(path, O_RDONLY | O_CLOEXEC), n;
    if (fd < 0) return;
    n = read(fd, buf, sizeof buf - 1);
    close(fd);
    if (n <= 0) return;
    buf[n] = 0;
    fprintf(f, "-- %s --\n%s%s", path, buf, (buf[n - 1] == '\n') ? "" : "\n");
}

static void audio_diag(const char *why)
{
    FILE *f = fopen("/mnt/mumu_audio_diag.log", "a");
    DIR *d;
    struct dirent *e;
    char p[96];
    int n, rc;

    if (!f) return;
    fprintf(f, "=== %s (tick=%u) ===\n", why, (unsigned)HAL_GetTick());
    diag_dump_file(f, "/proc/asound/cards");
    diag_dump_file(f, "/sys/class/extcon/extcon0/state");
    diag_dump_file(f, "/sys/class/udc/musb-hdrc.1.auto/state");
    for (n = 0; n < 8; n++) {
        snprintf(p, sizeof p, "/proc/asound/card%d/stream0", n);
        if (access(p, F_OK) == 0) diag_dump_file(f, p);
    }
    fprintf(f, "-- /dev/snd --\n");
    d = opendir("/dev/snd");
    if (d) {
        while ((e = readdir(d)) != NULL) {
            if (e->d_name[0] == '.') continue;
            fprintf(f, "%s\n", e->d_name);
        }
        closedir(d);
    }
    fflush(f);
    fclose(f);
    rc = system("/bin/dmesg | /usr/bin/tail -n 60 >> /mnt/mumu_audio_diag.log");
    (void)rc;
}

static int pcm_open_dev(const char *dev)
{
    int fd, c, err, fmt, bits, ch;
    const char *fname;
    struct snd_pcm_hw_params hp, q;
    struct snd_pcm_sw_params sp;

    fd = open(dev, O_RDWR | O_CLOEXEC);
    if (fd < 0) {
        rgn_trace("alsa open failed dev=%s errno=%d", dev, errno);
        return -1;
    }

    /* 第一遍:全 any 的 HW_REFINE 让内核填回“这台声卡实际支持的格式/声道/采样率” */
    memset(&q, 0, sizeof q);
    for (c = SNDRV_PCM_HW_PARAM_FIRST_MASK; c <= SNDRV_PCM_HW_PARAM_LAST_MASK; c++)
        m_any(hw_mask(&q, c));
    for (c = SNDRV_PCM_HW_PARAM_FIRST_INTERVAL; c <= SNDRV_PCM_HW_PARAM_LAST_INTERVAL; c++)
        i_any(hw_ival(&q, c));
    q.rmask = ~0u;
    ioctl(fd, SNDRV_PCM_IOCTL_HW_REFINE, &q);

    {
        struct snd_mask *fm = hw_mask(&q, SNDRV_PCM_HW_PARAM_FORMAT);
        if (m_has(fm, SNDRV_PCM_FORMAT_S16_LE))            { fmt = PCM_FMT_S16;   bits = 16; fname = "S16_LE"; }
        else if (m_has(fm, SNDRV_PCM_FORMAT_S32_LE))       { fmt = PCM_FMT_S32;   bits = 32; fname = "S32_LE"; }
        else if (m_has(fm, SNDRV_PCM_FORMAT_S24_3LE))      { fmt = PCM_FMT_S24_3; bits = 24; fname = "S24_3LE"; }
        else if (m_has(fm, SNDRV_PCM_FORMAT_S24_LE))       { fmt = PCM_FMT_S24;   bits = 24; fname = "S24_LE"; }
        else {
            rgn_trace("alsa no usable format dev=%s", dev);
            close(fd);
            return -1;
        }
    }
    {
        struct snd_interval *ci = hw_ival(&q, SNDRV_PCM_HW_PARAM_CHANNELS);
        struct snd_interval *ri = hw_ival(&q, SNDRV_PCM_HW_PARAM_RATE);
        ch = i_has(ci, 2) ? 2 : (i_has(ci, 1) ? 1 : 2);
        if (!i_has(ri, PCM_RATE))
            rgn_trace("alsa rate %d unsupported dev=%s (range %u..%u)", PCM_RATE, dev, ri->min, ri->max);
    }

    memset(&hp, 0, sizeof hp);
    for (c = SNDRV_PCM_HW_PARAM_FIRST_MASK; c <= SNDRV_PCM_HW_PARAM_LAST_MASK; c++)
        m_any(hw_mask(&hp, c));
    for (c = SNDRV_PCM_HW_PARAM_FIRST_INTERVAL; c <= SNDRV_PCM_HW_PARAM_LAST_INTERVAL; c++)
        i_any(hw_ival(&hp, c));
    hp.rmask = ~0u;
    ioctl(fd, SNDRV_PCM_IOCTL_HW_REFINE, &hp);

    m_set(hw_mask(&hp, SNDRV_PCM_HW_PARAM_ACCESS), SNDRV_PCM_ACCESS_RW_INTERLEAVED);
    m_set(hw_mask(&hp, SNDRV_PCM_HW_PARAM_FORMAT),
          fmt == PCM_FMT_S16 ? SNDRV_PCM_FORMAT_S16_LE :
          fmt == PCM_FMT_S32 ? SNDRV_PCM_FORMAT_S32_LE :
          fmt == PCM_FMT_S24_3 ? SNDRV_PCM_FORMAT_S24_3LE : SNDRV_PCM_FORMAT_S24_LE);
    m_set(hw_mask(&hp, SNDRV_PCM_HW_PARAM_SUBFORMAT), SNDRV_PCM_SUBFORMAT_STD);
    i_set(hw_ival(&hp, SNDRV_PCM_HW_PARAM_SAMPLE_BITS), bits);
    i_set(hw_ival(&hp, SNDRV_PCM_HW_PARAM_CHANNELS), ch);
    i_set(hw_ival(&hp, SNDRV_PCM_HW_PARAM_RATE), PCM_RATE);
    i_set(hw_ival(&hp, SNDRV_PCM_HW_PARAM_PERIOD_SIZE), PCM_PERIOD);
    i_set(hw_ival(&hp, SNDRV_PCM_HW_PARAM_PERIODS), PCM_PERIODS);
    i_set(hw_ival(&hp, SNDRV_PCM_HW_PARAM_BUFFER_SIZE), PCM_PERIOD * PCM_PERIODS);
    hp.rmask = ~0u;
    err = ioctl(fd, SNDRV_PCM_IOCTL_HW_PARAMS, &hp);
    if (err < 0) {
        rgn_trace("alsa hw_params failed dev=%s errno=%d (%dch %dHz %s)", dev, errno, ch, PCM_RATE, fname);
        close(fd);
        return -1;
    }

    memset(&sp, 0, sizeof sp);
    sp.tstamp_mode = SNDRV_PCM_TSTAMP_NONE;
    sp.period_step = 1;
    sp.avail_min = PCM_PERIOD;
    sp.start_threshold = PCM_PERIOD;
    sp.stop_threshold = PCM_PERIOD * PCM_PERIODS;
    sp.silence_threshold = PCM_PERIOD * PCM_PERIODS;
    sp.silence_size = 0;
    ioctl(fd, SNDRV_PCM_IOCTL_SW_PARAMS, &sp);
    ioctl(fd, SNDRV_PCM_IOCTL_PREPARE, 0);

    g_out_fmt = fmt;
    g_out_ch = ch;
    rgn_trace("alsa pcm open ok dev=%s (%dch %dHz %s, period=%d x%d)", dev, ch, PCM_RATE, fname, PCM_PERIOD, PCM_PERIODS);
    return fd;
}

/* ---- 热插拔:每 300ms 复查声卡,USB 声卡出现/消失/换卡就切输出 ---- */
static char g_pcm_dev[64];        /* 当前打开(或最近一次打开)的节点 */
static char g_usb_dev[64];        /* 当前 USB 声卡播放节点(空 = 没插) */
static char g_usb_key[64];        /* USB 声卡身份(cardN:usbid);换卡时变 */
static int  g_usb_fail;           /* 这张 USB 卡开过但失败 → 先留在内置,等它被拔插再试 */
static uint32_t g_pcm_poll_t;

static void pcm_switch_to(const char *want, const char *why)
{
    int fd;
    if (g_pcm_fd >= 0) { close(g_pcm_fd); g_pcm_fd = -1; }
    rgn_trace("audio dev switch: %s -> %s (%s)", g_pcm_dev[0] ? g_pcm_dev : "(none)", want, why);
    fd = pcm_open_dev(want);
    if (fd < 0) { g_pcm_dev[0] = 0; return; }
    g_pcm_fd = fd;
    snprintf(g_pcm_dev, sizeof g_pcm_dev, "%s", want);
}

static void pcm_poll(void)
{
    char usb[64] = "", key[64] = "";
    int have = find_usb_playback(usb, sizeof usb, key, sizeof key);
    static int diag_init;

    if (!diag_init) {
        diag_init = 1;
        audio_diag("audio-init");
        rgn_trace("audio init: usb=%d dev=%s", have, have ? usb : "(none)");
    }

    if (have) {
        if (strcmp(key, g_usb_key) != 0) {
            int had = g_usb_key[0] != 0;
            snprintf(g_usb_key, sizeof g_usb_key, "%s", key);
            snprintf(g_usb_dev, sizeof g_usb_dev, "%s", usb);
            g_usb_fail = 0;
            rgn_trace("audio hotplug: usb %s key=%s dev=%s", had ? "changed" : "added", key, usb);
            audio_diag(had ? "usb-changed" : "usb-added");
        }
    } else if (g_usb_key[0]) {
        g_usb_key[0] = 0; g_usb_dev[0] = 0; g_usb_fail = 0;
        rgn_trace("audio hotplug: usb removed -> builtin");
        audio_diag("usb-removed");
    }

    if (g_usb_dev[0] && !g_usb_fail) {
        if (strcmp(g_pcm_dev, g_usb_dev) != 0 || g_pcm_fd < 0)
            pcm_switch_to(g_usb_dev, "usb");
        if (g_pcm_fd < 0) {
            g_usb_fail = 1;
            rgn_trace("audio: usb dev %s unusable, fallback to builtin", g_usb_dev);
            audio_diag("usb-open-failed");
        }
        if (!g_usb_fail) return;
    }
    if (strcmp(g_pcm_dev, PCM_DEV_BUILTIN) != 0 || g_pcm_fd < 0)
        pcm_switch_to(PCM_DEV_BUILTIN, "builtin");
}

/* 把 ring 里 1 个 mono int16 帧复制成 ch 声道并按 fmt 打包 */
static void pcm_pack(uint8_t *out, int frames, int ch, int fmt, int vol, int play)
{
    int i, c2;
    int bps = (fmt == PCM_FMT_S16) ? 2 : (fmt == PCM_FMT_S24_3) ? 3 : 4;

    for (i = 0; i < frames; i++) {
        int16_t s = 0;
        if (play) {
            uint16_t h = *g_head, t = *g_tail;
            if (h != t) {
                s = g_ring[t];
                t = (uint16_t)((t + 1) % g_ring_size);
                *g_tail = t;
                g_audio_pos++;
                dma_counter++;
            }
        }
        s = (int16_t)((int)s * vol / 255);
        for (c2 = 0; c2 < ch; c2++) {
            uint8_t *p = out + (i * ch + c2) * bps;
            switch (fmt) {
            case PCM_FMT_S16:
                p[0] = (uint8_t)((uint16_t)s & 0xff);
                p[1] = (uint8_t)((uint16_t)s >> 8);
                break;
            case PCM_FMT_S24_3:
                p[0] = 0;
                p[1] = (uint8_t)((uint16_t)s & 0xff);
                p[2] = (uint8_t)((uint16_t)s >> 8);
                break;
            case PCM_FMT_S24: {
                uint32_t v = ((uint32_t)(uint16_t)s) << 8;
                p[0] = (uint8_t)v; p[1] = (uint8_t)(v >> 8); p[2] = (uint8_t)(v >> 16); p[3] = (uint8_t)(v >> 24);
                break;
            }
            default: {
                uint32_t v = ((uint32_t)(uint16_t)s) << 16;
                p[0] = (uint8_t)v; p[1] = (uint8_t)(v >> 8); p[2] = (uint8_t)(v >> 16); p[3] = (uint8_t)(v >> 24);
                break;
            }
            }
        }
    }
}

static void *audio_thread(void *arg)
{
    static uint8_t buf[PCM_PERIOD * 2 * 4];      /* 最多 2ch × 4 字节/采样 */

    (void)arg;
    for (;;) {
        int vol, play;

        if (!g_audio_on || !g_ring) {
            usleep(15000);
            continue;
        }
        /* 热插拔:每 300ms 复查一次;声卡打不开时也立刻重查 */
        if ((int32_t)(HAL_GetTick() - g_pcm_poll_t) >= 0 || g_pcm_fd < 0) {
            g_pcm_poll_t = HAL_GetTick() + 300;
            pcm_poll();
        }

        if (g_pcm_fd < 0) {
            /* 没声卡:按真实时间把 ring 抽走(静音),否则 audio_pump 会死等 */
            int produced = 0;
            while (produced < PCM_PERIOD) {
                uint16_t h = *g_head, t = *g_tail;
                if (h == t) break;
                if (g_audio_play) g_audio_pos++;
                t = (uint16_t)((t + 1) % g_ring_size);
                if (g_tail) *g_tail = t;
                dma_counter++;
                produced++;
            }
            usleep(21000);
            continue;
        }

        vol = g_audio_vol;
        play = g_audio_play;
        pcm_pack(buf, PCM_PERIOD, g_out_ch, g_out_fmt, vol, play);

        {
            struct snd_xferi xf;
            xf.buf = buf;
            xf.frames = PCM_PERIOD;
            xf.result = 0;
            if (ioctl(g_pcm_fd, SNDRV_PCM_IOCTL_WRITEI_FRAMES, &xf) < 0) {
                if (errno == EPIPE || errno == ESTRPIPE) {
                    ioctl(g_pcm_fd, SNDRV_PCM_IOCTL_PREPARE, 0);
                } else if (errno != EINTR) {
                    rgn_trace("alsa write failed errno=%d, reopen", errno);
                    close(g_pcm_fd);
                    g_pcm_fd = -1;
                    usleep(100000);
                }
            }
        }
    }
    return NULL;
}

void pcm_attach(int16_t *ring, int size, volatile uint16_t *head, volatile uint16_t *tail)
{
    g_ring = ring;
    g_ring_size = size > 0 ? size : 1;
    g_head = head;
    g_tail = tail;
    if (!g_audio_thread_started) {
        if (pthread_create(&g_audio_th, NULL, audio_thread, NULL) == 0)
            g_audio_thread_started = 1;
    }
}

void pcm_audio_enable(int on) { g_audio_on = on; }
void pcm_audio_set(int vol, int play)
{
    if (vol >= 0)
        g_audio_vol = vol > 255 ? 255 : vol;
    g_audio_play = play;
}
void pcm_audio_setpos(uint32_t samples) { g_audio_pos = samples; }
uint32_t pcm_audio_pos(void) { return g_audio_pos; }

uint16_t audio_get_buffer_length(void) { return AUDIO_BUFFER_LENGTH; }
uint16_t audio_get_buffer_full_length(void) { return AUDIO_BUFFER_LENGTH * 2; }
uint16_t audio_get_buffer_size(void) { return AUDIO_BUFFER_LENGTH * 2 * sizeof(int16_t); }
int16_t *audio_get_active_buffer(void) { return NULL; }
int16_t *audio_get_inactive_buffer(void) { return NULL; }
void audio_clear_active_buffer(void) { }
void audio_clear_inactive_buffer(void) { }
void audio_clear_buffers(void) { }
void audio_set_buffer_length(uint16_t l) { (void)l; }
void audio_start_playing(uint16_t length) { (void)length; g_audio_on = 1; g_audio_play = 1; }
void audio_start_playing_full_length(uint16_t length) { (void)length; g_audio_on = 1; g_audio_play = 1; }
void audio_stop_playing(void) { g_audio_on = 0; g_audio_play = 0; }

/* 系统音量:档位(0..9)是唯一真值,0..255 只是它的换算结果。
 * 以前把 g_audio_vol 当两用(档位往返换算 + 静音),踩了两个坑:
 * 1) pcm_audio_set(0,0) 静音会把 g_audio_vol 清 0 → common_emu_sound_get_volume()
 *    也变 0 → playback_feed 每帧又把它写回 0:切歌/拖动进度后永远没声音,要调一次音量才活过来。
 * 2) odroid_audio_volume_get() 用 g_audio_vol*9/255 反算档位,整数截断(28*9/255=0),
 *    档位永远卡在 1 档,音量怎么按都差不多。
 * 现在:档位存 g_vol_level,系统音量存 g_sys_vol,pcm_audio_set 的 g_audio_vol 只管输出增益。 */
int odroid_audio_volume_get(void) { return g_vol_level; }
void odroid_audio_volume_set(int level)
{
    if (level < ODROID_AUDIO_VOLUME_MIN)
        level = ODROID_AUDIO_VOLUME_MIN;
    if (level > ODROID_AUDIO_VOLUME_MAX)
        level = ODROID_AUDIO_VOLUME_MAX;
    g_vol_level = level;
    g_sys_vol = (level * 255 + ODROID_AUDIO_VOLUME_MAX / 2) / ODROID_AUDIO_VOLUME_MAX;
}

uint8_t common_emu_sound_get_volume(void) { return (uint8_t)g_sys_vol; }
void common_emu_sound_sync(bool use_nops) { (void)use_nops; SDL_Delay(4); }
void common_emu_sound_sync_reset(void) { }
uint32_t common_emu_sound_underflow = 0;
uint32_t common_emu_frame_partition = 0;

/* ---------------------------------------------------------------- 调试 --- */

static FILE *g_trace;

void rgn_trace(const char *fmt, ...)
{
    va_list ap;
    struct timespec ts;

    if (!g_trace) {
        const char *p = getenv("MU_TRACE");
        g_trace = fopen(p && *p ? p : "/mnt/mumu_trace.log", "a");
        if (!g_trace)
            return;
        setvbuf(g_trace, NULL, _IONBF, 0);
    }
    clock_gettime(CLOCK_MONOTONIC, &ts);
    fprintf(g_trace, "[%6ld.%03ld] ", (long)ts.tv_sec, (long)(ts.tv_nsec / 1000000));
    va_start(ap, fmt);
    vfprintf(g_trace, fmt, ap);
    va_end(ap);
    fputc('\n', g_trace);
    fflush(g_trace);
    fsync(fileno(g_trace));
}

static void crash_handler(int sig, siginfo_t *si, void *uc)
{
    unsigned long pc = 0, lr = 0, sp = 0;
#if defined(__arm__)
    ucontext_t *c = (ucontext_t *)uc;
    pc = (unsigned long)c->uc_mcontext.arm_pc;
    lr = (unsigned long)c->uc_mcontext.arm_lr;
    sp = (unsigned long)c->uc_mcontext.arm_sp;
#endif
    rgn_trace("FATAL sig=%d addr=%p pc=0x%08lx lr=0x%08lx sp=0x%08lx",
              sig, si ? si->si_addr : (void *)0, pc, lr, sp);
    _exit(128 + sig);
}

void rgn_enable_crash_hook(void)
{
    static const int sigs[] = { SIGSEGV, SIGBUS, SIGILL, SIGFPE, SIGABRT };
    struct sigaction sa;
    unsigned i;

    memset(&sa, 0, sizeof(sa));
    sa.sa_sigaction = crash_handler;
    sa.sa_flags = SA_SIGINFO;
    sigemptyset(&sa.sa_mask);
    for (i = 0; i < sizeof(sigs) / sizeof(sigs[0]); i++)
        sigaction(sigs[i], &sa, NULL);
}

/* ---------------------------------------------------------------- 对话框 --- */

#define DIALOG_LAST_ID 0x0F0F0F0F
#define DIALOG_SEP_ID  0x0F0F0F0E

static void dlg_fill(int x, int y, int w, int h, Uint16 c)
{
    int i, j;
    for (j = 0; j < h; j++) {
        int yy = y + j;
        if (yy < 0 || yy >= RGN_H) continue;
        for (i = 0; i < w; i++) {
            int xx = x + i;
            if (xx >= 0 && xx < RGN_W) g_fb[(size_t)yy * RGN_W + xx] = c;
        }
    }
}

/* 简化版菜单:整屏一个卡片,上下选、左/右调值、A 确认、B/START 取消。
 * GW 原版有圆角 + 滚动条 + 逐行高亮动画,这里先保证能用与行为一致,
 * 外观等主流程跑通后再按 GW 补。 */
int odroid_overlay_dialog(const char *header, odroid_dialog_choice_t *options,
                          int selected, void_callback_t repaint, odroid_menu_flags_t flags)
{
    int n = 0, sel, i;
    odroid_gamepad_state_t prev, cur;
    const Uint16 COL_BG = 0x1082, COL_CARD = 0x2104, COL_HI = 0x4E9F;
    const Uint16 COL_TX = 0xFFFF, COL_SUB = 0x7BEF;

    (void)flags;
    if (!options)
        return 0;
    while (n < 32 && options[n].id != DIALOG_LAST_ID && options[n].label)
        n++;
    if (n == 0)
        return 0;
    sel = (selected >= 0 && selected < n) ? selected : 0;

    memset(&prev, 0, sizeof(prev));

    for (;;) {
        int top = 24, rowh = 26;
        if (repaint)
            repaint();
        dlg_fill(0, 0, RGN_W, RGN_H, 0x0000);
        dlg_fill(8, 10, RGN_W - 16, RGN_H - 20, COL_CARD);
        i18n_draw_text_line(16, 14, RGN_W - 32, header ? header : "", COL_HI, COL_CARD, 0);

        for (i = 0; i < n && i < 7; i++) {
            int y = top + i * rowh;
            const odroid_dialog_choice_t *c = &options[i];
            if (c->id == DIALOG_SEP_ID) {
                dlg_fill(16, y + rowh / 2, RGN_W - 32, 1, 0x4208);
                continue;
            }
            if (i == sel)
                dlg_fill(12, y, RGN_W - 24, rowh - 2, COL_BG);
            i18n_draw_text_line(18, y + 4, 120, c->label,
                                i == sel ? COL_TX : COL_SUB, i == sel ? COL_BG : COL_CARD, 0);
            if (c->value && c->value[0])
                i18n_draw_text_line(140, y + 4, RGN_W - 152, c->value, COL_TX,
                                    i == sel ? COL_BG : COL_CARD, 0);
        }
        lcd_swap();

        odroid_input_read_gamepad(&cur);
        for (i = 0; i < ODROID_INPUT_MAX; i++) {
            if (!prev.values[i] && cur.values[i]) {
                int act = 0;
                switch (i) {
                case ODROID_INPUT_UP:
                    do { sel = (sel + n - 1) % n; } while (options[sel].id == DIALOG_SEP_ID && n > 1);
                    act = 1;
                    break;
                case ODROID_INPUT_DOWN:
                    do { sel = (sel + 1) % n; } while (options[sel].id == DIALOG_SEP_ID && n > 1);
                    act = 1;
                    break;
                case ODROID_INPUT_LEFT:
                case ODROID_INPUT_RIGHT:
                    if (options[sel].update_cb)
                        options[sel].update_cb(&options[sel],
                            i == ODROID_INPUT_LEFT ? ODROID_DIALOG_PREV : ODROID_DIALOG_NEXT, 0);
                    act = 1;
                    break;
                case ODROID_INPUT_A:
                    if (options[sel].update_cb)
                        options[sel].update_cb(&options[sel], ODROID_DIALOG_ENTER, 0);
                    prev = cur;
                    return options[sel].id;
                case ODROID_INPUT_B:
                case ODROID_INPUT_START:
                    prev = cur;
                    return 0;
                default:
                    break;
                }
                (void)act;
            }
        }
        prev = cur;
        SDL_Delay(30);
    }
}
