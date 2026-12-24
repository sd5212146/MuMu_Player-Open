#!/bin/bash
# 编译 G&W 版音乐播放器(MuMuPlayer-GW)。
# 用法: build_music.sh <版本号如 v1.0.12> [输出目录(WSL 路径)]
# 说明:必须用 Arm 官方 newlib 工具链,Kali 自带 gcc-arm-none-eabi(picolibc)
#       和 devkitARM(ARM 模式 libgcc)都链不通,详见 Dev/notes/music-gw.md 第 9 节。
set -u
VER="${1:-v1.0.12}"
OUT="${2:-/tmp/gwout}"

TC=/opt/arm-gnu-toolchain-13.3.rel1-x86_64-arm-none-eabi
TARBALL=/opt/arm-gnu-toolchain-13.3.rel1.tar.xz   # 离线包已删,工具链常驻 /opt
# 路径按脚本自身位置推断: Dev/tools/build_music.sh -> 仓库根/GW
HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/../.." && pwd)/GW"

if [ ! -x "$TC/bin/arm-none-eabi-gcc" ]; then
  echo "== extracting toolchain =="
  [ -f "$TARBALL" ] || { echo "!! 缺少 $TARBALL"; exit 1; }
  tar -xf "$TARBALL" -C /opt || exit 1
fi
export PATH="$TC/bin:$PATH"
arm-none-eabi-gcc --version | head -1

cd "$REPO" || exit 1
make clean >/dev/null 2>&1
echo "== build ($VER) =="
make PROJECT_KIND=homebrew CORE_VERSION="${VER#v}" 2>&1 | tail -14
[ -f MuMuPlayer.bin ] || { echo "== FAILED =="; exit 1; }

mkdir -p "$OUT"
cp -f MuMuPlayer.bin "$OUT/"
cp -f build/homebrew/music_core.elf "$OUT/MuMuPlayer-debug.elf"
cp -f build/homebrew/music_core.map "$OUT/MuMuPlayer.map"
echo "== staged to $OUT =="
ls -l "$OUT"
