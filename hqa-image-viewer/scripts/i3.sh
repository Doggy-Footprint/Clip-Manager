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
OUT="$S/shots/i3-$TAG"
mkdir -p "$OUT"
bash "$S/make-i3-fixtures.sh" "$S/fx"
"$ADB" shell mkdir -p /sdcard/test/hqa_i3
for f in animated.gif bars.webp 투명배경.png alpha_ok.png; do "$ADB" push "$S/fx/$f" /sdcard/test/hqa_i3/ >/dev/null; done
"$ADB" shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1 || true
$U reset >/dev/null
$U clearlogs
shoot() { "$ADB" exec-out screencap -p > "$OUT/$1.png"; }
show() {
  $U goto test/hqa_i3 >/dev/null
  $U open "$1" >/dev/null
  sleep 2.5
  shoot "$2-a"
  sleep 0.7
  shoot "$2-b"
}
show animated.gif gif
show bars.webp webp
show 투명배경.png png_device
show alpha_ok.png png_alpha
python3 -I "$S/png_alpha.py" "$S/fx/투명배경.png"
python3 -I "$S/png_alpha.py" "$S/fx/alpha_ok.png"
$U crash
python3 -I "$S/measure.py" i3 "$LEFT" "$TOP" "$BOTTOM" "$OUT"
