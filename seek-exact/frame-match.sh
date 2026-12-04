#!/usr/bin/env bash
set -uo pipefail
FLOW=FRAME-MATCH
HARNESS="${HARNESS:?set HARNESS to the flows folder of the AVD harness}"
HERE="$(cd "$(dirname "$0")" && pwd)"
source "$HARNESS/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
for f in seek_gop6s_bf0.mp4 seek_gop6s_bf2.mp4; do
  "$A" push "$HERE/fixtures/$f" /sdcard/test/seek/ >/dev/null
done
for f in ${FILES:-seek_gop6s_bf0.mp4 seek_gop6s_bf2.mp4}; do
  $U goto test/seek >/dev/null
  $U open "$f" >/dev/null; sleep 1.5
  $U ctl =일시정지 >/dev/null; sleep 0.8
  for step in 1 2 3; do
    $U ctl "=5초 앞으로" >/dev/null; sleep 1.5
    pos="$("$A" logcat -d -s ClipPlayer | grep -oE "position_ms=[0-9]+" | tail -1)"
    $U shot "$FLOW-$TAG-${f%.mp4}-$step" >/dev/null
    echo "$f step $step $pos"
  done
done
