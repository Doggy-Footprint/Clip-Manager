#!/usr/bin/env bash
set -uo pipefail
export ANDROID_SERIAL=emulator-5554
TAG="${1:-run}"
OUT=/private/tmp/claude-501/s/711121420236/scratchpad/hqa/shots
mkdir -p "$OUT"
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
A="$HOME/Library/Android/sdk/platform-tools/adb"
SRC=/sdcard/test/many
DST=/sdcard/test/ClipTest
fails=0

shot() { "$A" exec-out screencap -p > "$OUT/E7-$TAG-$1.png"; }
check() {
  local name="$1"
  shift
  if "$@"; then echo "PASS $name"; else echo "FAIL $name"; fails=$((fails + 1)); fi
}
on_screen() { [ "$($U has "$1")" = yes ]; }
off_screen() { [ "$($U has "$1")" = no ]; }
count_in() { "$A" shell "ls '$1' 2>/dev/null | wc -l" | tr -d ' \r'; }

"$A" devices | grep -q '^emulator-5554' || { echo "no emulator-5554"; exit 2; }
"$A" shell "mkdir -p $SRC $DST; rm -rf $DST/* $DST/.*.clip-partial"
if [ "$(count_in $SRC)" != 155 ]; then
  "$A" shell "rm -rf $SRC/*; for i in \$(seq 1 155); do dd if=/dev/urandom of=$SRC/f\$i.bin bs=1048576 count=2 2>/dev/null; done"
fi
echo "source files: $(count_in $SRC)"
$U reset >/dev/null
$U clearlogs >/dev/null

stage_many() {
  $U goto test >/dev/null
  $U reveal many >/dev/null
  $U longtap "=many" >/dev/null
  sleep 0.8
  $U tap "=복사" >/dev/null
  sleep 0.8
  $U open ClipTest >/dev/null
  sleep 1
}

stage_many
$U tap "=붙여넣기" >/dev/null
for _ in $(seq 1 90); do
  [ "$(count_in $DST/many)" = 155 ] && off_screen "복사 중" && break
  sleep 1
done
check "first copy lands all 155 files" [ "$(count_in $DST/many)" = 155 ]

stage_many
$U tap "=붙여넣기" >/dev/null
$U wait "이름 충돌" 15 >/dev/null
shot conflict
check "conflict dialog says where the name clashes and what to do" on_screen "이 폴더에 이미 있습니다"

$U tap "=취소" >/dev/null
sleep 1.5
shot after-conflict-cancel
check "paste bar is gone after cancelling the conflict" off_screen "=붙여넣기"

stage_many
$U tap "=붙여넣기" >/dev/null
$U wait "이름 충돌" 15 >/dev/null
$U tap "=자동 이름 변경" >/dev/null
if $U wait "복사 중" 15 >/dev/null; then
  shot progress
  $U tap "=취소" >/dev/null
fi
sleep 4
shot after-progress-cancel
left="$("$A" shell ls -a $DST | tr -d '\r' | grep -E '^many \(|clip-partial' || true)"
check "cancelled copy leaves no half-copied folder (left: ${left:-none})" [ -z "$left" ]
check "the first copy is still whole" [ "$(count_in $DST/many)" = 155 ]

stage_many
shot bar
on_screen "=취소" && $U tap "=취소" >/dev/null
sleep 1
shot after-bar-cancel
check "paste bar offers a cancel that releases the staging" off_screen "=붙여넣기"

if $U crash >/dev/null; then echo "PASS no crash or new ANR"; else echo "FAIL crash or new ANR"; fails=$((fails + 1)); fi
"$A" shell "rm -rf $DST"
echo "fails=$fails"
exit $fails
