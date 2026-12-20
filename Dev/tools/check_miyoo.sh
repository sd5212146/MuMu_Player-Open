#!/bin/sh
# MIYOO 版自检:导入 + 离屏全页面 + 英文审计 + 新增功能断言
# 用法(Windows): powershell -File ..\adbsh.ps1 -Script ..\..\_devtools\tools\check_miyoo.sh
APP=${1:-/mnt/sdcard/App/MuMuPlayer}
cd "$APP" || { echo "NO APP DIR"; exit 1; }
export PYSDL2_DLL_PATH=/usr/lib
export LD_LIBRARY_PATH=/usr/lib:/mnt/sdcard/Emu/MPV/lib:$LD_LIBRARY_PATH
export MU_OFFSCREEN=1
PY=/mnt/sdcard/pyui/bin/python3
# 断言里会改 settings/state(切设置、切队列),跑完还原,不把用户配置改坏
DATA=/mnt/sdcard/Saves/mu_music
BK=/tmp/mu_miyoo_bk
rm -rf "$BK"; mkdir -p "$BK"; cp -a $DATA/*.json "$BK"/ 2>/dev/null
echo "   已备份用户数据: $(ls "$BK" | tr '\n' ' ')"

echo "== 0) 环境 =="
$PY --version 2>&1
echo "   APP=$APP"
echo "   另一实例: $(pgrep -f 'MuMuPlayer' | tr '\n' ' ')"

echo "== 1) 全模块导入 =="
$PY - <<'PY'
import sys, traceback
sys.path.insert(0, ".")
mods = ["core.config", "core.library", "core.player", "core.tags", "core.batch",
        "core.logger", "core.eq", "core.i18n", "core.installer", "core.deps",
        "ui.app", "ui.graphic", "ui.theme", "ui.input", "meta.cover", "meta.lyrics"]
bad = []
for m in mods:
    try:
        __import__(m)
    except Exception as e:
        bad.append((m, repr(e)))
        traceback.print_exc()
print("IMPORTS", "OK" if not bad else "FAIL", len(mods) - len(bad), "/", len(mods))
for m, e in bad:
    print("   !!", m, e)
PY

echo "== 2) 方法级冒烟 + 断言 =="
$PY - <<'PY'
import json
import os
import time
import traceback
from ui import app as appmod
try:
    a = appmod.App(use_player=False)
    print("   背光节点=%s  霍尔节点=%s" % (appmod.BL_NODE or "未发现", appmod.HALL_NODE))
    print("   熄屏通道 BL_KIND=%s  DISP_DEV=%r" % (appmod.BL_KIND, appmod.DISP_DEV))
    assert appmod.BL_KIND == "file", "MIYOO 应走亮度节点通道"
    assert appmod.DISP_IOC_SET_LEVEL == 0x102 and appmod.DISP_IOC_GET_LEVEL == 0x103
    assert not hasattr(appmod, "DISP_IOC_BL_ON"), \
        "0x104/0x105 会翻转 PWM 极性,不得出现在代码里"
    assert appmod.BL_NODE, "没找到 /sys/class/backlight/*/brightness"
    assert os.path.exists(appmod.HALL_NODE), "霍尔节点不存在:%s" % appmod.HALL_NODE
    assert a.page == appmod.PAGE_PLAYER, "启动应落在播放页"
    assert a.focus == "list", "启动焦点应是内容区"
    a.library.scan()
    print("   曲库 %d 首 / %d 个文件夹" % (len(a.library.songs), len(a.library.folders)))
    for name in ("lib", "songs", "player", "full", "full_lyrics", "settings",
                 "set_group", "set_group2", "set_opts", "set_flags",
                 "set_lyric_opts", "set_eq", "status_bar", "guide", "about",
                 "splash"):
        a.shot(name)
    print("   全页面渲染 OK")

    # ---- i18n 表:重复 key 会静默互相覆盖 ----
    import ast as _ast
    _tree = _ast.parse(open("core/i18n.py", encoding="utf-8").read())
    for _nd in _ast.walk(_tree):
        if isinstance(_nd, _ast.Dict):
            _ks = [x.value for x in _nd.keys
                   if isinstance(x, _ast.Constant) and isinstance(x.value, str)]
            _dup = sorted(k for k in set(_ks) if _ks.count(k) > 1)
            assert not _dup, "i18n 表存在重复 key: %s" % _dup
    print("   i18n 无重复 key OK")

    # ---- 英文审计:逐屏渲染采集实际绘制字符串 ----
    import re as _re
    from ui import graphic as _g
    from core.i18n import I18n
    _drawn, _leak = [], []
    _CJK = _re.compile(r"[\u4e00-\u9fff]")
    _KANA = _re.compile(r"[\u3040-\u30ff]")
    _ALLOW = {"中文", "沐木SD (Hua Miller)"}
    _UI = _g.UserInterface
    _orig_text, _orig_tc = _UI.text, _UI.text_centered

    def _w_text(self, pos, text, *args, **kw):
        _drawn.append(str(text)); return _orig_text(self, pos, text, *args, **kw)

    def _w_tc(self, cx, cy, text, *args, **kw):
        _drawn.append(str(text)); return _orig_tc(self, cx, cy, text, *args, **kw)

    _UI.text, _UI.text_centered = _w_text, _w_tc
    _songs = set()
    for _s in a.library.songs:
        for _v in (_s.title, _s.artist, _s.folder_name, _s.album):
            if _v:
                _songs.add(_v)
    _ly = getattr(a, "song_lyrics", None)          # 歌词正文也是真实数据,不是 UI 文案
    for _pair in (getattr(_ly, "lines", None) or []):
        try:
            _txt = _pair[1]
        except Exception:
            continue
        if _txt:
            _songs.add(_txt)
    I18n.set_lang(1)
    for _n in ("lib", "songs", "player", "full", "settings", "set_group",
               "set_group2", "set_opts", "set_flags", "set_lyric_opts",
               "set_eq", "status_bar", "guide", "about", "player_empty"):
        _rounds = 1
        if _n == "guide":
            a.shot(_n)
            _rounds = max(1, len((a.panel or {}).get("sections") or []))
        elif _n == "player_empty":
            _keep = (list(a.playlist.items), a.playlist.index)
            a.shot("player")
            a.playlist.items = []
        for _r in range(_rounds):
            _drawn = []
            a.status_msg = ""
            # 上一轮 shot("about"/"guide") 留下的弹层会被每页都画上去,
            # 不清掉就会把弹层文案误报成每页的中文残留
            if _n not in ("guide", "about"):
                a.panel = None
            if _n == "guide":
                a.guide_sel = _r
                a.render()
            elif _n == "player_empty":
                a.render()
            else:
                a.shot(_n)
            for _t in _drawn:
                if not _CJK.search(_t) or _KANA.search(_t) or _t in _ALLOW:
                    continue
                _bare = _t.rstrip("…").strip()
                # 列表/顶栏会裁剪长标题,所以双向包含都算真实数据
                if any(_bare == x or (x and (x in _bare or _bare in x))
                       for x in _songs):
                    continue
                _leak.append(_t[:52])
                print("   [英文残留] %-12s %s" % (_n, _t[:52]))
        if _n == "player_empty":
            a.playlist.items, a.playlist.index = _keep
    _UI.text, _UI.text_centered = _orig_text, _orig_tc
    I18n.set_lang(0)
    print("   英文审计完成,残留 %d 条" % len(set(_leak)))
    # 不硬断:MIYOO 分支从未做过逐屏英文审计,先把清单抽出来再决定(新增文案
    # 漏译会在下面“设置项注册”里靠标签一致性间接暴露)
    _NEW = ("扳机双击切歌", "合盖关背光省电", "双击切歌", "再按一次 L2 切上一曲",
            "再按一次 R2 切下一曲", "关背光 开", "双击 L2/R2")
    _miss = [x for x in _NEW if x in set(_leak)]
    assert not _miss, "新增文案漏翻译: %s" % _miss
    print("   新增文案英文表 OK")

    # ---- 设置页新项必须存在且默认为开 ----
    groups = a._setting_groups()
    func = next(g for g in groups if g["key"] == "func")
    keys = [r.get("key") for r in func["rows"]]
    assert "trig_double" in keys, "功能设置缺 扳机双击切歌"
    assert "lid_blanking" in keys, "功能设置缺 合盖关背光省电"
    rowd = next(r for r in func["rows"] if r["key"] == "trig_double")
    rowb = next(r for r in func["rows"] if r["key"] == "lid_blanking")
    assert rowd.get("default") is True and rowb.get("default") is True, "两项须默认开启"
    assert a.settings.get("trig_double", True) is True
    print("   设置项注册 OK(%s / %s)" % (rowd["label"], rowb["label"]))

    # ---- v0.3.15:设置主页恰好 6 项,末项是直接执行的“退出程序” ----
    _g = a._setting_groups()
    assert len(_g) == 6, "设置主页应恰好 6 项,实际 %d" % len(_g)
    assert _g[-1].get("kind") == "action" and _g[-1].get("key") == "exit", \
        "设置主页末项应是可直接执行的退出程序: %s" % _g[-1].get("key")
    _gone = [x.get("key") for x in _g
             if x.get("key") in ("lyric", "cover", "scan", "about")]
    assert not _gone, "旧的独立分组还在主页: %s" % _gone
    print("   设置主页 6 项:", " / ".join(x["label"] for x in _g))

    # ---- 菜单层级焦点隔离(v0.3.15,从别的项目带过来的 bug,这里防回归) ----
    a.panel = None
    a.screen = ""
    a.focus = "list"
    a.page = appmod.PAGE_SETTINGS
    a.set_level = 0
    a.set_sel = 1
    a._handle(["A"])
    _cr = next(i for i, r in enumerate(a._settings_rows())
               if r["kind"] == "cycle")
    a.row_sel = _cr
    a._handle(["A"])
    assert a.set_level == 2, "候选页没进去,无法验焦点隔离"
    a.opt_sel = 0
    _outer = (a.set_sel, a.row_sel)
    for _k in ("DOWN", "DOWN", "UP"):
        a._handle([_k])
    assert (a.set_sel, a.row_sel) == _outer, \
        "三级菜单上下带动了外层焦点: %s -> %s" % (_outer, (a.set_sel, a.row_sel))
    assert a.set_level == 2 and a.focus == "list", \
        "候选页不该自己退层或抖焦点(level=%s focus=%s)" % (a.set_level, a.focus)
    a.set_level = 1
    a.row_sel = len(a._settings_rows()) - 1
    a._handle(["DOWN"])
    assert a.focus == "list", \
        "分组项列表触底不该跳到底部导航(focus=%s)" % a.focus
    a.set_level = 0
    a.set_sel = len(a._setting_groups()) - 1
    a._should_exit = False
    a._handle(["A"])
    assert a._should_exit, "设置主页末项按 A 应直接退出程序"
    a._should_exit = False
    a.page = appmod.PAGE_PLAYER
    print("   焦点隔离 / 三级页不带动外层 / 主页末项退出 OK")

    # ---- 充电状态独立轮询(与 H700 / MuMuVideo 同步的修正) ----
    # 曾经容量与 status 共用 _BAT_TTL=20s,插上充电器最长 20s 才出闪电。
    assert appmod._BATST_TTL <= 3.0 and appmod._BATST_TTL < appmod._BAT_TTL, \
        "充电状态与容量又共用一个 TTL 了: %s / %s" % (
            appmod._BATST_TTL, appmod._BAT_TTL)
    # MIYOO 的充电判据是 ac/online 与 usb/online(即插即变),只有两个
    # online 节点都读不到时才回退 battery/status(满电拔线 status 会滞留 Full)。
    # 所以测试必须把 online 节点也换掉,否则插着 USB 跑自检时 usb/online=1
    # 会让“首次应未充电”必然失败。
    _bc, _bs = "/tmp/mu_bat_cap", "/tmp/mu_bat_st"
    _ba, _bu = "/tmp/mu_bat_ac", "/tmp/mu_bat_usb"
    open(_bc, "w").write("50\n"); open(_bs, "w").write("Discharging\n")
    open(_ba, "w").write("0\n"); open(_bu, "w").write("0\n")
    _opc, _ops = appmod.BAT_PATH, appmod.BAT_STATUS
    _opa, _opu = appmod.AC_ONLINE, appmod.USB_ONLINE
    appmod.BAT_PATH, appmod.BAT_STATUS = _bc, _bs
    appmod.AC_ONLINE, appmod.USB_ONLINE = _ba, _bu
    try:
        a._bat_pct = None; a._bat_t = 0.0
        a._batst_t = 0.0; a._bat_chg = True
        assert a._read_battery() == 50 and a._bat_chg is False, \
            "首次应读到 50 / 未充电(online 都为 0)"
        open(_bc, "w").write("90\n"); open(_bu, "w").write("1\n")
        a._bat_t = time.time()              # 容量仍在缓存窗内
        a._batst_t = time.time() - appmod._BATST_TTL - 0.1
        assert a._read_battery() == 50, "容量不该被提前重读(按 TTL 缓存)"
        assert a._bat_chg is True, "充电状态必须按 _BATST_TTL 独立刷新(usb online=1)"
        a._batst_t = time.time()            # 未到轮询窗
        open(_bu, "w").write("0\n")
        a._read_battery()
        assert a._bat_chg is True, "未到轮询窗不该每帧重读 sysfs"
        a._batst_t = time.time() - appmod._BATST_TTL - 0.1
        a._read_battery()
        assert a._bat_chg is False, "usb online 归 0 后应判未充电"
        # online 节点都缺失 → 回退 battery/status
        open(_bs, "w").write("Charging\n")
        appmod.AC_ONLINE, appmod.USB_ONLINE = "/tmp/mu_no_ac", "/tmp/mu_no_usb"
        assert a._read_charging() is True, "online 节点缺失时应回退 status"
        open(_bs, "w").write("Discharging\n")
        assert a._read_charging() is False, 'Discharging 不得被判成充电'
    finally:
        appmod.BAT_PATH, appmod.BAT_STATUS = _opc, _ops
        appmod.AC_ONLINE, appmod.USB_ONLINE = _opa, _opu
        for _p in (_bc, _bs, _ba, _bu):
            try:
                os.remove(_p)
            except OSError:
                pass
        a._bat_pct = None; a._bat_t = 0.0
        a._batst_t = 0.0; a._bat_chg = False
    print("   充电状态独立轮询 OK(status %.1fs / 容量 %.0fs)" % (
        appmod._BATST_TTL, appmod._BAT_TTL))

    # ---- 扳机双击切歌状态机 ----
    a.panel = None
    a.screen = ""
    a.page = appmod.PAGE_PLAYER
    a.focus = "list"
    a.player = None
    a.use_player = False
    a.settings["online_lyrics"] = False
    a.settings["online_cover"] = False
    a.settings["prev_double"] = False
    a.settings["trig_double"] = True
    # 必须先把模式钉成 NORMAL:恢复的 state 可能是 SHUFFLE,next() 会随机跳
    a.playlist.mode = appmod.lib.NORMAL
    a.playlist.set_list(a.library.songs[:5], 2)
    a.sim_pos = 1.0
    a._trig_at = {}
    i0 = a.playlist.index
    a._handle(["R2"])
    assert a.playlist.index == i0, "第一下 R2 不该切歌"
    assert "R2" in a.status_msg, "第一下要有再按一次提示,实际 %r" % a.status_msg
    a._handle(["R2"])
    assert a.playlist.index == i0 + 1, "窗口内第二下必须切下一曲,实际 %s" % a.playlist.index
    i0 = a.playlist.index
    a._trig_at = {}
    a._handle(["L2"])
    a._handle(["L2"])
    assert a.playlist.index == i0 - 1, "L2 双击回上一曲,实际 %s" % a.playlist.index
    # 与 prev_double 叠加:不得串成四次按键
    a.settings["prev_double"] = True
    a._trig_at = {}
    i0 = a.playlist.index
    a._handle(["L2"])
    a._handle(["L2"])
    assert a.playlist.index == i0 - 1, "开了上一曲双击确认也不能把 L2 变成四次按键"
    a.settings["prev_double"] = False
    # 窗口过期 → 重新算第一次
    a._trig_at = {}
    i0 = a.playlist.index
    a._handle(["R2"])
    a._trig_at["R2"] -= appmod.TRIG_DBL_WINDOW + 1.0
    a._handle(["R2"])
    assert a.playlist.index == i0, "超过双击窗口的第二下不该切歌"
    assert a._trig_at["R2"], "过期后应重新记下第一次的时刻"
    # 关闭设置 → 单击直接切
    a.settings["trig_double"] = False
    a._trig_at = {}
    i0 = a.playlist.index
    a._handle(["R2"])
    assert a.playlist.index == (i0 + 1) % 5, "关掉双击后单击直接切下一曲"
    a.sim_pos = 1.0
    i0 = a.playlist.index
    a._handle(["L2"])
    assert a.playlist.index == i0 - 1, "关掉双击后单击直接切上一曲"
    print("   扳机双击切歌 OK(双击/窗口过期/单击回退/不与 prev_double 叠加)")

    # ---- 边界回绕(NORMAL 末首 R2 回首曲,首曲 L2 到末首) ----
    a.settings["trig_double"] = False
    a.playlist.mode = appmod.lib.NORMAL
    a.playlist.set_list(a.library.songs[:5], 4)
    a.sim_pos = 1.0
    a._handle(["R2"])
    assert a.playlist.index == 0, "末首按 R2 应回绕到第一首"
    a._handle(["L2"])
    assert a.playlist.index == 4, "第一首按 L2 应回绕到末首"
    print("   边界回绕 OK")

    # ---- 合盖熄屏(背光)状态机:用临时节点,不碰真背光 ----
    _bl = "/tmp/mu_test_bl"
    _hall = "/tmp/mu_test_hall"
    _saved = "/tmp/mu_test_bl_saved"
    _keep_bl, _keep_hall, _keep_saved = (appmod.BL_NODE, appmod.HALL_NODE, appmod.BL_SAVED)
    appmod.BL_NODE, appmod.HALL_NODE, appmod.BL_SAVED = _bl, _hall, _saved
    for p in (_bl, _hall, _saved):
        try:
            os.remove(p)
        except OSError:
            pass
    with open(_bl, "w") as f:
        f.write("140")
    with open(_hall, "w") as f:
        f.write("1")          # 开盖 = 基线
    a._bl_off = False
    a._bl_saved = None
    a._hall_open = None
    a._lid_seen = None
    a._lid_t = 0.0
    a._pwr_warned = False
    a.settings["keep_screen_on"] = True
    a.settings["lid_blanking"] = True
    a.settings["prev_double"] = False
    a._read = lambda: open(_bl).read().strip()
    a._pwr_chk = 0.0
    T = 10000.0
    a._watch_power(T)                          # 建立开盖基线
    with open(_hall, "w") as f:
        f.write("0")                           # 合盖
    a._watch_power(T + 1.0)                    # 状态变化,开始计时
    assert a._read() == "140", "刚合盖(稳定期内)不得熄屏"
    a._watch_power(T + 1.0 + appmod.LID_HOLD + 0.1)
    assert a._read() == "0" and a._bl_off, "合盖稳定后必须关背光"
    assert int(open(_saved).read()) == 140, "原亮度要落盘,防实例被 kill"
    assert os.path.exists(appmod.PWR_LOCK), "常亮开启时必须持有 stay_awake"
    a._watch_power(T + 30.0)
    assert a._read() == "0", "持续合盖不得反复写节点(幂等)"
    with open(_hall, "w") as f:
        f.write("1")                           # 开盖
    a._watch_power(T + 40.0)
    a._watch_power(T + 40.0 + appmod.LID_HOLD + 0.1)
    assert a._read() == "140" and not a._bl_off, "开盖必须恢复背光"
    assert not os.path.exists(_saved), "恢复后要清掉遗留文件"
    # 合盖期间跳过绘制(run 循环里的分支),这里只做静态断言
    src = open("ui/app.py", encoding="utf-8").read()
    assert "if not self._bl_off:" in src, "主循环要在熄屏时跳过 render"
    # 关掉开关 → 已熄的屏要立刻还回去,且不再熄
    with open(_hall, "w") as f:
        f.write("1")
    a._lid_seen = None
    a.settings["lid_blanking"] = False
    a._watch_power(T + 60.0)
    with open(_hall, "w") as f:
        f.write("0")
    a._watch_power(T + 61.0)
    a._watch_power(T + 61.0 + appmod.LID_HOLD + 0.1)
    assert a._read() == "140" and not a._bl_off, "关掉合盖熄屏后不得再动背光"
    # 常亮关闭 → 背光先还给用户(待机交给 keymon)
    a.settings["lid_blanking"] = True
    a._lid_seen = None
    a._watch_power(T + 80.0)
    with open(_hall, "w") as f:
        f.write("0")
    a._watch_power(T + 81.0)
    a._watch_power(T + 81.0 + appmod.LID_HOLD + 0.1)
    assert a._bl_off, "重新开启后合盖应熄屏"
    a.settings["keep_screen_on"] = False
    a._apply_screen_blank()
    assert a._read() == "140" and not a._bl_off, "切到待机模式必须先把背光还回去"
    assert not os.path.exists(appmod.PWR_LOCK), "常亮关闭后要删掉 stay_awake"
    # 遗留背光恢复(上个实例死在熄屏态)
    with open(_bl, "w") as f:
        f.write("0")
    with open(_saved, "w") as f:
        f.write("200")
    a._recover_backlight()
    assert a._read() == "200", "启动时要恢复上个实例遗留的背光"
    assert not os.path.exists(_saved)
    appmod.BL_NODE, appmod.HALL_NODE, appmod.BL_SAVED = _keep_bl, _keep_hall, _keep_saved
    for p in (_bl, _hall, _saved):
        try:
            os.remove(p)
        except OSError:
            pass
    print("   合盖熄屏 OK(稳定期/幂等/开盖恢复/开关回退/遗留恢复/不抢待机)")

    # ---- 待机路径在 MIYOO 上保持由 keymon 负责 ----
    assert appmod.LID_STANDBY is False, "MIYOO 不自己写 /sys/power/state"
    _calls = []
    _real = a._request_standby
    a._request_standby = lambda: _calls.append(1)
    a.settings["keep_screen_on"] = False
    a._watch_power(1.0)
    assert not _calls, "关闭常亮后本程序不得自己触发待机"
    a._request_standby = _real
    print("   待机落点 OK(交 keymon)")

    # ---- 停滞看门狗(与 H700 同步的修正:位置倒退不算停滞)----
    # 设备日志实证:单曲循环 `_seek(0)` 后 _last_pos 还停在旧曲尾部,
    # 看门狗每 4s 升一级去“治疗”一首正常放的歌,第三级整曲重载 = 那 2 秒静音。
    class _FP:
        def __init__(self):
            self.seeks = []
            self.paused = None
            self.loaded = None
        def alive(self):
            return True
        def idle(self):
            return False
        def seek_to(self, sec):
            self.seeks.append(sec)
        def set_pause(self, v):
            self.paused = bool(v)
        def load(self, path, play=True, start_at=None):
            self.loaded = (path, start_at, play)
        # 后面 _cleanup/_save_state 还会调这些,不补就会 AttributeError
        def position(self):
            return 0.0
        def duration(self):
            return 0.0
        def probe(self, timeout=0.6):
            return None
        def is_paused(self):
            return False
        def pause(self):
            pass
        def stop(self):
            pass
        def metadata(self):
            return {}
        def drain_events(self):
            return []
        def set_speed(self, s):
            pass
        def set_volume(self, v, remember=True):
            self.vol = v
            if remember:
                self.volume = v
        def get_volume(self, timeout=0.4):
            return getattr(self, "vol", getattr(self, "volume", 70))
        def apply_equalizer(self, c):
            return True
        def toggle(self):
            self.paused = not bool(self.paused)
            return not bool(self.paused)
        def is_finished(self):
            return (False, "")
        def seek_rel(self, d):
            self.seeks.append(d)
        def start(self, *a, **k):
            return (True, "fake")

    _real_player = a.player          # 用完必须还回去,不然假的会漏给 _cleanup
    a._loaded = True
    a._loaded_at = time.time() - 10.0      # 避开“刚切歌 3s 内不判定”的守卫
    a._last_pos = 230.5
    a._stall_t = time.time() - 5.0
    a._stall_stage = 0
    a.player = _FP()
    a._watch_stall({"pause": False, "time-pos": 3.9, "duration": 231.6},
                   False, time.time())
    assert a._stall_stage == 0, \
        "位置倒退被判成停滞(stage=%d),会打断正常播放" % a._stall_stage
    assert a._last_pos == 3.9, "倒退后没重排基线: %s" % a._last_pos
    assert a.player.paused is None and a.player.loaded is None \
        and not a.player.seeks, "假停滞不该真的去“治疗”: %s" % a.player.seeks
    # _seek 必须重排基线(单曲循环走的就是这条路)
    a._last_pos = 200.0
    a._stall_stage = 2
    a._seek(5.0)
    assert a._last_pos == 5.0 and a._stall_stage == 0, \
        "_seek 没重排看门狗基线(last=%s stage=%s)" % (a._last_pos, a._stall_stage)
    # 真停滞仍要升级,第一级必须是 seek(unpause 治不了 PCM 假死)
    a._loaded_at = time.time() - 10.0
    a._last_pos = 100.0
    a._stall_t = time.time() - appmod.STALL_LIMIT - 0.1
    a._stall_stage = 0
    a.player = _FP()
    a._watch_stall({"pause": False, "time-pos": 100.0, "duration": 600.0},
                   False, time.time())
    assert a._stall_stage == 1, "真停滞没升级: stage=%d" % a._stall_stage
    assert a.player.seeks == [100.0], \
        "第一级必须是原位 seek,实际 %s" % a.player.seeks
    print("   停滞看门狗 OK(倒退不误判 / _seek 重排基线 / 第一级 seek)")
    a.player = _real_player

    # ---- 清理路径不留背光/闩锁 ----
    a._cleanup()
    print("   cleanup OK")
    print("ALL ASSERTIONS PASSED")
except Exception as e:
    print("   !! 运行期异常:", repr(e))
    traceback.print_exc()
    raise SystemExit(1)
PY
echo "   check exit=$?"

echo "== 3) 本次日志尾部 =="
tail -10 /mnt/sdcard/Saves/mu_music/log/mu_music.log 2>/dev/null

echo "== 4) 还原用户数据 =="
cp -a "$BK"/*.json $DATA/ 2>/dev/null
echo "   settings/state/favorites 已还原"

echo "== 5) 残留进程 =="
echo "   APP=$(pgrep -f main.py | tr '\n' ' ') MPV=$(pgrep mpv | wc -l)"
# 坑(与 H700 同):用户自己启的实例也在跑,绝不 pkill mu_mpv.sock
