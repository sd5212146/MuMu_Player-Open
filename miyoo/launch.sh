#!/bin/sh
# MuMuPlayer for MIYOO Flip 355
# Deployed at /mnt/sdcard/App/MuMuPlayer/launch.sh
BIN_PATH=$(dirname "$0")
cd "$BIN_PATH"
touch /tmp/stay_awake
PYUI=/mnt/sdcard/pyui
export PATH="$PYUI/bin:$PATH"
export PYSDL2_DLL_PATH=/usr/lib
export LD_LIBRARY_PATH=/usr/lib:/mnt/sdcard/Emu/MPV/lib:$LD_LIBRARY_PATH
"$PYUI/bin/python3" "$BIN_PATH/main.py" "$@"
rm -f /tmp/stay_awake
