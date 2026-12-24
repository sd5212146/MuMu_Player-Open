#!/usr/bin/env python3
"""生成 GB2312 → Unicode 查表,输出到 music 项目的 src/music/gw_gb2312_tab.c。

用途:卡上的 .lrc 歌词常见 GBK/GB2312 编码,而设备字库(unicode_cjk.bin)
只吃 UTF-8,所以要在加载时转码。完整 GBK 表太大(几万字),GB2312 的
94x94 区(0xA1A1..0xF7FE)覆盖简体中文歌词的绝大多数,只占 17.7KB 常量,
放 .rodata(算进 code 段,不占 bss)。
"""
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "GW/src/music/gw_gb2312_tab.c"
ROWS = 94  # 0xA1..0xF8 区间号
COLS = 94  # 0xA1..0xFE 位号

vals = []
for hi in range(0xA1, 0xA1 + ROWS):
    for lo in range(0xA1, 0xA1 + COLS):
        try:
            ch = bytes([hi, lo]).decode("gb2312")
            vals.append(ord(ch))
        except Exception:
            vals.append(0)

lines = [
    "/* Auto-generated, do not edit: GB2312 (0xA1A1..0xF8FE) -> Unicode.",
    " * Generator: Dev/tools/gen_gb2312_table.py",
    " * idx = (hi-0xA1)*94 + (lo-0xA1); 0 = undefined pair. */",
    "#include <stdint.h>",
    "",
    f"#define GB2312_ROWS {ROWS}",
    f"#define GB2312_COLS {COLS}",
    "",
    "const uint16_t gw_gb2312_tab[GB2312_ROWS * GB2312_COLS] = {",
]
for i in range(0, len(vals), 12):
    lines.append("    " + " ".join(f"0x{v:04X}," for v in vals[i:i + 12]))
lines.append("};")
lines.append("")

OUT.write_text("\n".join(lines), encoding="ascii")
hit = sum(1 for v in vals if v)
print(f"wrote {OUT}  entries={len(vals)} defined={hit} size={OUT.stat().st_size}B")
