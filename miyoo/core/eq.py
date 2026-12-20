#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""10 段图形均衡器:频段定义、预设曲线、以及给 mpv 组装 af 滤镜链。

频段按 Android 9+ `DynamicsProcessing` 的 10 段规范:
    31 / 62 / 125 / 250 / 500 / 1k / 2k / 4k / 8k / 16k (Hz)
增益范围 ±12 dB —— 再高在全志 audiocodec 上容易失真,也超出人耳可分辨。

mpv 端:
- 原生 `equalizer` 是**单频段** IIR(参数 `f`/`g`/`w`),要多段得串多个实例;
- 用 `@label:equalizer=…` 语法给每段命名,方便日志与后续可能的 af 命令;
- **不要**用 `af` IPC 命令(本机 mpv 0.35 报 "invalid parameter");
  改增益走 `set_property af <完整数组>` —— 实测可用,`{"user":[…]}` 形式
  反而报 "unsupported format",必须是裸 list。
"""

BANDS_HZ = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]
BAND_LABELS = ["31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"]
GAIN_MIN = -12
GAIN_MAX = 12
N_BANDS = len(BANDS_HZ)

# (名字, 10 段 dB 值)。第一项必须是 "关闭" —— 索引 0 与 eq_enabled=False
# 语义重合,让用户从预设页也能一键关掉。最后一项 "自定义" 值为 None,
# 表示套用当前 eq_gains(即从编辑页回来时不覆盖用户手动调的曲线)。
PRESETS = [
    ("关闭",      [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]),
    ("平坦",      [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]),
    ("低音增强",  [9, 8, 6, 3, 0, 0, 0, 0, 0, 0]),
    ("摇滚",      [5, 4, 2, 0, -1, -1, 1, 3, 4, 5]),
    ("流行",      [-1, 1, 4, 5, 3, 0, -1, 0, 2, 3]),
    ("爵士",      [4, 3, 1, 0, -1, 0, 1, 3, 4, 4]),
    ("古典",      [5, 4, 2, 0, -1, -1, 0, 2, 4, 5]),
    ("人声",      [-3, -1, 0, 3, 5, 4, 2, 0, -1, -2]),
    ("高音",      [0, 0, 0, -1, -1, 1, 3, 6, 8, 9]),
    ("电子",      [6, 5, 1, 0, -1, 2, 1, 0, 4, 6]),
    ("自定义",    None),
]
PRESET_NAMES = [n for n, _g in PRESETS]
CUSTOM_IDX = len(PRESETS) - 1            # "自定义" 的下标


def clamp(v):
    return max(GAIN_MIN, min(GAIN_MAX, int(round(float(v)))))


def normalize(gains):
    """把任意输入裁成 10 个 int,长度不对就补零/截断。"""
    if not gains:
        return [0] * N_BANDS
    out = [0] * N_BANDS
    for i in range(N_BANDS):
        try:
            out[i] = clamp(gains[i])
        except (IndexError, TypeError, ValueError):
            out[i] = 0
    return out


def gains_for_preset(idx, prev=None):
    """预设下标 → 10 段增益。"自定义"(None) 或越界都返回 prev。"""
    if idx is None or idx < 0 or idx >= len(PRESETS):
        return normalize(prev)
    _name, g = PRESETS[idx]
    if g is None:
        return normalize(prev)
    return list(g)


def match_preset(gains):
    """反查一组增益匹配哪个预设(用于摘要显示)。找不到返回 None。"""
    g = normalize(gains)
    for i, (_name, vals) in enumerate(PRESETS):
        if vals is None:
            continue
        if list(vals) == g:
            return i
    return None


def build_chain(gains, output_rate, enabled=True):
    """按当前增益组装 mpv 的 af 数组(直接喂 set_property af)。

    关闭或全零时只保留 `format:srate=…` —— 10 段 IIR 一直挂着会白占 CPU,
    而掌机上 mpv 的音频线程饿死会表现为切歌刺啦(见 NOTES 第 5 节第 18 条)。
    """
    chain = [{
        "name": "format",
        "enabled": True,
        "params": {"srate": str(int(output_rate))},
    }]
    if not enabled:
        return chain
    g = normalize(gains)
    if all(v == 0 for v in g):
        return chain
    for i, v in enumerate(g):
        chain.append({
            "name": "equalizer",
            "label": "eq%d" % i,
            "enabled": True,
            "params": {"f": str(BANDS_HZ[i]), "g": str(int(v))},
        })
    return chain
