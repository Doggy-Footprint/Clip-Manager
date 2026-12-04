#!/usr/bin/env bash
set -uo pipefail
TAG="${1:?tag}"
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/shots"; mkdir -p "$OUT"
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
DIR="${HQA_DIR:-test/hqa52}"
WHOLE_RATIO=1.415

python3 -I "$HERE/make_a4.py" "$HERE/a4.pdf" 3
"$ADB" shell mkdir -p "/sdcard/$DIR"
"$ADB" push "$HERE/a4.pdf" "/sdcard/$DIR/a4.pdf" >/dev/null
"$ADB" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/$DIR/a4.pdf" >/dev/null
"$ADB" logcat -b all -c
if [ -n "${HQA_OPEN:-}" ]; then $HQA_OPEN; else $U goto "$DIR" >/dev/null; fi
$U open a4.pdf >/dev/null; sleep 2.5
read -r L T R B RATIO <<<"$(python3 -I "$HERE/page_bounds.py" 1페이지)"
echo "before pinch: page 1 at [$L,$T][$R,$B] $RATIO"
"$ADB" exec-out screencap -p > "$OUT/r52-$TAG-before.png"
CX=$(( (L + R) / 2 ))
SCREEN_H=$("$ADB" shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1)
CY=$(( T + 300 ))
python3 -I "$HERE/pinch.py" "$CX" "$CY" $(( (R - L) * 4 / 10 )) 30
sleep 1.5
read -r L2 T2 R2 B2 RATIO2 <<<"$(python3 -I "$HERE/page_bounds.py" 1페이지)"
echo "after pinch:  page 1 at [$L2,$T2][$R2,$B2] $RATIO2"
"$ADB" exec-out screencap -p > "$OUT/r52-$TAG-after.png"
CRASH="$("$ADB" logcat -b crash -d | grep -c 'FATAL' || true)"
echo "crash lines: $CRASH"
WANT=$(python3 -c "print(abs(float('${RATIO2#ratio=}') - $WHOLE_RATIO) < 0.03)")
if [ "$WANT" = True ] && [ "$CRASH" = 0 ]; then echo "PASS r52: a whole page is on screen"; else echo "FAIL r52: page 1 is cut off (ratio ${RATIO2#ratio=}, whole page is $WHOLE_RATIO)"; exit 1; fi
