#!/usr/bin/env bash
set -uo pipefail
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
U="$H/bin/ui"
TAG="${1:-run}"
SHOTS="$(dirname "$0")/shots"
mkdir -p "$SHOTS"
title() { $U dump | grep -oE "'Shuffle 0[0-9]'" | head -1 | tr -d "'" | sed 's/Shuffle //'; }
state() { $U dump | grep -E "'(이전 파일|다음 파일|셔플)'" | awk '{print $2, $NF}' | tr '\n' ' '; }
walk() {
  local seq="$(title)"
  for _ in 1 2 3 4 5 6 7; do
    $U tap "=다음 파일" >/dev/null; sleep 1.2
    seq="$seq $(title)"
  done
  echo "$seq"
}
verdict() {
  local name="$1" seq="$2"
  local distinct; distinct="$(echo "$seq" | tr ' ' '\n' | sort -u | grep -c .)"
  if [ "$seq" = "01 02 03 04 05 06 07 08" ]; then echo "FAIL $name: shuffle on, next walked folder order: $seq"; return 1; fi
  if [ "$distinct" != 8 ]; then echo "FAIL $name: shuffle on, next did not visit all 8 once: $seq"; return 1; fi
  echo "PASS $name: shuffled order $seq"
}
$U reset >/dev/null
$U clearlogs
rc=0

$U goto test/shuffle >/dev/null
$U open s01.mp3 >/dev/null; sleep 2
$U tap "=셔플" >/dev/null; sleep 0.8
echo "after shuffle tap: $(state)"
$U shot "shuffle-$TAG-plain-on" >/dev/null; cp "$H/shots/shuffle-$TAG-plain-on.png" "$SHOTS/" 2>/dev/null
seq="$(walk)"
$U shot "shuffle-$TAG-plain-end" >/dev/null; cp "$H/shots/shuffle-$TAG-plain-end.png" "$SHOTS/" 2>/dev/null
verdict plain "$seq" || rc=1
$U tap =뒤로 >/dev/null; sleep 1

$U goto test/shuffle >/dev/null
$U open s01.mp3 >/dev/null; sleep 2
$U tap "=다음 파일" >/dev/null; sleep 1.2
$U tap "=이전 파일" >/dev/null; sleep 1.2
$U tap "=반복 안 함" >/dev/null; sleep 0.5
$U tap "=전체 반복" >/dev/null; sleep 0.5
$U tap "=한 곡 반복" >/dev/null; sleep 0.5
$U tap "=셔플" >/dev/null; sleep 0.8
echo "after qa-order shuffle tap: $(state)"
seq="$(walk)"
$U shot "shuffle-$TAG-qa-end" >/dev/null; cp "$H/shots/shuffle-$TAG-qa-end.png" "$SHOTS/" 2>/dev/null
verdict qa-order "$seq" || rc=1
$U tap =뒤로 >/dev/null; sleep 1
$U crash || rc=1
exit $rc
