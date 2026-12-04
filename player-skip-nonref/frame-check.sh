#!/usr/bin/env bash
set -uo pipefail
SERIAL="$1"
FILE="$2"
TAG="$3"
FRACS="${FRACS:-0.42 0.77}"
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/frames"
PKG=com.doggy.clip_manager
A=("$HOME/Library/Android/sdk/platform-tools/adb" -s "$SERIAL")
read -r cx cy <<<"${TAP_XY:-643 1787}"
mkdir -p "$OUT"

node_bounds() {
  "${A[@]}" exec-out uiautomator dump /dev/tty 2>/dev/null | python3 -I -c '
import re, sys
for m in re.finditer(r"<node [^>]*>", sys.stdin.read()):
    n = m.group(0)
    if sys.argv[1] in n:
        print(" ".join(re.findall(r"\d+", re.search(r"bounds=\"([^\"]+)\"", n).group(1))))
        break
' "$1"
}

controls() {
  local what="$1" b
  for _ in 1 2 3; do
    b="$(node_bounds "$what")"
    [ -n "$b" ] && { echo "$b"; return; }
    "${A[@]}" shell input tap "$cx" "$cy"; sleep 0.6
  done
}

"${A[@]}" shell am force-stop "$PKG"
"${A[@]}" logcat -c
"${A[@]}" shell am start -a android.intent.action.VIEW -d "file://$FILE" -t video/mp4 -n "$PKG/.MainActivity" >/dev/null
sleep 4
read -r x1 y1 x2 y2 <<<"$(controls 'content-desc="일시정지"')"
"${A[@]}" shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
sleep 1
for frac in $FRACS; do
  read -r x1 y1 x2 y2 <<<"$(controls SeekBar)"
  x=$(python3 -I -c "print(round($x1 + 12 + ($x2 - $x1 - 24) * $frac))")
  "${A[@]}" shell input tap "$x" $(( (y1 + y2) / 2 ))
  sleep 3
  pos="$("${A[@]}" logcat -d -s ClipPlayer | grep -oE "first frame after seek .*position_ms=[0-9]+" | tail -1 | grep -oE "[0-9]+$")"
  "${A[@]}" exec-out screencap -p > "$OUT/$TAG-$frac.png"
  echo "$TAG frac=$frac position_ms=$pos shot=$OUT/$TAG-$frac.png"
done
"${A[@]}" logcat -d -s ClipPlayer | grep -E "first frame after seek" | tail -3
"${A[@]}" logcat -b crash -d | grep -c "$PKG" | sed 's/^/crash lines for app: /'
