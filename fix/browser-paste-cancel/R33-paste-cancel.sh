#!/usr/bin/env bash
set -euo pipefail
export ANDROID_SERIAL=emulator-5554
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
FLOW=R33; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
OUT="${OUT:-/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/shots}"; mkdir -p "$OUT"
shot() { "$A" exec-out screencap -p > "$OUT/$1.png"; echo "$OUT/$1.png"; }
trap '"$A" shell rm -rf /sdcard/test/r33 >/dev/null 2>&1 || true' EXIT
"$A" shell 'rm -rf /sdcard/test/r33; mkdir -p /sdcard/test/r33/inbox; echo a > /sdcard/test/r33/report.txt'
bad=0
check() { if [ "$($U has "$2")" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1"; bad=1; fi; }
$U clearlogs
$U goto test/r33
$U tap "=report.txt 메뉴"; sleep 0.8
$U tap =복사; sleep 1
shot "R33-$TAG-1-staged"
check "paste bar is up" "=붙여넣기" yes
check "paste bar offers to cancel" "=취소" yes
if [ "$($U has =취소)" = yes ]; then $U tap =취소; sleep 1; fi
shot "R33-$TAG-2-after-cancel"
check "cancel takes the paste bar away" "=붙여넣기" no
$U tap =inbox; sleep 1
shot "R33-$TAG-3-in-another-folder"
check "no paste bar in the next folder" "=붙여넣기" no
[ "$bad" = 0 ] || fail "a staged paste could not be cancelled"
pass
