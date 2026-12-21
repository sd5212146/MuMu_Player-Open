#!/bin/bash
set -e
SRC=/userdata/mu_music_test
APPS=/mnt/mmc/Roms/APPS
DST="$APPS/mu_music"
rm -rf "$DST"
mkdir -p "$DST"
cp -r "$SRC"/. "$DST"/
find "$DST" -name '__pycache__' -type d -prune -exec rm -rf {} + 2>/dev/null || true
find "$DST" -name '*.pyc' -delete 2>/dev/null || true
# 品牌 logo(放进 App 目录,供启动页使用)
if [ -f /tmp/mumu.png ]; then cp /tmp/mumu.png "$DST/logo.png"; fi
# 依赖自举包:缺 Pillow 时程序自己解压安装,不用联网
if [ -f /tmp/pillow.tar.gz ]; then cp /tmp/pillow.tar.gz "$DST/pillow.tar.gz"; fi
# 启动器
cat > "$APPS/MuMuPlayer.sh" <<'LAUNCH'
#!/bin/bash
progdir="$(cd "$(dirname "$0")" || exit; pwd)"/mu_music
export PYSDL2_DLL_PATH="/usr/lib"
program="python3 ${progdir}/main.py"
log_file="/tmp/mu_music.log"
$program > "$log_file" 2>&1
LAUNCH
chmod +x "$APPS/MuMuPlayer.sh"
# 图标:优先用手工推的 /tmp/mumu.png,否则直接用包里那份 logo.png ——
# 只认 /tmp/mumu.png 会让启动器图标漏更新(它一直停在旧版方角图)
if [ -f /tmp/mumu.png ]; then
    cp /tmp/mumu.png "$APPS/Imgs/MuMuPlayer.png"
elif [ -f "$DST/logo.png" ]; then
    cp "$DST/logo.png" "$APPS/Imgs/MuMuPlayer.png"
fi
# 清理旧的中文名版本
rm -f "$APPS/音乐播放器.sh" "$APPS/Imgs/音乐播放器.png" 2>/dev/null || true
echo "=== DEPLOYED ==="
ls -la "$APPS/MuMuPlayer.sh" "$DST/logo.png" "$APPS/Imgs/MuMuPlayer.png" 2>&1
echo "--- tree ---"; (cd "$DST" && find . -name '*.py' | sort | tr '\n' ' '); echo
