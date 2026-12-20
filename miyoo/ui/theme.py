#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""主题系统:1:1 复刻参考项目 PlayerTheme.PRESETS 的 7 套配色。
参考主题为浅色为主;这里把 primary/secondary/accent/text/background 映射到绘图层所需字段,
并用 alpha 混合派生出 panel / text_sub / bar_bg 等。"""


def _rgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def _hex(rgb):
    return "#%02x%02x%02x" % (int(rgb[0]), int(rgb[1]), int(rgb[2]))


def _blend(fg_hex, bg_hex, alpha):
    f = _rgb(fg_hex)
    b = _rgb(bg_hex)
    return _hex(tuple(f[i] * alpha + b[i] * (1 - alpha) for i in range(3)))


def _darken(h, f=0.82):
    return _hex(tuple(int(x * f) for x in _rgb(h)))


# ---- Walkman 金属质感层(1:1 对应 PlayerTheme.kt 的三层 Brush) ----
# stops: (位置, 颜色, alpha)  kind: radial(中心+半径) / linear(左上->右下)
_METAL = {
    "walkman_classic": [
        {"kind": "radial", "cx": 0.50, "cy": 0.05, "r": 1.30, "stops": [
            (0.00, "#FFFFFF", 0.70), (0.25, "#E0E7F0", 0.40),
            (0.50, "#B0BEC5", 0.15), (0.75, "#B0BEC5", 0.00)]},
        {"kind": "linear", "stops": [
            (0.00, "#FFFFFF", 0.00), (0.20, "#CFD8DC", 0.15),
            (0.33, "#FFFFFF", 0.50), (0.48, "#CFD8DC", 0.15),
            (0.70, "#FFFFFF", 0.00)]},
        {"kind": "radial", "cx": 0.50, "cy": 0.50, "r": 0.80, "stops": [
            (0.00, "#1A237E", 0.00), (0.50, "#1A237E", 0.00),
            (0.70, "#1A237E", 0.10), (1.00, "#1A237E", 0.25)]},
    ],
    "walkman_blackgold": [
        {"kind": "linear", "stops": [
            (0.00, "#1A1508", 0.18), (0.10, "#3A3015", 0.22),
            (0.20, "#6B5A25", 0.25), (0.30, "#A8903D", 0.30),
            (0.38, "#D4AF37", 0.35), (0.50, "#F5E6B8", 0.38),
            (0.62, "#D4AF37", 0.35), (0.70, "#A8903D", 0.30),
            (0.80, "#6B5A25", 0.25), (0.90, "#3A3015", 0.22),
            (1.00, "#1A1508", 0.18)]},
        {"kind": "radial", "cx": 0.50, "cy": 0.50, "r": 0.80, "stops": [
            (0.00, "#000000", 0.00), (0.50, "#000000", 0.00),
            (0.75, "#000000", 0.15), (1.00, "#000000", 0.30)]},
    ],
}


# 每套直接给出参考里的原始色值
_RAW = [
    {"id": "classic_black", "name": "经典白", "name_en": "Classic White",
     "primary": "#1565C0", "secondary": "#E3F2FD", "background": "#FFFFFF",
     "text": "#1A1A1A", "accent": "#1976D2", "button": "#BBDEFB"},
    {"id": "retro_orange", "name": "复古橙", "name_en": "Retro Orange",
     "primary": "#E65100", "secondary": "#FFF3E0", "background": "#FDF5E6",
     "text": "#3E2723", "accent": "#FF6F00", "button": "#FFE0B2"},
    {"id": "cyber_blue", "name": "赛博蓝", "name_en": "Cyber Blue",
     "primary": "#1565C0", "secondary": "#BBDEFB", "background": "#E3F2FD",
     "text": "#00173E", "accent": "#1E88E5", "button": "#BBDEFB"},
    {"id": "forest_green", "name": "森林绿", "name_en": "Forest Green",
     "primary": "#2E7D32", "secondary": "#C8E6C9", "background": "#E8F5E9",
     "text": "#002D04", "accent": "#43A047", "button": "#C8E6C9"},
    {"id": "china_red", "name": "中国红", "name_en": "China Red",
     "primary": "#D32F2F", "secondary": "#FFEBEE", "background": "#FFF5F5",
     "text": "#5C0000", "accent": "#E53935", "button": "#FFCDD2"},
    {"id": "walkman_classic", "name": "Walkman 经典", "name_en": "Walkman Classic",
     "primary": "#1A237E", "secondary": "#FFCC80", "background": "#F0F2F5",
     "text": "#1A237E", "accent": "#FF6D00", "button": "#C5CAE9"},
    {"id": "walkman_blackgold", "name": "Walkman 黑金", "name_en": "Walkman BlackGold",
     "primary": "#C9A84C", "secondary": "#1A1A1A", "background": "#050505",
     "text": "#E8D5A3", "accent": "#D4AF37", "button": "#222222"},
]

THEMES = []
for r in _RAW:
    bg = r["background"]
    txt = r["text"]
    THEMES.append({
        "id": r["id"], "name": r["name"], "name_en": r["name_en"],
        "bg": bg,
        "panel": r["secondary"],
        "panel_d": _blend(txt, bg, 0.06),
        "fg": txt,
        "text_sub": _blend(txt, bg, 0.60),
        "accent": r["accent"],
        "accent_d": _darken(r["accent"]),
        "highlight": r["primary"],
        "heart": "#E53935",
        "bar_bg": _blend(txt, bg, 0.15),
        "button": r["button"],
        "is_dark": sum(_rgb(bg)) < 300,
        "metal": _METAL.get(r["id"]),
    })


def index_of(theme_id):
    for i, t in enumerate(THEMES):
        if t["id"] == theme_id:
            return i
    return 0


def _lum(hexcolor):
    """相对亮度(WCAG 简化版)。"""
    r, g, b = _rgb(hexcolor)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(bg, candidates):
    """从候选色里挑与背景对比度最高的一个(用于分组标题等强调文字)。"""
    lb = _lum(bg)
    best, score = candidates[0], -1.0
    for c in candidates:
        d = abs(_lum(c) - lb)
        if d > score:
            best, score = c, d
    return best


def apply(ui, index):
    t = THEMES[index % len(THEMES)]
    ui.theme_name = t["name"]
    ui.theme_id = t["id"]
    ui.bg = t["bg"]
    ui.panel = t["panel"]
    ui.panel_d = t["panel_d"]
    ui.fg = t["fg"]
    ui.text_sub = t["text_sub"]
    ui.accent = t["accent"]
    ui.accent_d = t["accent_d"]
    ui.highlight = t["highlight"]
    ui.heart = t["heart"]
    ui.bar_bg = t["bar_bg"]
    ui.button = t["button"]
    ui.is_dark = t["is_dark"]
    ui.metal = t["metal"]          # Walkman 金属质感层(非 Walkman 为 None)
    ui.metal_img = None            # 失效绘图层缓存
    if hasattr(ui, "clear_aa_cache"):
        ui.clear_aa_cache()        # 颜色变了,抗锯齿图块缓存要重建
    return t
