// MuMuPlayer Switch - playback engine
// One long-lived decode thread owns the ffmpeg contexts (SD reads are fast, no
// demux/queue threads needed). The main loop only sets flags and polls state.
#include "player.h"
#include "audio.h"
#include "log.h"
#include "util.h"
#include <switch.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#include <pthread.h>
#include <unistd.h>
#include <libavformat/avformat.h>
#include <libavcodec/avcodec.h>
#include <libswresample/swresample.h>
#include <libavutil/opt.h>
#include <libavutil/channel_layout.h>
#include <libavutil/samplefmt.h>

#define ARATE 48000
#define ACH   2

/* ---------------- EQ: 10 peaking biquads in series ---------------- */
typedef struct { float b0, b1, b2, a1, a2; float x1, x2, y1, y2; } Biquad;
static Biquad g_eq[10][ACH];
static float  g_eq_pre = 1.0f;         // headroom trim when boosting hard
static int    g_eq_on = 0;
static pthread_mutex_t g_eqm = PTHREAD_MUTEX_INITIALIZER;
static const int EQ_HZ[10] = { 31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000 };

static void eq_calc(Biquad* q, double f, double gain_db, double sr, double Q)
{
    double A = pow(10.0, gain_db / 40.0);
    double w0 = 2.0 * M_PI * f / sr;
    double cw = cos(w0);
    double alpha = sin(w0) / (2.0 * Q);
    double a0 = 1.0 + alpha / A;
    q->b0 = (float)((1.0 + alpha * A) / a0);
    q->b1 = (float)((-2.0 * cw) / a0);
    q->b2 = (float)((1.0 - alpha * A) / a0);
    q->a1 = (float)((-2.0 * cw) / a0);
    q->a2 = (float)((1.0 - alpha / A) / a0);
    q->x1 = q->x2 = q->y1 = q->y2 = 0.0f;
}

void player_set_eq(int enabled, const int gains[10])
{
    pthread_mutex_lock(&g_eqm);
    g_eq_on = enabled ? 1 : 0;
    if (g_eq_on) {
        double maxg = 0;
        for (int i = 0; i < 10; i++) if (gains[i] > maxg) maxg = gains[i];
        g_eq_pre = maxg > 6.0 ? (float)(pow(10.0, -(maxg - 6.0) / 20.0)) : 1.0f;
        for (int i = 0; i < 10; i++)
            for (int c = 0; c < ACH; c++)
                eq_calc(&g_eq[i][c], EQ_HZ[i], (double)gains[i], ARATE, 1.1);
    }
    pthread_mutex_unlock(&g_eqm);
}

static void eq_reset(void)
{
    pthread_mutex_lock(&g_eqm);
    for (int i = 0; i < 10; i++)
        for (int c = 0; c < ACH; c++)
            g_eq[i][c].x1 = g_eq[i][c].x2 = g_eq[i][c].y1 = g_eq[i][c].y2 = 0.0f;
    pthread_mutex_unlock(&g_eqm);
}

static inline float clampf(float v)
{
    if (v > 0.999f) return 0.999f;
    if (v < -0.999f) return -0.999f;
    return v;
}

static void eq_run(float* s, int samples)
{
    if (!g_eq_on) return;
    pthread_mutex_lock(&g_eqm);
    for (int i = 0; i < samples; i++) {
        for (int c = 0; c < ACH; c++) {
            float x = s[i * ACH + c] * g_eq_pre;
            for (int b = 0; b < 10; b++) {
                Biquad* q = &g_eq[b][c];
                float y = q->b0 * x + q->b1 * q->x1 + q->b2 * q->x2
                        - q->a1 * q->y1 - q->a2 * q->y2;
                q->x2 = q->x1; q->x1 = x;
                q->y2 = q->y1; q->y1 = y;
                x = y;
            }
            s[i * ACH + c] = clampf(x);
        }
    }
    pthread_mutex_unlock(&g_eqm);
}

/* ---------------- shared state ---------------- */
static pthread_mutex_t g_m = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t  g_c = PTHREAD_COND_INITIALIZER;
static pthread_t g_th;
static int  g_run = 0;
static int  g_seq = 0;            // bumped on every request
static int  g_seen = 0;
static char g_path[SONG_PATH];
static double g_start = 0;
static int  g_stopreq = 0;

static volatile int    g_paused = 0;
static volatile int    g_active = 0;
static volatile int    g_ended = 0;
static volatile int    g_seekreq = 0;
static volatile double g_seekto = 0;
static volatile double g_dur = 0;
static volatile double g_base = 0;         // seconds at the last seek/start
static volatile long   g_sent = 0;         // output samples since g_base
static volatile double g_pause_pos = 0;

static double pos_locked(void)
{
    if (g_paused) return g_pause_pos;
    double lat = audio_latency_ms() / 1000.0;
    double v = g_base + (double)g_sent / (double)ARATE - lat;
    if (v < 0) v = 0;
    if (g_dur > 0 && v > g_dur) v = g_dur;
    return v;
}

double player_pos(Player* p)
{
    (void)p;
    return pos_locked();
}

double player_dur(Player* p)
{
    (void)p;
    return g_dur;
}

int player_ended(Player* p) { (void)p; return g_ended; }
int player_active(Player* p) { (void)p; return g_active; }
int player_is_paused(const Player* p) { (void)p; return g_paused; }

static void decode_file(const char* path, double start)
{
    AVFormatContext* fmt = NULL;
    AVCodecContext* ctx = NULL;
    SwrContext* swr = NULL;
    AVFrame* fr = NULL;
    AVPacket* pkt = NULL;
    float* fbuf = NULL;
    int16_t* sbuf = NULL;
    int aidx = -1;
    int rc = -1;
    int logged_first = 0;

    char target[SONG_PATH + 8];
    if (strncmp(path, "file:", 5) == 0) snprintf(target, sizeof(target), "%s", path);
    else snprintf(target, sizeof(target), "file:%s", path);

    fmt = avformat_alloc_context();
    if (!fmt) goto out;
    if (avformat_open_input(&fmt, target, NULL, NULL) < 0) {
        mlog("player: open fail %s", path);
        goto out;
    }
    if (avformat_find_stream_info(fmt, NULL) < 0) { mlog("player: no streams %s", path); goto out; }
    for (unsigned i = 0; i < fmt->nb_streams; i++)
        if (fmt->streams[i]->codecpar->codec_type == AVMEDIA_TYPE_AUDIO) { aidx = (int)i; break; }
    if (aidx < 0) { mlog("player: no audio stream %s", path); goto out; }

    const AVCodec* dec = avcodec_find_decoder(fmt->streams[aidx]->codecpar->codec_id);
    if (!dec) { mlog("player: no decoder"); goto out; }
    ctx = avcodec_alloc_context3(dec);
    if (!ctx) goto out;
    if (avcodec_parameters_to_context(ctx, fmt->streams[aidx]->codecpar) < 0) goto out;
    ctx->thread_count = 1;          // audio decoders are fine single-threaded
    if (avcodec_open2(ctx, dec, NULL) < 0) { mlog("player: codec open fail"); goto out; }
    mlog("player: open ok %s codec=%s sr=%d dur=%.1fs", path, dec->name,
         ctx->sample_rate, fmt->duration > 0 ? (double)fmt->duration / AV_TIME_BASE : 0.0);

    AVChannelLayout outl = AV_CHANNEL_LAYOUT_STEREO;
    if (swr_alloc_set_opts2(&swr, &outl, AV_SAMPLE_FMT_FLT, ARATE,
                            &ctx->ch_layout, ctx->sample_fmt, ctx->sample_rate, 0, NULL) < 0
        || !swr || swr_init(swr) < 0) {
        mlog("player: swr init fail");
        goto out;
    }
    fr = av_frame_alloc();
    pkt = av_packet_alloc();
    fbuf = (float*)malloc(65536 * ACH * sizeof(float));
    sbuf = (int16_t*)malloc(65536 * ACH * sizeof(int16_t));
    if (!fr || !pkt || !fbuf || !sbuf) goto out;

    g_dur = fmt->duration > 0 ? (double)fmt->duration / (double)AV_TIME_BASE : 0.0;
    g_sent = 0;
    g_base = 0;
    eq_reset();
    audio_flush();

    if (start > 0.5 && g_dur > 0) {
        int64_t ts = (int64_t)(start * (double)AV_TIME_BASE);
        mlog("player: resume seek %.1fs ->", start);
        int sr = av_seek_frame(fmt, -1, ts, AVSEEK_FLAG_BACKWARD);
        mlog("player: av_seek_frame rc=%d", sr);
        if (sr >= 0) {
            avcodec_flush_buffers(ctx);
            g_base = start;
            g_sent = 0;
        }
    }
    g_active = 1;
    g_ended = 0;
    rc = 0;
    mlog("player: playing %s (dur %.1fs)", path, g_dur);

    while (g_run) {
        pthread_mutex_lock(&g_m);
        int newer = (g_seq != g_seen);
        int stopreq = g_stopreq;
        pthread_mutex_unlock(&g_m);
        if (newer || stopreq) { rc = 0; goto out; }

        if (g_paused) { usleep(25000); continue; }

        if (g_seekreq) {
            double to = g_seekto;
            g_seekreq = 0;
            if (to < 0) to = 0;
            if (g_dur > 0 && to > g_dur) to = g_dur;
            int64_t ts = (int64_t)(to * (double)AV_TIME_BASE);
            mlog("player: seek to %.1fs", to);
            int sr = av_seek_frame(fmt, -1, ts, AVSEEK_FLAG_BACKWARD);
            mlog("player: seek rc=%d", sr);
            if (sr >= 0) {
                avcodec_flush_buffers(ctx);
                g_base = to;
                g_sent = 0;
                g_pause_pos = to;
                audio_flush();
                eq_reset();
            }
            continue;
        }

        int r = av_read_frame(fmt, pkt);
        if (r < 0) {
            if (r == AVERROR_EOF) {
                // let the ring drain so the tail of the song is not cut off
                int guard = 0;
                while (g_run && audio_buffered_ms() > 60 && guard++ < 200) usleep(30000);
                pthread_mutex_lock(&g_m);
                int still = (g_seq == g_seen) && !g_stopreq;
                pthread_mutex_unlock(&g_m);
                if (still) { g_sent = (long)(g_dur > 0 ? g_dur * ARATE : g_sent); g_ended = 1; }
            }
            goto out;
        }
        if (pkt->stream_index != aidx) { av_packet_unref(pkt); continue; }
        if (avcodec_send_packet(ctx, pkt) == 0) {
            while (avcodec_receive_frame(ctx, fr) == 0) {
                int delay = swr_get_delay(swr, ctx->sample_rate);
                int outn = swr_get_out_samples(swr, fr->nb_samples + delay);
                if (outn > 65536) outn = 65536;
                if (outn <= 0) { av_frame_unref(fr); continue; }
                int got = swr_convert(swr, (uint8_t*[]){ (uint8_t*)fbuf, NULL }, outn,
                                      (const uint8_t**)fr->extended_data, fr->nb_samples);
                if (got > 0) {
                    eq_run(fbuf, got);
                    for (int i = 0; i < got * ACH; i++) {
                        float v = fbuf[i];
                        int s = (int)(v >= 0 ? v * 32767.0f : v * 32768.0f);
                        if (s > 32767) s = 32767;
                        if (s < -32768) s = -32768;
                        sbuf[i] = (int16_t)s;
                    }
                    audio_push(sbuf, got);
                    g_sent += got;
                    if (!logged_first) { logged_first = 1; mlog("player: first audio %d samples", got); }
                }
                av_frame_unref(fr);
                // keep the buffer modest so seek/pause stay responsive
                while (audio_buffered_ms() > 900 && g_run) {
                    pthread_mutex_lock(&g_m);
                    int newer2 = (g_seq != g_seen) || g_stopreq;
                    pthread_mutex_unlock(&g_m);
                    if (newer2 || g_paused || g_seekreq) break;
                    usleep(20000);
                }
            }
        }
        av_packet_unref(pkt);
    }

out:
    if (pkt) av_packet_free(&pkt);
    if (fr) av_frame_free(&fr);
    if (swr) swr_free(&swr);
    if (ctx) avcodec_free_context(&ctx);
    if (fmt) avformat_close_input(&fmt);
    free(fbuf);
    free(sbuf);
    g_active = 0;
    if (rc != 0) {
        g_ended = 1;                 // treat a broken file as "finished"
        mlog("player: open failed, marked ended: %s", path);
    }
}

static void* dec_thread(void* arg)
{
    (void)arg;
    for (;;) {
        char path[SONG_PATH];
        double start;
        pthread_mutex_lock(&g_m);
        while (g_run && g_seq == g_seen)
            pthread_cond_wait(&g_c, &g_m);
        if (!g_run) { pthread_mutex_unlock(&g_m); break; }
        g_seen = g_seq;
        int stop = g_stopreq;
        g_stopreq = 0;
        snprintf(path, sizeof(path), "%s", g_path);
        start = g_start;
        pthread_mutex_unlock(&g_m);

        if (stop) { g_sent = 0; g_base = 0; audio_flush(); continue; }
        if (!path[0]) { audio_flush(); continue; }
        decode_file(path, start);
    }
    return NULL;
}

int player_open_system(void)
{
    if (g_run) return 0;
    g_run = 1;
    pthread_attr_t at;
    pthread_attr_init(&at);
    // one thread does open + probe + decode + seek; give it the same headroom
    // as a full main-thread avformat_open_input (MuMuTV opens on main thread)
    pthread_attr_setstacksize(&at, 1024 * 1024);
    int rc = pthread_create(&g_th, &at, dec_thread, NULL);
    pthread_attr_destroy(&at);
    if (rc != 0) { g_run = 0; mlog("player: thread create fail %d", rc); return -1; }
    mlog("player: decode thread up");
    return 0;
}

void player_shutdown(void)
{
    if (!g_run) return;
    pthread_mutex_lock(&g_m);
    g_run = 0;
    pthread_cond_broadcast(&g_c);
    pthread_mutex_unlock(&g_m);
    pthread_join(g_th, NULL);
}

static void request(const char* path, double start, int stop)
{
    pthread_mutex_lock(&g_m);
    if (stop) g_stopreq = 1;
    else {
        snprintf(g_path, sizeof(g_path), "%s", path ? path : "");
        g_start = start;
    }
    g_seq++;
    pthread_cond_broadcast(&g_c);
    pthread_mutex_unlock(&g_m);
}

int player_play(Player* p, const char* path, double start_sec)
{
    if (!g_run || !path || !path[0]) return -1;
    if (p) {
        snprintf(p->path, sizeof(p->path), "%s", path);
        p->active = 1;
        p->paused = 0;
        p->ended = 0;
        p->duration = 0;
        p->pos = start_sec;
    }
    g_paused = 0;
    g_ended = 0;
    g_dur = 0;
    g_sent = 0;
    g_base = start_sec;
    g_pause_pos = start_sec;
    audio_resume();                 // a fresh track must play even if the last one was paused
    request(path, start_sec, 0);
    return 0;
}

void player_stop(Player* p)
{
    if (p) { p->active = 0; p->paused = 0; }
    g_active = 0;
    g_ended = 0;
    g_paused = 0;
    audio_resume();
    request(NULL, 0, 1);
    audio_flush();
}

void player_set_paused(Player* p, int paused)
{
    if (paused) {
        if (!g_paused) {
            g_pause_pos = pos_locked();
            g_paused = 1;
            if (p) p->paused = 1;
            audio_pause();          // stop the voice now; keep the ring for a seamless resume
        }
        return;
    }
    if (g_paused) {
        g_paused = 0;
        if (p) p->paused = 0;
        audio_resume();             // continue from the buffered position (no flush)
    }
}

void player_seek(Player* p, double sec)
{
    if (sec < 0) sec = 0;
    g_seekto = sec;
    g_seekreq = 1;                 // absolute target in g_seekto
    g_pause_pos = sec;
    if (p) p->pos = sec;
}
