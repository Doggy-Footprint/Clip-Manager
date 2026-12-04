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
FILES_TAB="101 165"; FIRST_ROW="600 610"; PANE="643 1787"; ARROW="296 1306"; FULLSCREEN="990 2267"
img() { python3 -I "$HERE/img.py" "$@"; }
shot() { "$A" exec-out screencap -p > "$OUT/F4m-$TAG-$1.png"; echo "$OUT/F4m-$TAG-$1.png"; }
in_app() { "$A" shell dumpsys activity activities | grep -m1 topResumedActivity | grep -q "$PKG" && echo yes || echo no; }
pane() { [ "$(img luma "$1" 206 1300 874 1000)" -gt 200 ] && echo "video closed" || echo "video shown"; }
list() { python3 -I -c "import sys; sys.exit(0 if float(sys.argv[1]) < 3 else 1)" "$(img diff "$1" "$2" 206 230 874 900)" && echo "list unchanged" || echo "list changed"; }
bar() { "$A" shell dumpsys window | grep -E 'InsetsSource.*statusBars' | grep -m1 -oE 'visible=(true|false)'; }
tap() { "$A" shell input tap $1; sleep "${2:-1}"; }
back() { "$A" shell input keyevent KEYCODE_BACK; sleep 1.5; }
launch() {
  "$A" shell am force-stop "$PKG"
  "$A" shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 2.5
  tap "$FILES_TAB"
}
open_clip() { "$A" shell am start -a android.intent.action.VIEW -d "file://$CLIP" -t video/mp4 -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep "${1:-3}"; }

launch; tap "$FIRST_ROW" 1.5
open_clip 9
back
p="$(shot closed)"; echo "reopen: back after 9 s of playback -> $(pane "$p")"
"$A" logcat -c
open_clip 2
a="$(shot reopened-a)"; sleep 1; b="$(shot reopened-b)"
echo "reopen: $("$A" logcat -d -s ClipPlayer | grep -m1 -oE 'seek request generation=[0-9]+ positionMs=[0-9]+' || echo 'no resume seek'), video area changed by $(img diff "$a" "$b" 206 1550 874 450) luma over 1 s"

sleep 5; tap "$PANE" 1.2
before="$(shot arrow-before)"
echo "arrow: controls shown before the tap: $([ "$(img luma "$before" 250 1260 100 90)" -gt 5 ] && echo yes || echo no)"
tap "$ARROW" 1.5
after="$(shot arrow-after)"
echo "arrow: $(pane "$after"), in app $(in_app)"
back
up="$(shot second-back)"
echo "second back after closing: in app $(in_app), $(list "$after" "$up")"

launch; tap "$FIRST_ROW" 1.5
open_clip 2
tap "$FULLSCREEN" 2
echo "fullscreen: status bar $(bar)"
back
f1="$(shot fullscreen-back1)"
echo "fullscreen back 1: status bar $(bar), $(pane "$f1")"
back
f2="$(shot fullscreen-back2)"
echo "fullscreen back 2: $(pane "$f2"), in app $(in_app)"
