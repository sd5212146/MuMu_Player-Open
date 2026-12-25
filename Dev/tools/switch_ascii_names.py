#!/usr/bin/env python3
# Rename non-ASCII audio file names on the Switch SD card (default F:\music) to
# ASCII names.  Reason: this Switch's exFAT stack hides / mangles non-ASCII
# names (see Dev/notes/music-switch.md pitfall 31).  ID3 tags are NOT touched,
# so the player still shows the original Chinese / Japanese titles.
#
# Usage: python switch_ascii_names.py [root] [--dry]
#   root defaults to F:\music ; also removes the old zz_probe test dir.
import os
import shutil
import sys

AUDIO_EXT = {".mp3", ".flac", ".m4a", ".wav", ".ogg", ".opus", ".aac", ".mp4", ".ape", ".wma"}

# files known to carry no ID3 title tag -> give them a readable ASCII name
SPECIAL = {
    "\u7fbd\u00b7\u6cc9 - \u5954\u8dd1.mp3": "yuquan_benpao",
}


def ascii_ok(s):
    return all(ord(c) < 128 for c in s)


def main():
    dry = "--dry" in sys.argv
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    root = args[0] if args else "F:\\music"
    if not os.path.isdir(root):
        print("root not found:", root)
        return 1

    probe = os.path.join(root, "zz_probe")
    if os.path.isdir(probe):
        print("remove probe dir:", probe, "(dry)" if dry else "")
        if not dry:
            shutil.rmtree(probe)

    for sub in sorted(os.listdir(root)):
        d = os.path.join(root, sub)
        if not os.path.isdir(d):
            continue
        prefix = {"Creation": "c", "_Favorites": "f"}.get(sub, "s")
        n = 0
        for f in sorted(os.listdir(d)):
            p = os.path.join(d, f)
            if not os.path.isfile(p):
                continue
            ext = os.path.splitext(f)[1].lower()
            if ext not in AUDIO_EXT or ascii_ok(f):
                continue
            n += 1
            sp = SPECIAL.get(f)
            new = ("%s%03d_%s%s" % (prefix, n, sp, ext)) if sp else ("%s%03d%s" % (prefix, n, ext))
            dst = os.path.join(d, new)
            while os.path.exists(dst):
                n += 1
                new = "%s%03d%s" % (prefix, n, ext)
                dst = os.path.join(d, new)
            print("%s: %s -> %s%s" % (sub, f, new, " (dry)" if dry else ""))
            if not dry:
                os.rename(p, dst)
        print("[%s] renamed %d file(s)%s" % (sub, n, " (dry)" if dry else ""))
    return 0


if __name__ == "__main__":
    sys.exit(main())
