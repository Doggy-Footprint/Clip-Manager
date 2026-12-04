#!/usr/bin/env bash
set -uo pipefail
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
U="$H/bin/ui"
title() { $U dump | grep -oE "'Shuffle 0[0-9]'" | head -1 | tr -d "'" | sed 's/Shuffle //'; }
slider_end() { $U xy 1110 540 >/dev/null; }
$U reset >/dev/null
$U clearlogs
$U goto test/shuffle >/dev/null
$U open s01.mp3 >/dev/null; sleep 2
$U tap "=셔플" >/dev/null; sleep 0.8
seq="$(title)"
for _ in 1 2 3 4; do
  slider_end; sleep 3.5
  seq="$seq $(title)"
done
echo "auto-advance order: $seq"
$U tap =뒤로 >/dev/null; sleep 1
$U crash >/dev/null || echo "crash or ANR"
case "$seq" in
  "01 02 03 04 05") echo "FAIL auto-advance walked folder order"; exit 1 ;;
esac
[ "$(echo "$seq" | tr ' ' '\n' | sort -u | grep -c .)" = 5 ] || { echo "FAIL auto-advance repeated or stalled: $seq"; exit 1; }
echo "PASS auto-advance shuffled: $seq"
