#!/usr/bin/env bash
set -uo pipefail
: "${ANDROID_SERIAL:?}"
MODE="$1"; ROW_Y="$2"; FRAC="$3"; TAG="$4"
A="$HOME/Library/Android/sdk/platform-tools/adb"
OUT="$(cd "$(dirname "$0")" && pwd)/out"
mkdir -p "$OUT"
X1=286; X2=1000; Y=2132
PLAY_XY="476 2267"
x_at() { python3 -I -c "print(round($X1 + 12 + ($X2 - $X1 - 24) * $1))"; }
mark() { "$A" shell log -t R1 "$1"; }
shot() { "$A" exec-out screencap -p > "$OUT/$TAG-$1.png"; }
from=$(x_at 0.30); to=$(x_at "$FRAC")
"$A" logcat -c
mark "open row y=$ROW_Y"
"$A" shell input tap 600 "$ROW_Y"
sleep 2
if [ "$MODE" = paused ]; then
  mark "tap pause"
  "$A" shell input tap $PLAY_XY; sleep 0.6
fi
mark "drag $from to $to frac=$FRAC"
"$A" shell input swipe "$from" "$Y" "$to" "$Y" 1200
mark "released"
if [ "$MODE" = paused ]; then
  sleep "${PLAY_DELAY:-0}"; "$A" shell input tap $PLAY_XY
  mark "tap play"
fi
shot r0
sleep 0.7; shot r1
sleep 1.3; shot r2
sleep 2; shot r4
sleep 4; shot r8
"$A" logcat -d -s ClipPlayer:I R1:I | grep -E "R1|seek request|first frame after seek|timeline" | sed -E 's/^[0-9-]+ ([0-9:.]+) +[0-9]+ +[0-9]+ I /\1 /'
