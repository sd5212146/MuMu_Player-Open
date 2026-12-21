# -*- coding: utf-8 -*-
"""无封面唱片占位图 · 第三版

改进:
  1) 沟槽(黑胶纹路)加强:主纹 + 每 ~44px 一条“音轨分隔环”,缩放后不产生摩尔纹
  2) 高光减弱,让纹路显出来
  3) 标签边缘补一圈受光弧
  4) D 的图案颜色改深(白标上画白音符看不见)
  5) 追加“播放页实际效果”模拟图(720x480 与 640x480 两档)
输出 Dev/_tmp/vinyl3_{A,B,C,D}.png、vinyl3_preview.png、vinyl3_player.png
"""
import math
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFont

BASE = r"e:\Program\MuMuPlayer-Open\Dev\_tmp"
S = 2048
OUT = 1024
R = S * 0.462
CX = CY = S / 2.0
LABEL = R * 0.315
HOLE = R * 0.030

yy, xx = np.mgrid[0:S, 0:S].astype(np.float64)
dx, dy = xx - CX, yy - CY
rad = np.sqrt(dx * dx + dy * dy)
ang = np.arctan2(dy, dx)
inside = rad <= R
t = np.clip(rad / R, 0.0, 1.0)


def mix3(stops, u):
    out = np.zeros(u.shape + (3,))
    for (p0, c0), (p1, c1) in zip(stops[:-1], stops[1:]):
        m = (u >= p0) & (u <= p1)
        k = (u[m] - p0) / max(1e-6, p1 - p0)
        for i in range(3):
            out[..., i][m] = c0[i] + (c1[i] - c0[i]) * k
    return out


def groove_field(period, depth, sep_every, sep_depth):
    """主纹(正弦)+ 细纹 + 音轨分隔环;标签内与最外圈不画。
    黑盘底色只有 RGB≈14,乘系数差几个级看不出来 —— 调用处用加性叠加。"""
    ph = rad * (2.0 * math.pi / period)
    w = 0.5 + 0.5 * np.sin(ph)
    fine = 0.5 + 0.5 * np.sin(ph * 2.35 + 0.7)
    g = 0.70 * w + 0.30 * fine
    sep = np.exp(-((rad % sep_every) / 2.6) ** 2) + np.exp(-(((rad % sep_every) - sep_every) / 2.6) ** 2)
    band = np.clip((t - 0.24) / 0.05, 0, 1) * np.clip((0.985 - t) / 0.04, 0, 1)
    return ((g - 0.5) * depth + sep * sep_depth) * band


def spec_field(tilt, w_main=17.0, w_thin=46.0, gain=1.0):
    a = ang - tilt
    broad = np.exp(-(np.sin(a) ** 2) * w_main)
    thin = np.exp(-(np.sin(a + 0.06) ** 2) * w_thin)
    fall = np.clip((t - 0.34) / 0.5, 0, 1) * np.clip((1.02 - t) / 0.14, 0, 1)
    return (broad * 0.62 + thin * 0.38) * fall * gain


def render(tag, body, gp, sp, mode, lstops, ink, rim_a=76, grain=0.50):
    cols = mix3([(0.0, body[1]), (0.30, body[0]), (0.86, body[0]), (0.985, body[0]),
                 (1.0, body[2])], t)
    # 沟槽用加性:亮处 +grain·255,暗处回到底色
    cols += (groove_field(*gp) * 255 * grain)[..., None]
    s = spec_field(*sp)
    cols[..., 0] += s * 118
    cols[..., 1] += s * 132
    cols[..., 2] += s * 156
    alpha = np.where(inside, 255, 0).astype(np.uint8)
    img = Image.fromarray(np.dstack([np.clip(cols, 0, 255).astype(np.uint8), alpha]), "RGBA")
    d = ImageDraw.Draw(img)
    label(d, img, mode, lstops, ink)
    d.ellipse([CX - R, CY - R, CX + R, CY + R], outline=(255, 255, 255, rim_a), width=4)
    d.ellipse([CX - R + 7, CY - R + 7, CX + R - 7, CY + R - 7], outline=(0, 0, 0, 130), width=7)
    out = img.resize((OUT, OUT), Image.Resampling.LANCZOS)
    out.save(os.path.join(BASE, "vinyl3_%s.png" % tag))
    return out


def label(d, img, mode, stops, ink):
    for k in range(72, 0, -1):
        u = k / 72.0
        rr = LABEL * u
        if u < 0.60:
            f = u / 0.60
            c = tuple(int(stops[1][i] + (stops[0][i] - stops[1][i]) * f) for i in range(3))
        else:
            f = (u - 0.60) / 0.40
            c = tuple(int(stops[0][i] + (stops[2][i] - stops[0][i]) * f) for i in range(3))
        d.ellipse([CX - rr, CY - rr, CX + rr, CY + rr], fill=c + (255,))
    # 标签外圈:内阴影 + 受光白环 + 内侧细环(白标额外加一圈深色边,免得浅底上发虚)
    if stops is IVORY:
        d.ellipse([CX - LABEL - 8, CY - LABEL - 8, CX + LABEL + 8, CY + LABEL + 8],
                  outline=(0, 0, 0, 150), width=10)
    d.ellipse([CX - LABEL, CY - LABEL, CX + LABEL, CY + LABEL], outline=(0, 0, 0, 86), width=9)
    d.ellipse([CX - LABEL, CY - LABEL, CX + LABEL, CY + LABEL], outline=(255, 255, 255, 104), width=4)
    d.ellipse([CX - LABEL * 0.87, CY - LABEL * 0.87, CX + LABEL * 0.87, CY + LABEL * 0.87],
              outline=(255, 255, 255, 46), width=3)
    # 顶部受光弧
    d.arc([CX - LABEL * 0.95, CY - LABEL * 0.95, CX + LABEL * 0.95, CY + LABEL * 0.95],
          start=200, end=340, fill=(255, 255, 255, 70), width=5)
    if mode == "ring":
        for f, al, wd in ((0.70, 130, 4), (0.50, 90, 3)):
            d.ellipse([CX - LABEL * f, CY - LABEL * f, CX + LABEL * f, CY + LABEL * f],
                      outline=(255, 255, 255, al), width=wd)
    elif mode == "note":
        note(img, CX, CY - LABEL * 0.16, LABEL * 0.40, ink)
    elif mode == "text":
        try:
            fnt = ImageFont.truetype(r"C:\Windows\Fonts\arialbd.ttf", int(LABEL * 0.44))
        except OSError:
            fnt = ImageFont.load_default()
        bb = d.textbbox((0, 0), "MuMu", font=fnt)
        tw = bb[2] - bb[0]
        d.text((CX - tw / 2 - bb[0], CY - LABEL * 0.66 - bb[1]), "MuMu", font=fnt, fill=ink)
        d.arc([CX - LABEL * 0.50, CY + LABEL * 0.16, CX + LABEL * 0.50, CY + LABEL * 0.74],
              start=25, end=155, fill=(ink[0], ink[1], ink[2], 120), width=4)
    # 中孔 + 孔壁
    d.ellipse([CX - HOLE - 6, CY - HOLE - 6, CX + HOLE + 6, CY + HOLE + 6], fill=(0, 0, 0, 160))
    d.ellipse([CX - HOLE, CY - HOLE, CX + HOLE, CY + HOLE], fill=(0, 0, 0, 0))


def note(img, cx, cy, s, ink):
    cell = Image.new("RGBA", (int(s * 6.4), int(s * 6.4)), (0, 0, 0, 0))
    e = ImageDraw.Draw(cell)
    hd_w, hd_h = s * 1.34, s * 1.00
    hx, hy = s * 1.55, s * 4.05
    e.ellipse([hx - hd_w / 2, hy - hd_h / 2, hx + hd_w / 2, hy + hd_h / 2], fill=ink)
    sx = hx + hd_w / 2 - s * 0.18
    e.rectangle([sx, hy - s * 3.0, sx + s * 0.32, hy], fill=ink)
    pts = [(sx + s * 0.32, hy - s * 3.0)]
    for i in range(13):
        a = i / 12.0
        pts.append((sx + s * 0.32 + s * 1.55 * a,
                    hy - s * 3.0 + s * 1.30 * (a ** 1.7)))
    for i in range(12, -1, -1):
        a = i / 12.0
        pts.append((sx + s * 0.32 + s * 0.86 * a,
                    hy - s * 3.0 + s * 1.30 * (a ** 1.7) + s * 0.46))
    e.polygon(pts, fill=ink)
    cell = cell.rotate(-12, resample=Image.Resampling.BICUBIC, center=(s * 3.2, s * 3.2))
    img.alpha_composite(cell, (int(cx - s * 3.2), int(cy - s * 3.2)))


RED = ((222, 44, 58), (250, 100, 108), (92, 4, 14))
CRIM = ((168, 20, 36), (206, 54, 64), (58, 0, 10))
IVORY = ((238, 240, 246), (255, 255, 255), (184, 188, 198))
BODY_DK = ((12, 12, 16), (30, 31, 38), (84, 86, 98))
BODY_MD = ((20, 22, 28), (44, 47, 56), (98, 101, 114))

GP = (7.6, 0.30, 44.0, 0.085)
GP2 = (9.2, 0.24, 56.0, 0.070)

imgs = [
    render("A", BODY_DK, GP, (math.pi / 5, 19.0, 60.0, 0.80), "note", RED,
           (255, 255, 255, 245)),
    render("B", BODY_DK, GP, (math.pi / 3.2, 21.0, 60.0, 0.76), "text", RED,
           (255, 255, 255, 245)),
    render("C", BODY_DK, GP2, (math.pi / 4, 23.0, 66.0, 0.70), "ring", CRIM,
           (255, 255, 255, 240)),
    render("D", BODY_MD, GP2, (math.pi / 4, 21.0, 62.0, 0.62), "note", IVORY,
           (188, 26, 40, 250)),
]

CAPS = ["A 黑胶 · 音符红标", "B 黑胶 · MuMu 红标", "C 黑胶 · 同心环深红", "D 深灰盘 · 白标红音符"]


def tile(im, size, bg):
    cell = Image.new("RGBA", (size + 20, size + 20), bg)
    cell.alpha_composite(im.resize((size, size), Image.Resampling.LANCZOS), (10, 10))
    return cell


DARK, LIGHT = (18, 20, 26, 255), (240, 242, 247, 255)
sheet = Image.new("RGBA", (1180, 1120), (250, 251, 253, 255))
sd = ImageDraw.Draw(sheet)
try:
    ft = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 25)
    fs = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 19)
except OSError:
    ft = fs = ImageFont.load_default()
sd.text((22, 14), "唱片占位图 第三版 · 每行: 400px深 / 400px浅 / 200px深 / 96px深",
        font=fs, fill=(70, 76, 88, 255))
y = 56
for im, cap in zip(imgs, CAPS):
    sd.text((26, y + 170), cap, font=ft, fill=(28, 32, 40, 255))
    x = 262
    for size, bg in ((200, DARK), (200, LIGHT), (100, DARK), (48, DARK)):
        tt = tile(im, size, bg)
        sheet.paste(tt, (x, y), tt)
        x += tt.width + 14
    y += 262
sheet.save(os.path.join(BASE, "vinyl3_preview.png"))


# ---- 播放页模拟(左封面框 + 右歌词),看实际观感 ----
def player_mock(im, w, h, title, artist, note2, path):
    bg = (18, 21, 28)
    pg = Image.new("RGBA", (w, h), bg + (255,))
    g = ImageDraw.Draw(pg)
    top, nav = 30, 62
    cs = min(h - top - nav - 70, int(min(w, h) * 0.5))
    pad = 14
    cb = [pad, top + max(0, (h - top - nav - 70 - cs) // 2), pad + cs,
          top + max(0, (h - top - nav - 70 - cs) // 2) + cs]
    # 封面框(与 H700 一样:圆角 12 + 高亮色 15% 底)
    g.rounded_rectangle(cb, radius=12, fill=(70, 78, 96, 255))
    box = im.resize((int(cs * 0.90), int(cs * 0.90)), Image.Resampling.LANCZOS)
    pg.alpha_composite(box, (int(cb[0] + (cs - box.width) / 2), int(cb[1] + (cs - box.height) / 2)))
    tx = pad + cs + 12
    try:
        f1 = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 26)
        f2 = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 15)
        f3 = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 20)
    except OSError:
        f1 = f2 = f3 = ImageFont.load_default()
    g.text((tx, cb[1] + 6), title, font=f1, fill=(238, 240, 246, 255))
    g.text((tx, cb[1] + 40), artist, font=f2, fill=(150, 158, 175, 255))
    cy = cb[1] + cs // 2
    g.text((tx + (w - tx - pad) // 2 - 60, cy - 16), note2[0], font=f3,
           fill=(150, 158, 175, 255))
    g.text((tx + (w - tx - pad) // 2 - 84, cy + 14), note2[1], font=ImageFont.truetype(
        r"C:\Windows\Fonts\msyh.ttc", 18) if True else f3, fill=(110, 118, 134, 255))
    pg.save(path)
    return pg


rows = []
for im, cap in zip(imgs, CAPS):
    rows.append(player_mock(im, 720, 480, "示例歌曲名", "歌手 - 专辑", ("当前是视频文件", "不联网获取 歌词/封面 信息"),
                            os.path.join(BASE, "vinyl3_player_%s.png" % cap[0])))
sheet2 = Image.new("RGBA", (760, 480 * 4 + 100), (250, 251, 253, 255))
sd2 = ImageDraw.Draw(sheet2)
sd2.text((16, 12), "播放页实际观感模拟(720x480,左侧封面框 + 右侧歌词区提示)",
         font=fs, fill=(70, 76, 88, 255))
yy2 = 44
for r, cap in zip(rows, CAPS):
    sheet2.paste(r.convert("RGB"), (16, yy2), r)
    sd2.text((748, yy2 + 220), cap, font=ft, fill=(28, 32, 40, 255))
    yy2 += 486
sheet2.save(os.path.join(BASE, "vinyl3_player.png"))
print("ok")
