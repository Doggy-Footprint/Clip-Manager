#!/usr/bin/env bash
set -euo pipefail
export ANDROID_SERIAL=emulator-5554
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
FLOW=R36; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
OUT="${OUT:-/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/shots}"; mkdir -p "$OUT"
FX=/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/fixtures; mkdir -p "$FX"
shot() { "$A" exec-out screencap -p > "$OUT/$1.png"; echo "$OUT/$1.png"; }
[ -f "$FX/r36_clip.mp4" ] || ffmpeg -hide_banner -loglevel error -f lavfi -i testsrc=duration=60:size=320x240:rate=25 -pix_fmt yuv420p "$FX/r36_clip.mp4"
trap '"$A" shell rm -rf /sdcard/test/r36 >/dev/null 2>&1 || true' EXIT
"$A" shell mkdir -p /sdcard/test/r36
"$A" push "$FX/r36_clip.mp4" /sdcard/test/r36/r36_playing.mp4 >/dev/null
"$A" push "$FX/r36_clip.mp4" /sdcard/test/r36/r36_chosen.mp4 >/dev/null
"$A" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/test/r36/r36_playing.mp4 >/dev/null 2>&1 || true
$U clearlogs
$U goto test/r36
$U tap "=r36_playing.mp4"; sleep 3
$U longtap "=r36_chosen.mp4"; sleep 1
shot "R36-$TAG-selection-while-playing"
$U dump | grep -E "r36_|재생 중|선택 해제" | tee "$OUT/R36-$TAG-dump.txt"
count="$($U has "=선택 해제 (1)")"
mark="$($U has "=재생 중")"
selected_rows="$(grep -c "^[^ ]* *[C✓]*S" "$OUT/R36-$TAG-dump.txt" || true)"
echo "selection count shows 1: $count; playing mark: $mark"
[ "$count" = yes ] || fail "selection mode did not start with one item"
[ "$mark" = yes ] || fail "the playing row has no mark of its own"
pass
