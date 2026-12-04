#!/usr/bin/env bash
set -uo pipefail
FLOW=SEEK-EXACT
HARNESS="${HARNESS:?set HARNESS to the flows folder of the AVD harness}"
HERE="$(cd "$(dirname "$0")" && pwd)"
source "$HARNESS/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
FAILED=()

check() {
  local name="$1" got="$2" lo="$3" hi="$4"
  $U shot "$FLOW-$TAG-$name" >/dev/null
  if [ "$got" -ge "$lo" ] && [ "$got" -le "$hi" ]; then
    echo "PASS $name: at ${got}s, wanted ${lo}..${hi}s"
  else
    echo "FAIL $name: at ${got}s, wanted ${lo}..${hi}s"
    FAILED+=("$name")
  fi
}

settle() { sleep "${1:-1.2}"; show_controls; position_secs; }

open_paused() {
  $U goto test/seek >/dev/null
  $U open "$1" >/dev/null; sleep 1.5
  $U ctl =일시정지 >/dev/null; sleep 0.8
  show_controls
}

slider_x() {
  local frac="$1"
  "$A" exec-out uiautomator dump /dev/tty 2>/dev/null | python3 -I -c '
import re, sys
xml = sys.stdin.read()
for m in re.finditer(r"<node [^>]*>", xml):
    n = m.group(0)
    if "SeekBar" in n:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", re.search(r"bounds=\"([^\"]+)\"", n).group(1)))
        pad = 10
        print(round(x1 + pad + (x2 - x1 - 2 * pad) * float(sys.argv[1])), (y1 + y2) // 2)
        break
' "$frac"
}

"$A" shell mkdir -p /sdcard/test/seek
for f in seek_gop6s.mp4 seek_gop6s_sw.mkv; do
  "$A" push "$HERE/fixtures/$f" /sdcard/test/seek/ >/dev/null
  "$A" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/test/seek/$f" >/dev/null
done
$U clearlogs

open_paused seek_gop6s.mp4
start="$(position_secs)"
echo "hw: paused at ${start}s, keyframes every 6s"
for step in 1 2 3; do
  $U ctl "=5초 앞으로" >/dev/null
  now="$(settle)"
  want=$((start + 5 * step))
  check "hw-skip-forward-x$step" "$now" $((want - 1)) $((want + 1))
done

$U ctl "=5초 뒤로" >/dev/null
now="$(settle)"
want=$((start + 10))
check "hw-skip-back" "$now" $((want - 1)) $((want + 1))

read -r sx sy <<<"$(slider_x 0.575)"
$U xy "$sx" "$sy" >/dev/null
now="$(settle 1.5)"
check "hw-slider-tap-23s" "$now" 22 24

read -r sx sy <<<"$(slider_x 1.0)"
$U xy "$sx" "$sy" >/dev/null
now="$(settle 2.0)"
check "hw-slider-tap-end" "$now" 39 39

read -r sx sy <<<"$(slider_x 0.25)"
$U xy "$sx" "$sy" >/dev/null
settle 1.5 >/dev/null
"$A" shell input motionevent DOWN 700 420
for x in 720 740 760 780 800; do "$A" shell input motionevent MOVE "$x" 420; done
target_label="$($U dump | grep -oE "'[+−][0-9]+:[0-9]{2} \([0-9]+:[0-9]{2}\)'" | head -1 | grep -oE "\([0-9]+:[0-9]{2}\)" | tr -d '()')"
"$A" shell input motionevent UP 800 420
now="$(settle 1.5)"
if [ -n "$target_label" ]; then
  want=$(( 10#${target_label%%:*} * 60 + 10#${target_label##*:} ))
  echo "swipe overlay target ${target_label}"
  check "hw-swipe" "$now" $((want - 1)) $((want + 1))
else
  echo "FAIL hw-swipe: no swipe overlay target on screen"; FAILED+=("hw-swipe")
fi

$U ctl =재생 >/dev/null; sleep 1.5
$U xy 1180 380; sleep 0.08; $U xy 1180 380; sleep 0.4
$U ctl =일시정지 >/dev/null
target_ms="$("$A" logcat -d -s ClipPlayer | grep -oE "seek request generation=[0-9]+ positionMs=[0-9]+" | tail -1 | grep -oE "[0-9]+$")"
q="$(settle 0.8)"
echo "playing double-tap asked for ${target_ms}ms"
check "hw-playing-double-tap" "$q" $((target_ms / 1000)) $((target_ms / 1000 + 3))

open_paused seek_gop6s.mp4
start="$(position_secs)"
$U ctl "=5초 앞으로" >/dev/null
landed="$(settle)"
"$A" shell input keyevent KEYCODE_HOME; sleep 1.5
$U resume >/dev/null; sleep 1.5
now="$(settle 0.5)"
echo "restore: landed at ${landed}s before Home"
check "hw-restore-after-home" "$now" $((start + 4)) $((start + 6))

open_paused seek_gop6s_sw.mkv
start="$(position_secs)"
echo "sw: paused at ${start}s"
$U ctl "=5초 앞으로" >/dev/null
now="$(settle 2.0)"
check "sw-skip-forward" "$now" $((start + 4)) $((start + 6))
read -r sx sy <<<"$(slider_x 1.0)"
$U xy "$sx" "$sy" >/dev/null
now="$(settle 2.5)"
check "sw-slider-tap-end" "$now" 39 39

"$A" logcat -d -s ClipPlayer | grep -E "seek|first frame|end of stream|eos" | tail -30 > "$HERE/logs-$TAG.txt"
$U crash || FAILED+=("crash-or-anr")
if [ "${#FAILED[@]}" -gt 0 ]; then
  echo "FAIL $FLOW: ${FAILED[*]}"
  exit 1
fi
echo "PASS $FLOW"
