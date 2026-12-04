#!/usr/bin/env bash
set -euo pipefail
export ANDROID_SERIAL=emulator-5554
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
FLOW=R38; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
OUT="${OUT:-/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/shots}"; mkdir -p "$OUT"
shot() { "$A" exec-out screencap -p > "$OUT/$1.png"; echo "$OUT/$1.png"; }
night_before="$("$A" shell cmd uimode night | tr -d '\r' | awk '{print $NF}')"
flip_night() { if [ "$("$A" shell cmd uimode night | tr -d '\r' | awk '{print $NF}')" = yes ]; then "$A" shell cmd uimode night no >/dev/null; else "$A" shell cmd uimode night yes >/dev/null; fi; sleep 3; }
trap '"$A" shell cmd uimode night "$night_before" >/dev/null 2>&1 || true; "$A" shell rm -rf /sdcard/test/r38 >/dev/null 2>&1 || true' EXIT
"$A" shell 'rm -rf /sdcard/test/r38; mkdir -p /sdcard/test/r38; for f in a b c; do echo $f > /sdcard/test/r38/$f.txt; done'
bad=0
check() { if [ "$($U has "$2")" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1"; bad=1; fi; }
$U clearlogs
$U goto test/r38
$U longtap =a.txt; sleep 0.8
$U tap =b.txt; sleep 0.8
$U wait "선택 해제 (2)" 5
shot "R38-$TAG-1-two-selected"
flip_night
shot "R38-$TAG-2-after-dark-mode"
check "selection of two survives the dark mode switch" "선택 해제 (2)" yes
for _ in 1 2; do [ "$($U has "선택 해제")" = no ] || { $U back; sleep 0.8; }; done
$U tap "=c.txt 메뉴"; sleep 0.8
$U tap "=이름 바꾸기"; sleep 1
$U settext "typed-name.txt"; sleep 0.6
shot "R38-$TAG-3-typing"
flip_night
shot "R38-$TAG-4-after-dark-mode"
check "rename dialog still open" "=이름 바꾸기" yes
check "typed name still in the field" "=typed-name.txt" yes
$U back; sleep 0.5
[ "$bad" = 0 ] || fail "state lost across the recreation"
pass
