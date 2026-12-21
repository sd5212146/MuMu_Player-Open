# -*- coding: utf-8 -*-
"""无封面时那台“唱机”的面板资源生成器(numpy + Pillow,只在开发机跑)。

产出:
  h700/deck.png, miyoo/deck.png      唱机面板(木纹 + 盘位阴影/细银边 + 枢轴),不含唱臂
  h700/deck_full.png, miyoo/deck_full.png  静态合成图(面板+黑胶+唱臂),列表缩略图用
  android/.../drawable/disk.png       同一张静态合成图(安卓没有逐帧唱臂)
  Dev/_tmp/tonearm7*.png           预览图
黑胶盘体仍是 disk.png(gen_vinyl.py 生成),运行时旋转贴到面板盘位上。

设计原则(三轮返工后的结论):240px 小图上细节全部糊成脏点,所以**少即是多** ——
  · 木纹 = 暖棕底 + 少量宽而淡的笔直纹线 + 两道拼缝 + 暗角(不做山形纹,那像水波)
  · 转盘 = 细银边(≈1.4px)+ 一圈接触阴影(不要粗白环,那是最廉价的部分)
  · 唱臂 = 细管 + 小唱头块 + 小枢轴(无配重/无滚花/无金属片/无旋钮)
⚠ ImageDraw 在 RGBA 图上用带 alpha 的 fill 是**直接写入 alpha 而不是混合**,会把底层
  挖成半透明空洞(“白环”就是这么来的)→ 半透明形状必须另建图层再 alpha_composite。
⚠ 下面的 DISK_C / DISK_R / PIVOT / ARM_LEN / RHO / LIFT 必须与两台 ui/app.py 里的
  DECK_* 常量一致 —— 掌机端每帧画的唱臂要能精确合到面板上的枢轴。
"""
import math
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFont

BASE = r"e:\Program\MuMuPlayer-Open"
OUT = os.path.join(BASE, "Dev", "_tmp")
SRC_DISK = os.path.join(BASE, "h700", "disk.png")

SIDE = 1024
DISK_C = (0.500, 0.500)      # 转盘中心(归一化)—— 居中,偏心看着不正
DISK_R = 0.420               # 唱片半径
PIVOT = (0.900, 0.130)       # 枢轴(盘居中后要往角上让开,否则压在盘边上)
ARM_LEN = 0.460              # 臂长(与 PIVOT 配合把扫角拉到 ~28°)
RHO_OUT, RHO_IN = 0.95, 0.36   # 内端贴到标签外缘(标签半径约 0.315rd),把扫角拉满
LIFT_DEG = 20.0


def wood(size=SIDE, seed=7):
    """深胡桃木:低对比、笔直、大尺度明暗 —— 不做正弦堆叠的山形纹(那像水波)。"""
    W = H = size
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:H, 0:W].astype(np.float64)
    # 底色:暖棕,左上略亮
    base = np.zeros((H, W, 3))
    tint = 0.86 + 0.20 * (1.0 - x / W) + 0.10 * (1.0 - y / H)
    for i, c0 in enumerate((74, 50, 33)):
        base[..., i] = c0 * tint
    # 大尺度木板色差(几块宽板拼接的感觉)
    wide = np.sin(x / (W * 0.21) + 0.7) * 0.5 + 0.5
    base *= (0.94 + 0.12 * wide)[..., None]
    # 木纹:少而宽、对比低的直线(太多太密就像条纹布),再加两道木板拼缝
    n_lines = 13
    for i in range(n_lines):
        yy0 = (i + rng.uniform(0.1, 0.9)) / n_lines * H
        amp = rng.uniform(2.0, 7.0)
        per = rng.uniform(W * 0.6, W * 1.6)
        ph = rng.uniform(0, 6.28)
        wdt = rng.uniform(2.5, 8.0)
        dep = rng.uniform(0.04, 0.11)
        curve = yy0 + amp * np.sin(x / per + ph)
        band = np.exp(-((y - curve) ** 2) / (2 * wdt ** 2))
        base *= (1 - dep * band)[..., None]
    for gy in (0.34, 0.71):                       # 拼缝:一条窄暗线 + 两侧微亮
        seam = H * gy + 6 * np.sin(x / (W * 0.9))
        band = np.exp(-((y - seam) ** 2) / (2 * 1.6 ** 2))
        base *= (1 - 0.26 * band)[..., None]
        halo = np.exp(-((y - seam) ** 2) / (2 * 7.0 ** 2))
        base += (halo * 7)[..., None] * np.array([1.0, 0.84, 0.66])
    # 少量更宽的浅纹(受光纤维)
    for i in range(9):
        yy0 = rng.uniform(0, H)
        curve = yy0 + 4 * np.sin(x / (W * 0.8) + i)
        band = np.exp(-((y - curve) ** 2) / (2 * 6.0 ** 2))
        base += (band * 12)[..., None] * np.array([1.0, 0.82, 0.62])
    # 暗角 + 顶部柔光
    rr = np.sqrt(((x - W * 0.5) / (W * 0.72)) ** 2 + ((y - H * 0.5) / (H * 0.72)) ** 2)
    base *= (1 - 0.20 * np.clip(rr - 0.55, 0, 1) ** 1.6)[..., None]
    glow = np.exp(-(((x - W * 0.3) ** 2 + (y - H * 0.18) ** 2) / (2 * (W * 0.55) ** 2)))
    base += (glow * 10)[..., None] * np.array([1.0, 0.85, 0.7])
    im = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGB").convert("RGBA")
    rad = int(W * 0.055)
    mask = Image.new("L", (W, H), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, W - 1, H - 1], radius=rad, fill=255)
    out = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    out.paste(im, (0, 0), mask)
    d = ImageDraw.Draw(out)
    d.rounded_rectangle([0, 0, W - 1, H - 1], radius=rad, outline=(214, 178, 140, 90), width=3)
    d.rounded_rectangle([4, 4, W - 5, H - 5], radius=max(1, rad - 4), outline=(16, 10, 6, 120), width=4)
    return out


def decorate(im):
    """盘位阴影 + 细银边 + 枢轴(只这些,不放旋钮)。
    ⚠ ImageDraw 在 RGBA 图上用带 alpha 的 fill 是**直接写入 alpha**而不是混合,
    会把底层挖成半透明空洞(之前那圈“白环”就是这么来的)→ 必须另建图层合成。"""
    W = im.size[0]
    ocx, ocy = W * DISK_C[0], W * DISK_C[1]
    orr = W * DISK_R
    sh = Image.new("RGBA", im.size, (0, 0, 0, 0))
    ds = ImageDraw.Draw(sh)
    for k, al in ((1.062, 150), (1.044, 185)):     # 盘下一圈接触阴影(柔和)
        rr = orr * k
        ds.ellipse([ocx - rr, ocy - rr, ocx + rr, ocy + rr], fill=(10, 6, 4, al))
    im.alpha_composite(sh)
    d = ImageDraw.Draw(im)
    rr = orr * 1.026
    d.ellipse([ocx - rr, ocy - rr, ocx + rr, ocy + rr], fill=(24, 24, 28))
    d.ellipse([ocx - rr, ocy - rr, ocx + rr, ocy + rr], outline=(126, 132, 142),
              width=max(1, int(W * 0.0014)))      # 银边要细要暗,粗白环最廉价
    # 枢轴:小而实,不要大灰圈
    px, py = W * PIVOT[0], W * PIVOT[1]
    sh2 = Image.new("RGBA", im.size, (0, 0, 0, 0))
    ds2 = ImageDraw.Draw(sh2)
    br = W * 0.030
    ds2.ellipse([px - br * 1.5 + 3, py - br * 1.5 + 5, px + br * 1.5 + 3, py + br * 1.5 + 5],
                fill=(10, 6, 4, 130))
    im.alpha_composite(sh2)
    d = ImageDraw.Draw(im)
    d.ellipse([px - br, py - br, px + br, py + br], fill=(30, 31, 35), outline=(14, 14, 17),
              width=max(1, int(W * 0.0016)))
    ir = br * 0.46
    d.ellipse([px - ir, py - ir, px + ir, py + ir], fill=(56, 58, 64), outline=(140, 146, 156),
              width=max(1, int(W * 0.0013)))
    d.ellipse([px - ir * 0.30, py - ir * 0.30, px + ir * 0.30, py + ir * 0.30], fill=(190, 196, 206))
    return im


def tip_point(progress, W=SIDE):
    """给定进度返回 (枢轴, 针尖) 像素坐标 —— 与两台 ui/app.py 的 _draw_tonearm 同公式。"""
    cx, cy = W * DISK_C[0], W * DISK_C[1]
    rd = W * DISK_R
    px, py = W * PIVOT[0], W * PIVOT[1]
    arm_l = W * ARM_LEN
    k = max(0.0, min(1.0, progress))
    rho = rd * (RHO_OUT - (RHO_OUT - RHO_IN) * k)
    dx0, dy0 = px - cx, py - cy
    dd = math.hypot(dx0, dy0)
    a = (rho * rho + dd * dd - arm_l * arm_l) / (2.0 * dd)
    h2 = rho * rho - a * a
    h = math.sqrt(h2) if h2 > 0 else 0.0
    ux0, uy0 = dx0 / dd, dy0 / dd
    return (px, py), (cx + a * ux0 - h * uy0, cy + a * uy0 + h * ux0)


def arm_sweep():
    """唱臂从曲首到曲尾绕枢轴转过的角度(安卓端用这个值做线性映射)。"""
    (px, py), (ax, ay) = tip_point(0.0)
    (bx, by) = tip_point(1.0)[1]
    a0 = math.degrees(math.atan2(ay - py, ax - px))
    a1 = math.degrees(math.atan2(by - py, bx - px))
    return round(a1 - a0, 2)


def arm(img, progress, lift, center_pivot=False):
    """一根干净的臂:细管 + 小唱头块 + 针尖。
    center_pivot=True 时把枢轴画在图正中心(安卓 sprite:绕图心旋转 = 绕枢轴旋转)。"""
    W = img.size[0]
    S = 2
    lay = Image.new("RGBA", (W * S, W * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(lay)
    cx, cy = W * DISK_C[0] * S, W * DISK_C[1] * S
    rd = W * DISK_R * S
    px, py = W * PIVOT[0] * S, W * PIVOT[1] * S
    if center_pivot:
        shift_x, shift_y = (W * S / 2.0 - px), (W * S / 2.0 - py)
        cx += shift_x
        cy += shift_y
        px += shift_x
        py += shift_y
    arm_l = W * ARM_LEN * S
    k = max(0.0, min(1.0, progress))
    rho = rd * (RHO_OUT - (RHO_OUT - RHO_IN) * k)
    dx0, dy0 = px - cx, py - cy
    dd = math.hypot(dx0, dy0)
    a = (rho * rho + dd * dd - arm_l * arm_l) / (2.0 * dd)
    h2 = rho * rho - a * a
    h = math.sqrt(h2) if h2 > 0 else 0.0
    ux0, uy0 = dx0 / dd, dy0 / dd
    bx = cx + a * ux0 - h * uy0
    by = cy + a * uy0 + h * ux0
    if lift > 0:
        ang = math.radians(-LIFT_DEG * lift)
        ca, sa = math.cos(ang), math.sin(ang)
        ddx, ddy = bx - px, by - py
        bx, by = px + ddx * ca - ddy * sa, py + ddx * sa + ddy * ca
    ax, ay = px, py
    vx, vy = bx - ax, by - ay
    ln = math.hypot(vx, vy) or 1.0
    ux, uy = vx / ln, vy / ln
    nx, ny = -uy, ux
    tube = (44, 46, 52)
    tube2 = (92, 97, 107)
    # 极淡的投影(只给一点悬浮感)
    d.line([(ax, ay + rd * 0.016 * S), (bx, by + rd * 0.016 * S)], fill=(8, 6, 4, 70),
           width=max(2, int(rd * 0.030 * S)))
    # 管身:一条深色细管 + 一侧更细的亮边
    d.line([(ax, ay), (bx, by)], fill=tube, width=max(2, int(rd * 0.030 * S)))
    d.line([(ax + nx * rd * 0.006 * S, ay + ny * rd * 0.006 * S),
            (bx + nx * rd * 0.005 * S, by + ny * rd * 0.005 * S)],
           fill=tube2, width=max(1, int(rd * 0.010 * S)))
    # 唱头块:一小段略宽的深色方块
    hl, hw = rd * 0.10, rd * 0.030
    sx, sy = bx - ux * hl, by - uy * hl
    d.polygon([(sx + nx * hw, sy + ny * hw), (bx + nx * hw * 0.8, by + ny * hw * 0.8),
               (bx - nx * hw * 0.8, by - ny * hw * 0.8), (sx - nx * hw, sy - ny * hw)],
              fill=(28, 29, 33))
    tr = rd * 0.014
    d.ellipse([bx - tr, by - tr, bx + tr, by + tr], fill=(186, 192, 202))
    # 枢轴盖压在臂根上
    cap = rd * 0.030
    d.ellipse([ax - cap, ay - cap, ax + cap, ay + cap], fill=(46, 48, 54), outline=(150, 156, 166),
              width=max(2, int(rd * 0.007 * S)))
    d.ellipse([ax - cap * 0.3, ay - cap * 0.3, ax + cap * 0.3, ay + cap * 0.3], fill=(200, 206, 216))
    lay = lay.resize((W, W), Image.Resampling.LANCZOS)
    img.paste(lay, (0, 0), lay)


def composite(progress=0.45, lift=0.0, angle=0, size=SIDE, disk_img=None):
    im = decorate(wood(size))
    dsk = disk_img or Image.open(SRC_DISK).convert("RGBA")
    rd = int(size * DISK_R)
    disc = dsk.resize((rd * 2, rd * 2), Image.Resampling.LANCZOS)
    if angle:
        disc = disc.rotate(-angle, resample=Image.Resampling.BICUBIC)
    ccx, ccy = size * DISK_C[0], size * DISK_C[1]
    im.paste(disc, (int(ccx - rd), int(ccy - rd)), disc)
    arm(im, progress, lift)
    return im


CS = 240
# 掌机用的面板:只到 decorate(不含唱臂,唱臂运行时按进度画才能动)
deck = decorate(wood(SIDE))
for _p in ("h700", "miyoo"):
    deck.save(os.path.join(BASE, _p, "deck.png"))
# 静态合成图(面板+黑胶+唱臂):掌机列表缩略图用 deck_full.png
static = composite(0.45, 0.0, 0, 768)
for _p in ("h700", "miyoo"):
    static.save(os.path.join(BASE, _p, "deck_full.png"))
# 安卓没有逐帧唱臂 → 给一张合成好的静态图(768 就够,控制 APK 体积)
# 通知/小组件/锁屏用这一张
static.save(os.path.join(
    BASE, "android", "app", "src", "main", "res", "drawable", "disk.png"))

# 安卓播放页不能整张旋转(会把木纹和唱臂一起转),所以另给三层分开图:
#   deck.png  面板(无唱片无臂) / vinyl.png 纯唱片(旋转) / arm.png 唱臂(按进度绕枢轴转)
adr = os.path.join(BASE, "android", "app", "src", "main", "res", "drawable")
resize = lambda im, n: im.resize((n, n), Image.Resampling.LANCZOS)
resize(deck, 768).save(os.path.join(adr, "deck.png"))
resize(Image.open(SRC_DISK).convert("RGBA"), 768).save(os.path.join(adr, "vinyl.png"))
arm_only = Image.new("RGBA", (SIDE, SIDE), (0, 0, 0, 0))
arm(arm_only, 0.0, 0.0, center_pivot=True)     # 枢轴在图中心,绕图心旋转即绕枢轴
resize(arm_only, 768).save(os.path.join(adr, "arm.png"))
print("arm sweep deg:", arm_sweep())
cases = [(0.02, 0.0, 0), (0.45, 0.0, 130), (0.95, 0.0, 250), (0.45, 1.0, 130)]
labels = ["begin", "mid", "end", "paused (lifted)"]
sheet = Image.new("RGB", (250 * 4 + 20, CS + 90), (232, 230, 228))
sd = ImageDraw.Draw(sheet)
try:
    f = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 15)
except OSError:
    f = ImageFont.load_default()
for i, ((p, l, a), lab) in enumerate(zip(cases, labels)):
    t = composite(p, l, a, SIDE).resize((CS, CS), Image.Resampling.LANCZOS)
    bg = Image.new("RGB", (CS, CS), (232, 230, 228))
    bg.paste(t, (0, 0), t)
    x = 20 + i * 250
    sheet.paste(bg, (x, 44))
    sd.text((x, 14), lab, font=f, fill=(40, 44, 54))
sheet.save(os.path.join(OUT, "tonearm7.png"))
composite(0.45, 0.0, 0, SIDE).save(os.path.join(OUT, "tonearm7_big.png"))
print("saved tonearm7.png / tonearm7_big.png")
