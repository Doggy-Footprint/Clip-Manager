#!/usr/bin/env bash
set -uo pipefail
TAG="${1:?tag}"; CX="${2:?viewer centre x}"; CY="${3:?viewer centre y}"; HALF="${4:-500}"
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/shots"; mkdir -p "$OUT"
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
DIR="${HQA_DIR:-test/hqa52}"
python3 -I "$HERE/make_a4.py" "$HERE/a4.pdf" 3
"$ADB" shell mkdir -p "/sdcard/$DIR"
"$ADB" push "$HERE/a4.pdf" "/sdcard/$DIR/a4.pdf" >/dev/null
"$ADB" logcat -b crash -c
"$ADB" shell am force-stop com.doggy.clip_manager
"$ADB" shell am start -a android.intent.action.VIEW -d "file:///sdcard/$DIR/a4.pdf" -t application/pdf -n com.doggy.clip_manager/.MainActivity >/dev/null
sleep 4
"$ADB" exec-out screencap -p > "$OUT/r52-$TAG-before.png"
echo "opened: $(python3 -I "$HERE/whole_page.py" "$OUT/r52-$TAG-before.png" | tail -1)"
python3 -I "$HERE/pinch.py" "$CX" "$CY" "$HALF" 20
sleep 2
"$ADB" exec-out screencap -p > "$OUT/r52-$TAG-after.png"
python3 -I "$HERE/whole_page.py" "$OUT/r52-$TAG-after.png"; whole=$?
"$ADB" logcat -b crash -d | grep -q FATAL && { echo "FAIL r52: crash"; exit 1; }
if [ "$whole" -eq 0 ]; then echo "PASS r52: after pinching out a whole page is on screen"; else echo "FAIL r52: after pinching out the page is still cut off"; exit 1; fi
