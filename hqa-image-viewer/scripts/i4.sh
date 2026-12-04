#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_SERIAL:?export ANDROID_SERIAL=emulator-5554}"
S="$(cd "$(dirname "$0")" && pwd)"
U=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/bin/ui
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
TAG="${1:-run}"
LEFT="${LEFT:-460}"
TOP="${TOP:-92}"
BOTTOM="${BOTTOM:-40}"
OUT="$S/shots/i4-$TAG"
FILE=/sdcard/test/hqa_i4/exif_rotate90.jpg
mkdir -p "$OUT"
bash "$S/make-i3-fixtures.sh" "$S/fx"
"$ADB" shell mkdir -p /sdcard/test/hqa_i4
"$ADB" push "$S/fx/exif_rotate90.jpg" "$FILE" >/dev/null
"$ADB" shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1 || true
before="$("$ADB" shell md5sum "$FILE" | cut -d' ' -f1)"
$U reset >/dev/null
$U clearlogs
$U goto test/hqa_i4 >/dev/null
$U open exif_rotate90.jpg >/dev/null
sleep 2.5
for turns in 0 1 2 3 4; do
  "$ADB" exec-out screencap -p > "$OUT/turns$turns.png"
  shape="$(python3 -I "$S/measure.py" shape "$LEFT" "$TOP" "$BOTTOM" "$OUT/turns$turns.png" | grep -oE 'content_box=.*')"
  $U tap =정보 >/dev/null
  sleep 1.5
  "$ADB" exec-out screencap -p > "$OUT/turns$turns-info.png"
  info="$($U dump | grep -oE "'[0-9]+°[^']*'" | head -1)"
  $U tap =닫기 >/dev/null
  sleep 0.6
  echo "rotate pressed $turns times: view $shape, info 방향 $info"
  [ "$turns" -lt 4 ] && { $U tap =회전 >/dev/null; sleep 1.2; }
done
after="$("$ADB" shell md5sum "$FILE" | cut -d' ' -f1)"
echo "file md5 before $before after $after $([ "$before" = "$after" ] && echo unchanged || echo CHANGED)"
$U crash
