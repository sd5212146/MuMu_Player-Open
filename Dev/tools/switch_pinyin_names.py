#!/usr/bin/env python3
# Rename audio files on the Switch SD card to readable PINYIN names derived from
# their ID3 tags (artist + title).  Chinese is romanised; any remaining non-ASCII
# (Japanese kana, etc.) is dropped, so the result is Switch-safe ASCII while the
# player still shows the original Chinese title from the ID3 tag.
#
# Usage: python switch_pinyin_names.py [root] [--dry]
#   root defaults to F:\music
import os
import re
import sys

from mutagen import File as MFile
from pypinyin import lazy_pinyin, Style

AUDIO_EXT = {".mp3", ".flac", ".m4a", ".wav", ".ogg", ".opus", ".aac", ".mp4", ".ape", ".wma"}


def to_ascii_slug(text):
    """Chinese -> pinyin; keep latin/digits; drop everything else (kana, punct)."""
    if not text:
        return ""
    # lazy_pinyin returns pinyin for CJK chars and the original char for others
    parts = lazy_pinyin(text, style=Style.NORMAL, errors=lambda x: x)
    joined = " ".join(parts)
    # only keep ascii letters/digits, turn other runs into separators
    joined = joined.lower()
    joined = re.sub(r"[^a-z0-9]+", " ", joined)
    return "_".join(joined.split())


def slug_from_tags(path, fallback):
    title = artist = ""
    try:
        f = MFile(path)
        if f is not None and f.tags is not None:
            t = f.tags
            for k in ("TIT2", "title", "\xa9nam"):
                if k in t:
                    title = str(t[k])
                    break
            for k in ("TPE1", "artist", "\xa9ART"):
                if k in t:
                    artist = str(t[k])
                    break
    except Exception:
        pass
    a = to_ascii_slug(artist)
    ti = to_ascii_slug(title)
    if a and ti:
        name = "%s-%s" % (a, ti)
    elif ti:
        name = ti
    elif a:
        name = a
    else:
        name = to_ascii_slug(fallback)
    name = re.sub(r"_+", "_", name).strip("_-")
    return name[:60]


def main():
    dry = "--dry" in sys.argv
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    root = args[0] if args else "F:\\music"
    if not os.path.isdir(root):
        print("root not found:", root)
        return 1

    total = 0
    for sub in sorted(os.listdir(root)):
        d = os.path.join(root, sub)
        if not os.path.isdir(d):
            continue
        used = {}
        for f in sorted(os.listdir(d)):
            p = os.path.join(d, f)
            if not os.path.isfile(p):
                continue
            ext = os.path.splitext(f)[1].lower()
            if ext not in AUDIO_EXT:
                continue
            stem = os.path.splitext(f)[0]
            name = slug_from_tags(p, stem)
            if not name:
                print("[%s] skip (no readable name): %s" % (sub, f))
                continue
            cand = name
            n = used.get(name, 0)
            while True:
                target = cand if n == 0 else "%s_%d" % (name, n + 1)
                tp = os.path.join(d, target + ext)
                if not os.path.exists(tp) or os.path.samefile(p, tp):
                    break
                n += 1
                cand = name
            used[name] = n
            total += 1
            if target + ext != f:
                print("%s: %s -> %s%s" % (sub, f, target + ext, " (dry)" if dry else ""))
                if not dry:
                    os.rename(p, tp)
            else:
                print("%s: %s (unchanged)" % (sub, f))
    print("done, %d audio file(s) processed%s" % (total, " (dry)" if dry else ""))
    return 0


if __name__ == "__main__":
    sys.exit(main())
