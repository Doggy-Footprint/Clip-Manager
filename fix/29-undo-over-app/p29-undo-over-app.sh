#!/usr/bin/env bash
set -uo pipefail
export ANDROID_SERIAL=emulator-5554
TAG="${1:-run}"
OUT=/private/tmp/claude-501/s/711121420236/scratchpad/hqa/shots
mkdir -p "$OUT"
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
A="$HOME/Library/Android/sdk/platform-tools/adb"
DIR=/sdcard/test/p29
TRASHED="휴지통으로 옮겼습니다"
fails=0
check() {
  local name="$1"
  shift
  if "$@"; then echo "PASS $name"; else echo "FAIL $name"; fails=$((fails + 1)); fi
}
shows_trashed() { [ "$($U has "$TRASHED")" = yes ]; }
hides_trashed() { [ "$($U has "$TRASHED")" = no ]; }

ffmpeg -hide_banner -loglevel error -y -f lavfi -i "testsrc=size=640x480" -frames:v 1 /private/tmp/claude-501/s/711121420236/scratchpad/hqa/p29_view.jpg
"$A" shell "rm -rf $DIR; mkdir -p $DIR && echo b > $DIR/p29_b.txt"
"$A" push /private/tmp/claude-501/s/711121420236/scratchpad/hqa/p29_view.jpg $DIR/p29_view.jpg >/dev/null
"$A" shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
$U reset >/dev/null
$U clearlogs >/dev/null
$U launch >/dev/null
$U tap =이미지 >/dev/null
sleep 2
$U tap "p29_view" 0 >/dev/null
sleep 2
$U tap "=파일 메뉴" >/dev/null
sleep 0.8
$U tap "=삭제" >/dev/null
sleep 1.5
"$A" exec-out screencap -p > "$OUT/P29-$TAG-image-tab-delete.png"
check "image tab delete shows the undo right away" shows_trashed
"$A" shell ls $DIR/p29_view.jpg >/dev/null 2>&1 && { echo "FAIL image still on disk"; fails=$((fails + 1)); }
sleep 11
$U tap =파일 >/dev/null
sleep 2
"$A" exec-out screencap -p > "$OUT/P29-$TAG-files-tab-later.png"
check "files tab opened later shows no stale undo" hides_trashed

$U goto test/p29 >/dev/null
$U tap "=p29_b.txt 메뉴" >/dev/null
sleep 0.6
$U tap "=삭제" >/dev/null
sleep 1.2
check "files tab delete shows the undo" shows_trashed
$U tap =이미지 >/dev/null
sleep 12
$U tap =파일 >/dev/null
sleep 2
"$A" exec-out screencap -p > "$OUT/P29-$TAG-files-tab-return.png"
check "files tab after 12s away shows no stale undo" hides_trashed
if $U crash >/dev/null; then echo "PASS no crash or new ANR"; else echo "FAIL crash or new ANR"; fails=$((fails + 1)); fi
"$A" shell rm -rf $DIR
"$A" shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
echo "fails=$fails"
exit $fails
