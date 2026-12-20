#!/bin/bash
# 导入自检 + live 模式冒烟测试(离屏渲染走不到 use_player 分支,必须单独测)
APP=${1:-/mnt/mmc/Roms/APPS/mu_music}
cd "$APP" || { echo "NO APP DIR"; exit 1; }
export PYSDL2_DLL_PATH=/usr/lib

echo "== 1) 全模块导入 =="
python3 - <<'PY'
import sys, traceback
sys.path.insert(0, ".")
mods = ["core.config", "core.library", "core.player", "core.tags", "core.batch",
        "core.logger", "core.eq", "core.i18n", "ui.app", "ui.graphic",
        "ui.theme", "ui.input", "meta.cover", "meta.lyrics"]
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
# 关键:函数内的延迟导入也要覆盖到
try:
    from core.player import MpvPlayer
    print("   MpvPlayer 可导入")
except Exception as e:
    print("   !! MpvPlayer", repr(e))
PY

echo "== 2) live 冒烟(8 秒,应优雅退出而非 traceback) =="
# 下面的冒烟会真实写 settings.json / state.json(改倍速、改队列),
# 先备份,跑完还原,不把用户配置改坏。
BK=/tmp/mu_state_bk
rm -rf "$BK"; mkdir -p "$BK"
cp -a /userdata/mu_music/*.json "$BK"/ 2>/dev/null
echo "   已备份用户数据: $(ls "$BK" | tr '\n' ' ')"
rm -f /tmp/mu_music.log
if pgrep -f 'mu_music/main.py' >/dev/null 2>&1; then
  echo "   跳过 live 冒烟:屏上已有一个 MuMuPlayer 在跑,不抢声卡不杀它的 mpv"
else
  timeout 8 python3 -u main.py >/dev/null 2>&1
  echo "   exit=$?  (3 = SDL 不可用时的正常退码;124 = 超时未退,需查)"
fi
echo "   参考:从 SSH 跑必定 SDL 失败退 3;从应用菜单启动才会退 0"
echo "== 3) 方法级冒烟(覆盖只有运行时才走的分支) =="
python3 - <<'PY'
import traceback
import os
import time
from ui import app as appmod
try:
    a = appmod.App(use_player=False)
    # 启动落点必须是播放页(用户要求),且焦点/导航光标要跟着对齐
    assert a.page == appmod.PAGE_PLAYER, "启动应落在播放页,实际 page=%s" % a.page
    assert a.focus == "list", "启动焦点应是内容区(一下 B 就能走),实际 %s" % a.focus
    assert a.nav_sel == appmod.PAGE_PLAYER, "底部导航光标要与当前页一致"
    a.screen = ""                 # splash 状态下 _handle 会把按键吞掉
    a._handle(["B"])              # 刚启动时一次 B 就该到音乐库
    assert a.page == appmod.PAGE_LIBRARY, "启动页按 B 应回音乐库,实际 page=%s" % a.page
    a.page = appmod.PAGE_PLAYER
    a.focus = "list"
    a.nav_sel = appmod.PAGE_PLAYER
    print("   启动落点 OK(播放页;B 一下回音乐库)")
    a.library.scan()
    for name in ("lib", "songs", "player", "full", "full_lyrics", "settings",
                 "set_group", "set_group2", "set_opts", "set_flags",
                 "set_lyric_opts", "set_eq", "status_bar",
                 "player_mode", "player_modes", "player_toast",
                 "nav_icons",
                 "guide_en", "settings_en", "set_group_en",
                 "about", "guide", "splash"):
        a.shot(name)
    print("   全页面渲染 OK")
    # 双语:切英文后关键文案应变英文,切回中文应还原
    import ast as _ast
    from core.i18n import I18n, tr as _tr, EN as _EN
    # EN 表里重复 key 会静默互相覆盖(曾经 "设置" 既是 Settings 又是 Change)
    _tree = _ast.parse(open("core/i18n.py", encoding="utf-8").read())
    for _nd in _ast.walk(_tree):
        if isinstance(_nd, _ast.Dict):
            # 注意:ast.Dict.keys 是属性(列表),不是方法,不能加括号
            _ks = [x.value for x in _nd.keys
                   if isinstance(x, _ast.Constant) and isinstance(x.value, str)]
            _dup = sorted(k for k in set(_ks) if _ks.count(k) > 1)
            assert not _dup, "i18n 表存在重复 key: %s" % _dup
    I18n.set_lang(1)
    en = _tr("音乐库"), _tr("设置"), _tr("一键安装媒体组件")
    I18n.set_lang(0)
    zh = _tr("音乐库"), _tr("设置")
    print("   EN:", en, " ZH:", zh)
    assert en == ("Library", "Settings", "Install media components"), "英文表未生效"
    assert zh == ("音乐库", "设置"), "切回中文失败"
    assert _tr("没翻译的中文") == "没翻译的中文", "缺词条应回退中文"
    print("   i18n 无重复 key OK")
    print("   双语 OK")
    # 英文审计:把每个页面用英文渲染一遍,抽出实际画到屏幕上的字符串,
    # 报告其中仍含中文的(排除歌名/歌手等真实数据)
    import re as _re
    from ui import graphic as _g
    _drawn = []
    _leak = []
    _CJK = _re.compile(r"[\u4e00-\u9fff]")
    _KANA = _re.compile(r"[\u3040-\u30ff]")     # 含假名 = 歌词内容,不是 UI 文案
    _ALLOW = {"中文", "沐木SD (Hua Miller)"}   # 语言名/作者笔名的,有意不译
    _UI = _g.UserInterface
    _orig_text, _orig_tc = _UI.text, _UI.text_centered

    def _w_text(self, pos, text, *a, **k):
        _drawn.append(str(text)); return _orig_text(self, pos, text, *a, **k)

    def _w_tc(self, cx, cy, text, *a, **k):
        _drawn.append(str(text)); return _orig_tc(self, cx, cy, text, *a, **k)

    _UI.text, _UI.text_centered = _w_text, _w_tc
    _songs = set()
    for _s in a.library.songs:
        _songs.add(_s.title or ""); _songs.add(_s.artist or "")
        _songs.add(_s.folder_name or ""); _songs.add(_s.album or "")
    _i18n = I18n
    _i18n.set_lang(1)
    for _n in ("lib", "songs", "player", "full", "full_lyrics", "settings",
               "set_group", "set_opts", "set_flags", "about", "guide",
               "set_eq", "status_bar",
               "player_empty"):
        _drawn = []
        a.status_msg = ""          # 上一个 shot 残留的 toast 会混进来
        _rounds = 1
        if _n == "guide":
            # 说明页只画可见卡片,不滚动就审计不到下面的分区
            a.shot(_n)
            _rounds = max(1, len((a.panel or {}).get("sections") or []))
        for _r in range(_rounds):
            _drawn = []
            if _n == "guide":
                if _r == 0:
                    a.shot(_n)          # 先建好 panel
                a.guide_sel = _r
                a.render()
            elif _n == "player_empty":
                # 启动默认页在没队列时会画“未在播放”,这条路惰渲染,
                # 不单独走一遍就审不到(与 v0.2.1 说明页同款盲点)
                _keep = (list(a.playlist.items), a.playlist.index)
                a.shot("player")
                a.playlist.items = []
                a.render()
                a.playlist.items, a.playlist.index = _keep
            else:
                a.shot(_n)
            for _t in _drawn:
                if not _CJK.search(_t) or _KANA.search(_t):
                    continue
                if _t in _ALLOW:
                    continue
                if any(_t == x or (x and x in _t) for x in _songs):
                    continue          # 歌名/歌手本身就是中文
                _leak.append(_t[:52])
                print("   [英文残留] %-8s %s" % (_n, _t[:52]))
    _UI.text, _UI.text_centered = _orig_text, _orig_tc
    _i18n.set_lang(0)
    print("   英文审计完成,残留 %d 条" % len(set(_leak)))
    # 设置页三层导航 + 按键翻页(走完 主页→分组→候选→选定→返回 整条路)
    a.panel = None          # shot("about"/"guide") 会把弹层留着,会吞掉按键
    a.screen = ""           # shot() 可能把屏幕停在 splash,_handle 会直接 return
    a.focus = "list"
    a.page = appmod.PAGE_SETTINGS
    a.set_level = a.set_tab = a.set_sel = a.row_sel = a.opt_sel = 0
    print("   分组主页可装 %d 个(共 %d 个)" % (
        a._list_page(appmod.GROUP_ROW_H + appmod.SET_GAP, nav_top=False),
        len(a._setting_groups())))
    # v0.3.15:设置主页只有一页 6 项,末项是直接执行的“退出程序”
    _g = a._setting_groups()
    assert len(_g) == 6, "设置主页应恰好 6 项,实际 %d" % len(_g)
    assert _g[-1].get("kind") == "action" and _g[-1].get("key") == "exit", \
        "设置主页末项应是可直接执行的退出程序: %s" % _g[-1].get("key")
    _gone = [x.get("key") for x in _g
             if x.get("key") in ("lyric", "cover", "scan", "about")]
    assert not _gone, "旧的独立分组还在主页: %s" % _gone
    print("   设置主页 6 项:", " / ".join(x["label"] for x in _g))
    a._handle(["DOWN"]); a._handle(["A"])
    assert a.set_level == 1, "A 应进入分组"
    n = len(a._settings_rows())
    pg = a._list_page(appmod.SET_ROW_H + appmod.SET_GAP)
    print("   分组[%s] rows=%d 每页=%d" % (
        a._current_group().get("label"), n, pg))
    if pg < n:
        a._handle(["RIGHT"]); assert a.row_sel >= pg, "左/右应该整页翻页"
        a._handle(["LEFT"]); assert a.row_sel < pg, "LEFT 应翻回上一页"
    a.row_sel = next(i for i, r in enumerate(a._settings_rows())
                     if r["kind"] == "cycle")
    a._handle(["A"]); assert a.set_level == 2, "cycle 项 A 应进候选页"
    print("   候选页 opts=", a._opt_count(a._settings_rows()[a.row_sel]))
    a._handle(["DOWN"]); a._handle(["A"])
    assert a.set_level == 1, "单选选定后应返回分组层"
    a._handle(["B"]); assert a.set_level == 0, "B 应退回分组主页"
    # 在分组主页按 B 应落在播放页(用户要求)
    a.page = appmod.PAGE_SETTINGS
    a.set_level = 0
    a._handle(["B"])
    assert a.page == appmod.PAGE_PLAYER, \
        "退出设置应落在播放页,实际 page=%s" % a.page
    assert a.focus == "ctrl"
    print("   退出设置→播放页 OK")
    # ---- 菜单层级焦点隔离(用户从别的项目带过来的 bug,这里防回归) ----
    a.page = appmod.PAGE_SETTINGS
    a.screen = ""
    a.focus = "list"
    a.set_level = 0
    a.set_sel = 1
    a._handle(["A"])                      # 进第二个分组
    _cycle_row = next(i for i, r in enumerate(a._settings_rows())
                      if r["kind"] == "cycle")
    a.row_sel = _cycle_row
    a._handle(["A"])                      # 进候选值页(level 2 = 三级菜单)
    assert a.set_level == 2, "候选页没进去,无法验焦点隔离"
    a.opt_sel = 0
    _outer = (a.set_sel, a.row_sel)
    for _k in ("DOWN", "DOWN", "UP"):
        a._handle([_k])
    assert (a.set_sel, a.row_sel) == _outer, \
        "三级菜单的上下键带动了外层焦点: %s -> %s" % (_outer, (a.set_sel, a.row_sel))
    assert a.set_level == 2, "候选页上下键不该自己退出该层"
    assert a.focus == "list", "候选页不该把焦点抖到导航栏(focus=%s)" % a.focus
    print("   三级菜单上下不带动外层焦点 OK")
    # 二级页滚到底再按 ↓:焦点不该逃到底部导航栏
    a.set_level = 1
    a.row_sel = len(a._settings_rows()) - 1
    a._handle(["DOWN"])
    assert a.focus == "list", \
        "分组项列表触底不该跳到底部导航(focus=%s)" % a.focus
    print("   分组项列表触底不外逃 OK")
    # 主页末项按 A = 直接退出程序(不再往下钻一层)
    a.set_level = 0
    a.set_sel = len(a._setting_groups()) - 1
    a._should_exit = False
    a._handle(["A"])
    assert a._should_exit, "设置主页末项按 A 应直接退出程序"
    a._should_exit = False
    print("   主页末项 A 直接退出 OK")
    a.set_level = a.set_tab = a.set_sel = a.row_sel = a.opt_sel = 0
    # ---- 顶栏状态栏:关掉按键提示后自动接管那一行 ----
    a.settings["hints"] = False
    assert a._hint_off() == appmod.HINT_H, "关按键提示后顶栏仍预留 20px 给状态栏"
    a.settings["hints"] = True
    assert a._hint_off() == appmod.HINT_H, "开按键提示时同一条 20px,不叠加"
    a.settings["hints"] = False
    # 数据源节点可读性(不断言具体值,因设备而异)
    a._bat_pct = None; a._bat_t = 0.0
    pct = a._read_battery()
    net = a._read_net()
    assert pct is None or (isinstance(pct, int) and 0 <= pct <= 100), \
        "电池百分比要么 None 要么 0-100"
    assert isinstance(net, bool), "网络探测必须返回 bool"
    print("   顶栏状态占位 OK  电池=%s%%  网络=%s" % (pct, "on" if net else "off"))
    # 充电状态必须跟得上插拔。曾经容量与 status 共用 _BAT_TTL=20s,
    # 插上充电器最长 20s 才出闪电(与 MuMuVideo 同一处 bug,两边同步修)。
    assert appmod._BATST_TTL <= 3.0 and appmod._BATST_TTL < appmod._BAT_TTL, \
        "充电状态与容量又共用一个 TTL 了: %s / %s" % (
            appmod._BATST_TTL, appmod._BAT_TTL)
    _bc, _bs = "/tmp/mu_bat_cap", "/tmp/mu_bat_st"
    open(_bc, "w").write("50\n"); open(_bs, "w").write("Discharging\n")
    _opc, _ops = appmod.BAT_PATH, appmod.BAT_STATUS
    appmod.BAT_PATH, appmod.BAT_STATUS = _bc, _bs
    try:
        a._bat_pct = None; a._bat_t = 0.0
        a._batst_t = 0.0; a._bat_chg = True
        assert a._read_battery() == 50 and a._bat_chg is False, \
            "首次应读到 50 / 未充电"
        open(_bc, "w").write("90\n"); open(_bs, "w").write("Charging\n")
        a._bat_t = time.time()              # 容量仍在缓存窗内
        a._batst_t = time.time() - appmod._BATST_TTL - 0.1
        assert a._read_battery() == 50, "容量不该被提前重读(按 TTL 缓存)"
        assert a._bat_chg is True, "充电状态必须按 _BATST_TTL 独立刷新"
        a._batst_t = time.time()            # 未到轮询窗
        open(_bs, "w").write("Not charging\n")
        a._read_battery()
        assert a._bat_chg is True, "未到轮询窗不该每帧重读 sysfs"
        a._batst_t = time.time() - appmod._BATST_TTL - 0.1
        a._read_battery()
        assert a._bat_chg is False, '"Not charging" 不能被判成充电'
    finally:
        appmod.BAT_PATH, appmod.BAT_STATUS = _opc, _ops
        for _p in (_bc, _bs):
            try:
                os.remove(_p)
            except OSError:
                pass
        a._bat_pct = None; a._bat_t = 0.0
        a._batst_t = 0.0; a._bat_chg = False
    print("   充电状态独立轮询 OK(status %.1fs / 容量 %.0fs)" % (
        appmod._BATST_TTL, appmod._BAT_TTL))
    # ---- 均衡器链结构(与 mpv 无关的纯函数) ----
    from core import eq as _eq
    assert _eq.N_BANDS == 10 and len(_eq.BANDS_HZ) == 10
    _c = _eq.build_chain([0]*10, 48000, enabled=True)
    assert len(_c) == 1 and _c[0]["name"] == "format", \
        "全零时只保留 format,不白挂 10 段 IIR 占 CPU"
    _c = _eq.build_chain([6, 0, 0, 0, 0, 0, 0, 0, 0, -6], 48000, True)
    assert len(_c) == 1 + 10, "非零时展开 10 段 equalizer"
    assert _c[1]["label"] == "eq0" and _c[1]["params"]["g"] == "6"
    assert _c[-1]["params"]["g"] == "-6" and _c[-1]["params"]["f"] == "16000"
    assert _c[1]["params"]["f"] == "31"
    assert len(_eq.build_chain([6]*10, 48000, enabled=False)) == 1, \
        "enabled=False 时不得插入 EQ"
    print("   EQ 链结构 OK")
    # 音乐库首页连按两次 B 才退出
    a.page = appmod.PAGE_LIBRARY
    a.level = appmod.LEVEL_ROOT
    a.set_level = 0
    a.screen = ""
    a.focus = "list"
    a.panel = None
    a._should_exit = False
    a._exit_at = 0.0
    a._handle(["B"])
    assert not a._should_exit, "第一次 B 应该只是提示,不能退"
    a._handle(["B"])
    assert a._should_exit, "第二次 B 应该退出"
    print("   连按两次 B 退出 OK")
    # 恢复队列后按播放必须真的起播(0.1.3 用户反馈"点播放没反应")
    class FakePlayer:
        def __init__(self):
            self.loaded = None
            self.toggles = 0
            self._idle = True
            self.paused = None
            self.probe_ret = None
            self.seeks = []
            self.volume = 70      # 基线音量(同 MpvPlayer.__init__)
            self.mv = 70          # mpv 实际音量
        def seek_to(self, sec):
            self.seeks.append(sec)
        def alive(self):
            return True
        def idle(self):
            return self._idle
        def toggle(self):
            self.toggles += 1
        def load(self, path, play=True, start_at=None):
            self.loaded = (path, start_at, play)
            self._idle = False
        def set_pause(self, val):
            self.paused = bool(val)
        def probe(self, timeout=0.6):
            return self.probe_ret
        def drain_events(self):
            return []
        def set_speed(self, spd):
            pass
        def apply_equalizer(self, chain):
            # 记录最后一次下发的 af 链,给均衡器断言用
            self.last_chain = chain
            self.eq_calls = getattr(self, "eq_calls", 0) + 1
            return True
        def set_volume(self, v, remember=True):
            # remember=False = 淡入中间值:只记 mpv 实际收到的值,不动基线
            self.mv = v
            if remember:
                self.volume = v
            return v
        def get_volume(self, timeout=0.4):
            return getattr(self, "mv", getattr(self, "volume", 70))
        def duration(self):
            return 0.0
        def position(self):
            return 0.0
        def is_paused(self):
            return False
        def metadata(self):
            return {}
    a.player = FakePlayer()
    a.use_player = True
    a.settings["online_lyrics"] = False
    a.settings["online_cover"] = False
    a._loaded = False
    a.playlist.set_list(a.library.songs[:5], 2)
    a.settings["volume"] = 70          # 固定住,淡入断言与用户存档无关(跑完会还原)
    a.toggle_play()
    assert a.player.loaded and a.player.toggles == 0, \
        "mpv 空载时按播放应该走起播而不是切 pause"
    # 起播淡入不得污染基线音量(音量“自己变低”的根因之一:mpv 重启用基线)
    assert a._fade_to is not None, "起播应进入淡入"
    assert a.player.volume == 70, \
        "淡入把基线音量写成 %s(应为 70)" % a.player.volume
    # 音量看门狗:mpv 实际值与设置值不一致 → 纠正并记日志
    assert a._loaded, "起播后应处于已装载状态"
    a.player.mv = 12
    a._fade_to = None
    a._vol_t = 0.0
    a._watch_volume(9999.0)
    assert a.player.mv == 70, "看门狗应把音量纠正回设置值,实际 %s" % a.player.mv
    print("   淡入不污染基线 / 音量看门狗纠正 OK")
    a.toggle_play()
    assert a.player.toggles == 1, "已起播后再按应该是暂停/恢复"
    print("   空载按播放 -> 起播;再按 -> 暂停 OK")
    a.player = None          # 后面的冒烟不需要假播放器
    a.use_player = False
    a._loaded = False
    # 队列持久化
    songs = a.library.songs[:7]
    a.playlist.set_list(songs, 3)
    a._save_state()
    a.playlist.set_list([songs[3]], 0)
    a._saved_state = __import__("json").load(
        open(appmod.config.STATE_FILE, encoding="utf-8"))
    a._resume_playlist()
    print("   队列恢复: %d 首 / index=%d (应为 7 首 / 3)" % (
        len(a.playlist.items), a.playlist.index))
    assert len(a.playlist.items) == 7 and a.playlist.index == 3, "队列恢复不对"
    # end-file reason=stop 不能当成播完(切歌后连环自动跳歌的根因)
    from core.player import MpvPlayer
    p = MpvPlayer("/tmp/mu_none.sock")
    p.pending_events = [{"event": "end-file", "reason": "stop"}]
    fin, why = p.is_finished(12.0, 200.0)
    print("   stop 事件判定: finished=%s reason=%r" % (fin, why))
    assert not fin, "loadfile replace 产生的 end-file(stop) 不算播完!"
    p.pending_events = [{"event": "end-file", "reason": "end-file"}]
    assert p.is_finished(12.0, 200.0)[0], "自然播完的 end-file 应该被识别"
    p.pending_events = []
    assert not p.is_finished(12.0, 200.0)[0], "正常走带不应误判播完"
    assert p.is_finished(199.9, 200.0)[0], "接近末尾应判播完"
    print("   播完判定 OK")
    # 歌词源注册表与顺序
    from meta import lyrics as _lyr
    print("   歌词源:", ",".join(k for k, _n in _lyr.SOURCES))
    assert len(_lyr.SOURCES) >= 6 and len(_lyr.FETCHERS) == len(_lyr.SOURCES)
    assert _lyr.ordered_sources({"lyric_first": "qq"})[0] == "qq"
    assert "kugou" not in _lyr.ordered_sources({"src_kugou": False})
    print("   源顺序/开关过滤 OK")
    # 一键安装器:不真装,只验证状态判断与安全拦截
    from core import installer as _inst
    ins = _inst.Installer()
    miss = ins.missing()
    print("   缺件=%s  联网探测=%s" % (miss or "无", ins.online()))
    started, m = ins.start(None)
    assert (not started) and ("已具备" in m), "mpv 已在时不应启动安装"
    assert ins.progress_text() == "" or not ins.running
    print("   安装器已安装拦截 OK")
    # 选歌必须从头播:断点只对“上次恢复的那一首”生效
    a.player = None
    a.use_player = False
    a.playlist.set_list(a.library.songs[:6], 0)
    a._resume_pos = 120.0
    a._resume_path = a.library.songs[5].path      # 断点属于另一首
    a._play_current()
    assert a.sim_pos == 0.0, "用户选另一首必须从头播,实际 sim_pos=%s" % a.sim_pos
    a._resume_pos = 120.0
    a._resume_path = a.playlist.current().path     # 同一首
    a._play_current()
    assert a.sim_pos == 120.0, "同一首应该接着断点,实际 %s" % a.sim_pos
    assert a._resume_pos == 0.0, "断点用过一次就该清零"
    print("   选歌从头播 / 恢复接着播 OK")
    # ---- 唤醒后必须原位重载(设备实测:只 set_pause 救不活被 suspend 杀死的 AO) ----
    a.settings["keep_screen_on"] = True      # 避开 _watch_power 去读真霍尔
    a._pwr_chk = time.time()
    a.player = FakePlayer()
    a.playlist.set_list(a.library.songs[:5], 2)
    a._loaded = True
    a._f_pos = 276.2
    _cur = a.playlist.current()
    a._after_standby(12.0, True)
    assert a.player.loaded == (_cur.path, 276.2, True), \
        "唤醒应带断点重新 loadfile,实际 %s" % (a.player.loaded,)
    assert a._f_pos == 276.2, "重载后进度条要停在断点而不是 0,实际 %s" % a._f_pos
    a._f_pos = 100.0
    a._after_standby(3.0, False)
    assert a.player.loaded[2] is False and a.player.paused is True, \
        "待机前是暂停 → 唤醒后装载但不能偷偷出声"
    # ---- 进度条不能被空载的 0 抹掉(_tick 里那份覆盖是“启动后在 0”的真因 ----
    a.player.probe_ret = {"time-pos": 0.0, "duration": 353.0,
                          "pause": True, "idle-active": False}
    a._loaded = False
    a._loaded_at = 0.0
    a._f_pos = 264.1
    a._probe = None
    a._probe_t = 0.0
    a._tick(0.05)
    assert a._f_pos == 264.1, "空载时 mpv 报 0 不能抹掉断点进度,实际 %s" % a._f_pos
    _now = time.time()
    assert not a._accept_pos(0.0, _now), "空载的 0 不该采信"
    a._loaded = True
    a._loaded_at = _now
    assert not a._accept_pos(0.0, _now), "刚带断点装载时的 0 不该采信"
    assert a._accept_pos(0.0, _now + 3.0), "缓冲期后的 0 就是真位置"
    assert a._accept_pos(12.3, _now), "有位置一律采信"
    a.player = None
    print("   唤醒原位重载 / 断点进度保留 OK")
    # ---- 均衡器:下发时机与编辑页交互 ----
    a.settings["eq_enabled"] = False
    a.settings["eq_gains"] = [0] * 10
    a.settings["eq_preset_idx"] = 0
    a.player = FakePlayer()
    a.use_player = True
    a._apply_eq()
    assert a.player.last_chain and len(a.player.last_chain) == 1, \
        "关 EQ 时只下发 format"
    # 选非零预设(2 = 低音增强)应自动开 EQ 并下发 10 段
    _groups = a._setting_groups()
    _audio = next(g for g in _groups if g["key"] == "audio")
    _row = next(r for r in _audio["rows"] if r["key"] == "eq_preset_idx")
    a.set_tab = _groups.index(_audio)
    a.row_sel = _audio["rows"].index(_row)
    a.set_level = 2
    a.opt_sel = 2
    a._opt_apply(_row)
    assert a.settings["eq_enabled"], "选非零预设应自动开 EQ"
    assert a.settings["eq_gains"] == _eq.PRESETS[2][1]
    assert len(a.player.last_chain) == 1 + 10, "应下发 10 段 af 链"
    assert a.player.last_chain[1]["params"]["g"] == "9"
    # 编辑页:UP/DOWN 选段,←→ 改增益,A 应用,B 回滚
    a.settings["eq_gains"] = [0] * 10
    a.settings["eq_preset_idx"] = 0
    a._eq_backup = [0] * 10
    a.page = appmod.PAGE_SETTINGS        # _handle_input 靠这个判定进 level3 分支
    a.set_level = 3
    a.eq_band_sel = 4
    a._handle(["RIGHT"])                # +1
    assert a.settings["eq_gains"][4] == 1
    a._handle(["RIGHT", "RIGHT"])       # +2
    assert a.settings["eq_gains"][4] == 3
    a._handle(["DOWN"])                 # 选下一段
    assert a.eq_band_sel == 5
    a._handle(["LEFT"])                 # -1
    assert a.settings["eq_gains"][5] == -1
    a._handle(["A"])                    # 应用
    assert a.set_level == 1, "A 后应回分组层"
    assert a.settings["eq_enabled"]
    assert a.settings["eq_preset_idx"] == _eq.CUSTOM_IDX, \
        "自定义曲线应把 preset_idx 标为自定义"
    assert a.player.last_chain[5 + 1]["params"]["g"] == "-1" and \
           a.player.last_chain[5 + 1]["params"]["f"] == "1000", \
        "A 后新链要下发 mpv(chain[0]=format,chain[i+1]=eq<i>)"
    # B 回滚
    a.settings["eq_gains"] = [0] * 10
    a._eq_backup = [0] * 10
    a.set_level = 3
    a.eq_band_sel = 0
    a._handle(["RIGHT", "RIGHT"])       # +2
    assert a.settings["eq_gains"][0] == 2, "编辑期应写 settings 供渲染"
    a._handle(["B"])
    assert a.settings["eq_gains"] == [0] * 10, "B 必须回滚到备份"
    assert a.set_level == 1
    # 上下限:连按 20 次 +1 应钉在 GAIN_MAX
    a._eq_backup = [0] * 10
    a.settings["eq_gains"] = [0] * 10
    a.set_level = 3
    a.eq_band_sel = 0
    for _ in range(20):
        a._handle(["RIGHT"])
    assert a.settings["eq_gains"][0] == _eq.GAIN_MAX, "必须钳在上限"
    a._handle(["Y"])                    # 全归零
    assert all(v == 0 for v in a.settings["eq_gains"]), "Y 全归零"
    a._handle(["B"])
    a.player = None
    a.use_player = False
    print("   EQ 预设/编辑/回滚/钳位 均 OK")
    # 音乐库不应再出现“存储卡整卡”入口;行图标必须走抗锯齿通道
    _groups = a._groups()
    _keys = [g[1] for g in _groups]
    assert not any(str(k).startswith(appmod.lib.STORAGE_KEY) for k in _keys), \
        "整卡分组已取消,不应再出现: %s" % _keys
    assert _keys[0] == appmod.lib.FAV_KEY and _keys[1] == appmod.lib.ALL_KEY
    print("   分组列表 OK(%d 项,无整卡入口)" % len(_groups))
    _src = open("ui/app.py", encoding="utf-8").read()
    for _fn in ("def _folder_row", "def _song_row", "def _empty_hint",
                "def _render_nav", "def _group_card", "def _set_card"):
        _i = _src.find(_fn)
        _seg = _src[_i:_i + 1400] if _i >= 0 else ""
        assert _i >= 0 and "ctrl_icon(" not in _seg, \
            "%s 里还有非抗锯齿图标" % _fn
    print("   图标抗锯齿 OK")
    # ---- 扳机双击切歌(L2/R2)----
    a.panel = None
    a.screen = ""
    a.page = appmod.PAGE_PLAYER
    a.focus = "list"
    a.use_player = False
    a.player = None
    a.settings["online_lyrics"] = False
    a.settings["online_cover"] = False
    a.settings["prev_double"] = False
    a.settings["trig_double"] = True
    a.playlist.mode = appmod.lib.NORMAL      # SHUFFLE 下 next() 会随机跳
    a.playlist.set_list(a.library.songs[:5], 2)
    a.sim_pos = 1.0
    a._trig_at = {}
    _i0 = a.playlist.index
    a._handle(["R2"])
    assert a.playlist.index == _i0, "第一下 R2 不该切歌"
    assert "R2" in a.status_msg, "第一下要有再按一次提示,实际 %r" % a.status_msg
    a._handle(["R2"])
    assert a.playlist.index == _i0 + 1, "窗口内第二下必须切下一曲,实际 %s" % a.playlist.index
    _i0 = a.playlist.index
    a._trig_at = {}
    a._handle(["L2"]); a._handle(["L2"])
    assert a.playlist.index == _i0 - 1, "L2 双击回上一曲"
    a.settings["prev_double"] = True        # 不得与“上一曲双击确认”叠成四次按键
    _i0 = a.playlist.index
    a._trig_at = {}
    a._handle(["L2"]); a._handle(["L2"])
    assert a.playlist.index == _i0 - 1, "开了 prev_double 后 L2 仍只需两次"
    a.settings["prev_double"] = False
    _i0 = a.playlist.index
    a._trig_at = {}
    a._handle(["R2"])
    a._trig_at["R2"] -= appmod.TRIG_DBL_WINDOW + 1.0
    a._handle(["R2"])
    assert a.playlist.index == _i0, "超过双击窗口的第二下不该切歌"
    a.settings["trig_double"] = False       # 关掉 → 单击直接切
    a._trig_at = {}
    _i0 = a.playlist.index
    a.sim_pos = 1.0
    a._handle(["R2"])
    assert a.playlist.index == (_i0 + 1) % 5, "关掉双击后单击直接切下一曲"
    _i0 = a.playlist.index
    a._handle(["L2"])
    assert a.playlist.index == _i0 - 1, "关掉双击后单击直接切上一曲"
    a.settings["trig_double"] = True
    print("   扳机双击切歌 OK(双击/窗口过期/单击回退/不与 prev_double 叠加)")
    # ---- 合盖关背光(只息背光不待机)----
    _groups = a._setting_groups()
    _func = next(g for g in _groups if g["key"] == "func")
    _rk = [r.get("key") for r in _func["rows"]]
    assert "trig_double" in _rk, "功能设置缺 扳机双击切歌"
    # 无任何亮度通道的机型不得把“合盖关背光”暴露给用户
    assert (("lid_blanking" in _rk) == bool(appmod.BL_KIND)), \
        "lid_blanking 行应与 BL_KIND 一致(BL_KIND=%r, 行=%s)" % (
            appmod.BL_KIND, "lid_blanking" in _rk)
    print("   熄屏通道 BL_KIND=%s  BL_NODE=%r  DISP_DEV=%r" % (
        appmod.BL_KIND, appmod.BL_NODE, appmod.DISP_DEV))
    if appmod.BL_KIND == "disp":
        # 真机端到端:只允许 0x102/0x103(0x104/0x105 会翻转 PWM 极性,禁用)
        assert appmod.DISP_IOC_SET_LEVEL == 0x102 and appmod.DISP_IOC_GET_LEVEL == 0x103
        assert not hasattr(appmod, "DISP_IOC_BL_ON"), \
            "0x104/0x105 会翻极性,必须从代码里移除"
        _lv0 = a._disp_get_level()
        assert isinstance(_lv0, int) and 0 <= _lv0 <= 200, \
            "GET 应返回 0~200 档位,实际 %r" % (_lv0,)
        assert a._disp_set_level(0) and a._disp_get_level() == 0, "压到 0 应生效"
        assert a._disp_restore_to(_lv0), "二分还原应成功"
        _lv1 = a._disp_get_level()
        assert abs(_lv1 - _lv0) <= appmod.DISP_TOLERANCE, \
            "还原后档位应回到 ±%d,实际 %d→%d" % (appmod.DISP_TOLERANCE, _lv0, _lv1)
        _pol = ""
        try:
            _s = open("/sys/kernel/debug/pwm").read()
            _i = _s.find("pwm-0")
            # 只看 pwm-0 那一行(窗口取长了会把 pwm-1 的 polarity 读进来)
            _line = _s[_i:].splitlines()[0] if _i >= 0 else ""
            _pol = _line.split("polarity:")[-1].strip() if "polarity:" in _line else "?"
        except OSError:
            pass
        print("   /dev/disp 端到端 OK(档位 %d→0→%d,极性=%s)" % (_lv0, _lv1, _pol or "?"))
    if appmod.BL_KIND:
        assert next(r for r in _func["rows"]
                    if r["key"] == "lid_blanking")["default"] is True
    _bl = "/tmp/mu_test_bl"
    _bks = "/tmp/mu_test_bl_saved"
    _keep_bl, _keep_bks, _keep_kind = (appmod.BL_NODE, appmod.BL_SAVED, appmod.BL_KIND)
    appmod.BL_NODE, appmod.BL_SAVED, appmod.BL_KIND = _bl, _bks, "file"
    for _p in (_bl, _bks):
        try:
            os.remove(_p)
        except OSError:
            pass
    with open(_bl, "w") as _f:
        _f.write("140")
    a._bl_off = False
    a._bl_saved = None
    a._lid_seen = None
    a._lid_t = 0.0
    a._pwr_warned = False
    a.settings["keep_screen_on"] = True
    a.settings["lid_blanking"] = True
    _hall2 = [1]                             # 1=开盖 0=合盖
    a._hall_closed = lambda: None if _hall2[0] not in (0, 1) else _hall2[0] == 0
    _rd = lambda: open(_bl).read().strip()
    T2 = 20000.0
    a._watch_lid_backlight(T2)               # 开盖:建立基线
    _hall2[0] = 0
    a._watch_lid_backlight(T2 + 1.0)
    assert _rd() == "140", "刚合盖(稳定期内)不得熄屏"
    a._watch_lid_backlight(T2 + 1.0 + appmod.LID_HOLD + 0.1)
    assert _rd() == "0" and a._bl_off, "合盖稳定后必须关背光"
    assert int(open(_bks).read()) == 140, "原亮度要落盘,防实例被 kill"
    a._watch_lid_backlight(T2 + 30.0)
    assert _rd() == "0", "持续合盖不得反复写节点(幂等)"
    _hall2[0] = 1
    a._watch_lid_backlight(T2 + 40.0)
    a._watch_lid_backlight(T2 + 40.0 + appmod.LID_HOLD + 0.1)
    assert _rd() == "140" and not a._bl_off, "开盖必须恢复背光"
    assert not os.path.exists(_bks), "恢复后要清掉遗留文件"
    _src2 = open("ui/app.py", encoding="utf-8").read()
    assert "if not self._bl_off:" in _src2, "主循环要在熄屏时跳过 render"
    a.settings["lid_blanking"] = False       # 关掉开关 → 不再动背光
    a._lid_seen = None
    _hall2[0] = 0
    a._watch_lid_backlight(T2 + 60.0)
    a._watch_lid_backlight(T2 + 60.0 + appmod.LID_HOLD + 0.1)
    assert _rd() == "140" and not a._bl_off, "关掉合盖熄屏后不得再动背光"
    a.settings["lid_blanking"] = True
    a._lid_seen = None
    _hall2[0] = 0
    a._watch_lid_backlight(T2 + 72.0)
    a._watch_lid_backlight(T2 + 72.0 + appmod.LID_HOLD + 0.1)
    assert a._bl_off, "重新开启后合盖应熄屏"
    a.settings["keep_screen_on"] = False
    a._apply_screen_blank()
    assert _rd() == "140" and not a._bl_off, "切到待机模式必须先把背光还回去"
    with open(_bl, "w") as _f:               # 遗留背光恢复(上个实例死在熄屏态)
        _f.write("0")
    with open(_bks, "w") as _f:
        _f.write("200")
    a._recover_backlight()
    assert _rd() == "200", "启动时要恢复上个实例遗留的背光"
    assert not os.path.exists(_bks)
    appmod.BL_NODE, appmod.BL_SAVED, appmod.BL_KIND = _keep_bl, _keep_bks, _keep_kind
    for _p in (_bl, _bks):
        try:
            os.remove(_p)
        except OSError:
            pass
    del a._hall_closed
    print("   合盖熄屏 OK(稳定期/幂等/开盖恢复/开关回退/遗留恢复)")
    # “播放时不休眠”必须真的拿到/释放 systemd-inhibit 锁
    import subprocess as _sp
    # 用户从菜单启的那个实例也在用 --who=MuMuPlayer、也在抢同一把
    # /tmp/.power_key,所以锁的归属只能按 pid 判;涉及“文件存在与否”的
    # 断言在双实例下不可靠,直接跳过(没别的实例时照旧硬断)。
    _other = [p for p in _sp.run(["pgrep", "-f", "mu_music/main.py"],
                                 capture_output=True, text=True).stdout.split()
              if p != str(os.getpid())]
    a.settings["keep_screen_on"] = True
    a._apply_screen_blank()
    time.sleep(0.6)
    _mine = str(a._inhibit.pid) if getattr(a, "_inhibit", None) else ""
    _skip = bool(_other) or not _mine
    if _other:
        print("   检测到另一个 MuMuPlayer 实例 pid=%s —— 跳过共享锁存在性断言" % _other)
    def _my_lock(lst):
        return any("MuMuPlayer" in l and _mine in l.split() for l in lst.splitlines())
    _lst = _sp.run(["systemd-inhibit", "--list"], capture_output=True,
                   text=True).stdout
    _has = _my_lock(_lst)
    a.settings["keep_screen_on"] = False
    a._apply_screen_blank()
    time.sleep(0.6)
    _lst2 = _sp.run(["systemd-inhibit", "--list"], capture_output=True,
                    text=True).stdout
    _gone = not _my_lock(_lst2)
    _lk = os.path.exists("/tmp/.power_key")
    print("   抑制锁: 开启=%s 关闭后释放=%s" % (_has, _gone))
    assert _skip or _has, "keep_screen_on 开启时应持有 idle:sleep 抑制锁"
    assert _skip or _gone, "关闭后必须释放抑制锁,不能留在系统里"
    # 固件闩锁:/tmp/.power_key 必须随开关上/下(它是 pwr_new.sh 的合盖闸门)
    a.settings["keep_screen_on"] = True
    a._apply_screen_blank()
    time.sleep(0.3)
    _lk_on = os.path.exists("/tmp/.power_key")
    a.settings["keep_screen_on"] = False
    a._apply_screen_blank()
    time.sleep(0.3)
    _lk_off = os.path.exists("/tmp/.power_key")
    print("   固件闩锁: 开启时存在=%s 关闭后已删=%s" % (_lk_on, not _lk_off))
    assert _skip or _lk_on, "开启时应写 /tmp/.power_key 拦住 pwr_new.sh 的 sleep_down"
    assert _skip or not _lk_off, "关闭后必须删掉,否则合盖永远无法待机"
    # ---- 合盖待机:App 前台时 dmenu.bin 已退出,霍尔得自己盯 ----
    _calls = []
    _real_standby = a._request_standby
    a._request_standby = lambda: _calls.append(1)
    _hall = [1]                                  # 1=开盖 0=合盖
    a._hall_closed = lambda: None if _hall[0] not in (0, 1) else _hall[0] == 0
    a.settings["keep_screen_on"] = False
    a._pwr_drop()
    a._lid_prev, a._lid_down = None, 0.0
    T = 10000.0
    a._watch_power(T)                            # 基线:开盖
    _hall[0] = 0
    a._watch_power(T)                            # 刚合上:开始计时
    a._watch_power(T + 1.0)                      # 未到 LID_HOLD
    assert not _calls, "合盖未满稳定期就待机太敏感(翻盖抖动会误睡)"
    a._watch_power(T + 1.0 + appmod.LID_HOLD)
    assert len(_calls) == 1, "合盖稳定后必须请求一次待机"
    _hall[0] = 1
    a._watch_power(T + 5.0)                      # 开盖:重新布防
    a._watch_power(T + 6.0)
    assert len(_calls) == 1, "开盖后不该再触发待机"
    _hall[0] = 0
    a._watch_power(T + 7.0)
    a._watch_power(T + 7.0 + appmod.LID_HOLD + 0.5)
    assert len(_calls) == 2, "第二次合盖也要能待机(边沿要重新武装)"
    _hall[0] = "x"
    a._watch_power(T + 9.0)                      # 读不到节点:什么也不做
    assert len(_calls) == 2, "霍尔节点读不到时不能瞎猜合盖"
    # 开启“不休眠”:合盖不许待机,且闩锁被删要自动补上
    a.settings["keep_screen_on"] = True
    a.settings["lid_blanking"] = False      # 本段只验待机,背光熄屏另测
    a._lid_seen = None
    _hall[0] = 0
    a._pwr_drop()
    a._pwr_chk = 0.0
    a._watch_power(T + 20.0)
    _reassert = os.path.exists("/tmp/.power_key")
    a._watch_power(T + 22.0)
    a._watch_power(T + 24.0)
    assert len(_calls) == 2, "开启“不休眠”后合盖绝不能待机"
    assert _reassert, "闩锁被误删时要自动补上"
    # 陈旧锁接管:上一个实例被 kill 留下的锁必须能清掉
    with open("/tmp/.power_key", "w") as _f:
        _f.write("999999")
    a._apply_sleep_block(True)
    with open("/tmp/.power_key") as _f:
        _own = _f.read().strip() == str(os.getpid())
    a._apply_sleep_block(False)
    print("   合盖待机: 稳定期/边沿触发/补闩锁/接管陈旧锁 均=%s" % (_own,))
    assert _own, "陈旧闩锁要接管成自己的 pid,否则关了开关也删不掉"
    assert _skip or not os.path.exists("/tmp/.power_key"), "退出时必须不留闩锁"
    a._request_standby = _real_standby
    del a._hall_closed
    a.settings["keep_screen_on"] = False
    a.settings["lid_blanking"] = True
    a._apply_sleep_block(False)
    print("   不休眠开关 OK")
    a._watch_audio_ready(0)
    a._watch_stall({}, False, 0.0)
    a._watch_stall({"time-pos": 12.0, "duration": 200.0}, False, 0.0)
    a._loaded = True
    a._tick(0.05)          # 覆盖主循环体(含看门狗调用行)
    a._maybe_autoscan()
    a._panel_guide(); a._render_panel(a.panel); a.panel = None
    a._panel_about(); a._render_panel(a.panel); a.panel = None
    a.batch.cancel()
    print("   看门狗/弹层/清理路径 OK")

    # ⚠ 停滞看门狗:位置倒退绝不能判成停滞 —— 设备日志里
    #   3.9→7.9→11.9 每步正好 +4.0s 就是这个洞(单曲循环 _seek(0) 后
    #   _last_pos 还停在旧曲的 230.5,看门狗永远追不上,每 4s 升一级去
    #   “治疗”一首正常放的歌,第三级整曲重载 = 用户听到的“停了 2 秒”)。
    def _must(cond, msg):
        if not cond:
            # ⚠ 用 SystemExit 而不是 assert:外层那圈 `except Exception` 会把
            # AssertionError 吞成“运行期异常”然后继续跑,拿不到失败退码。
            raise SystemExit("停滞看门狗断言失败: %s" % msg)

    a._loaded = True
    a._loaded_at = time.time() - 10.0   # 避开“刚切歌 3s 内不判定”的守卫
    a._last_pos = 230.5
    a._stall_t = time.time() - 5.0
    a._stall_stage = 0
    a.player = FakePlayer()
    a._watch_stall({"pause": False, "time-pos": 3.9, "duration": 231.6},
                   False, time.time())
    _must(a._stall_stage == 0,
          "位置倒退被判成停滞(stage=%d),会打断正常播放" % a._stall_stage)
    _must(a._last_pos == 3.9, "倒退后没重排基线: %s" % a._last_pos)
    _must(a.player.paused is None, "假停滞不该调 set_pause")
    _must(a.player.loaded is None, "假停滞不该重载本曲")
    _must(not a.player.seeks, "假停滞不该发 seek: %s" % a.player.seeks)
    # _seek 必须重排基线(单曲循环走的就是这条路)
    a._last_pos = 200.0
    a._stall_stage = 2
    a.player._idle = False          # idle=True 会走“空载起播”分支,测不到 seek
    a._seek(5.0)
    _must(a._last_pos == 5.0 and a._stall_stage == 0,
          "_seek 没重排看门狗基线(last=%s stage=%s)" % (a._last_pos, a._stall_stage))
    # 真停滞仍要能升级,且第一级就是 seek(unpause 治不了 PCM 假死)
    a._loaded_at = time.time() - 10.0
    a._last_pos = 100.0
    a._stall_t = time.time() - appmod.STALL_LIMIT - 0.1
    a._stall_stage = 0
    a.player = FakePlayer()
    a._watch_stall({"pause": False, "time-pos": 100.0, "duration": 600.0},
                   False, time.time())
    _must(a._stall_stage == 1, "真停滞没升级: stage=%d" % a._stall_stage)
    _must(a.player.seeks == [100.0],
          "第一级必须是原位 seek,实际 %s" % a.player.seeks)
    # 位置不动满 8s 再升到第二级(解除暂停 + 回退)
    a._stall_t = time.time() - appmod.STALL_LIMIT - 0.1
    a._watch_stall({"pause": False, "time-pos": 100.0, "duration": 600.0},
                   False, time.time())
    _must(a._stall_stage == 2, "第二级没触发: stage=%d" % a._stall_stage)
    _must(a.player.paused is False, "第二级应解除暂停")
    _must(len(a.player.seeks) == 2 and abs(a.player.seeks[1] - 99.5) < 0.01,
          "第二级应回退 0.5s seek,实际 %s" % a.player.seeks)
    # 心跳镜像字段(下次“停了一下”要能靠日志还原时间线)
    _src2 = open("ui/app.py", encoding="utf-8").read()
    _must("HB pos=%.1f dur=%.1f" in _src2, "缺 20s 一次的心跳镜像日志")
    _must("_hb_log_t" in _src2, "缺 _hb_log_t 时间戳")
    print("   停滞看门狗 OK(倒退不误判 / _seek 重排基线 / 一二级 seek + 解停)")

    # 心跳镜像:必须真的会打。第一版把门写成 `now - self._hb_t >= 1.0`,而
    # 上面那个块刚把 _hb_t 设成 now → 恒为 False,静默失效(一条 HB 都没出)。
    _src3 = open("ui/app.py", encoding="utf-8").read()
    _must("HB pos=%.1f dur=%.1f" in _src3, "缺 20s 一次的心跳镜像日志")
    _hbline = [l for l in _src3.splitlines() if "_hb_log_t >= 20.0" in l]
    _must(_hbline, "心跳镜像的门条件丢了")
    _must(not any("_hb_t >=" in l or "_hb_t <" in l for l in _hbline),
          "心跳门条件又挂回 _hb_t 了(它刚被置成 now,恒 False)")
    # 停滞升级时要带声卡状态:XRUN / RUNNING 直接指向病因
    _must("def _alsa_state" in _src3, "缺声卡状态采样 _alsa_state")
    _st_a = a._alsa_state()
    _must(_st_a in ("XRUN", "RUNNING", "DRAINING", "PREPARED", "SETUP",
                    "OPEN", "CLOSED", "?", "n/a"),
          "声卡状态取值异常: %r" % _st_a)
    print("   心跳镜像门 OK / 声卡状态采样 OK (alsa=%s)" % _st_a)
except Exception as e:
    print("   !! 运行期异常:", repr(e))
    traceback.print_exc()
PY

echo "== 4) 本次运行日志 =="
tail -14 /tmp/mu_music.log 2>/dev/null
echo "== 5) 还原用户数据 =="
cp -a "$BK"/*.json /userdata/mu_music/ 2>/dev/null
echo "   settings/state/favorites 已还原"
echo "== 6) 残留进程 =="
echo "   APP=$(pgrep -f main.py | tr '\n' ' ') MPV=$(pgrep -d, mpv)"
# 坑:用户自己从菜单启动的 App 也在跑时,pkill -f mu_mpv.sock 会把它
# 的 mpv 杀掉,表现为“界面正常但突然没声”。有真 App 在跑就只报不杀。
if pgrep -f 'mu_music/main.py' >/dev/null 2>&1; then
  echo "   有 MuMuPlayer 在运行,跳过清理(避免把它的 mpv 杀成静音)"
else
  pkill -9 -f mu_mpv.sock 2>/dev/null
  echo "   清理后 MPV=$(pgrep -c mpv)"
fi
