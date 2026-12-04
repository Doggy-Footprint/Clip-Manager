#!/usr/bin/env bash
set -uo pipefail
S=/private/tmp/claude-501/s/711121420236/scratchpad/hqa
L=/Users/hwansu/orca/workspaces/clip-manager/HQA-fix/.wt/hqa-fix/s21.sh
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
A="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.doggy.clip_manager
BRANCH=fix-26-selection-scale
DIR=/sdcard/test/$BRANCH/sel3000
OUT=$S/shots
TAPS=12
SER="$($L acquire fix/26-selection-scale)"
[ -n "$SER" ] || { echo "no S21 serial"; $L release; exit 2; }
case "$SER" in 192.168.0.38:*) ;; *) echo "unexpected serial $SER"; $L release; exit 2 ;; esac
export ANDROID_SERIAL="$SER"
trap '"$A" -s "$SER" shell rm -rf /sdcard/test/$BRANCH; $L release' EXIT
echo "device: $("$A" -s "$SER" shell getprop ro.product.model | tr -d '\r') serial $SER"
"$A" -s "$SER" shell "mkdir -p $DIR; cd $DIR; i=1; while [ \$i -le 3000 ]; do echo \$i > f\$(printf %04d \$i).txt; i=\$((i + 1)); done"
echo "files: $("$A" -s "$SER" shell "ls $DIR | wc -l" | tr -d ' \r')"
run() {
  local tag="$1" apk="$2"
  echo "=== $tag: $(basename "$apk")"
  result="$("$A" -s "$SER" install -r "$apk" 2>&1 | tail -1)"
  echo "$result"
  [ "$result" = "Success" ] || { echo "install failed, skip $tag"; return; }
  $U launch >/dev/null
  $U tap "=파일" >/dev/null
  sleep 0.6
  $U tap "=내장 저장소" >/dev/null
  sleep 1
  for _ in 1 2 3 4; do "$A" -s "$SER" shell input swipe 640 1150 640 450 400; sleep 0.5; done
  $U tap "=test" >/dev/null || { echo "test folder not found"; return; }
  sleep 1
  $U tap "=$BRANCH" >/dev/null
  sleep 1
  $U tap "=sel3000" >/dev/null
  sleep 2
  $U tap "=선택" >/dev/null
  sleep 1
  $U tap "=전체 선택" >/dev/null
  sleep 3
  "$A" -s "$SER" exec-out screencap -p > "$OUT/s21-sel3000-$tag-all.png"
  rows="$($U dump | grep -E "'f0[0-9]{3}\.txt'" | head -4)"
  ys="$(echo "$rows" | sed -E 's/.*\[([0-9]+), ([0-9]+), ([0-9]+), ([0-9]+)\].*/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2) "," int(($2+$4)/2)}')"
  "$A" -s "$SER" shell dumpsys gfxinfo $PKG reset >/dev/null
  for i in $(seq 1 "$TAPS"); do
    xy="$(echo "$ys" | sed -n "$(( (i - 1) % 4 + 1 ))p")"
    "$A" -s "$SER" shell input tap "${xy%,*}" "${xy#*,}"
    sleep 0.8
  done
  "$A" -s "$SER" exec-out screencap -p > "$OUT/s21-sel3000-$tag-toggled.png"
  "$A" -s "$SER" shell dumpsys gfxinfo $PKG | grep -E "Total frames rendered|Janky frames|percentile|Number Slow UI thread" | grep -v gpu | tr -d '\r'
  "$A" -s "$SER" shell dumpsys gfxinfo $PKG framestats | tr -d '\r' | awk -F, '/^Flags,/ { for (i = 1; i <= NF; i++) { if ($i == "IntendedVsync") s = i; if ($i == "FrameCompleted") e = i }; next } s && /^0,/ { d = ($e - $s) / 1000000; if (d > 0 && d < 10000) print d }' | sort -n | tail -5 | tr '\n' ' '
  echo "<- slowest frames ms"
  $U crash >/dev/null && echo "no crash or new ANR" || echo "CRASH or ANR"
  "$A" -s "$SER" shell input keyevent KEYCODE_BACK
}
$U clearlogs >/dev/null
run master "$S/master.apk"
run stack "$S/stack.apk"
