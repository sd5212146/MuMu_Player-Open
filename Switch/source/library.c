// MuMuPlayer Switch - library implementation
#include "library.h"
#include "tags.h"
#include "util.h"
#include "log.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <ctype.h>
#include <errno.h>
#include <dirent.h>
#include <sys/stat.h>
#include <time.h>

static const char* AUDIO_EXTS[] = {
    ".mp3", ".flac", ".ape", ".wav", ".wave", ".ogg", ".oga", ".m4a", ".aac",
    ".wma", ".opus", ".aiff", ".aif", ".m4b", ".dsf", NULL
};
static const char* VIDEO_EXTS[] = {
    ".mp4", ".m4v", ".mkv", ".avi", ".wmv", ".flv", ".mov", ".webm", ".ts",
    ".m2ts", ".mpg", ".mpeg", ".3gp", ".vob", ".rm", ".rmvb", ".ogv", NULL
};
// homebrew/system trees that never hold music
static const char* SKIP_DIRS[] = {
    "Nintendo", "switch", "atmosphere", "bootloader", "emummc", "payloads",
    "props", "themes", "titles", "roms", "saves", "save", "states", "screenshots",
    "thumbnails", "video", "system volume information", "recycler", "$recycle.bin",
    ".config", ".hacks", "tmp", "cache", "android", "lost+found", "srvtest", NULL
};

#define ABNORMAL_MIN 15.0
#define ABNORMAL_MAX 720.0

static Song g_songs[LIB_MAX];
static int  g_n = 0;
static Folder g_folders[600];
static int  g_fn = 0;

static char g_favs[FAV_MAX][SONG_PATH];
static int  g_fav_n = 0;

int is_audio_ext(const char* path, int with_video)
{
    if (has_any_suffix_ic(path, AUDIO_EXTS, 32)) return 1;
    if (with_video && has_any_suffix_ic(path, VIDEO_EXTS, 32)) return 1;
    return 0;
}

int is_video_ext(const char* path)
{
    return has_any_suffix_ic(path, VIDEO_EXTS, 32);
}

static int skip_dir(const char* name)
{
    if (name[0] == '.') return 1;
    for (int i = 0; SKIP_DIRS[i]; i++)
        if (strcasecmp(name, SKIP_DIRS[i]) == 0) return 1;
    return 0;
}

static void folder_display(const char* dir, char* out, int cap)
{
    // sdmc:/music/x/y -> y ; the card root itself -> "SD"
    char tmp[SONG_PATH];
    snprintf(tmp, sizeof(tmp), "%s", dir);
    size_t l = strlen(tmp);
    while (l > 1 && tmp[l - 1] == '/') tmp[--l] = 0;
    char* slash = strrchr(tmp, '/');
    const char* base = slash ? slash + 1 : tmp;
    if (!*base) snprintf(out, cap, "SD");
    else snprintf(out, cap, "%s", base);
}

/* ---------------- scanning ---------------- */
static int cmp_path_ic(const void* a, const void* b)
{
    const Song* x = (const Song*)a;
    const Song* y = (const Song*)b;
    return strcasecmp(x->path, y->path);
}

static void add_song(const char* path)
{
    if (g_n >= LIB_MAX) return;
    Song* s = &g_songs[g_n++];
    memset(s, 0, sizeof(*s));
    snprintf(s->path, sizeof(s->path), "%s", path);
    char base[SONG_PATH];
    path_base(path, base, sizeof(base));
    path_stem(path, s->title, sizeof(s->title));
    char dir[SONG_PATH];
    path_dir(path, dir, sizeof(dir));
    folder_display(dir, s->folder, sizeof(s->folder));
}

static void walk(const char* root, int depth, int with_video)
{
    if (depth > 8) return;
    DIR* d = opendir(root);
    if (!d) { mlog("walk: opendir FAIL %s errno=%d", root, errno); return; }
    struct dirent* de;
    char child[SONG_PATH];
    int nent = 0;
    int n0 = g_n;
    while ((de = readdir(d)) != NULL) {
        if (!strcmp(de->d_name, ".") || !strcmp(de->d_name, "..")) continue;
        if (de->d_name[0] == 0) continue;
        nent++;
        path_join(child, sizeof(child), root, de->d_name);
        if (de->d_type == DT_DIR) {
            if (skip_dir(de->d_name)) continue;
            walk(child, depth + 1, with_video);
        } else if (de->d_type == DT_REG) {
            if (is_audio_ext(child, with_video)) add_song(child);
        } else {
            // some libnx builds report DT_UNKNOWN: fall back to stat
            struct stat st;
            if (stat(child, &st) == 0 && S_ISDIR(st.st_mode)) {
                if (!skip_dir(de->d_name)) walk(child, depth + 1, with_video);
            } else if (is_audio_ext(child, with_video)) {
                add_song(child);
            }
        }
        if (g_n >= LIB_MAX) break;
    }
    closedir(d);
    if (depth == 0 || g_n != n0)
        mlog("walk %s depth=%d entries=%d added=%d", root, depth, nent, g_n - n0);
}

/* cache map: path hash -> cached record */
#define CACHE_SLOTS 16384
struct CRec { char path[SONG_PATH]; char title[SONG_TXT]; char artist[120]; char album[120];
              float dur; int has_meta; int used; };
static struct CRec* g_cache = NULL;

static void cache_load(void)
{
    if (g_cache) return;
    g_cache = (struct CRec*)calloc(CACHE_SLOTS, sizeof(struct CRec));
    if (!g_cache) return;
    size_t len = 0;
    char* txt = read_file(F_LIB, &len);
    if (!txt) return;
    char* line = strtok(txt, "\n");
    int put = 0;
    while (line) {
        char* f[6] = { 0 };
        int nf = 0;
        char* p = line;
        while (nf < 6) {
            f[nf++] = p;
            char* t = strchr(p, '\t');
            if (!t) break;
            *t = 0;
            p = t + 1;
        }
        if (nf >= 1 && *f[0]) {
            uint64_t h = fnv64(f[0]) % CACHE_SLOTS;
            for (int k = 0; k < 64; k++) {
                struct CRec* c = &g_cache[(h + (uint64_t)k) % CACHE_SLOTS];
                if (!c->used) {
                    c->used = 1;
                    snprintf(c->path, sizeof(c->path), "%s", f[0]);
                    snprintf(c->title, sizeof(c->title), "%s", nf > 1 ? f[1] : "");
                    snprintf(c->artist, sizeof(c->artist), "%s", nf > 2 ? f[2] : "");
                    snprintf(c->album, sizeof(c->album), "%s", nf > 3 ? f[3] : "");
                    c->dur = nf > 4 ? (float)atof(f[4]) : 0.0f;
                    c->has_meta = nf > 5 ? atoi(f[5]) : 0;
                    put++;
                    break;
                }
            }
        }
        line = strtok(NULL, "\n");
    }
    free(txt);
    mlog("library cache: %d records", put);
}

static struct CRec* cache_get(const char* path)
{
    if (!g_cache) return NULL;
    uint64_t h = fnv64(path) % CACHE_SLOTS;
    for (int k = 0; k < 64; k++) {
        struct CRec* c = &g_cache[(h + (uint64_t)k) % CACHE_SLOTS];
        if (!c->used) return NULL;
        if (!strcmp(c->path, path)) return c;
    }
    return NULL;
}

static void cache_put(const Song* s)
{
    if (!g_cache) return;
    uint64_t h = fnv64(s->path) % CACHE_SLOTS;
    for (int k = 0; k < 64; k++) {
        struct CRec* c = &g_cache[(h + (uint64_t)k) % CACHE_SLOTS];
        if (!c->used || !strcmp(c->path, s->path)) {
            c->used = 1;
            snprintf(c->path, sizeof(c->path), "%s", s->path);
            snprintf(c->title, sizeof(c->title), "%s", s->title);
            snprintf(c->artist, sizeof(c->artist), "%s", s->artist);
            snprintf(c->album, sizeof(c->album), "%s", s->album);
            c->dur = s->duration;
            c->has_meta = s->has_meta;
            return;
        }
    }
}

void lib_save_cache(void)
{
    cache_load();
    if (!g_cache) return;
    mkdir_p(DIR_APP);
    FILE* fp = fopen(F_LIB, "wb");
    if (!fp) { mlog("lib_save_cache: fopen FAIL"); return; }
    for (int i = 0; i < CACHE_SLOTS; i++) {
        if (!g_cache[i].used) continue;
        fprintf(fp, "%s\t%s\t%s\t%s\t%.2f\t%d\n", g_cache[i].path, g_cache[i].title,
                g_cache[i].artist, g_cache[i].album, (double)g_cache[i].dur, g_cache[i].has_meta);
    }
    fclose(fp);
}

static void build_folders(void)
{
    g_fn = 0;
    int i = 0;
    while (i < g_n) {
        char dir[SONG_PATH];
        path_dir(g_songs[i].path, dir, sizeof(dir));
        int j = i + 1;
        char d2[SONG_PATH];
        while (j < g_n) {
            path_dir(g_songs[j].path, d2, sizeof(d2));
            if (strcasecmp(d2, dir) != 0) break;
            j++;
        }
        if (g_fn < 600) {
            Folder* f = &g_folders[g_fn++];
            snprintf(f->path, sizeof(f->path), "%s", dir);
            folder_display(dir, f->name, sizeof(f->name));
            f->first = i;
            f->count = j - i;
        }
        i = j;
    }
    // same ordering rule as H700: names not starting with a letter first, then A..Z
    for (int a = 1; a < g_fn; a++) {
        Folder key = g_folders[a];
        int b = a - 1;
        int ka = isalpha((unsigned char)g_folders[a].name[0]) ? 1 : 0;
        while (b >= 0) {
            int kb = isalpha((unsigned char)g_folders[b].name[0]) ? 1 : 0;
            int cmp;
            if (kb != ka) cmp = kb > ka ? 1 : 0;
            else cmp = strcasecmp(g_folders[b].name, key.name) > 0;
            if (!cmp) break;
            g_folders[b + 1] = g_folders[b];
            b--;
        }
        g_folders[b + 1] = key;
    }
}

static int drop_abnormal(const Song* s, int skip_abnormal)
{
    if (!skip_abnormal) return 0;
    double d = s->duration;
    if (d <= 0) return 0;                      // unknown -> keep
    return (d < ABNORMAL_MIN || d > ABNORMAL_MAX);
}

int lib_scan(const Settings* set, void (*progress_cb)(int))
{
    g_n = 0;
    int with_video = set ? set->scan_video : 1;
    int skip_ab = set ? set->skip_abnormal : 0;

    char roots[8][SONG_PATH];
    int nr = 0;
    snprintf(roots[nr++], SONG_PATH, "sdmc:/music");
    snprintf(roots[nr++], SONG_PATH, "sdmc:/Music");   // case variant; deduped below on FAT
    snprintf(roots[nr++], SONG_PATH, "sdmc:/switch/MuMuPlayer/music");
    size_t len = 0;
    char* extra = read_file(F_ROOTS, &len);
    if (extra) {
        char* line = strtok(extra, "\n");
        while (line && nr < 8) {
            char* t = str_trim(line);
            if (*t && *t != '#') {
                int dup = 0;
                for (int i = 0; i < nr; i++)
                    if (strcasecmp(roots[i], t) == 0) { dup = 1; break; }
                if (!dup) snprintf(roots[nr++], SONG_PATH, "%s", t);
            }
            line = strtok(NULL, "\n");
        }
        free(extra);
    }
    // the card is FAT (case insensitive): never walk the same tree twice
    for (int i = 0; i < nr; i++) {
        int dup = 0;
        for (int k = 0; k < i; k++)
            if (strcasecmp(roots[k], roots[i]) == 0) { dup = 1; break; }
        if (dup) continue;
        int ok = is_dir(roots[i]);
        mlog("scan root %s -> %s", roots[i], ok ? "walk" : "missing");
        if (!ok) continue;
        walk(roots[i], 0, with_video);
        if (progress_cb) progress_cb(g_n);
    }
    mlog("scan: %d candidate files", g_n);

    qsort(g_songs, (size_t)g_n, sizeof(Song), cmp_path_ic);
    cache_load();
    long t0 = clock();
    int parsed = 0;
    for (int i = 0; i < g_n; i++) {
        Song* s = &g_songs[i];
        struct CRec* c = cache_get(s->path);
        if (c) {
            if (c->title[0]) snprintf(s->title, sizeof(s->title), "%s", c->title);
            snprintf(s->artist, sizeof(s->artist), "%s", c->artist);
            snprintf(s->album, sizeof(s->album), "%s", c->album);
            s->duration = c->dur;
            s->has_meta = c->has_meta;
            continue;
        }
        Tags t;
        mlog("scan tag: %s", s->path);
        tags_read(s->path, &t);
        if (t.title[0]) snprintf(s->title, sizeof(s->title), "%s", t.title);
        snprintf(s->artist, sizeof(s->artist), "%s", t.artist);
        snprintf(s->album, sizeof(s->album), "%s", t.album);
        s->duration = (float)(t.duration ? t.duration : tags_duration(s->path));
        s->has_meta = (t.title[0] || t.artist[0] || t.album[0]) ? 1 : 0;
        tags_free(&t);
        cache_put(s);
        parsed++;
        if (progress_cb && (parsed % 16) == 0) progress_cb(i);
    }
    mlog("scan: tags parsed for %d new files in %ldms", parsed,
         parsed ? (long)((clock() - t0) * 1000 / CLOCKS_PER_SEC) : 0);

    if (skip_ab) {
        int w = 0, dropped = 0;
        for (int i = 0; i < g_n; i++) {
            if (drop_abnormal(&g_songs[i], 1)) { dropped++; continue; }
            if (w != i) g_songs[w] = g_songs[i];
            w++;
        }
        g_n = w;
        if (dropped) mlog("scan: dropped %d abnormal-length files", dropped);
    }
    build_folders();
    lib_save_cache();
    if (progress_cb) progress_cb(g_n);
    mlog("library ready: %d songs / %d folders", g_n, g_fn);
    return g_n;
}

int   lib_count(void) { return g_n; }
Song* lib_song(int i) { return (i >= 0 && i < g_n) ? &g_songs[i] : NULL; }
int   lib_folder_count(void) { return g_fn; }
Folder* lib_folder(int i) { return (i >= 0 && i < g_fn) ? &g_folders[i] : NULL; }

Song* lib_find(const char* path)
{
    if (!path || !path[0]) return NULL;
    for (int i = 0; i < g_n; i++)
        if (!strcasecmp(g_songs[i].path, path)) return &g_songs[i];
    return NULL;
}

int lib_folder_songs(int fi, Song** out, int max)
{
    if (fi < 0 || fi >= g_fn) return 0;
    Folder* f = &g_folders[fi];
    int n = 0;
    for (int i = f->first; i < f->first + f->count && n < max; i++) out[n++] = &g_songs[i];
    lib_sort(out, n, -1);
    return n;
}

int lib_all_songs(Song** out, int max, int sort_idx)
{
    int n = g_n < max ? g_n : max;
    for (int i = 0; i < n; i++) out[i] = &g_songs[i];
    lib_sort(out, n, sort_idx);
    return n;
}

int lib_fav_songs(Song** out, int max, int sort_idx)
{
    int n = 0;
    for (int i = 0; i < g_n && n < max; i++)
        if (fav_has(g_songs[i].path)) out[n++] = &g_songs[i];
    lib_sort(out, n, sort_idx);
    return n;
}

/* sorting: 0 title, 1 artist, 2 album, 3 file, 4 duration (same order as H700) */
static const char* sort_key_of(const Song* s, int idx, char* buf, int cap)
{
    switch (idx) {
        case 1: snprintf(buf, cap, "%s", s->artist[0] ? s->artist : s->folder); return buf;
        case 2: snprintf(buf, cap, "%s", s->album); return buf;
        case 3: { char b[SONG_PATH]; path_base(s->path, b, sizeof(b)); snprintf(buf, cap, "%s", b); return buf; }
        case 4: snprintf(buf, cap, "%013.3f", (double)s->duration); return buf;
        default: snprintf(buf, cap, "%s", s->title); return buf;
    }
}

struct Slot { Song* s; char k[SONG_PATH]; };

static int cmp_slot(const void* a, const void* b)
{
    const struct Slot* x = (const struct Slot*)a;
    const struct Slot* y = (const struct Slot*)b;
    return strcasecmp(x->k, y->k);
}

void lib_sort(Song** arr, int n, int sort_idx)
{
    if (sort_idx < 0) sort_idx = 0;
    if (sort_idx == 4) {
        // numeric for duration, insertion sort is plenty (folders are small)
        for (int i = 1; i < n; i++) {
            Song* key = arr[i];
            int j = i - 1;
            while (j >= 0 && arr[j]->duration > key->duration) { arr[j + 1] = arr[j]; j--; }
            arr[j + 1] = key;
        }
        return;
    }
    static struct Slot slots[LIB_MAX];
    if (n > LIB_MAX) n = LIB_MAX;
    char tmp[SONG_PATH];
    for (int i = 0; i < n; i++) {
        slots[i].s = arr[i];
        snprintf(slots[i].k, sizeof(slots[i].k), "%s", sort_key_of(arr[i], sort_idx, tmp, sizeof(tmp)));
    }
    qsort(slots, (size_t)n, sizeof(struct Slot), cmp_slot);
    for (int i = 0; i < n; i++) arr[i] = slots[i].s;
}

static int contains_ic(const char* hay, const char* needle)
{
    if (!hay || !needle || !*needle) return 0;
    return str_icontains(hay, needle);
}

int lib_search(const char* q, Song** out, int max, int sort_idx)
{
    if (!q || !*q) return 0;
    static int tier[LIB_MAX];
    int n = 0;
    for (int i = 0; i < g_n && n < max; i++) {
        Song* s = &g_songs[i];
        int t = -1;
        char base[SONG_PATH];
        path_base(s->path, base, sizeof(base));
        if (contains_ic(s->title, q) || contains_ic(base, q)) t = 0;
        else if (contains_ic(s->artist, q) || contains_ic(s->album, q)) t = 1;
        else if (contains_ic(s->folder, q)) t = 2;
        if (t < 0) continue;
        tier[n] = t;
        out[n++] = s;
    }
    // stable-ish: sort by tier first, then by the active sort mode inside a tier
    lib_sort(out, n, sort_idx);
    for (int i = 1; i < n; i++) {
        Song* ks = out[i];
        int kt = tier[i];
        int j = i - 1;
        while (j >= 0 && tier[j] > kt) { out[j + 1] = out[j]; tier[j + 1] = tier[j]; j--; }
        out[j + 1] = ks;
        tier[j + 1] = kt;
    }
    return n;
}

/* ---------------- favourites ---------------- */
void fav_load(void)
{
    g_fav_n = 0;
    size_t len = 0;
    char* txt = read_file(F_FAV, &len);
    if (!txt) return;
    char* line = strtok(txt, "\n");
    while (line && g_fav_n < FAV_MAX) {
        char* t = str_trim(line);
        if (*t) snprintf(g_favs[g_fav_n++], SONG_PATH, "%s", t);
        line = strtok(NULL, "\n");
    }
    free(txt);
    mlog("favourites: %d", g_fav_n);
}

void fav_save(void)
{
    mkdir_p(DIR_APP);
    FILE* fp = fopen(F_FAV, "wb");
    if (!fp) return;
    for (int i = 0; i < g_fav_n; i++) fprintf(fp, "%s\n", g_favs[i]);
    fclose(fp);
}

int fav_has(const char* path)
{
    if (!path) return 0;
    for (int i = 0; i < g_fav_n; i++)
        if (!strcasecmp(g_favs[i], path)) return 1;
    return 0;
}

int fav_toggle(const char* path)
{
    for (int i = 0; i < g_fav_n; i++) {
        if (!strcasecmp(g_favs[i], path)) {
            for (int j = i; j + 1 < g_fav_n; j++) memcpy(g_favs[j], g_favs[j + 1], SONG_PATH);
            g_fav_n--;
            fav_save();
            return 0;
        }
    }
    if (g_fav_n < FAV_MAX) {
        snprintf(g_favs[g_fav_n++], SONG_PATH, "%s", path);
        fav_save();
    }
    return 1;
}

int fav_count(void) { return g_fav_n; }
const char* fav_path(int i) { return (i >= 0 && i < g_fav_n) ? g_favs[i] : NULL; }

void lib_init(void)
{
    cache_load();
}

/* ---------------- playlist ---------------- */
static void pl_shuffle(Playlist* p)
{
    p->shuf_n = p->n;
    for (int i = 0; i < p->n; i++) p->shuf[i] = i;
    for (int i = p->n - 1; i > 0; i--) {
        int j = rand() % (i + 1);
        int t = p->shuf[i]; p->shuf[i] = p->shuf[j]; p->shuf[j] = t;
    }
    p->shuf_pos = 0;
    for (int i = 0; i < p->n; i++)
        if (p->shuf[i] == p->index) {
            int t = p->shuf[0]; p->shuf[0] = p->shuf[i]; p->shuf[i] = t;
            p->shuf_pos = 0;
            break;
        }
}

void pl_set(Playlist* p, Song** items, int n, int start)
{
    if (n > PL_MAX) n = PL_MAX;
    p->n = n;
    for (int i = 0; i < n; i++) p->items[i] = items[i];
    p->index = (start >= 0 && start < n) ? start : 0;
    if (p->mode == MODE_SHUFFLE) pl_shuffle(p);
}

Song* pl_cur(const Playlist* p)
{
    return (p->index >= 0 && p->index < p->n) ? p->items[p->index] : NULL;
}

Song* pl_next(Playlist* p, int wrap)
{
    if (!p->n) return NULL;
    if (p->mode == MODE_SHUFFLE) {
        if (!p->shuf_n) pl_shuffle(p);
        p->shuf_pos++;
        if (p->shuf_pos >= p->shuf_n) {
            if (!wrap && p->mode != MODE_FOLDER) return NULL;
            pl_shuffle(p);
        }
        p->index = p->shuf[p->shuf_pos];
        return p->items[p->index];
    }
    p->index++;
    if (p->index >= p->n) {
        if (p->mode == MODE_FOLDER || wrap) p->index = 0;
        else { p->index = p->n - 1; return NULL; }
    }
    return p->items[p->index];
}

Song* pl_prev(Playlist* p)
{
    if (!p->n) return NULL;
    if (p->mode == MODE_SHUFFLE && p->shuf_pos > 0) {
        p->shuf_pos--;
        p->index = p->shuf[p->shuf_pos];
        return p->items[p->index];
    }
    p->index--;
    if (p->index < 0) p->index = p->n - 1;
    return p->items[p->index];
}

int pl_cycle_mode(Playlist* p)
{
    p->mode = (p->mode + 1) % 4;
    if (p->mode == MODE_SHUFFLE) pl_shuffle(p);
    return p->mode;
}

void pl_relink(Playlist* p)
{
    for (int i = 0; i < p->n; i++) {
        Song* s = p->items[i] ? lib_find(p->items[i]->path) : NULL;
        if (s) p->items[i] = s;
    }
}

void state_save(Playlist* p, double pos)
{
    mkdir_p(DIR_APP);
    FILE* fp = fopen(F_STATE, "wb");
    if (!fp) return;
    fprintf(fp, "mode=%d\nindex=%d\npos=%.2f\n", p->mode, p->index, pos);
    int lim = p->n < 400 ? p->n : 400;
    for (int i = 0; i < lim; i++)
        if (p->items[i]) fprintf(fp, "q\t%s\n", p->items[i]->path);
    fclose(fp);
}

int state_load(Playlist* p, double* pos, char* cur_path, int cap)
{
    size_t len = 0;
    char* txt = read_file(F_STATE, &len);
    if (!txt) return 0;
    static Song* items[PL_MAX];
    int n = 0;
    int index = 0;
    p->mode = MODE_NORMAL;
    *pos = 0;
    if (cur_path) cur_path[0] = 0;
    char* line = strtok(txt, "\n");
    while (line) {
        char* t = str_trim(line);
        if (!strncmp(t, "mode=", 5)) p->mode = atoi(t + 5) % 4;
        else if (!strncmp(t, "index=", 6)) index = atoi(t + 6);
        else if (!strncmp(t, "pos=", 4)) *pos = atof(t + 4);
        else if (t[0] == 'q' && t[1] == '\t') {
            Song* s = lib_find(t + 2);
            if (s && n < PL_MAX) items[n++] = s;
        }
        line = strtok(NULL, "\n");
    }
    free(txt);
    if (!n) return 0;
    if (index < 0 || index >= n) index = 0;
    p->n = n;
    for (int i = 0; i < n; i++) p->items[i] = items[i];
    p->index = index;
    if (p->mode == MODE_SHUFFLE) pl_shuffle(p);
    Song* c = pl_cur(p);
    if (c && cur_path) snprintf(cur_path, cap, "%s", c->path);
    mlog("state: %d songs, index %d, pos %.1f, mode %d", n, index, *pos, p->mode);
    return 1;
}
