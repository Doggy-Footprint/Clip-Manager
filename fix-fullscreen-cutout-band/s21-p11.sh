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
"$A" shell am force-stop "$PKG"
"$A" shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 2.5
"$A" shell am start -a android.intent.action.VIEW -d "file://$CLIP" -t video/mp4 -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 2
"$A" shell input tap 990 2267; sleep 3
P="$OUT/P11-$TAG-fullscreen.png"
"$A" exec-out screencap -p > "$P"
echo "P11 $TAG fullscreen, mean luma of the top 100 px in 25 px rows: $(python3 -I "$HERE/img.py" rows "$P" 4)"
echo "  status bar $("$A" shell dumpsys window | grep -E 'InsetsSource.*statusBars' | grep -m1 -oE 'visible=(true|false)'), $("$A" shell dumpsys window displays | grep -m1 -oE 'DisplayCutout\{insets=Rect\([^)]*\)')"
echo "  $P"
"$A" shell input keyevent KEYCODE_BACK; sleep 1
