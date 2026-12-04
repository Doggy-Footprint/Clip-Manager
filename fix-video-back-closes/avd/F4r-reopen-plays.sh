#!/usr/bin/env bash
set -euo pipefail
H=$HARNESS
FLOW=F4r; source "$H/flows/lib.sh"
$U clearlogs
$U goto test/video
$U open long_60s_1080p.mp4; sleep 8
show_controls; t0="$(position_secs)"
$U back; sleep 1.5
[ "$($U has "=재생할 동영상을 선택하세요")" = yes ] || fail "back did not close the video"
$U open long_60s_1080p.mp4; sleep 4
show_controls; t1="$(position_secs)"
$U shot "F4r-$TAG-reopened"
echo "position ${t0}s when closed, ${t1}s four seconds after reopening the same file"
[ "$($U has =일시정지)" = yes ] || fail "the reopened video is not playing"
[ "$t1" -ge $((t0 + 2)) ] || fail "the reopened video did not resume from ${t0}s and play (${t1}s)"
pass
