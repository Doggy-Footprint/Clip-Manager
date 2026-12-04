#!/usr/bin/env bash
set -uo pipefail
export ANDROID_SERIAL=emulator-5554
TAG="${1:-run}"
OUT=/private/tmp/claude-501/s/711121420236/scratchpad/hqa/shots
mkdir -p "$OUT"
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
A="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.doggy.clip_manager
DIR=/sdcard/test/p31
fails=0
check() {
  local name="$1"
  shift
  if "$@"; then echo "PASS $name"; else echo "FAIL $name"; fails=$((fails + 1)); fi
}

"$A" shell "rm -rf $DIR; mkdir -p $DIR/inner && echo staged > $DIR/inner/keep.txt"
$U reset >/dev/null
$U clearlogs >/dev/null
$U goto test/p31/inner >/dev/null
$U longtap "=keep.txt" >/dev/null
sleep 0.8
$U tap "=복사" >/dev/null
sleep 0.8
check "paste bar shows after staging" [ "$($U has "=붙여넣기")" = yes ]
"$A" shell input keyevent KEYCODE_HOME
sleep 1.5
"$A" shell am kill $PKG
sleep 1
pid="$("$A" shell pidof $PKG | tr -d '\r')"
check "process is gone after am kill (pid='${pid}')" [ -z "$pid" ]
$U resume >/dev/null
sleep 2.5
"$A" exec-out screencap -p > "$OUT/P31-$TAG-after-death.png"
check "paste bar is back after process death" [ "$($U has "=붙여넣기")" = yes ]
if $U crash >/dev/null; then echo "PASS no crash or new ANR"; else echo "FAIL crash or new ANR"; fails=$((fails + 1)); fi
"$A" shell rm -rf $DIR
echo "fails=$fails"
exit $fails
