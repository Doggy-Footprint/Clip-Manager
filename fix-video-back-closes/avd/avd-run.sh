#!/usr/bin/env bash
set -uo pipefail
V=/private/tmp/claude-501/s/711121420236/scratchpad/vv2
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/heavy.sh
A="$HOME/Library/Android/sdk/platform-tools/adb"
export ANDROID_SERIAL=emulator-5554
"$H" avd-begin
trap '"$H" avd-end' EXIT
"$A" wait-for-device
echo "avd: started $(date +%T)"

crashes() {
  echo "crash buffer:"; "$A" logcat -b crash -d | tail -20
  echo "anr traces:"; "$A" shell ls /data/anr 2>&1 | tail -5
}

"$A" logcat -b crash -c
echo "=== master F4v"
FLOWS=" " bash "$V/avd/avd-check.sh" master "$V/../seek/app-debug-master-a95ac36.apk" F4v-back-closes-video F4r-reopen-plays

"$A" logcat -b crash -c
echo "=== combo3 (video-viewer stack + cutout band)"
FLOWS="P6 G1 G5 P3 P14 R4 R5 P0a P1 P2 B2d G4s G4v X10" bash "$V/avd/avd-check.sh" combo3 "$V/apk-combo3.apk" F4v-back-closes-video F4r-reopen-plays
crashes

"$A" logcat -b crash -c
echo "=== r1 after (play near end)"
FLOWS="P1 P2 P3 P4 P14 P8" bash "$V/avd/avd-check.sh" r1after "$V/apk-r1-after.apk"
crashes
echo "avd: done $(date +%T)"
echo "=== combo3 X10 rerun"
FLOWS="X10 X10" bash "$V/avd/avd-check.sh" combo3x "$V/apk-combo3.apk"
echo "avd: x10 done $(date +%T)"
