#!/usr/bin/env bash
set -uo pipefail
SERIAL="$1"
APK="$2"
FILE="$3"
TAG="$4"
OUT="$(cd "$(dirname "$0")" && pwd)/measure"
FRACS="${FRACS:-0.30 0.55 0.80 0.20 0.65 0.45 0.90 0.35 0.70 0.15}"
PKG=com.doggy.clip_manager
A=("$HOME/Library/Android/sdk/platform-tools/adb" -s "$SERIAL")
mkdir -p "$OUT"

seekbar() {
  "${A[@]}" exec-out uiautomator dump /dev/tty 2>/dev/null | python3 -I -c '
import re, sys
for m in re.finditer(r"<node [^>]*>", sys.stdin.read()):
    n = m.group(0)
    if "SeekBar" in n:
        print(" ".join(re.findall(r"\d+", re.search(r"bounds=\"([^\"]+)\"", n).group(1))))
        break
'
}

screen_center() {
  "${A[@]}" shell wm size | grep -oE "[0-9]+x[0-9]+" | tail -1 | awk -Fx '{print int($1/2), int($2/3)}'
}

"${A[@]}" install -r "$APK" | tail -1
"${A[@]}" shell am force-stop "$PKG"
"${A[@]}" logcat -c
"${A[@]}" shell am start -a android.intent.action.VIEW -d "file://$FILE" -t video/mp4 -n "$PKG/.MainActivity" >/dev/null
sleep 4
read -r cx cy <<<"${TAP_XY:-$(screen_center)}"
for frac in $FRACS; do
  bounds="$(seekbar)"
  for _ in 1 2 3; do
    [ -n "$bounds" ] && break
    "${A[@]}" shell input tap "$cx" "$cy"; sleep 0.5; bounds="$(seekbar)"
  done
  [ -n "$bounds" ] || { echo "no seek bar for $frac"; continue; }
  read -r x1 y1 x2 y2 <<<"$bounds"
  x=$(python3 -I -c "print(round($x1 + 12 + ($x2 - $x1 - 24) * $frac))")
  "${A[@]}" shell input tap "$x" $(( (y1 + y2) / 2 ))
  sleep 2.5
done
"${A[@]}" logcat -d -s ClipPlayer | grep -E "seek request|first frame after seek|landing" > "$OUT/$TAG.log"
"${A[@]}" logcat -b crash -d | grep -c "$PKG" | sed 's/^/crash lines for app: /'
grep -c "first frame after seek" "$OUT/$TAG.log" | sed 's/^/landings: /'
