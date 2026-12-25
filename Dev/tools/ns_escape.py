#!/usr/bin/env python3
"""Convert non-ASCII characters inside C string literals to \\uXXXX escapes.

Mirrors MuMuTV/DEV/tools/esc_lits.py: C sources stay pure ASCII so the editor
tooling never has to guess their encoding. Comments must already be English.
Usage: py -3 Dev/tools/ns_escape.py Switch/source/*.c Switch/source/*.h
"""
import re
import sys

lit = re.compile(r'"(?:\\.|[^"\\])*"')


def conv(m):
    s = m.group(0)
    out = []
    for ch in s:
        o = ord(ch)
        if o < 128:
            out.append(ch)
        elif o <= 0xFFFF:
            out.append("\\u%04x" % o)
        else:
            out.append("\\U%08x" % o)
    return "".join(out)


def main():
    rc = 0
    for path in sys.argv[1:]:
        with open(path, encoding="utf-8", newline="") as f:
            src = f.read()
        new = lit.sub(conv, src)
        outside = lit.sub("", new)
        bad = [ch for ch in outside if ord(ch) > 127]
        if bad:
            print("WARN non-ascii outside strings in %s: %r" % (path, "".join(sorted(set(bad)))))
            rc = 1
        with open(path, "w", encoding="utf-8", newline="") as f:
            f.write(new)
        print("escaped:", path, "changed" if new != src else "nochange")
    return rc


if __name__ == "__main__":
    sys.exit(main())
