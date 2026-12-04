#!/usr/bin/env bash
set -euo pipefail
H=$HARNESS
FLOW=P11f; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
IDLE="${IDLE:-12}"
bar() { "$A" shell dumpsys window | grep -E "InsetsSource.*$1" | grep -m1 -oE "visible=(true|false)" || true; }
keep_on() { "$A" shell dumpsys window windows | grep -A12 "com.doggy.clip_manager/com.doggy.clip_manager.MainActivity" | grep -m1 -oE "fl=[^ ]+" | grep -q KEEP_SCREEN_ON && echo yes || echo no; }
controls() { $U has =축소화면; }
$U clearlogs
$U goto test/video
$U open long_60s_1080p.mp4; sleep 2
$U ctl =전체화면
sleep "$IDLE"
$U shot "P11f-$TAG-idle"
s="$(bar statusBars)"; n="$(bar navigationBars)"; k="$(keep_on)"; c="$(controls)"
echo "after ${IDLE}s untouched in fullscreen: statusBars $s, navigationBars $n, keep screen on $k, player controls shown $c"
[ "$s" = visible=false ] || fail "status bar shown"
[ "$n" = visible=false ] || fail "navigation bar shown"
[ "$k" = yes ] || fail "screen may turn off"
[ "$c" = no ] || fail "player controls still shown"
pass
