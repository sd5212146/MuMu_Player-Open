#pragma once
#include <stdbool.h>

/* MuMuPlayer 设置:模型 + 三层设置页(分组 → 项 → 选项)。
 * 结构照 H700 的 render_settings/_render_set_home/_render_set_rows/_render_set_options;
 * 只放这台机器上真能生效的项。持久化复用 <root>/.mumu(gw_state 写)。 */

typedef struct {
    int  lang;           /* 界面语言:0 中文 / 1 English */
    int  vol;            /* 音量档 0..ODROID_AUDIO_VOLUME_MAX(默认 3;启动时恢复上次的值) */
    int  theme;          /* 皮肤索引,见 gw_theme.c */
    bool hints;          /* 顶部按键提示条 */
    int  loop;           /* 0 不循环 / 1 列表循环 / 2 单曲循环 */
    bool shuffle;        /* 随机 */
    bool resume;         /* 断点续播 */
    bool lyr_show;       /* 播放页右侧三行歌词 */
    bool remember_dir;   /* 记住上次所在目录 */
    bool small_art;      /* 小图模式(封面 48px) */
    int  lyr_off;        /* 歌词偏移档:0..10 → (idx-5)*100ms */
    int  lyr_size;       /* 全屏歌词字号:0 小 / 1 默认 / 2 大 */
    bool simplified;     /* 简版列表:隐藏序号 */
    int  sort;           /* 列表排序:0 名称↑ / 1 名称↓ / 2 大小↓ */
} gw_settings_t;

extern gw_settings_t GSET;

void gw_settings_defaults(void);
/* .mumu 读写用:key=value 两参数,由 main_music 的状态文件调用 */
void gw_settings_set(const char *key, const char *val);
void gw_settings_get(const char *key, char *out, int cap);

/* 进入设置页循环(自带输入与刷屏)。返回 0=回音乐库,1=切到播放页。 */
int  gw_settings_run(void);
