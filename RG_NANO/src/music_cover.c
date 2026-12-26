// Album-art rendering — see music_cover.h.

#include "music_cover.h"
#include "music_id3.h"
#include "gw_lcd.h"
#include "tjpgd.h"
#include "lupng.h"
#include "progjpeg.h"
#include "miniz.h"
#include <stdio.h>
#include <string.h>

#define SCRATCH_MAX   (352 * 1024)   // PNG inflate pool — also lent to JPEG as its
                                     // work area (see JPEG_WORK_SZ); the two decoders
                                     // never run at once, so they share this buffer.
#define JPEG_WORK_SZ  (32 * 1024)    // tjpgd work area, carved from g_scratch

// Not static: the Video app's JPEG decoder reuses this as its tjpgd work area
// (Music and Video share the overlay and never run at once). See music_cover.h.
uint8_t g_scratch[SCRATCH_MAX];

_Static_assert(JPEG_WORK_SZ <= SCRATCH_MAX, "JPEG work area must fit in g_scratch");

// Cover art is decoded by STREAMING straight from the file (embedded APIC at an
// offset, or a sidecar starting at 0) — we never hold the whole compressed image
// in RAM, so arbitrarily large covers decode and there is no size cap. g_src is
// the located source; cover_open() returns a FILE* seeked to the image start.
typedef struct {
    char path[260];
    long off;            // byte offset of the image data within the file
    long len;            // image byte length
    bool is_png;
    bool valid;
} cover_src_t;
static cover_src_t g_src;

/* See music_cover.h: keeps the PCM ring fed during long streamed decodes. */
static void (*g_io_idle)(void);
void cover_set_io_idle(void (*fn)(void)) { g_io_idle = fn; }
void cover_io_idle(void) { if (g_io_idle) g_io_idle(); }

static FILE *cover_open(long *remain)
{
    if (!g_src.valid) return NULL;
    FILE *f = fopen(g_src.path, "rb");
    if (!f) return NULL;
    if (g_src.off > 0 && fseek(f, g_src.off, SEEK_SET) != 0) { fclose(f); return NULL; }
    *remain = g_src.len;
    return f;
}

// --- sidecar lookup ---------------------------------------------------------

static bool file_exists(const char *path)
{
    FILE *f = fopen(path, "rb");
    if (!f) return false;
    fclose(f);
    return true;
}

// Find a cover image beside the track (same-name .jpg/.png, or cover/folder.*).
static bool find_sidecar(const char *mp3path, char *out, size_t outsz, bool *is_png)
{
    char base[260];
    snprintf(base, sizeof(base), "%s", mp3path);
    char *dot = strrchr(base, '.');
    if (dot) {
        *dot = '\0';
        snprintf(out, outsz, "%s.jpg", base);
        if (file_exists(out)) { *is_png = false; return true; }
        snprintf(out, outsz, "%s.png", base);
        if (file_exists(out)) { *is_png = true; return true; }
    }
    char dir[260];
    snprintf(dir, sizeof(dir), "%s", mp3path);
    char *slash = strrchr(dir, '/');
    if (slash) *slash = '\0'; else dir[0] = '\0';

    static const char *names[] = { "cover.jpg", "folder.jpg", "cover.png", "folder.png" };
    for (int i = 0; i < 4; i++) {
        snprintf(out, outsz, "%s/%s", dir, names[i]);
        if (file_exists(out)) { *is_png = (strstr(names[i], ".png") != NULL); return true; }
    }
    return false;
}

static long file_size(const char *path)
{
    FILE *f = fopen(path, "rb");
    if (!f) return 0;
    long n = (fseek(f, 0, SEEK_END) == 0) ? ftell(f) : 0;
    fclose(f);
    return n < 0 ? 0 : n;
}

int cover_load(const char *path, bool *is_png)
{
    g_src.valid = false;

    long off = 0, len = 0; bool png = false;
    if (id3_locate_cover(path, &off, &len, &png) && len > 8) {
        snprintf(g_src.path, sizeof(g_src.path), "%s", path);
        g_src.off = off; g_src.len = len; g_src.is_png = png; g_src.valid = true;
    } else {
        char side[260]; bool spng = false;
        if (!find_sidecar(path, side, sizeof(side), &spng)) return 0;
        long sz = file_size(side);
        if (sz <= 8) return 0;
        snprintf(g_src.path, sizeof(g_src.path), "%s", side);
        g_src.off = 0; g_src.len = sz; g_src.is_png = spng; g_src.valid = true;
    }
    *is_png = g_src.is_png;
    return (int)(g_src.len > 0x7fffffff ? 0x7fffffff : g_src.len);   // truthy "have cover"
}

// --- JPEG (TJpgDec) ---------------------------------------------------------

typedef struct { FILE *f; long remain; } jpg_src_t;

// tjpgd input: read bytes into buf, or skip them when buf == NULL. Streams from
// the file so the compressed JPEG is never fully resident in RAM.
static size_t jpg_in(JDEC *jd, uint8_t *buf, size_t len)
{
    jpg_src_t *s = (jpg_src_t *)jd->device;
    cover_io_idle();   /* a big cover decode must not starve the PCM ring */
    if (len > (size_t)s->remain) len = (size_t)s->remain;
    if (buf) {
        size_t got = fread(buf, 1, len, s->f);
        s->remain -= (long)got;
        return got;
    }
    if (fseek(s->f, (long)len, SEEK_CUR) != 0) return 0;   // skip
    s->remain -= (long)len;
    return len;
}

static int g_ox, g_oy, g_clip_x0, g_clip_y0, g_clip_x1, g_clip_y1;

static int jpg_out(JDEC *jd, void *bitmap, JRECT *rect)
{
    (void)jd;
    uint16_t *fb = lcd_get_active_buffer();
    const uint16_t *src = (const uint16_t *)bitmap;
    for (int y = rect->top; y <= rect->bottom; y++) {
        int dy = g_oy + y;
        for (int x = rect->left; x <= rect->right; x++) {
            uint16_t px = *src++;
            int dx = g_ox + x;
            if (dx >= g_clip_x0 && dx < g_clip_x1 && dy >= g_clip_y0 && dy < g_clip_y1)
                fb[dy * GW_LCD_WIDTH + dx] = px;
        }
    }
    return 1;
}

// Forward decls (defined below in the PNG section).
static void blit_rgb_box(const uint8_t *px, int w, int h, int ch,
                         int bx, int by, int bw, int bh);
static void scale_rgb_to_thumb(const uint8_t *px, int w, int h, int ch,
                               uint16_t *out, int sz);

// --- progressive-JPEG fallback (DC-only 1/8-resolution preview) -------------
// TJpgDec rejects progressive JPEGs (JDR_FMT3). progjpeg reconstructs a small
// 1/8-res preview from the first DC scan — plenty for the 112/34px card/thumb.

static int pj_file_get(void *u)
{
    jpg_src_t *s = (jpg_src_t *)u;
    if (s->remain <= 0) return -1;
    if (((uint32_t)s->remain & 0xFFF) == 0)
        cover_io_idle();   /* byte-at-a-time reader: feed the ring every 4KB */
    int c = fgetc(s->f);
    if (c < 0) return -1;
    s->remain--;
    return c;
}

// Decode the located progressive cover into g_scratch as RGB888. The baseline
// decoder is dead by now, so g_scratch is free as the output buffer.
static bool prog_decode(uint8_t **rgb, int *w, int *h)
{
    long remain; FILE *f = cover_open(&remain);
    if (!f) return false;
    jpg_src_t fs = { f, remain };
    PjSource src = { pj_file_get, &fs };
    int ok = pj_decode_dc(&src, g_scratch, SCRATCH_MAX, w, h);
    fclose(f);
    if (!ok) return false;
    *rgb = g_scratch;
    return true;
}

// Stream-decode the located JPEG cover, scaled to fit (bw,bh), centered at (bx,by).
static bool jpeg_to_box(int n, int bx, int by, int bw, int bh)
{
    (void)n;
    long remain; FILE *f = cover_open(&remain);
    if (!f) return false;

    JDEC jd;
    jpg_src_t src = { f, remain };
    // Borrow g_scratch as the tjpgd work area — PNG decode (its only other user)
    // never runs concurrently with JPEG decode.
    int pr = jd_prepare(&jd, jpg_in, g_scratch, JPEG_WORK_SZ, &src);
    if (pr != JDR_OK) {
        fclose(f);
        if (pr == JDR_FMT3) {                  // progressive → DC preview fallback
            uint8_t *rgb; int w, h;
            if (prog_decode(&rgb, &w, &h)) {
                blit_rgb_box(rgb, w, h, 3, bx, by, bw, bh);
                return true;
            }
        }
        return false;
    }
    uint8_t sc = 0;
    /* 低档(1/4、1/8)是简化 IDCT,画面会糊;实测 400x400 封面 sc=0 的颜色与 PIL
     * 完全一致,sc=3 则明显偏色。这里按目标框大小选最清晰的可用档。*/
    while (sc < 2 && (((int)jd.width >> sc) > bw * 4 || ((int)jd.height >> sc) > bh * 4))
        sc++;
    int w = (int)jd.width >> sc, h = (int)jd.height >> sc;
    g_ox = bx + (bw - w) / 2;
    g_oy = by + (bh - h) / 2;
    g_clip_x0 = bx; g_clip_y0 = by;
    g_clip_x1 = bx + bw; g_clip_y1 = by + bh;
    if (g_clip_x1 > GW_LCD_WIDTH)  g_clip_x1 = GW_LCD_WIDTH;
    if (g_clip_y1 > GW_LCD_HEIGHT) g_clip_y1 = GW_LCD_HEIGHT;
    bool ok = jd_decomp(&jd, jpg_out, sc) == JDR_OK;
    fclose(f);
    return ok;
}

// --- PNG (lupng over a bump allocator) --------------------------------------

static size_t g_scratch_off;

static void *scratch_alloc(size_t size, void *u)
{
    (void)u;
    size = (size + 3u) & ~(size_t)3u;
    if (g_scratch_off + size > SCRATCH_MAX) return NULL;
    void *p = g_scratch + g_scratch_off;
    g_scratch_off += size;
    return p;
}
static void scratch_free(void *p, void *u) { (void)p; (void)u; }

typedef struct { FILE *f; long remain; } file_reader_t;

// lupng input: streams the compressed PNG from the file (decompressed pixels go
// to g_scratch via scratch_alloc).
static size_t file_read(void *out, size_t size, size_t count, void *u)
{
    file_reader_t *r = (file_reader_t *)u;
    cover_io_idle();   /* PNG inflate streams too — keep the ring fed */
    size_t want = size * count;
    if (want > (size_t)r->remain) want = (size_t)r->remain;
    size_t got = fread(out, 1, want, r->f);
    r->remain -= (long)got;
    return size ? got / size : 0;
}

// Blit an 8-bit RGB(A) image into the box (bx,by,bw,bh), centered + scaled to fit.
static void blit_rgb_box(const uint8_t *px, int w, int h, int ch,
                         int bx, int by, int bw, int bh)
{
    uint16_t *fb = lcd_get_active_buffer();
    if (w < 1 || h < 1) return;
    // Contain-fit to the box, preserving aspect ratio. Scale UP to fill when the
    // source is smaller than the box (e.g. the 1/8-res progressive-JPEG DC
    // preview), not only down — the dest->src sampling below maps correctly in
    // either direction, so nearest-neighbour upscaling needs no other change.
    int tw = bw, th = (int)((long)h * bw / w);
    if (th > bh) { th = bh; tw = (int)((long)w * bh / h); }
    if (tw < 1) tw = 1;
    if (th < 1) th = 1;
    int ox = bx + (bw - tw) / 2;
    int oy = by + (bh - th) / 2;

    for (int y = 0; y < th; y++) {
        int sy = y * h / th;
        const uint8_t *row = px + (size_t)sy * w * ch;
        int dy = oy + y;
        if (dy < 0 || dy >= GW_LCD_HEIGHT) continue;
        uint16_t *dst = fb + (size_t)dy * GW_LCD_WIDTH + ox;
        for (int x = 0; x < tw; x++) {
            int dx = ox + x;
            if (dx < 0 || dx >= GW_LCD_WIDTH) continue;
            const uint8_t *p = row + (size_t)(x * w / tw) * ch;
            dst[x] = (uint16_t)(((p[0] >> 3) << 11) | ((p[1] >> 2) << 5) | (p[2] >> 3));
        }
    }
}

// 面积平均缩放一个 8-bit RGB(A) 图到 sz×sz 的 RGB565 缩略图。
// 用于渐进式 JPEG 的 DC 预览(源只有 1/8 尺寸)与 lupng 整图回退路径。
static void scale_rgb_to_thumb(const uint8_t *px, int w, int h, int ch,
                               uint16_t *out, int sz)
{
    for (int ty = 0; ty < sz; ty++) {
        int y0 = (int)((long)ty * h / sz), y1 = (int)((long)(ty + 1) * h / sz);
        if (y1 <= y0) y1 = y0 + 1;
        if (y1 > h) y1 = h;
        for (int tx = 0; tx < sz; tx++) {
            int x0 = (int)((long)tx * w / sz), x1 = (int)((long)(tx + 1) * w / sz);
            if (x1 <= x0) x1 = x0 + 1;
            if (x1 > w) x1 = w;
            unsigned r = 0, g = 0, b = 0, n = 0;
            for (int sy = y0; sy < y1; sy++) {
                const uint8_t *row = px + (size_t)sy * w * ch;
                for (int sx = x0; sx < x1; sx++) {
                    const uint8_t *p = row + (size_t)sx * ch;
                    r += p[0]; g += p[1]; b += p[2]; n++;
                }
            }
            if (!n) n = 1;
            out[ty * sz + tx] = (uint16_t)((((r / n) >> 3) << 11) | (((g / n) >> 2) << 5) | ((b / n) >> 3));
        }
    }
}

static bool png_to_box(int n, int bx, int by, int bw, int bh)
{
    (void)n;
    long remain; FILE *f = cover_open(&remain);
    if (!f) return false;
    file_reader_t rd = { f, remain };
    g_scratch_off = 0;

    LuUserContext uc;
    luUserContextInitDefault(&uc);
    uc.readProc = file_read;      uc.readProcUserPtr = &rd;
    uc.allocProc = scratch_alloc; uc.allocProcUserPtr = NULL;
    uc.freeProc = scratch_free;   uc.freeProcUserPtr = NULL;
    uc.warnProc = NULL;

    LuImage *img = luPngReadUC(&uc);
    fclose(f);
    if (!img) return false;
    if (img->depth != 8 || img->channels < 3) return false;
    blit_rgb_box(img->data, img->width, img->height, img->channels, bx, by, bw, bh);
    return true;
}

// --- public render ----------------------------------------------------------

static void darken_all(void)
{
    uint16_t *fb = lcd_get_active_buffer();
    int n = GW_LCD_WIDTH * GW_LCD_HEIGHT;
    for (int i = 0; i < n; i++) {
        uint16_t c = fb[i];
        c = (uint16_t)((c >> 1) & 0x7BEF);     // 1/2
        c = (uint16_t)((c >> 1) & 0x7BEF);     // 1/4
        fb[i] = c;
    }
}

bool cover_render_backdrop(int n, bool is_png)
{
    if (n <= 0) return false;
    bool ok = is_png ? png_to_box(n, 0, 0, GW_LCD_WIDTH, GW_LCD_HEIGHT)
                     : jpeg_to_box(n, 0, 0, GW_LCD_WIDTH, GW_LCD_HEIGHT);
    if (ok) darken_all();
    return ok;
}

bool cover_render_card(int n, bool is_png, int bx, int by, int bw, int bh)
{
    if (n <= 0) return false;
    return is_png ? png_to_box(n, bx, by, bw, bh)
                  : jpeg_to_box(n, bx, by, bw, bh);
}

// --- thumbnail (JPEG only) --------------------------------------------------

/* 面积平均(box)缩放:源 sw×sh 的 RGB565 → sz×sz。
 * 之前是每目标像素只取一个源像素(400→76 就是每 5 个取 1),细节全丢+严重
 * 走样,看上去一团糊。源比目标小时退化为单点采样。 */
static void box_avg_565(const uint16_t *src, int sw, int sh, uint16_t *dst, int sz)
{
    for (int ty = 0; ty < sz; ty++) {
        int y0 = (int)((long)ty * sh / sz), y1 = (int)((long)(ty + 1) * sh / sz);
        if (y1 <= y0) y1 = y0 + 1;
        if (y1 > sh) y1 = sh;
        for (int tx = 0; tx < sz; tx++) {
            int x0 = (int)((long)tx * sw / sz), x1 = (int)((long)(tx + 1) * sw / sz);
            if (x1 <= x0) x1 = x0 + 1;
            if (x1 > sw) x1 = sw;
            unsigned r = 0, g = 0, b = 0, n = 0;
            for (int sy = y0; sy < y1; sy++) {
                const uint16_t *p = src + (size_t)sy * sw;
                for (int sx = x0; sx < x1; sx++) {
                    unsigned c = p[sx];
                    r += (c >> 11) & 0x1F; g += (c >> 5) & 0x3F; b += c & 0x1F; n++;
                }
            }
            if (!n) n = 1;
            dst[ty * sz + tx] = (uint16_t)(((r / n) << 11) | ((g / n) << 5) | (b / n));
        }
    }
}

static uint16_t *g_thumb_dst;
static int g_thumb_sw, g_thumb_sh;         /* 源(缩放后)尺寸 */
static int g_thumb_dw, g_thumb_dh;         /* 目标缓冲尺寸 */

/* 恒等映射写入(目标缓冲 = 源大小时就是逐像素存),平均在解码结束后做。
 * 注意不能在这里做“行累加”:jd_decomp 是外层 y、内层 x 一个 MCU 一个 MCU 回调,
 * 同一个 y 范围会被每一列 MCU 重复遍历一次,行累加只会留下最后一块的数据。 */
static int jpg_thumb_out(JDEC *jd, void *bitmap, JRECT *rect)
{
    (void)jd;
    const uint16_t *src = (const uint16_t *)bitmap;
    for (int y = rect->top; y <= rect->bottom; y++)
        for (int x = rect->left; x <= rect->right; x++) {
            uint16_t px = *src++;
            int tx = g_thumb_sw > 0 ? x * g_thumb_dw / g_thumb_sw : 0;
            int ty = g_thumb_sh > 0 ? y * g_thumb_dh / g_thumb_sh : 0;
            if (tx < g_thumb_dw && ty < g_thumb_dh) g_thumb_dst[ty * g_thumb_dw + tx] = px;
        }
    return 1;
}

static bool jpeg_to_thumb(int n, uint16_t *out, int sz)
{
    (void)n;
    long remain; FILE *f = cover_open(&remain);
    if (!f) return false;

    JDEC jd;
    jpg_src_t src = { f, remain };
    // Same shared work area as jpeg_to_box() — see note there.
    int pr = jd_prepare(&jd, jpg_in, g_scratch, JPEG_WORK_SZ, &src);
    if (pr != JDR_OK) {
        fclose(f);
        if (pr == JDR_FMT3) {                  // progressive → DC preview fallback
            uint8_t *rgb; int w, h;
            if (prog_decode(&rgb, &w, &h)) { scale_rgb_to_thumb(rgb, w, h, 3, out, sz); return true; }
        }
        return false;
    }
    /* 档位选择:1/8(sc=3) 对 4:2:0 彩色 JPEG 会解错色(实测均色从 173,154,112
     * 跳到 67,63,49),绝对不用;1/4(sc=2) 是简化 IDCT、画面发糊。
     * 封面普遍只有 400x400,全尺寸解码也只几十毫秒 → 从 sc=0 往上试,
     * 整张图装不进中间缓冲才降档。 */
    uint16_t *tmp = (uint16_t *)(g_scratch + JPEG_WORK_SZ);
    const size_t cap = (size_t)(SCRATCH_MAX - JPEG_WORK_SZ);
    uint8_t sc = 0;
    for (;;) {
        int tw = (int)jd.width >> sc, th = (int)jd.height >> sc;
        if (tw >= sz && th >= sz && (size_t)tw * th * sizeof(uint16_t) <= cap) break;
        if (sc >= 2) break;                    /* 再降就碰错色/过糊的下限 */
        sc++;
    }
    int sw = (int)jd.width >> sc, sh = (int)jd.height >> sc;
    if (sw < 1 || sh < 1 || (size_t)sw * sh * sizeof(uint16_t) > cap) {
        /* 连 sc=2 都装不下(超大图):退回直接抽样 */
        sw = sh = 0;
    }
    if (sw > 0) {
        g_thumb_sw = sw; g_thumb_sh = sh;
        g_thumb_dst = tmp;
        g_thumb_dw = sw; g_thumb_dh = sh;         /* 恒等映射 = 先整张存下 */
        memset(tmp, 0, (size_t)sw * sh * sizeof(uint16_t));
        bool ok = jd_decomp(&jd, jpg_thumb_out, sc) == JDR_OK;
        fclose(f);
        if (ok) box_avg_565(tmp, sw, sh, out, sz);
        return ok;
    }
    g_thumb_sw = (int)jd.width >> 2;
    g_thumb_sh = (int)jd.height >> 2;
    g_thumb_dst = out;
    g_thumb_dw = g_thumb_dh = sz;
    memset(out, 0, (size_t)sz * sz * sizeof(uint16_t));
    bool ok = jd_decomp(&jd, jpg_thumb_out, 2) == JDR_OK;
    fclose(f);
    return ok;
}

static bool png_to_thumb(int n, uint16_t *out, int sz)
{
    (void)n;
    long remain; FILE *f = cover_open(&remain);
    if (!f) return false;
    file_reader_t rd = { f, remain };
    g_scratch_off = 0;

    LuUserContext uc;
    luUserContextInitDefault(&uc);
    uc.readProc = file_read;      uc.readProcUserPtr = &rd;
    uc.allocProc = scratch_alloc; uc.allocProcUserPtr = NULL;
    uc.freeProc = scratch_free;   uc.freeProcUserPtr = NULL;
    uc.warnProc = NULL;

    LuImage *img = luPngReadUC(&uc);
    fclose(f);
    if (!img) return false;
    if (img->depth != 8 || img->channels < 3) return false;

    scale_rgb_to_thumb(img->data, img->width, img->height, img->channels, out, sz);
    return true;
}

// --- streaming PNG thumbnail (8-bit RGB/RGBA, non-interlaced) ---------------
// 大封面(如 960x960 RGBA 整图 3.7MB)放不进 352KB 的 g_scratch,lupng 会失败。
// 这里用 miniz 的 tinfl 边解压边逐行去掉滤镜,只采样出 sz x sz 缩略图。
#define PST_ROW_MAX 16384

static uint32_t pst_be32(const uint8_t *p)
{
    return ((uint32_t)p[0] << 24) | ((uint32_t)p[1] << 16) | ((uint32_t)p[2] << 8) | p[3];
}

/* 流式逐行缩略图的行累加器:一个目标行覆盖的多个源行逐列累加,凑满后一次平均
 * 写出。之前是每目标像素取一个源像素(960→76 每 12 个取 1),封面就是一团糊。 */
/* 行累加器每列一组:240 够全屏背景尺寸(以前是 96,全屏封面 240 会被拒) */
#define PST_SZ_MAX 240
static uint32_t g_pacc[PST_SZ_MAX][3];
static uint16_t g_pcnt[PST_SZ_MAX];

static void pst_flush(uint16_t *out, int ty, int sz)
{
    for (int tx = 0; tx < sz; tx++) {
        if (!g_pcnt[tx]) continue;
        unsigned r = g_pacc[tx][0] / g_pcnt[tx];
        unsigned g = g_pacc[tx][1] / g_pcnt[tx];
        unsigned b = g_pacc[tx][2] / g_pcnt[tx];
        out[ty * sz + tx] = (uint16_t)(((r >> 3) << 11) | ((g >> 2) << 5) | (b >> 3));
    }
    /* 源比目标小(放大)时有些目标列没采到像素 → 拿邻近的填,不要留黑点 */
    int prev = -1;
    for (int tx = 0; tx < sz; tx++) {
        if (g_pcnt[tx]) { prev = tx; continue; }
        if (prev >= 0) { out[ty * sz + tx] = out[ty * sz + prev]; continue; }
        int nx = -1;
        for (int k = tx + 1; k < sz; k++) if (g_pcnt[k]) { nx = k; break; }
        out[ty * sz + tx] = (nx >= 0) ? out[ty * sz + nx] : 0;
    }
    memset(g_pacc, 0, sizeof(g_pacc));
    memset(g_pcnt, 0, sizeof(g_pcnt));
}

static void pst_unfilter(uint8_t *row, const uint8_t *prev, int n, int bpp, uint8_t ft)
{
    for (int i = 0; i < n; i++) {
        int a = (i >= bpp) ? row[i - bpp] : 0;
        int b = prev[i];
        int c = (i >= bpp) ? prev[i - bpp] : 0;
        int v = row[i];
        switch (ft) {
        case 1: v += a; break;
        case 2: v += b; break;
        case 3: v += (a + b) >> 1; break;
        case 4: {
            int p = a + b - c;
            int pa = p > a ? p - a : a - p, pb = p > b ? p - b : b - p, pc = p > c ? p - c : c - p;
            v += (pa <= pb && pa <= pc) ? a : (pb <= pc ? b : c);
            break;
        }
        default: break;
        }
        row[i] = (uint8_t)v;
    }
}

static bool png_stream_thumb(uint16_t *out, int sz)
{
    if (sz > PST_SZ_MAX) return false;      /* 累加器装不下 */
    long remain;
    FILE *f = cover_open(&remain);
    if (!f) return false;
    memset(g_pacc, 0, sizeof(g_pacc));
    memset(g_pcnt, 0, sizeof(g_pcnt));

    uint8_t *scratch = g_scratch;
    tinfl_decompressor *d = (tinfl_decompressor *)scratch;   /* ~11KB */
    uint8_t *inbuf = scratch + 16384;                        /* 4KB */
    uint8_t *win   = scratch + 20480;                        /* 32KB 回环字典 */
    uint8_t *prev  = scratch + 53248;                        /* 16KB 上一行 */
    uint8_t *cur   = scratch + 69632;                        /* 16KB 当前行 */

    uint8_t sig[8];
    if (fread(sig, 1, 8, f) != 8 || memcmp(sig, "\x89PNG\r\n\x1a\n", 8) != 0) { fclose(f); return false; }

    bool ok = false, done = false;
    int w = 0, h = 0, ch = 0, rowbytes = 0, bpp = 0;
    int sy = 0, row_fill = 0, last_ty = -1;
    size_t win_pos = 0;
    tinfl_init(d);

    while (!done) {
        uint8_t ch8[8];
        if (fread(ch8, 1, 8, f) != 8) break;
        uint32_t len = pst_be32(ch8);
        if (!memcmp(ch8 + 4, "IHDR", 4)) {
            uint8_t ih[13];
            if (len < 13 || fread(ih, 1, 13, f) != 13) break;
            w = (int)pst_be32(ih); h = (int)pst_be32(ih + 4);
            int depth = ih[8], ctype = ih[9], inter = ih[12];
            if (len > 13) fseek(f, (long)(len - 13), SEEK_CUR);
            fseek(f, 4, SEEK_CUR);
            if (depth != 8 || inter != 0 || (ctype != 2 && ctype != 6)) break;
            ch = (ctype == 6) ? 4 : 3; bpp = ch;
            rowbytes = w * ch;
            if (w < 8 || h < 8 || rowbytes > PST_ROW_MAX) break;
            memset(prev, 0, (size_t)rowbytes);
            memset(out, 0, (size_t)sz * sz * sizeof(uint16_t));
            continue;
        }
        if (memcmp(ch8 + 4, "IDAT", 4)) {
            if (fseek(f, (long)len + 4, SEEK_CUR) != 0) break;
            continue;
        }
        uint32_t left = len;
        while (left && !done) {
            int want = left < 4096 ? (int)left : 4096;
            if (fread(inbuf, 1, (size_t)want, f) != (size_t)want) { left = 0; break; }
            left -= (uint32_t)want;
            const uint8_t *inp = inbuf;
            size_t in_avail = (size_t)want;
            for (;;) {
                size_t in_bytes = in_avail;
                size_t out_bytes = 32768 - win_pos;
                tinfl_status st = tinfl_decompress(d, inp, &in_bytes, win, win + win_pos, &out_bytes,
                    TINFL_FLAG_PARSE_ZLIB_HEADER | TINFL_FLAG_HAS_MORE_INPUT);
                /* tinfl 返回的是已消耗的字节数(不是剩余):inp 前进 in_bytes */
                inp += in_bytes;
                in_avail -= in_bytes;
                for (size_t k = 0; k < out_bytes; k++) {
                    uint8_t b = win[win_pos + k];
                    if (row_fill == 0) { cur[0] = b; row_fill = 1; }
                    else {
                        cur[row_fill++] = b;
                        if (row_fill == rowbytes + 1) {
                            pst_unfilter(cur + 1, prev, rowbytes, bpp, cur[0]);
                            if (sy < h) {
                                int ty = sy * sz / h;
                                if (ty != last_ty) {
                                    if (last_ty >= 0) pst_flush(out, last_ty, sz);
                                    last_ty = ty;
                                }
                                /* 本行每个源像素累加到它所属的目标列 */
                                const uint8_t *rp = cur + 1;
                                for (int x = 0; x < w; x++) {
                                    int tx = x * sz / w;
                                    const uint8_t *p = rp + (size_t)x * ch;
                                    g_pacc[tx][0] += p[0]; g_pacc[tx][1] += p[1]; g_pacc[tx][2] += p[2];
                                    g_pcnt[tx]++;
                                }
                            }
                            memcpy(prev, cur + 1, (size_t)rowbytes);
                            row_fill = 0; sy++;
                        }
                    }
                }
                win_pos = (win_pos + out_bytes) & 32767;
                if (st == TINFL_STATUS_DONE) { done = true; break; }
                if (st == TINFL_STATUS_NEEDS_MORE_INPUT) break;
                if (st == TINFL_STATUS_HAS_MORE_OUTPUT) continue;
                goto out;
            }
        }
        fseek(f, 4, SEEK_CUR);              /* IDAT CRC */
        if (done) { ok = sy > 0; break; }
    }
out:
    fclose(f);
    if (sy > 0 && last_ty >= 0) pst_flush(out, last_ty, sz);   /* 最后一段目标行 */
    return ok && sy > 0;
}

bool cover_thumb(const char *path, uint16_t *out, int sz)
{
    // Decoded on demand for visible rows; the caller keeps a small RAM ring
    // (g_meta) so on-screen thumbnails are not re-decoded. No on-disk cache.
    bool is_png = false;
    int n = cover_load(path, &is_png);
    if (n <= 0) return false;
    if (is_png) {
        if (png_stream_thumb(out, sz)) return true;   /* 大 PNG 封面流式解码 */
        return png_to_thumb(n, out, sz);               /* 小图/调色板回退 lupng */
    }
    return jpeg_to_thumb(n, out, sz);
}

