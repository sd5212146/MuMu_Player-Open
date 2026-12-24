#!/usr/bin/env python3
"""生成 GWHB 封面(186x100 JPEG,<=10KiB)。

素材来自 MuMuPlayer-Open/h700/logo.png(圆角 squircle 台标),已复制进
本仓库 src/assets/logo.png,避免构建依赖工作区外的路径。
尺寸/体积上限必须和固件一致:硬解上限 186x100(pack_homebrew.py 的
COVER_MAX_WIDTH/HEIGHT、gui.c 同名宏),但卡上整套封面库实测都是 133x100
(gencovers.py 保持宽高比、高 100),启动器按原图居中绘制不缩放,
所以按 133x100 做才能和邻居一致。体积≤ COVER_SIZE(10KiB)。
"""
import argparse
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

W, H = 133, 100
LIMIT = 10 * 1024
BG_TOP = (255, 246, 247)   # 粉白皮肤同色系(用户选定候选1)
BG_BOT = (252, 228, 236)
ACCENT = (216, 27, 96)


def find_font(size):
    for p in (
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
    ):
        if Path(p).exists():
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--logo", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--title", default="MuMuPlayer")
    args = ap.parse_args()

    img = Image.new("RGB", (W, H), BG_BOT)
    for y in range(H):  # 竖直渐变底
        t = y / (H - 1)
        img.paste(tuple(int(a + (b - a) * t) for a, b in zip(BG_TOP, BG_BOT)), (0, y, W, y + 1))

    logo = Image.open(args.logo).convert("RGBA")
    side = 82
    logo.thumbnail((side, side), Image.LANCZOS)
    img.paste(logo, ((W - logo.width) // 2, (H - logo.height) // 2), logo)

    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, W - 1, H - 1), outline=ACCENT, width=1)

    img.save(args.out, "JPEG", quality=88, optimize=True)
    size = Path(args.out).stat().st_size
    if size > LIMIT:
        img.save(args.out, "JPEG", quality=70, optimize=True)
        size = Path(args.out).stat().st_size
    assert size <= LIMIT, f"cover too big: {size}"
    print(f"cover: {args.out} {W}x{H} {size}B")


if __name__ == "__main__":
    main()
