#!/usr/bin/env bash
set -uo pipefail
: "${ANDROID_SERIAL:?set ANDROID_SERIAL to the S21+ serial}"
TAG="$1"
A="$HOME/Library/Android/sdk/platform-tools/adb"
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/out"
mkdir -p "$OUT"
PKG=com.doggy.clip_manager
CLIP=/sdcard/test/fix-video-back-closes/clip_a_60s.mp4
FILES_TAB="101 165"; IMAGES_TAB="101 672"; FIRST_ROW="600 610"
img() { python3 -I "$HERE/img.py" "$@"; }
shot() { "$A" exec-out screencap -p > "$OUT/F4-$TAG-$1.png"; echo "$OUT/F4-$TAG-$1.png"; }
in_app() { "$A" shell dumpsys activity activities | grep -m1 topResumedActivity | grep -q "$PKG" && echo yes || echo no; }
pane() { [ "$(img luma "$1" 206 1300 874 1000)" -gt 200 ] && echo "empty (video closed)" || echo "video still shown"; }
list() { python3 -I -c "import sys; sys.exit(0 if float(sys.argv[1]) < 3 else 1)" "$(img diff "$1" "$2" 206 230 874 900)" && echo "list unchanged" || echo "list changed"; }
tap() { "$A" shell input tap $1; sleep "${2:-1}"; }
launch() {
  "$A" shell am force-stop "$PKG"
  "$A" shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 2.5
  tap "$FILES_TAB"
}
open_clip() {
  "$A" shell am start -a android.intent.action.VIEW -d "file://$CLIP" -t video/mp4 -n "$PKG/.MainActivity" >/dev/null
  sleep 3
}
back() { "$A" shell input keyevent KEYCODE_BACK; sleep 1.5; }
check() {
  local before="$1" name="$2" label="$3" after
  back
  if [ "$(in_app)" = no ]; then echo "F4 $TAG $label: left the app"; shot "$name" >/dev/null; return; fi
  after="$(shot "$name")"
  echo "F4 $TAG $label: in app, $(pane "$after"), $(list "$before" "$after")"
  echo "  $after"
}

launch; tap "$FIRST_ROW" 1.5; open_clip
check "$(shot subfolder-before)" subfolder-after "back in a subfolder with a video open"

launch; tap "$FIRST_ROW" 1.5; open_clip
tap "$IMAGES_TAB" 1.5; tap "$FILES_TAB" 1.5
check "$(shot tab-switch-before)" tab-switch-after "back in a subfolder after a tab switch"

launch; open_clip
check "$(shot root-before)" root-after "back at the root with a video open"
