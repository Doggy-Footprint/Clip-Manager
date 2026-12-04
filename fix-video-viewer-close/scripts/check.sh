#!/usr/bin/env bash
set -uo pipefail
: "${ANDROID_SERIAL:?set ANDROID_SERIAL to the S21+ serial}"
TAG="$1"; shift
H=$HARNESS
S=$SCRATCH
U="$H/bin/ui"
A="$HOME/Library/Android/sdk/platform-tools/adb"
DIR=fix-video-viewer-close
SHOTS="$S/s21/shots"
mkdir -p "$SHOTS"
EMPTY="=재생할 동영상을 선택하세요"
shot() { "$A" exec-out screencap -p > "$SHOTS/$1.png"; echo "$SHOTS/$1.png"; }
bar() { "$A" shell dumpsys window | grep -E "InsetsSource.*type=$1" | grep -m1 -oE "visible=(true|false)" || true; }
keep_on() {
  local fl; fl="$("$A" shell dumpsys window windows | grep -A14 "com.doggy.clip_manager/com.doggy.clip_manager.MainActivity" | grep -m1 -oE " fl=[^ ]+" | cut -d= -f2)"
  if echo "$fl" | grep -q KEEP_SCREEN_ON; then echo yes; elif [ -n "$fl" ] && [ $(( 0x$fl & 0x80 )) -ne 0 ] 2>/dev/null; then echo yes; else echo "no($fl)"; fi
}
tap_control() {
  for _ in 1 2 3 4; do
    if [ "$($U has "=$1")" = yes ]; then $U tap "=$1" >/dev/null; return 0; fi
    pane_tap; sleep 1.2
  done
  echo "control not found: $1" >&2; return 1
}
in_app() { "$A" shell dumpsys activity activities | grep -m1 -E "topResumedActivity" | grep -q com.doggy.clip_manager && echo yes || echo no; }
pane_tap() { "$A" shell input tap 540 1850; }
pane_controls_shown() {
  "$A" exec-out screencap -p > "$SHOTS/.probe.png"
  [ "$(python3 -I "$S/s21/bright.py" "$SHOTS/.probe.png" 206 2200 1080 2330)" -gt 1000 ]
}
enter_fullscreen() {
  pane_controls_shown || { pane_tap; sleep 0.8; }
  "$A" shell input tap 986 2267
}
find_tap() {
  for _ in $(seq 1 25); do
    if [ "$($U has "=$1")" = yes ]; then $U tap "=$1" >/dev/null; sleep 1; return 0; fi
    "$A" shell input swipe 600 1150 600 500 250; sleep 0.8
  done
  for _ in $(seq 1 25); do
    if [ "$($U has "=$1")" = yes ]; then $U tap "=$1" >/dev/null; sleep 1; return 0; fi
    "$A" shell input swipe 600 500 600 1150 250; sleep 0.8
  done
  echo "not found: $1" >&2; return 1
}
open_video() {
  "$A" shell am force-stop com.doggy.clip_manager
  "$A" shell monkey -p com.doggy.clip_manager -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 2.5
  $U tap =파일 >/dev/null; sleep 0.8
  $U tap "=내장 저장소" >/dev/null; sleep 1
  find_tap test && find_tap "$DIR" && find_tap "$1"
}
p11() {
  local idle="${IDLE:-12}"
  open_video a_long_90s.mp4; sleep 1.5
  tap_control 전체화면
  sleep "$idle"
  local p; p="$(shot "P11-$TAG-${idle}s")"
  echo "P11 $TAG after ${idle}s untouched in fullscreen: statusBars $(bar statusBars), navigationBars $(bar navigationBars), keep screen on $(keep_on), player controls shown $($U has =축소화면)"
  echo "  $p"
  $U back; sleep 1
}
f4() {
  open_video a_long_90s.mp4; sleep 2
  $U back; sleep 1.5
  echo "F4 $TAG back with a video open: in app $(in_app), video closed $($U has "$EMPTY")"
  echo "  $(shot "F4-$TAG-after-back")"
  if [ "$(in_app)" = yes ]; then
    open_video a_long_90s.mp4; sleep 2
    $U tap =이미지 >/dev/null; sleep 1.5
    $U tap =파일 >/dev/null; sleep 1.5
    $U back; sleep 1.5
    echo "F4 $TAG back after a tab switch: in app $(in_app), video closed $($U has "$EMPTY")"
    echo "  $(shot "F4-$TAG-after-tab-back")"
  fi
}
p9() {
  for f in rot_phone_cw90.mp4 rot_ccw90_like_fixture.mp4 fixture_rot90.mp4; do
    open_video "$f"; sleep 7
    local p; p="$(shot "P9-$TAG-${f%.mp4}")"
    "$A" logcat -d -s ClipPlayer | grep -E "geometry|decoder|fallback|MediaCodec" | tail -3
    python3 -I "$S/p9/orient.py" "$p" "${CROP:-1080:1000:0:1300}"
  done
}
p11long() {
  open_video a_long_90s.mp4; sleep 1.5
  enter_fullscreen
  local start=$SECONDS
  for t in 8 30 65; do
    while [ $((SECONDS - start)) -lt $t ]; do sleep 0.5; done
    local p; p="$(shot "P11long-$TAG-${t}s")"
    echo "P11 $TAG ${t}s untouched in fullscreen: statusBars $(bar statusBars), navigationBars $(bar navigationBars), keep screen on $(keep_on), $(python3 -I "$S/s21/controls.py" "$p")"
  done
  "$A" shell input keyevent KEYCODE_BACK; sleep 1
}
p11paused() {
  open_video a_long_90s.mp4; sleep 1.5
  enter_fullscreen; sleep 1
  "$A" exec-out screencap -p > "$SHOTS/.probe.png"
  [ "$(python3 -I "$S/s21/bright.py" "$SHOTS/.probe.png" 0 2250 1080 2370)" -gt 1000 ] || { "$A" shell input tap 540 1200; sleep 0.8; }
  "$A" shell input tap 345 2310
  local start=$SECONDS
  for t in 10 30; do
    while [ $((SECONDS - start)) -lt $t ]; do sleep 0.5; done
    local p; p="$(shot "P11paused-$TAG-${t}s")"
    echo "P11 $TAG paused ${t}s untouched in fullscreen: statusBars $(bar statusBars), navigationBars $(bar navigationBars), keep screen on $(keep_on), $(python3 -I "$S/s21/controls.py" "$p")"
  done
  "$A" shell input keyevent KEYCODE_BACK; sleep 1
}
for step in "$@"; do "$step"; done
