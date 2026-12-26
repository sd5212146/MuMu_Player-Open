# -*- coding: utf-8 -*-
"""RG Nano 版 i18n 自检:rgn_tr("...") 字面量(含 \\xNN 转义)能否在 rgn_i18n.c 的翻译表里命中,
以及设置页 settings_guide() 的按键说明每一行是否都有对应词条。

用法: python Dev/tools/check_rgnano_i18n.py
"""
import re, io, os

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
SRC = os.path.join(ROOT, 'RG_NANO', 'src')
FILES = ['gw_shell.c', 'gw_settings.c', 'music_ui.c', 'main_music.c',
         'rgn_platform.c', 'hb_compat.c', 'main.c', 'rgn_i18n.c']


def decode(lit):
    b = bytearray(); i = 0
    while i < len(lit):
        c = lit[i]
        if c == '\\' and i + 1 < len(lit):
            nx = lit[i + 1]
            if nx == 'x' and i + 4 <= len(lit):
                try:
                    b.append(int(lit[i + 2:i + 4], 16)); i += 4; continue
                except ValueError:
                    pass
            mp = {'n': 10, 't': 9, '\\': 92, '"': 34, 'r': 13, '0': 0}
            if nx in mp:
                b.append(mp[nx]); i += 2; continue
        b.extend(c.encode('utf-8')); i += 1
    return b.decode('utf-8', 'replace')


tab = io.open(os.path.join(SRC, 'rgn_i18n.c'), encoding='utf-8').read()
keys = set()
for m in re.finditer(r'\{"((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"\}', tab):
    keys.add(decode(m.group(1)))

out = []
miss = []
pat = re.compile(r'rgn_tr\(\s*"((?:[^"\\]|\\.)*)"\s*\)')
for f in FILES:
    if f == 'rgn_i18n.c':
        continue
    s = io.open(os.path.join(SRC, f), encoding='utf-8', errors='replace').read()
    for m in pat.finditer(s):
        txt = decode(m.group(1))
        has_cjk = any(0x4E00 <= ord(ch) <= 0x9FFF for ch in txt)
        if has_cjk and txt not in keys:
            line = s[:m.start()].count('\n') + 1
            miss.append((f, line, txt))

print('table keys: %d' % len(keys))
if miss:
    print('MISSING (%d):' % len(miss))
    for f, ln, t in miss:
        print('  %s:%d  %r' % (f, ln, t))
else:
    print('all rgn_tr(...) literals hit the table.')

g = io.open(os.path.join(SRC, 'gw_settings.c'), encoding='utf-8').read()
m = re.search(r'static void settings_guide\(void\)\s*\{\s*static const char \*lines\[\] = \{(.*?)\};', g, re.S)
if m:
    gl = re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(1))
    gm = [t for t in (decode(x) for x in gl) if t not in keys]
    print('guide lines: %d, missing: %r' % (len(gl), gm))
