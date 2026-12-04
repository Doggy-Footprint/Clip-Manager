#!/usr/bin/env bash
set -uo pipefail
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
U="$H/bin/ui"
PICK="${1:-s05.mp3}"
title() { $U dump | grep -oE "'Shuffle 0[0-9]'" | head -1 | tr -d "'" | sed 's/Shuffle //'; }
enabled() { $U dump | grep -E "'$1'" | head -1 | grep -q " C " && echo on || echo off; }
$U reset >/dev/null
$U clearlogs
$U goto test/shuffle >/dev/null
$U open s01.mp3 >/dev/null; sleep 2
$U tap "=셔플" >/dev/null; sleep 0.8
$U tap "=$PICK" >/dev/null; sleep 1.5
seq="$(title)"
prev_state="$($U dump | grep -E "'이전 파일'")"
for _ in 1 2 3 4 5 6 7 8; do
  before="$(title)"
  $U tap "=다음 파일" >/dev/null; sleep 1.2
  now="$(title)"
  [ "$now" = "$before" ] && break
  seq="$seq $now"
done
echo "picked $PICK with shuffle on, then next until it stops: $seq"
SHOT="pick-${SHOT_TAG:-run}-${PICK%.mp3}"
$U shot "$SHOT" >/dev/null && mkdir -p "$(dirname "$0")/shots" && cp "$H/shots/$SHOT.png" "$(dirname "$0")/shots/"
echo "previous button right after the pick: $prev_state"
$U tap =뒤로 >/dev/null; sleep 1
$U crash >/dev/null || echo "crash or ANR"
n="$(echo "$seq" | tr ' ' '\n' | sort -u | grep -c .)"
[ "$n" = 8 ] || { echo "FAIL shuffle after picking a file played $n of 8 files: $seq"; exit 1; }
echo "PASS shuffle after picking a file played all 8: $seq"
