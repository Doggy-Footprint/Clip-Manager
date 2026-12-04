#!/usr/bin/env bash
set -uo pipefail
TAG="${1:?tag}"
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/shots"; mkdir -p "$OUT"
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
CROP="${HQA_CROP:?grid crop w:h:x:y}"
RUNS="${HQA_RUNS:-5}"
stale=0
for run in $(seq 1 "$RUNS"); do
  "$ADB" shell am force-stop com.doggy.clip_manager
  "$ADB" shell monkey -p com.doggy.clip_manager -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 2.5
  if [ -n "${HQA_TAP_VIDEO:-}" ]; then "$ADB" shell input tap $HQA_TAP_VIDEO; else $U tap =동영상 >/dev/null; fi; sleep 3
  "$ADB" shell rm -f /sdcard/hqa35.mp4
  "$ADB" shell screenrecord --time-limit 4 /sdcard/hqa35.mp4 &
  REC=$!
  sleep 1.2
  if [ -n "${HQA_TAP_IMAGE:-}" ]; then "$ADB" shell input tap $HQA_TAP_IMAGE; else $U tap =이미지 >/dev/null; fi
  wait $REC
  "$ADB" pull /sdcard/hqa35.mp4 "$OUT/r35-$TAG-$run.mp4" >/dev/null
  result="$(python3 -I "$HERE/frames35.py" "$OUT/r35-$TAG-$run.mp4" "$CROP")"
  echo "run $run: $(echo "$result" | sed -n 2p) $(echo "$result" | tail -1)"
  echo "$result" | tail -1 | grep -q STALE && stale=$((stale + 1))
done
"$ADB" shell rm -f /sdcard/hqa35.mp4
"$ADB" logcat -b crash -d | grep -q FATAL && { echo "FAIL r35: crash"; exit 1; }
if [ "$stale" -gt 0 ]; then echo "FAIL r35: the Videos list showed under the Images tab in $stale of $RUNS switches"; exit 1; fi
echo "PASS r35: no switch showed the previous tab's list ($RUNS runs)"
