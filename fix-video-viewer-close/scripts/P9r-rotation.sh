#!/usr/bin/env bash
set -euo pipefail
H=$HARNESS
S=$SCRATCH/p9
FLOW=P9r; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
"$A" shell mkdir -p /sdcard/test/rot
for f in rot_phone_cw90.mp4 rot_ccw90_like_fixture.mp4 fixture_rot90.mp4; do
  "$A" push "$S/out/$f" /sdcard/test/rot/ >/dev/null
done
"$A" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/test/rot >/dev/null 2>&1 || true
$U clearlogs
bad=0
for f in rot_phone_cw90.mp4 rot_ccw90_like_fixture.mp4 fixture_rot90.mp4; do
  $U goto test/rot
  $U open "$f"; sleep 7
  shot="$($U shot "P9r-$TAG-${f%.mp4}")"
  "$A" logcat -d -s ClipPlayer | grep -E "video geometry|decoder" | tail -2 || true
  if [ "$f" = fixture_rot90.mp4 ]; then
    echo "$shot (testsrc2 content, landscape before rotation: correct display shows horizontal bars)"
  else
    python3 -I "$S/orient.py" "$shot" "${CROP:-780:690:490:110}" || bad=1
  fi
done
[ "$bad" = 0 ] || fail "a rotated video is not upright"
pass
