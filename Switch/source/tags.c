// MuMuPlayer Switch - metadata reader implementation
#include "tags.h"
#include "util.h"
#include "log.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>

void tags_init(Tags* t)
{
    memset(t, 0, sizeof(*t));
}

void tags_free(Tags* t)
{
    if (t->cover) { free(t->cover); t->cover = NULL; t->cover_len = 0; }
}

static long fsize(const char* p)
{
    struct stat st;
    return (stat(p, &st) == 0) ? (long)st.st_size : -1;
}

static unsigned char* read_at(const char* path, long off, size_t len, size_t* got)
{
    FILE* fp = fopen(path, "rb");
    if (!fp) return NULL;
    if (fseek(fp, off, SEEK_SET) != 0) { fclose(fp); return NULL; }
    unsigned char* b = (unsigned char*)malloc(len + 1);
    if (!b) { fclose(fp); return NULL; }
    size_t r = fread(b, 1, len, fp);
    fclose(fp);
    b[r] = 0;
    if (got) *got = r;
    return b;
}

static unsigned be32(const unsigned char* p)
{
    return ((unsigned)p[0] << 24) | ((unsigned)p[1] << 16) |
           ((unsigned)p[2] << 8) | p[3];
}

static unsigned le32(const unsigned char* p)
{
    return ((unsigned)p[3] << 24) | ((unsigned)p[2] << 16) |
           ((unsigned)p[1] << 8) | p[0];
}

static unsigned syncsafe(const unsigned char* p)
{
    return ((unsigned)(p[0] & 0x7f) << 21) | ((unsigned)(p[1] & 0x7f) << 14) |
           ((unsigned)(p[2] & 0x7f) << 7) | (p[3] & 0x7f);
}

static void strip_nul(char* s)
{
    size_t n = strlen(s);
    while (n && (s[n - 1] == ' ' || s[n - 1] == '\0')) s[--n] = 0;
}

// ID3 text encoding 0..3 -> utf-8
static void id3_text(unsigned char enc, const unsigned char* raw, int len, char* out, int cap)
{
    out[0] = 0;
    if (len <= 0) return;
    if (enc == 0) latin1_to_utf8(raw, len, out, cap);
    else if (enc == 1) mu_utf16_to_utf8(raw, len, 0, out, cap);
    else if (enc == 2) mu_utf16_to_utf8(raw, len, 1, out, cap);
    else {
        int n = len < cap - 1 ? len : cap - 1;
        memcpy(out, raw, (size_t)n);
        out[n] = 0;
    }
    strip_nul(out);
}

static int id3_parse(const char* path, Tags* t, int want_cover)
{
    size_t got = 0;
    unsigned char* hdr = read_at(path, 0, 10, &got);
    if (!hdr || got < 10 || memcmp(hdr, "ID3", 3) != 0) { free(hdr); return -1; }
    int ver = hdr[3];
    int flags = hdr[5];
    unsigned size = syncsafe(hdr + 6);
    free(hdr);
    if (size > 8u * 1024u * 1024u) size = 8u * 1024u * 1024u;

    size_t blen = 0;
    unsigned char* body = read_at(path, 10, size, &blen);
    if (!body || blen < 10) { free(body); return -1; }

    int off = 0;
    if (flags & 0x40) {                      // extended header
        if (ver == 4) off += (int)syncsafe(body);
        else off += 4 + (int)be32(body);
        if (off < 0 || (size_t)off >= blen) off = 0;
    }
    int isv22 = (ver == 2);
    int idlen = isv22 ? 3 : 4;
    int hdrlen = isv22 ? 6 : 10;

    while (off + hdrlen <= (int)blen) {
        char id[5] = { 0, 0, 0, 0, 0 };
        memcpy(id, body + off, (size_t)idlen);
        if (id[0] < 0x20 || id[0] >= 0x7f) break;
        int fsz;
        if (isv22) fsz = ((int)body[off + 3] << 16) | ((int)body[off + 4] << 8) | body[off + 5];
        else if (ver == 4) fsz = (int)syncsafe(body + off + 4);
        else fsz = (int)be32(body + off + 4);
        const unsigned char* fd = body + off + hdrlen;
        int avail = (int)blen - off - hdrlen;
        if (fsz <= 0 || avail < fsz) break;
        off += hdrlen + fsz;

        int is_title = !strcmp(id, "TIT2") || !strcmp(id, "TT2");
        int is_artist = !strcmp(id, "TPE1") || !strcmp(id, "TP1");
        int is_album = !strcmp(id, "TALB") || !strcmp(id, "TAL");
        if (is_title || is_artist || is_album) {
            char tmp[256];
            id3_text(fd[0], fd + 1, fsz - 1, tmp, sizeof(tmp));
            if (!tmp[0]) continue;
            if (is_title && !t->title[0]) snprintf(t->title, sizeof(t->title), "%s", tmp);
            else if (is_artist && !t->artist[0]) snprintf(t->artist, sizeof(t->artist), "%s", tmp);
            else if (is_album && !t->album[0]) snprintf(t->album, sizeof(t->album), "%s", tmp);
            continue;
        }
        if (want_cover && !t->cover && (!strcmp(id, "APIC") || !strcmp(id, "PIC"))) {
            unsigned char enc = fd[0];
            const unsigned char* p = fd + 1;
            int left = fsz - 1;
            if (isv22) {
                if (left < 3) continue;
                p += 3; left -= 3;                    // 3-char image format
            } else {
                int ml = 0;
                while (ml < left && p[ml]) ml++;       // mime, latin1
                if (ml >= left) continue;
                p += ml + 1; left -= ml + 1;
            }
            if (left < 1) continue;
            p += 1; left -= 1;                          // picture type
            if (enc == 1 || enc == 2) {
                int i = 0;
                while (i + 1 < left) { if (!p[i] && !p[i + 1]) break; i += 2; }
                p += i + 2; left -= i + 2;
            } else {
                int i = 0;
                while (i < left && p[i]) i++;
                p += i + 1; left -= i + 1;
            }
            if (left > 200) {
                t->cover = (unsigned char*)malloc((size_t)left);
                if (t->cover) { memcpy(t->cover, p, (size_t)left); t->cover_len = left; }
            }
        }
    }
    free(body);
    return 0;
}

static void id3v1_fallback(const char* path, Tags* t)
{
    long sz = fsize(path);
    if (sz < 128) return;
    size_t got = 0;
    unsigned char* b = read_at(path, sz - 128, 128, &got);
    if (!b || got < 128 || memcmp(b, "TAG", 3) != 0) { free(b); return; }
    char tmp[40];
    for (int i = 0; i < 3; i++) {
        static const int off[] = { 3, 33, 63 };
        static const int cap[] = { 30, 30, 30 };
        int o = off[i], c = cap[i];
        memcpy(tmp, b + o, (size_t)c);
        tmp[c] = 0;
        latin1_to_utf8((const unsigned char*)tmp, c, tmp, sizeof(tmp));
        strip_nul(tmp);
        if (!tmp[0]) continue;
        if (i == 0 && !t->title[0]) snprintf(t->title, sizeof(t->title), "%s", tmp);
        if (i == 1 && !t->artist[0]) snprintf(t->artist, sizeof(t->artist), "%s", tmp);
        if (i == 2 && !t->album[0]) snprintf(t->album, sizeof(t->album), "%s", tmp);
    }
    free(b);
}

// ---------------- FLAC ----------------
static int flac_parse(const char* path, Tags* t, int want_cover, double* dur)
{
    size_t got = 0;
    unsigned char* hdr = read_at(path, 0, 4, &got);
    if (!hdr || got < 4 || memcmp(hdr, "fLaC", 4) != 0) { free(hdr); return -1; }
    free(hdr);

    FILE* fp = fopen(path, "rb");
    if (!fp) return -1;
    long pos = 4;
    for (;;) {
        unsigned char b0;
        if (fseek(fp, pos, SEEK_SET) || fread(&b0, 1, 1, fp) != 1) break;
        int last = b0 & 0x80;
        int type = b0 & 0x7f;
        unsigned char ln3[3];
        if (fread(ln3, 1, 3, fp) != 3) break;
        unsigned len = ((unsigned)ln3[0] << 16) | ((unsigned)ln3[1] << 8) | ln3[2];
        long data = pos + 4;
        if (len > 8u * 1024u * 1024u) break;
        size_t rd = 0;
        unsigned char* blk = (len && (type == 0 || type == 4 || (want_cover && type == 6)))
                             ? read_at(path, data, len, &rd) : NULL;
        if (blk && rd == len) {
            if (type == 0 && rd >= 18 && dur && !*dur) {
                unsigned v = be32(blk + 10);
                unsigned sr = v >> 12;
                unsigned long long total = ((unsigned long long)(v & 0x0F) << 32) | be32(blk + 14);
                if (sr && total) *dur = (double)total / (double)sr;
            } else if (type == 4) {
                size_t p = 0;
                if (p + 4 <= rd) {
                    unsigned vl = le32(blk + p); p += 4 + vl;
                    if (p + 4 <= rd) {
                        unsigned cnt = le32(blk + p); p += 4;
                        for (unsigned i = 0; i < cnt && p + 4 <= rd; i++) {
                            unsigned cl = le32(blk + p); p += 4;
                            if (p + cl > rd) break;
                            char* item = (char*)blk + p; p += cl;
                            char* eq = memchr(item, '=', cl);
                            if (!eq) continue;
                            int klen = (int)(eq - item);
                            int vlen = (int)(cl) - klen - 1;
                            char key[24] = { 0 };
                            if (klen >= (int)sizeof(key)) continue;
                            for (int k = 0; k < klen; k++)
                                key[k] = (char)((item[k] >= 'a' && item[k] <= 'z') ? item[k] - 32 : item[k]);
                            const char* src = eq + 1;
                            if (!strcmp(key, "TITLE") && !t->title[0]) {
                                int n = vlen < (int)sizeof(t->title) - 1 ? vlen : (int)sizeof(t->title) - 1;
                                memcpy(t->title, src, (size_t)n); t->title[n] = 0;
                            } else if (!strcmp(key, "ARTIST") && !t->artist[0]) {
                                int n = vlen < (int)sizeof(t->artist) - 1 ? vlen : (int)sizeof(t->artist) - 1;
                                memcpy(t->artist, src, (size_t)n); t->artist[n] = 0;
                            } else if (!strcmp(key, "ALBUM") && !t->album[0]) {
                                int n = vlen < (int)sizeof(t->album) - 1 ? vlen : (int)sizeof(t->album) - 1;
                                memcpy(t->album, src, (size_t)n); t->album[n] = 0;
                            }
                        }
                    }
                }
            } else if (type == 6 && want_cover && !t->cover) {
                size_t p = 16;
                if (p + 4 <= rd) {
                    unsigned ml = le32(blk + p); p += 4 + ml;
                    if (p + 4 <= rd) {
                        unsigned dl = le32(blk + p); p += 4 + dl;
                        if (p + 4 <= rd) {
                            unsigned il = le32(blk + p); p += 4;
                            if (il > 200 && p + il <= rd) {
                                t->cover = (unsigned char*)malloc(il);
                                if (t->cover) {
                                    memcpy(t->cover, blk + p, il);
                                    t->cover_len = (int)il;
                                }
                            }
                        }
                    }
                }
            }
        }
        free(blk);
        pos = data + (long)len;
        if (last) break;
    }
    fclose(fp);
    return 0;
}

// ---------------- MP4 / M4A ----------------
static int mp4_walk(const unsigned char* buf, size_t len, Tags* t, int want_cover, double* dur);

static int mp4_parse(const char* path, Tags* t, int want_cover, double* dur)
{
    long sz = fsize(path);
    if (sz < 16) return -1;
    size_t head = (size_t)(sz > (3L << 20) ? (3L << 20) : sz);
    size_t rd = 0;
    unsigned char* buf = read_at(path, 0, head, &rd);
    if (!buf) return -1;
    int found = mp4_walk(buf, rd, t, want_cover, dur);
    if ((want_cover && !t->cover) || (dur && !*dur)) {
        size_t tail = 0;
        if (sz > (long)head + 1024) {
            unsigned char* tb = read_at(path, sz - (1 << 20), (size_t)(sz - (1L << 20) < (1 << 20) ? sz - (1L << 20) : (1 << 20)), &tail);
            if (tb) { mp4_walk(tb, tail, t, want_cover, dur); free(tb); }
        }
    }
    free(buf);
    return found;
}

static int mp4_walk(const unsigned char* buf, size_t len, Tags* t, int want_cover, double* dur)
{
    size_t i = 0;
    int hit = 0;
    while (i + 8 <= len) {
        unsigned sz = be32(buf + i);
        const unsigned char* typ = buf + i + 4;
        if (sz < 8) {
            if (sz == 1 && i + 16 <= len) {
                unsigned long long big = 0;
                for (int k = 0; k < 8; k++) big = (big << 8) | buf[i + 8 + k];
                sz = (unsigned)(big > len ? len : big);
            } else break;
        }
        if (i + sz > len) sz = (unsigned)(len - i);
        if (!memcmp(typ, "moov", 4) || !memcmp(typ, "udta", 4) ||
            !memcmp(typ, "ilst", 4) || !memcmp(typ, "meta", 4)) {
            size_t sub = i + 8 + (!memcmp(typ, "meta", 4) ? 4 : 0);
            if (sub < i + sz) hit |= mp4_walk(buf + sub, sz - (sub - i), t, want_cover, dur);
        } else if (!memcmp(typ, "mvhd", 4) && dur && !*dur && sz >= 28) {
            const unsigned char* p = buf + i + 8;
            int version = p[0];
            unsigned ts = 0; unsigned long long du = 0;
            if (version == 1) {
                if (sz >= 40) {
                    ts = be32(p + 20);
                    du = ((unsigned long long)be32(p + 24) << 32) | be32(p + 28);
                }
            } else {
                ts = be32(p + 12);
                du = be32(p + 16);
            }
            if (ts && du) *dur = (double)du / (double)ts;
        } else if (sz >= 16 && (want_cover || t->title[0] == 0 || t->artist[0] == 0 || t->album[0] == 0)) {
            const char* key = NULL;
            if (!memcmp(typ, "\xa9" "nam", 5)) key = "title";
            else if (!memcmp(typ, "\xa9" "ART", 5)) key = "artist";
            else if (!memcmp(typ, "\xa9" "alb", 5)) key = "album";
            else if (!memcmp(typ, "covr", 4)) key = "cover";
            if (key) {
                size_t p = i + 8;
                while (p + 8 <= i + sz) {
                    unsigned dsz = be32(buf + p);
                    if (dsz < 8 || p + dsz > i + sz) break;
                    if (!memcmp(buf + p + 4, "data", 4) && dsz > 16) {
                        const unsigned char* pl = buf + p + 16;
                        unsigned pn = dsz - 16;
                        if (!strcmp(key, "cover")) {
                            if (want_cover && !t->cover && pn > 100) {
                                t->cover = (unsigned char*)malloc(pn);
                                if (t->cover) { memcpy(t->cover, pl, pn); t->cover_len = (int)pn; }
                                hit = 1;
                            }
                        } else {
                            char* dst = !strcmp(key, "title") ? t->title
                                      : !strcmp(key, "artist") ? t->artist : t->album;
                            int cap = !strcmp(key, "title") ? (int)sizeof(t->title)
                                  : !strcmp(key, "artist") ? (int)sizeof(t->artist) : (int)sizeof(t->album);
                            if (!dst[0]) {
                                int n = pn < (unsigned)(cap - 1) ? (int)pn : cap - 1;
                                memcpy(dst, pl, (size_t)n);
                                dst[n] = 0;
                                hit = 1;
                            }
                        }
                        break;
                    }
                    p += dsz;
                }
            }
        }
        i += sz;
    }
    return hit;
}

// ---------------- duration probes ----------------
static const int BR_V1L3[16] = { 0,32,40,48,56,64,80,96,112,128,160,192,224,256,320,0 };
static const int BR_V1L2[16] = { 0,32,48,56,64,80,96,112,128,160,192,224,256,320,384,0 };
static const int BR_V2L3[16] = { 0,8,16,24,32,40,48,56,64,80,96,112,128,144,160,0 };
static const int RATE_V1[4] = { 44100,48000,32000,0 };
static const int RATE_V2[4] = { 22050,24000,16000,0 };
static const int RATE_V25[4] = { 11025,12000,8000,0 };

static double dur_mp3(const char* path)
{
    long size = fsize(path);
    if (size < 64) return 0.0;
    long start = 0;
    size_t got = 0;
    unsigned char* h = read_at(path, 0, 10, &got);
    if (h && got >= 10 && !memcmp(h, "ID3", 3)) {
        start = 10 + (long)syncsafe(h + 6);
        if (h[5] & 0x10) start += 10;
    }
    free(h);
    size_t win = (size_t)(size - start > 65536 ? 65536 : size - start);
    unsigned char* buf = read_at(path, start, win, &got);
    if (!buf) return 0.0;
    double out = 0.0;
    for (size_t i = 0; i + 4 < got; i++) {
        if (buf[i] != 0xFF || (buf[i + 1] & 0xE0) != 0xE0) continue;
        int vbits = (buf[i + 1] >> 3) & 3;
        int lbits = (buf[i + 1] >> 1) & 3;
        if (vbits == 1 || lbits == 0) continue;
        int layer = (lbits == 1) ? 3 : (lbits == 2) ? 2 : 1;
        if (layer == 1) break;
        const int* br;
        int spf, factor, rate;
        const int* rates;
        if (vbits == 3) { rates = RATE_V1; br = (layer == 3) ? BR_V1L3 : BR_V1L2; spf = 1152; factor = 144; }
        else if (vbits == 2) { rates = RATE_V2; br = (layer == 3) ? BR_V2L3 : BR_V2L3; spf = 576; factor = 72; }
        else { rates = RATE_V25; br = BR_V2L3; spf = 576; factor = 72; }
        int bri = (buf[i + 2] >> 4) & 15;
        int sri = (buf[i + 2] >> 2) & 3;
        int pad = (buf[i + 2] >> 1) & 1;
        int kbps = br[bri];
        rate = rates[sri];
        if (vbits != 3 && layer == 2) { spf = 576; }
        if (!kbps || !rate) continue;
        int flen = factor * kbps * 1000 / rate + pad;
        if (flen <= 0) continue;
        size_t segend = i + (size_t)flen + 96;
        if (segend > got) segend = got;
        // Xing / Info header carries the exact frame count
        for (size_t k = i; k + 12 < segend; k++) {
            if (!memcmp(buf + k, "Xing", 4) || !memcmp(buf + k, "Info", 4)) {
                if ((be32(buf + k + 4)) & 1u) {
                    unsigned frames = be32(buf + k + 8);
                    if (frames) { out = (double)frames * spf / rate; break; }
                }
            }
        }
        if (out) break;
        for (size_t k = i; k + 18 < segend; k++) {
            if (!memcmp(buf + k, "VBRI", 4)) {
                unsigned frames = be32(buf + k + 14);
                if (frames) { out = (double)frames * spf / rate; break; }
            }
        }
        if (out) break;
        long audio = size - start - 128;
        if (audio > 0) out = (double)audio * 8.0 / ((double)kbps * 1000.0);
        break;
    }
    free(buf);
    return out;
}

static double dur_flac(const char* path)
{
    double d = 0.0;
    Tags t;
    tags_init(&t);
    flac_parse(path, &t, 0, &d);
    tags_free(&t);
    return d;
}

static double dur_wav(const char* path)
{
    long size = fsize(path);
    if (size < 44) return 0.0;
    size_t got = 0;
    unsigned char* hdr = read_at(path, 0, 12, &got);
    if (!hdr || got < 12 || memcmp(hdr, "RIFF", 4) || memcmp(hdr + 8, "WAVE", 4)) { free(hdr); return 0.0; }
    free(hdr);
    unsigned byte_rate = 0;
    double out = 0.0;
    long pos = 12;
    FILE* fp = fopen(path, "rb");
    if (!fp) return 0.0;
    while (pos + 8 <= size) {
        unsigned char ch[8];
        if (fseek(fp, pos, SEEK_SET) || fread(ch, 1, 8, fp) != 8) break;
        unsigned len = le32(ch + 4);
        if (!memcmp(ch, "fmt ", 4) && len >= 12) {
            unsigned char f[16];
            if (fread(f, 1, 16, fp) == 16) byte_rate = le32(f + 8);
        } else if (!memcmp(ch, "data", 4)) {
            if (!byte_rate) break;
            unsigned long long n = len;
            if (n == 0 || n == 0xFFFFFFFFu || pos + 8 + (long)n > size)
                n = (unsigned long long)(size - (pos + 8));
            out = (double)n / (double)byte_rate;
            break;
        }
        pos += 8 + (long)len + (long)(len & 1);
    }
    fclose(fp);
    return out;
}

static double dur_mp4(const char* path)
{
    double d = 0.0;
    Tags t;
    tags_init(&t);
    mp4_parse(path, &t, 0, &d);
    tags_free(&t);
    return d;
}

double tags_duration(const char* path)
{
    if (has_suffix_ic(path, ".mp3")) return dur_mp3(path);
    if (has_suffix_ic(path, ".flac")) return dur_flac(path);
    if (has_suffix_ic(path, ".wav") || has_suffix_ic(path, ".wave")) return dur_wav(path);
    if (has_suffix_ic(path, ".m4a") || has_suffix_ic(path, ".m4b") ||
        has_suffix_ic(path, ".mp4") || has_suffix_ic(path, ".m4v") ||
        has_suffix_ic(path, ".mov") || has_suffix_ic(path, ".aac")) return dur_mp4(path);
    return 0.0;
}

int tags_read(const char* path, Tags* t)
{
    tags_init(t);
    double dur = 0.0;
    if (has_suffix_ic(path, ".flac")) flac_parse(path, t, 1, &dur);
    else if (has_suffix_ic(path, ".m4a") || has_suffix_ic(path, ".m4b") ||
             has_suffix_ic(path, ".mp4") || has_suffix_ic(path, ".mov"))
        mp4_parse(path, t, 1, &dur);
    else {
        id3_parse(path, t, 1);
        if (!t->title[0] && !t->artist[0] && !t->album[0]) id3v1_fallback(path, t);
    }
    t->duration = dur ? dur : tags_duration(path);
    return 0;
}

int tags_cover(const char* path, unsigned char** out, int* out_len)
{
    Tags t;
    tags_init(&t);
    if (has_suffix_ic(path, ".flac")) { double d = 0; flac_parse(path, &t, 1, &d); }
    else if (has_suffix_ic(path, ".m4a") || has_suffix_ic(path, ".mp4") ||
             has_suffix_ic(path, ".mov")) { double d = 0; mp4_parse(path, &t, 1, &d); }
    else id3_parse(path, &t, 1);
    if (!t.cover) { tags_free(&t); return -1; }
    *out = t.cover;
    *out_len = t.cover_len;
    return 0;
}
