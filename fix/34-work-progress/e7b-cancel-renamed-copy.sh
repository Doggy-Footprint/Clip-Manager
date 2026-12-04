#!/usr/bin/env bash
set -uo pipefail
export ANDROID_SERIAL=emulator-5554
TAG="${1:-run}"
OUT=/private/tmp/claude-501/s/711121420236/scratchpad/hqa/shots
mkdir -p "$OUT"
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
A="$HOME/Library/Android/sdk/platform-tools/adb"
SRC=/sdcard/test/many8
DST=/sdcard/test/ClipTest
fails=0
shot() { "$A" exec-out screencap -p > "$OUT/E7b-$TAG-$1.png"; }
check() {
  local name="$1"
  shift
  if "$@"; then echo "PASS $name"; else echo "FAIL $name"; fails=$((fails + 1)); fi
}
count_in() { "$A" shell "ls '$1' 2>/dev/null | wc -l" | tr -d ' \r'; }

"$A" shell "rm -rf $DST; mkdir -p $SRC $DST/many8"
if [ "$(count_in $SRC)" != 155 ]; then
  "$A" shell "rm -rf $SRC/*; for i in \$(seq 1 155); do dd if=/dev/zero of=$SRC/f\$i.bin bs=1048576 count=8 2>/dev/null; done"
fi
echo "source files: $(count_in $SRC)"
$U reset >/dev/null
$U clearlogs >/dev/null
$U goto test >/dev/null
$U reveal many8 >/dev/null
$U longtap "=many8" >/dev/null
sleep 0.8
$U tap "=복사" >/dev/null
sleep 0.8
$U open ClipTest >/dev/null
sleep 1
$U tap "=붙여넣기" >/dev/null
$U wait "이름 충돌" 15 >/dev/null
$U tap "=자동 이름 변경" >/dev/null
cancelled=no
if $U wait "복사 중" 20 >/dev/null; then
  shot progress
  $U tap "=취소" >/dev/null
  cancelled=yes
fi
sleep 4
shot after-cancel
check "the progress dialog showed and took the cancel" [ "$cancelled" = yes ]
left="$("$A" shell ls -a $DST | tr -d '\r' | grep -E '^many8 \(|clip-partial' || true)"
check "cancelled copy leaves no half-copied folder (left: ${left:-none})" [ -z "$left" ]
check "the folder that was already there is untouched" [ "$(count_in $DST/many8)" = 0 ]
if $U crash >/dev/null; then echo "PASS no crash or new ANR"; else echo "FAIL crash or new ANR"; fails=$((fails + 1)); fi
"$A" shell rm -rf $SRC $DST
echo "fails=$fails"
exit $fails
