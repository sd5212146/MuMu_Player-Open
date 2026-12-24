#!/usr/bin/env python3
"""生成 MuMuPlayer 封面候选(186x100 JPEG,≤10KiB)。

素材取自 MuMuPlayer-Open/h700 的 logo / disk / deck。
输出到 Dev/_tmp/covers-preview/(临时区,可清),文件名既是预览图也是可直接放进
SD 卡 /covers/homebrew/MuMuPlayer.img 的成品(启动器优先用卡上文件,
换图不用重编译)。
"""
from pathlib import Path

from PIL import Image, ImageDraw

W, H = 133, 100   # 与卡上整套封面库同尺寸(gencovers.py 保持宽高比、高 100)
LIMIT = 10 * 1024
_ROOT = Path(__file__).resolve().parents[2]
SRC = _ROOT / "h700"
OUT = _ROOT / "Dev/_tmp/covers-preview"
PINK = (255, 246, 247)
PINK2 = (252, 228, 236)
DARK = (12, 10, 14)
GOLD = (212, 175, 55)


def vgrad(top, bot):
    img = Image.new("RGB", (W, H))
    for y in range(H):
        t = y / (H - 1)
        img.paste(tuple(int(a + (b - a) * t) for a, b in zip(top, bot)), (0, y, W, y + 1))
    return img


def centered(name, bg_top, bg_bot, size, ring=None):
    img = vgrad(bg_top, bg_bot)
    im = Image.open(SRC / name).convert("RGBA")
    im.thumbnail((size, size), Image.LANCZOS)
    x = (W - im.width) // 2
    y = (H - im.height) // 2
    img.paste(im, (x, y), im)
    if ring:
        d = ImageDraw.Draw(img)
        d.rectangle((0, 0, W - 1, H - 1), outline=ring, width=1)
    return img


def side_by_side():
    """台标居左 + 右侧线条(更像应用图标而非相册封面)"""
    img = vgrad(PINK, PINK2)
    im = Image.open(SRC / "logo.png").convert("RGBA")
    im.thumbnail((76, 76), Image.LANCZOS)
    img.paste(im, (8, (H - im.height) // 2), im)
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, W - 1, H - 1), outline=(216, 27, 96), width=1)
    d.line((92, 34, 126, 34), fill=(216, 27, 96), width=3)
    d.line((92, 50, 114, 50), fill=(236, 64, 122), width=3)
    d.line((92, 66, 122, 66), fill=(252, 228, 236), width=3)
    return img


def save(name, img):
    p = OUT / name
    img.save(p, "JPEG", quality=88, optimize=True)
    if p.stat().st_size > LIMIT:
        img.save(p, "JPEG", quality=70, optimize=True)
    print(f"{name:26} {p.stat().st_size:6}B")


OUT.mkdir(parents=True, exist_ok=True)
save("1-pink-logo.jpg", centered("logo.png", PINK, PINK2, 82, ring=(216, 27, 96)))
save("2-dark-disk.jpg", centered("disk.png", DARK, (30, 24, 16), 88, ring=GOLD))
save("3-dark-deck.jpg", centered("deck.png", DARK, (26, 20, 12), 90, ring=GOLD))
save("4-pink-side.jpg", side_by_side())
