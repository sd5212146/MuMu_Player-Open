// MuMuPlayer Switch - audio metadata (ID3v2/ID3v1, FLAC, MP4) + cover + duration
// Mirrors h700/core/tags.py: never trust a missing field, duration 0 == unknown.
#ifndef MUMU_TAGS_H
#define MUMU_TAGS_H

typedef struct {
    char title[160];
    char artist[128];
    char album[128];
    double duration;            // seconds, 0 = unknown
    unsigned char* cover;       // malloc'ed jpeg/png bytes, or NULL
    int cover_len;
} Tags;

void tags_init(Tags* t);
int  tags_read(const char* path, Tags* t);   // 0 = parsed (fields may still be empty)
void tags_free(Tags* t);

// cheap container-header probe, does not decode audio
double tags_duration(const char* path);
// copy of the embedded picture (malloc'ed); 0 = found
int  tags_cover(const char* path, unsigned char** out, int* out_len);

#endif
