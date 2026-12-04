#!/usr/bin/env bash
set -uo pipefail
TAG="${1:?tag}"
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/shots"; mkdir -p "$OUT"
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
night_before="$("$ADB" shell cmd uimode night | grep -oE 'yes|no' | head -1)"
flip() {
  local now; now="$("$ADB" shell cmd uimode night | grep -oE 'yes|no' | head -1)"
  "$ADB" shell cmd uimode night "$([ "$now" = yes ] && echo no || echo yes)" >/dev/null
  sleep 3
}
fails=0
check() { if [ "$($U has "$1")" = yes ]; then echo "  ok: '$1' on screen"; else echo "  LOST: '$1' not on screen"; fails=$((fails + 1)); fi; }
"$ADB" logcat -b all -c
$U launch >/dev/null
$U tap =동영상 >/dev/null; sleep 2
$U tap =선택 >/dev/null; sleep 0.5
$U tap =hqa_red_01.mp4 >/dev/null
$U tap =hqa_red_02.mp4 >/dev/null; sleep 0.5
echo "selected two videos: $($U has '=선택 해제 (2)')"
"$ADB" exec-out screencap -p > "$OUT/r38-$TAG-1-selected.png"
flip
"$ADB" exec-out screencap -p > "$OUT/r38-$TAG-2-after-dark-mode.png"
echo "after dark-mode change:"
check '=선택 해제 (2)'
$U tap =더보기 >/dev/null; sleep 0.5
$U tap =ZIP >/dev/null; sleep 1
$U settext hqa_typed_name >/dev/null; sleep 0.5
"$ADB" exec-out screencap -p > "$OUT/r38-$TAG-3-zip-typed.png"
"$ADB" shell settings put system font_scale 1.15; sleep 3
"$ADB" exec-out screencap -p > "$OUT/r38-$TAG-4-after-font-scale.png"
echo "after font-size change:"
check '=ZIP 만들기'
check 'hqa_typed_name'
"$ADB" shell settings put system font_scale 1.0
"$ADB" shell cmd uimode night "$night_before" >/dev/null
$U key KEYCODE_BACK >/dev/null; $U key KEYCODE_BACK >/dev/null
"$ADB" logcat -b crash -d | grep -q FATAL && { echo "FAIL r38: crash"; exit 1; }
[ "$fails" -eq 0 ] && echo "PASS r38: selection and zip name survived" || { echo "FAIL r38: $fails things lost"; exit 1; }
