#!/usr/bin/env bash
set -uo pipefail
export ANDROID_SERIAL=emulator-5554
TAG="${1:-run}"
TAPS="${2:-12}"
OUT=/private/tmp/claude-501/s/711121420236/scratchpad/hqa/shots
mkdir -p "$OUT"
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
A="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.doggy.clip_manager
DIR=/sdcard/test/sel3000

"$A" devices | grep -q '^emulator-5554' || { echo "no emulator-5554"; exit 2; }
if [ "$("$A" shell "ls $DIR 2>/dev/null | wc -l" | tr -d ' \r')" != 3000 ]; then
  "$A" shell "rm -rf $DIR; mkdir -p $DIR; cd $DIR; i=1; while [ \$i -le 3000 ]; do echo \$i > f\$(printf %04d \$i).txt; i=\$((i + 1)); done"
fi
echo "files: $("$A" shell "ls $DIR | wc -l" | tr -d ' \r')"
$U reset >/dev/null
$U clearlogs >/dev/null
$U goto test >/dev/null
$U open sel3000 >/dev/null
sleep 2
$U tap "=선택" >/dev/null
sleep 1
$U tap "=전체 선택" >/dev/null
sleep 3
"$A" exec-out screencap -p > "$OUT/sel3000-$TAG-all.png"
rows="$($U dump | grep -E "'f0[0-9]{3}\.txt'" | head -6)"
echo "$rows"
ys="$(echo "$rows" | sed -E 's/.*\[([0-9]+), ([0-9]+), ([0-9]+), ([0-9]+)\].*/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2) "," int(($2+$4)/2)}')"
"$A" shell dumpsys gfxinfo $PKG reset >/dev/null
for i in $(seq 1 "$TAPS"); do
  xy="$(echo "$ys" | sed -n "$(( (i - 1) % 4 + 1 ))p")"
  "$A" shell input tap "${xy%,*}" "${xy#*,}"
  sleep 0.8
done
"$A" exec-out screencap -p > "$OUT/sel3000-$TAG-toggled.png"
"$A" shell dumpsys gfxinfo $PKG | grep -E "Total frames rendered|Janky frames|percentile|Number Slow UI thread|Number Frame deadline missed" | tr -d '\r'
"$A" shell dumpsys gfxinfo $PKG framestats | tr -d '\r' | awk -F, '/^Flags,/ { for (i = 1; i <= NF; i++) { if ($i == "IntendedVsync") s = i; if ($i == "FrameCompleted") e = i }; next } s && /^0,/ { d = ($e - $s) / 1000000; if (d > 0 && d < 10000) print d }' | sort -n | tail -5 | tr '\n' ' '
echo "<- slowest frames ms (vsync to frame completed)"
if $U crash >/dev/null; then echo "no crash or new ANR"; else echo "crash or new ANR"; fi
