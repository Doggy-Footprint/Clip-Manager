#!/usr/bin/env bash
set -uo pipefail
export ANDROID_SERIAL=emulator-5554
TAG="${1:-run}"
OUT=/private/tmp/claude-501/s/711121420236/scratchpad/hqa/shots
mkdir -p "$OUT"
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
A="$HOME/Library/Android/sdk/platform-tools/adb"
DIR=/sdcard/test/p34
COUNT=400
fails=0
check() {
  local name="$1"
  shift
  if "$@"; then echo "PASS $name"; else echo "FAIL $name"; fails=$((fails + 1)); fi
}
left() { "$A" shell "ls $DIR/del 2>/dev/null | wc -l" | tr -d ' \r'; }

"$A" shell "rm -rf $DIR; mkdir -p $DIR/del; cd $DIR/del; i=1; while [ \$i -le $COUNT ]; do echo \$i > f\$(printf %04d \$i).txt; i=\$((i + 1)); done"
echo "files: $(left)"
$U reset >/dev/null
$U clearlogs >/dev/null
$U goto test/p34 >/dev/null
$U open del >/dev/null
sleep 2
$U tap "=선택" >/dev/null
sleep 1
$U tap "=전체 선택" >/dev/null
sleep 2
$U tap "=삭제" >/dev/null
seen=no
for _ in $(seq 1 20); do
  if [ "$($U has "=삭제 중")" = yes ]; then seen=yes; break; fi
  sleep 0.3
done
"$A" exec-out screencap -p > "$OUT/P34-$TAG-deleting.png"
check "deleting $COUNT files shows a progress dialog" [ "$seen" = yes ]
if [ "$seen" = yes ]; then $U tap "=취소" >/dev/null; fi
for _ in $(seq 1 120); do
  [ "$($U has "=삭제 중")" = no ] && break
  sleep 1
done
sleep 1.5
"$A" exec-out screencap -p > "$OUT/P34-$TAG-after-cancel.png"
remaining="$(left)"
echo "left after cancel: $remaining"
check "cancel stops the delete partway (left $remaining of $COUNT)" [ "$remaining" -gt 0 -a "$remaining" -lt "$COUNT" ]
check "the cancel says how many it moved" [ "$($U has "취소됨, 완료")" = yes ]
if $U crash >/dev/null; then echo "PASS no crash or new ANR"; else echo "FAIL crash or new ANR"; fails=$((fails + 1)); fi
"$A" shell rm -rf $DIR
echo "fails=$fails"
exit $fails
