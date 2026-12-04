#!/usr/bin/env bash
set -uo pipefail
: "${ANDROID_SERIAL:?}"
FILE="$1"; FRAC="$2"; TAG="$3"
A="$HOME/Library/Android/sdk/platform-tools/adb"
OUT="$(cd "$(dirname "$0")" && pwd)/out"
mkdir -p "$OUT"
PKG=com.doggy.clip_manager
X1=286; X2=1000; Y=2132
PLAY_XY="476 2267"
x_at() { python3 -I -c "print(round($X1 + 12 + ($X2 - $X1 - 24) * $1))"; }
mark() { "$A" shell log -t R1 "'$1'"; }
shot() { "$A" exec-out screencap -p > "$OUT/$TAG-$1.png"; }
from=$(x_at 0.30); to=$(x_at "$FRAC")
"$A" shell am force-stop "$PKG"
"$A" shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 2.5
"$A" logcat -c
mark "open $FILE"
"$A" shell am start -a android.intent.action.VIEW -d "'file://$FILE'" -t video/mp4 -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 2
mark "tap pause"
"$A" shell input tap $PLAY_XY; sleep 0.6
mark "drag $from to $to frac=$FRAC"
"$A" shell input swipe "$from" "$Y" "$to" "$Y" 1200
mark "released"
sleep "${PLAY_DELAY:-1}"
"$A" shell input tap $PLAY_XY
mark "tap play"
shot r0
sleep 2; shot r2
sleep 2; shot r4
sleep 4; shot r8
if [ "${AGAIN:-0}" = 1 ]; then
  [ "$(python3 -I "$(dirname "$0")/../img.py" luma "$OUT/$TAG-r8.png" 446 2237 60 60)" -gt 5 ] || { "$A" shell input tap 643 1787; sleep 0.8; }
  mark "tap play again after the end"
  "$A" shell input tap $PLAY_XY
  sleep 2; shot again2
fi
"$A" logcat -d -s ClipPlayer:I R1:I | grep -E "R1|seek request|first frame after seek|open|timeline" | sed -E 's/^[0-9-]+ ([0-9:.]+) +[0-9]+ +[0-9]+ I /\1 /'
