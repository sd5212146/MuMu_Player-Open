#!/usr/bin/env bash
# Wait for the player's log/debug port (TCP 28500) and fetch the boot log,
# then send DUMP + LOGFILE so a push can be verified without touching the
# console (same idea as MuMuTV DEV/tools/wait_log.sh).
# Usage: switch_waitlog.sh [retries=15] [gap_seconds=2]
IP="${SWITCH_IP:-192.168.0.112}"
PORT=28500
RETRIES="${1:-15}"
GAP="${2:-2}"
for i in $(seq 1 "$RETRIES"); do
    if timeout 2 bash -c "echo > /dev/tcp/$IP/$PORT" 2>/dev/null; then
        echo "== LOG PORT READY (attempt $i) =="
        exec 3<>"/dev/tcp/$IP/$PORT" || exit 1
        printf 'DUMP\nLOGFILE 80\n' >&3
        timeout 2 cat <&3 | tail -n 200
        exec 3<&-
        exec 3>&-
        exit 0
    fi
    echo "attempt $i: $PORT not ready"
    sleep "$GAP"
done
echo "== LOG PORT NOT READY (app not running / crashed before log_net_start) =="
exit 1
