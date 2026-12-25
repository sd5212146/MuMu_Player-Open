// MuMuPlayer Switch - cover resolution
#include "cover.h"
#include "image.h"
#include "util.h"
#include "net.h"
#include "log.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <pthread.h>
#include <unistd.h>
#include <dirent.h>

static const char* IMG_EXTS[] = { ".jpg", ".jpeg", ".png", NULL };
static const char* FOLDER_NAMES[] = { "folder", "cover", "front", "album", "albumart",
                                      "albumcover", NULL };

// Case-SENSITIVE check that `dir` contains a file named exactly `name`.
// The Switch fsdev is case-insensitive, so the lowercase folder-level candidates
// below would otherwise match Windows Media Player artifacts like "Folder.jpg"
// / "AlbumArt*.jpg" sitting in a mixed folder (e.g. _Favorites) and apply that
// single image to EVERY song -- both showing one identical cover and suppressing
// the per-song online lookup (pitfall 31 follow-up).  Requiring the exact
// lowercase name reproduces the H700 behaviour and keeps intentional album
// covers (a user-placed "folder.jpg") working.
static int dir_has_exact(const char* dir, const char* name)
{
    DIR* d = opendir(dir);
    if (!d) return 0;
    struct dirent* de;
    int found = 0;
    while ((de = readdir(d)) != NULL) {
        if (strcmp(de->d_name, name) == 0) { found = 1; break; }
    }
    closedir(d);
    return found;
}

static void online_file(const char* song, char* out, int cap)
{
    snprintf(out, cap, DIR_COV "/%016llx.jpg", (unsigned long long)fnv64(song));
}

int cov_sidecar_path(const char* song, char* out, int cap)
{
    char stem[SONG_PATH];
    path_stem(song, stem, sizeof(stem));
    for (int i = 0; IMG_EXTS[i]; i++) {
        snprintf(out, cap, "%s%s", stem, IMG_EXTS[i]);
        if (path_exists(out)) return 1;
        snprintf(out, cap, "%s%s", song, IMG_EXTS[i]);
        if (path_exists(out)) return 1;
    }
    char dir[SONG_PATH];
    path_dir(song, dir, sizeof(dir));
    for (int i = 0; FOLDER_NAMES[i]; i++) {
        for (int e = 0; IMG_EXTS[e]; e++) {
            char nm[64];
            snprintf(nm, sizeof(nm), "%s%s", FOLDER_NAMES[i], IMG_EXTS[e]);
            if (!dir_has_exact(dir, nm)) continue;   // exact lowercase name only
            path_join(out, cap, dir, nm);
            if (path_exists(out)) return 1;
        }
    }
    out[0] = 0;
    return 0;
}

// per-song resolution cache: cov_peek() runs for every visible row every frame,
// and probing sidecar files with stat() on the SD card is far too slow for that.
#define CK_N 64
static struct { char song[SONG_PATH]; char key[SONG_PATH + 8]; } g_ck[CK_N];
static int g_ckn = 0, g_ckrr = 0;

static const char* cov_key_for(const char* song)
{
    for (int i = 0; i < g_ckn; i++)
        if (!strcmp(g_ck[i].song, song)) return g_ck[i].key;
    char p[SONG_PATH], key[SONG_PATH + 8];
    if (cov_sidecar_path(song, p, sizeof(p))) snprintf(key, sizeof(key), "img:%s", p);
    else snprintf(key, sizeof(key), "art:%s", song);
    int slot;
    if (g_ckn < CK_N) slot = g_ckn++;
    else { slot = g_ckrr; g_ckrr = (g_ckrr + 1) % CK_N; }
    snprintf(g_ck[slot].song, sizeof(g_ck[slot].song), "%s", song);
    snprintf(g_ck[slot].key, sizeof(g_ck[slot].key), "%s", key);
    return g_ck[slot].key;
}

void cov_request(const char* song)
{
    if (!song || !*song) return;
    char p[SONG_PATH];
    img_prefetch(cov_key_for(song));
    online_file(song, p, sizeof(p));
    if (path_exists(p)) {
        char key[SONG_PATH + 8];
        snprintf(key, sizeof(key), "img:%s", p);
        img_prefetch(key);
    }
}

const Img* cov_peek(const char* song)
{
    if (!song || !*song) return NULL;
    const Img* im = img_peek(cov_key_for(song));
    if (im) return im;
    char p[SONG_PATH], key[SONG_PATH + 8];
    online_file(song, p, sizeof(p));
    snprintf(key, sizeof(key), "img:%s", p);
    return img_peek(key);
}

/* ---------------- online lookup worker ---------------- */
static pthread_t g_th;
static pthread_mutex_t g_m = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t  g_c = PTHREAD_COND_INITIALIZER;
static int g_run = 0, g_has = 0, g_seq = 0, g_seen = 0;
static char g_song[SONG_PATH], g_title[SONG_TXT], g_artist[120];
static int g_itunes = 1, g_netease = 1, g_deezer = 0;
static int g_last_result = 0;        // 1 = stored, -1 = miss (main polls)

// https://itunes.apple.com/search?term=.. -> artworkUrl100 (bump to 600x600)
static int lookup_itunes(const char* title, const char* artist, char* url, int cap)
{
    char kw[400], enc[1200], q[1600];
    static char buf[64 * 1024];
    snprintf(kw, sizeof(kw), "%s %s", artist && *artist ? artist : "", title);
    url_encode(str_trim(kw), enc, sizeof(enc));
    snprintf(q, sizeof(q), "https://itunes.apple.com/search?term=%s&entity=song&limit=1", enc);
    if (net_fetch(q, buf, sizeof(buf)) <= 0) return 0;
    if (!strstr(buf, "\"resultCount\":0") && json_get_string(buf, "artworkUrl100", url, (size_t)cap)) {
        char* p = strstr(url, "100x100");
        if (p) memcpy(p, "600x600", 7);
        return url[0] ? 1 : 0;
    }
    return 0;
}

static int lookup_netease(const char* title, const char* artist, char* url, int cap)
{
    char kw[400], enc[1200], q[1600];
    static char buf[128 * 1024];
    snprintf(kw, sizeof(kw), "%s %s", artist && *artist ? artist : "", title);
    url_encode(str_trim(kw), enc, sizeof(enc));
    snprintf(q, sizeof(q),
             "https://music.163.com/api/search/get?type=1&limit=5&offset=0&s=%s", enc);
    if (net_fetch_hdr(q, "https://music.163.com", buf, sizeof(buf)) <= 0) return 0;
    if (json_get_string(buf, "picUrl", url, (size_t)cap) && url[0]) return 1;
    // older responses only carry the album id -> ask for the album detail
    const char* p = strstr(buf, "\"album\"");
    if (!p) return 0;
    p = strstr(p, "\"id\"");
    if (!p) return 0;
    p = strchr(p, ':');
    if (!p) return 0;
    long long id = strtoll(p + 1, NULL, 10);
    if (!id) return 0;
    snprintf(q, sizeof(q), "https://music.163.com/api/album/%lld", id);
    if (net_fetch_hdr(q, "https://music.163.com", buf, sizeof(buf)) <= 0) return 0;
    return json_get_string(buf, "picUrl", url, (size_t)cap) && url[0] ? 1 : 0;
}

// https://api.deezer.com/search?q=.. -> data[0].album.cover_xl
static int lookup_deezer(const char* title, const char* artist, char* url, int cap)
{
    char kw[400], enc[1200], q[1600];
    static char buf[64 * 1024];
    snprintf(kw, sizeof(kw), "%s %s", artist && *artist ? artist : "", title);
    url_encode(str_trim(kw), enc, sizeof(enc));
    snprintf(q, sizeof(q), "https://api.deezer.com/search?q=%s&limit=5", enc);
    if (net_fetch(q, buf, sizeof(buf)) <= 0) return 0;
    const char* a = strstr(buf, "\"album\"");
    if (!a) return 0;
    return json_get_string(a, "cover_xl", url, (size_t)cap) && url[0] ? 1 : 0;
}

static void* worker(void* arg)
{
    (void)arg;
    static char dl[512 * 1024];
    while (g_run) {
        char song[SONG_PATH], title[SONG_TXT], artist[120];
        int it = 1, ne = 1, de = 0;
        pthread_mutex_lock(&g_m);
        while (g_run && !g_has) pthread_cond_wait(&g_c, &g_m);
        if (!g_run) { pthread_mutex_unlock(&g_m); break; }
        snprintf(song, sizeof(song), "%s", g_song);
        snprintf(title, sizeof(title), "%s", g_title);
        snprintf(artist, sizeof(artist), "%s", g_artist);
        it = g_itunes; ne = g_netease; de = g_deezer;
        g_has = 0;
        g_seen = g_seq;
        pthread_mutex_unlock(&g_m);

        char url[1200] = { 0 };
        int ok = 0;
        if (title[0]) {
            if (it) ok = lookup_itunes(title, artist, url, sizeof(url));
            if (!ok && ne) ok = lookup_netease(title, artist, url, sizeof(url));
            if (!ok && de) ok = lookup_deezer(title, artist, url, sizeof(url));
        }
        if (ok) {
            long n = net_fetch(url, dl, sizeof(dl));
            if (n > 200) {
                char file[SONG_PATH];
                online_file(song, file, sizeof(file));
                mkdir_p(DIR_COV);
                FILE* fp = fopen(file, "wb");
                if (fp) { fwrite(dl, 1, (size_t)n, fp); fclose(fp); }
                char key[SONG_PATH + 8];
                snprintf(key, sizeof(key), "img:%s", file);
                img_prefetch(key);
                ok = 1;
                mlog("cover online ok: %s (%ldB)", url, n);
            } else ok = 0;
        }
        pthread_mutex_lock(&g_m);
        g_last_result = ok ? 1 : -1;
        snprintf(g_song, sizeof(g_song), "%s", song);
        pthread_mutex_unlock(&g_m);
        if (!ok) mlog("cover online miss: %s / %s", title, artist);
    }
    return NULL;
}

void cov_start(void)
{
    if (g_run) return;
    mkdir_p(DIR_COV);
    g_run = 1;
    pthread_attr_t at; pthread_attr_init(&at);
    pthread_attr_setstacksize(&at, 256 * 1024);
    if (pthread_create(&g_th, &at, worker, NULL) != 0) g_run = 0;
    pthread_attr_destroy(&at);
}

void cov_stop(void)
{
    if (!g_run) return;
    pthread_mutex_lock(&g_m);
    g_run = 0;
    pthread_cond_broadcast(&g_c);
    pthread_mutex_unlock(&g_m);
    pthread_join(g_th, NULL);
}

void cov_online_async(const char* song, const char* title, const char* artist,
                      const Settings* set)
{
    if (!g_run || !song || !*song || !title || !*title) return;
    if (path_exists(DIR_COV)) {
        char file[SONG_PATH];
        online_file(song, file, sizeof(file));
        if (path_exists(file)) return;             // already fetched earlier
    }
    pthread_mutex_lock(&g_m);
    snprintf(g_song, sizeof(g_song), "%s", song);
    snprintf(g_title, sizeof(g_title), "%s", title);
    snprintf(g_artist, sizeof(g_artist), "%s", artist ? artist : "");
    if (set) { g_itunes = set->src_itunes; g_netease = set->src_netease_cover; g_deezer = set->src_deezer; }
    g_last_result = 0;
    g_has = 1;
    g_seq++;
    pthread_cond_broadcast(&g_c);
    pthread_mutex_unlock(&g_m);
}
