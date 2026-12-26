/* MuMuPlayer · RG Nano 入口。
 *
 * 蓝本是 GW 版(GW/src/main.c → app_main_music)。区别:
 *   - GW 版由 Retro-Go 启动器准备好显示/输入/音频后再调 app_main;
 *     RG Nano 版这些由 rgn_platform.c 在 main() 里自己准备好。
 *   - 自检日志那套已经不需要了:机器支持 adb,直接 adb shell 看现场。
 *
 * 环境变量:
 *   MU_ROOT   曲库根目录(默认 /mnt/Music)
 *   MU_FONT   字体路径(默认 /usr/share/fonts/droid/DroidSansFallback.ttf)
 *   MU_SHOT   渲染一帧后存 BMP 并退出(给 PC 上的 qemu 出图用)
 */
#include <SDL/SDL.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "gw_audio.h"
#include "main_music.h"
#include "odroid_system.h"
#include "rg_storage.h"
#include "rgn_platform.h"

int  rgn_video_init(void);
void rgn_video_quit(void);
void rgn_enable_dump_signal(void);

/* 从 gmenu2x 启动时 stderr 没人接,所以自己往卡上写一份启动日志 */
static FILE *g_boot;
static void boot_log(const char *what)
{
    if (!g_boot)
        g_boot = fopen("/mnt/mumu_boot.log", "w");
    if (g_boot) {
        fprintf(g_boot, "%s\n", what);
        fflush(g_boot);
    }
}

int main(int argc, char **argv)
{
    (void)argc;
    (void)argv;

    rgn_enable_crash_hook();           /* 先装钩子,连初始化阶段的崩也能记下来 */
    rgn_trace("main start (ver %s)", MU_VERSION);

    if (rgn_video_init() != 0) {
        fprintf(stderr, "video init failed\n");
        boot_log("video init FAILED");
        rgn_trace("video init FAILED");
        return 3;
    }
    boot_log("video ok");
    rgn_trace("video ok");
    rgn_enable_dump_signal();          /* kill -USR1 <pid> 即存一张当前画面 */
    rg_storage_init();
    odroid_system_init(0, AUDIO_SAMPLE_RATE);
    fprintf(stderr, "[mumu] entering app_main_music\n");
    boot_log("entering app_main_music");
    rgn_trace("entering app_main_music");

    app_main_music(0, 0, -1);

    fprintf(stderr, "[mumu] app returned\n");
    boot_log("app returned");
    rgn_trace("app returned normally");
    rgn_video_quit();
    return 0;
}
