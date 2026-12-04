#!/usr/bin/env bash
set -uo pipefail
SERIAL="$1"
FILE="$2"
TAG="$3"
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/frames"
PKG=com.doggy.clip_manager
A=("$HOME/Library/Android/sdk/platform-tools/adb" -s "$SERIAL")
read -r cx cy <<<"${TAP_XY:-643 1787}"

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
  local b
  for _ in 1 2 3; do
    b="$(node_bounds "$1")"
    [ -n "$b" ] && { echo "$b"; return; }
    "${A[@]}" shell input tap "$cx" "$cy"; sleep 0.6
  done
}

"${A[@]}" shell am force-stop "$PKG"
"${A[@]}" logcat -c
"${A[@]}" shell am start -a android.intent.action.VIEW -d "file://$FILE" -t video/mp4 -n "$PKG/.MainActivity" >/dev/null
sleep 2.5
read -r x1 y1 x2 y2 <<<"$(controls 'content-desc="일시정지"')"
"${A[@]}" shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
sleep 1
read -r x1 y1 x2 y2 <<<"$(controls SeekBar)"
echo "seek bar $x1 $y1 $x2 $y2"
y=$(( (y1 + y2) / 2 ))
"${A[@]}" shell input swipe $(( x1 + (x2 - x1) / 2 )) "$y" $(( x2 + 40 )) "$y" 400
sleep 3
"${A[@]}" exec-out screencap -p > "$OUT/$TAG.png"
"${A[@]}" logcat -d -s ClipPlayer | grep -E "seek request|first frame after seek" | tail -4
"${A[@]}" logcat -b crash -d | grep -c "$PKG" | sed 's/^/crash lines for app: /'
