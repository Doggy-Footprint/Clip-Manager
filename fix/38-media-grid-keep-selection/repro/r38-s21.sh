#!/usr/bin/env bash
set -uo pipefail
TAG="${1:?tag}"
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/shots"; mkdir -p "$OUT"
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
shot() { "$ADB" exec-out screencap -p > "$OUT/r38-$TAG-$1.png"; }
font_before="$("$ADB" shell settings get system font_scale)"
"$ADB" shell cmd uimode night no >/dev/null
"$ADB" logcat -b crash -c
"$ADB" shell am force-stop com.doggy.clip_manager
"$ADB" shell monkey -p com.doggy.clip_manager -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 2.5
"$ADB" shell input tap 100 333; sleep 2.5
"$ADB" shell input tap 987 151; sleep 0.6
"$ADB" shell input tap 350 380; sleep 0.4
"$ADB" shell input tap 650 380; sleep 0.8
shot 1-selected
"$ADB" shell cmd uimode night yes >/dev/null; sleep 3
shot 2-after-dark-mode
"$ADB" shell cmd uimode night no >/dev/null; sleep 2
"$ADB" shell am force-stop com.doggy.clip_manager
"$ADB" shell monkey -p com.doggy.clip_manager -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 2.5
"$ADB" shell input tap 100 333; sleep 2.5
"$ADB" shell input tap 987 151; sleep 0.6
"$ADB" shell input tap 350 380; sleep 0.4
"$ADB" shell input tap 650 380; sleep 0.8
"$ADB" shell input tap 988 1138; sleep 0.8
"$ADB" shell input tap 805 1293; sleep 1.2
"$ADB" shell input keyevent KEYCODE_MOVE_END
"$ADB" shell input keyevent $(printf 'KEYCODE_DEL %.0s' $(seq 1 12))
"$ADB" shell input text hqa_typed_name; sleep 0.6
shot 3-zip-typed
"$ADB" shell settings put system font_scale 1.1; sleep 3
shot 4-after-font-size
"$ADB" shell settings put system font_scale "$font_before"
"$ADB" shell input keyevent KEYCODE_BACK; sleep 0.3; "$ADB" shell input keyevent KEYCODE_BACK; sleep 0.3; "$ADB" shell input keyevent KEYCODE_BACK
"$ADB" logcat -b crash -d | grep -q FATAL && echo "crash" || echo "no crash"
ffmpeg -hide_banner -loglevel error -y -i "$OUT/r38-$TAG-1-selected.png" -i "$OUT/r38-$TAG-2-after-dark-mode.png" -i "$OUT/r38-$TAG-3-zip-typed.png" -i "$OUT/r38-$TAG-4-after-font-size.png" \
  -filter_complex "[0]scale=360:-1[a];[1]scale=360:-1[b];[2]scale=360:-1[c];[3]scale=360:-1[d];[a][b][c][d]hstack=inputs=4" "$OUT/r38-$TAG-strip.png"
echo "strip: $OUT/r38-$TAG-strip.png"
