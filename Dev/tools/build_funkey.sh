#!/usr/bin/env bash
# 交叉编译 MuMuPlayer RG Nano 版并打成 .opk(在 WSL 里跑,Windows 侧用 build_funkey.ps1)。
#
#   bash Dev/tools/build_funkey.sh              # 编译 + 打 opk
#   bash Dev/tools/build_funkey.sh --shot       # 另外在 qemu 里跑一帧,导出界面图
#   bash Dev/tools/build_funkey.sh --no-opk     # 只编译
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
APP="$ROOT/RG_NANO"

SDK="${FUNKEY_SDK:-/opt/FunKey-sdk-2.3.0}"
SYS="$SDK/arm-funkey-linux-musleabihf/sysroot"
CC="$SDK/bin/arm-funkey-linux-musleabihf-gcc"
STRIP="$SDK/bin/arm-funkey-linux-musleabihf-strip"
QEMU="$(command -v qemu-arm-static || command -v qemu-arm)"

WANT_SHOT=0
WANT_OPK=1
for a in "$@"; do
	case "$a" in
		--shot)   WANT_SHOT=1 ;;
		--no-opk) WANT_OPK=0 ;;
		*) echo "unknown option: $a" >&2; exit 2 ;;
	esac
done

[ -x "$CC" ] || { echo "ERROR: 找不到 SDK 编译器 $CC(先解 Dev/deps/FunKey-sdk-2.3.0.tar.gz 到 /opt)" >&2; exit 1; }

echo "== assets"
if command -v python3 >/dev/null 2>&1; then
	(cd "$ROOT" && python3 Dev/tools/gen_rgn_assets.py) || echo "   (资源生成失败,沿用已有头文件)"
fi

echo "== build"
# 必须把 SDK 的 environment-setup 走一遍(否则 make 会用宿主机 gcc,链到 ARM 库时报
# "skipping incompatible libSDL.a");再把 CC 显式传下去双保险。
ENV_SETUP="$(find "$SDK" -maxdepth 2 -name 'environment-setup*' -type f | head -n 1 || true)"
if [ -n "$ENV_SETUP" ]; then
	set +u
	# shellcheck disable=SC1090
	source "$ENV_SETUP" >/dev/null
	set -u
fi
grep -q 'arm-funkey' <<<"$PATH" || export PATH="$SDK/bin:$PATH"
make -C "$APP" -f Makefile.funkey clean >/dev/null
make -C "$APP" -f Makefile.funkey CC="$CC"
BIN="$APP/build/mumu"
file "$BIN" | sed 's/^/   /'
SIZE=$(stat -c%s "$BIN")
echo "   binary $SIZE bytes"

if [ "$WANT_SHOT" = 1 ]; then
	echo "== qemu render (240x240)"
	mkdir -p "$APP/build"
	rm -f "$APP/build/shot.bmp" "$APP/build/selftest.log"
	# 虚拟屏用 dummy 驱动,画面照样能 SaveBMP
	MU_SHOT="$APP/build/shot.bmp" MU_LOG="$APP/build/selftest.log" \
		SDL_VIDEODRIVER=dummy SDL_AUDIODRIVER=dummy \
		"$QEMU" -L "$SYS" "$BIN" || true
	[ -f "$APP/build/shot.bmp" ] && echo "   shot.bmp ok ($(stat -c%s "$APP/build/shot.bmp") bytes)"
	if [ -f "$APP/build/selftest.log" ]; then
		echo "   selftest.log:"
		sed -n '1,8p' "$APP/build/selftest.log" | sed 's/^/     /'
	fi
	if [ -f "$APP/build/shot.bmp" ] && command -v python3 >/dev/null; then
		python3 - "$APP" <<'PY' || echo "   (没 PIL,只留 shot.bmp;Windows 侧会转 png)"
import sys, os
from PIL import Image
app = sys.argv[1]
src = os.path.join(app, "build", "shot.bmp")
dst = os.path.join(app, "build", "shot.png")
Image.open(src).convert("RGB").save(dst)
print("   shot.png ok ->", dst)
PY
	fi
fi

[ "$WANT_OPK" = 1 ] || exit 0

echo "== stage + opk"
STAGE="$APP/build/stage"
rm -rf "$STAGE"; mkdir -p "$STAGE"
cp "$BIN" "$STAGE/mumu"
chmod +x "$STAGE/mumu"
[ -n "$(command -v "$STRIP" || true)" ] && "$STRIP" "$STAGE/mumu" 2>/dev/null || true
cp "$APP/opk/"*.desktop "$APP/opk/MuMuPlayer.png" "$STAGE/"
# gmenu2x 挑剔:必须 LF,且文件末尾要留一个空行
sed -i 's/\r$//' "$STAGE"/*.desktop
for f in "$STAGE"/*.desktop; do
	[ "$(tail -c1 "$f" | od -An -tx1 | tr -d ' \n')" = "0a" ] || printf '\n' >>"$f"
done

mkdir -p "$APP/dist"
rm -f "$APP/dist/MuMuPlayer.opk"
mksquashfs "$STAGE" "$APP/dist/MuMuPlayer.opk" \
	-all-root -noappend -no-exports -no-xattrs >/dev/null
echo "   opk: $APP/dist/MuMuPlayer.opk ($(stat -c%s "$APP/dist/MuMuPlayer.opk") bytes)"
ls -l "$STAGE" | sed 's/^/   /' | tail -n +2
