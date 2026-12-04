#!/usr/bin/env bash
set -euo pipefail
H=$HARNESS
FLOW=F4v; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
EMPTY="=재생할 동영상을 선택하세요"
in_app() { "$A" shell dumpsys activity activities | grep -m1 -E "topResumedActivity" | grep -q com.doggy.clip_manager; }
$U clearlogs
$U goto test/video
$U open long_60s_1080p.mp4; sleep 2
expect_not "$EMPTY"
$U back; sleep 1.5
$U shot "F4v-$TAG-after-back"
in_app || fail "back left the app"
[ "$($U has "$EMPTY")" = yes ] || fail "back did not close the video viewer"
expect "=video"
$U open long_60s_1080p.mp4; sleep 2
$U tap =이미지; sleep 1.5
$U tap =파일; sleep 1.5
$U back; sleep 1.5
$U shot "F4v-$TAG-after-tab-back"
in_app || fail "back after a tab switch left the app"
[ "$($U has "$EMPTY")" = yes ] || fail "back after a tab switch did not close the video viewer"
expect "=video"
pass
