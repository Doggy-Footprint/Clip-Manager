#!/usr/bin/env bash
set -uo pipefail
FLOW=LANE
HARNESS=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/flows
HERE="$(cd "$(dirname "$0")" && pwd)"
DEV="$HERE/../dev"
OUTDIR="$HERE/../out"
source "$HARNESS/lib.sh"
SHOTS="$(dirname "$HARNESS")/shots"
A="$HOME/Library/Android/sdk/platform-tools/adb"
ONLY="${ONLY:-ch end tail idle subs}"
mkdir -p "$OUTDIR"
FAILED=()
result() { if [ "$2" = ok ]; then echo "PASS $1: $3"; else echo "FAIL $1: $3"; FAILED+=("$1"); fi; }

push() {
  "$A" shell mkdir -p "/sdcard/test/lane/$1"
  "$A" push "$DEV/$2" "/sdcard/test/lane/$1/" >/dev/null
  "$A" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/test/lane/$1/$2" >/dev/null
}
push ch ch_switch.ts
push end short4.mp4
push tail av_tail.mp4
push tail zz_next.mp4
push idle idle60.mp4
push subs subs.mkv
push rot rot90_sw.mov
push rot rot90_hw.mp4

if [[ " $ONLY " == *" ch "* ]]; then
  $U clearlogs
  $U goto test/lane/ch >/dev/null
  $U open ch_switch.ts >/dev/null; sleep 17
  $U shot "LANE-$TAG-ch" >/dev/null
  "$A" logcat -d -s ClipPlayer | grep "audio stretch" > "$OUTDIR/ch-$TAG.log"
  decoded="$(grep -oE "in_frames=[0-9]+" "$OUTDIR/ch-$TAG.log" | cut -d= -f2 | paste -sd+ - | bc)"
  seconds="$(echo "scale=1; ${decoded:-0} / 48000" | bc)"
  windows="$(grep -c . "$OUTDIR/ch-$TAG.log")"
  if ! $U crash >/dev/null; then result channel-switch bad "crashed"
  elif [ "$windows" -ge 2 ]; then result channel-switch ok "${seconds}s of the 15s sound reached the writer in $windows 5 s windows, no crash"
  else result channel-switch bad "only ${seconds}s of the 15s sound reached the writer; the 10 s stereo part after 5 s never did"; fi
fi

if [[ " $ONLY " == *" end "* ]]; then
  $U clearlogs
  $U goto test/lane/end >/dev/null
  $U open short4.mp4 >/dev/null; sleep 8
  $U shot "LANE-$TAG-end-ended" >/dev/null
  "$A" shell input keyevent KEYCODE_HOME; sleep 2
  $U resume >/dev/null; sleep 2.5
  $U shot "LANE-$TAG-end-back" >/dev/null
  le="$(pane_luma "$SHOTS/LANE-$TAG-end-ended.png")"; lb="$(pane_luma "$SHOTS/LANE-$TAG-end-back.png")"
  "$A" logcat -d -s ClipPlayer | grep -E "surface set|seek request" > "$OUTDIR/end-$TAG.log"
  waits="$(grep -oE "wait_ms=[0-9.]+" "$OUTDIR/end-$TAG.log" | tr '\n' ' ')"
  restores="$(grep -c "seek request" "$OUTDIR/end-$TAG.log")"
  detail="pane luma ended=$le back=$lb; surface waits: ${waits:-none logged}; seek requests=$restores"
  [ "$lb" -gt 40 ] && result ended-home-back ok "$detail" || result ended-home-back bad "$detail"
fi

if [[ " $ONLY " == *" tail "* ]]; then
  $U clearlogs
  $U goto test/lane/tail >/dev/null
  $U open av_tail.mp4 >/dev/null; sleep 20
  labels=""
  for _ in 1 2 3 4; do
    show_controls
    labels="$($U dump | grep -oE "'([0-9]+:[0-9]{2}|재생|일시정지)'" | tr -d "'" | tr '\n' ' ')"
    [ -n "$labels" ] && break
    sleep 1
  done
  $U shot "LANE-$TAG-tail" >/dev/null
  if [[ " $labels " == *" 0:06 "* ]]; then result audio-tail-ends ok "moved on to zz_next.mp4 (labels: $labels)"
  else result audio-tail-ends bad "still on av_tail.mp4 (labels: $labels)"; fi
fi

if [[ " $ONLY " == *" idle "* ]]; then
  $U goto test/lane/idle >/dev/null; sleep 3
  echo "idle baseline, no video opened:"; bash "$HERE/threads.sh" 30 | tee "$OUTDIR/idle-baseline-$TAG.txt"
  $U open idle60.mp4 >/dev/null; sleep 3
  for _ in 1 2 3; do
    [ "$($U has =재생)" = yes ] && break
    "$A" shell input tap 870 400; sleep 0.6
    [ "$($U has =일시정지)" = yes ] && $U ctl =일시정지 >/dev/null; sleep 0.6
  done
  [ "$($U has =재생)" = yes ] || { echo "FAIL could not pause"; FAILED+=(pause); }
  sleep 3
  echo "idle paused:"; bash "$HERE/threads.sh" 30 | tee "$OUTDIR/idle-paused-$TAG.txt"
  $U goto test/lane/end >/dev/null
  $U open short4.mp4 >/dev/null; sleep 9
  echo "idle ended:"; bash "$HERE/threads.sh" 30 | tee "$OUTDIR/idle-ended-$TAG.txt"
  $U back >/dev/null; sleep 3
  echo "idle after closing the viewer:"; bash "$HERE/threads.sh" 30 | tee "$OUTDIR/idle-closed-$TAG.txt"
fi

if [[ " $ONLY " == *" subs "* ]]; then
  $U clearlogs
  $U goto test/lane/subs >/dev/null
  $U open subs.mkv >/dev/null; sleep 1.5
  $U shot "LANE-$TAG-subs" >/dev/null
  "$A" logcat -d -s ClipPlayer | grep "track stream" | sed 's/.*ClipPlayer: //' | tee "$OUTDIR/subs-$TAG.log"
  shown="$($U dump | grep -oE "'(ENGLISH|KOREAN|SIGNS)'" | head -1)"
  echo "INFO subtitle on screen at 1.5 s: ${shown:-none}"
fi

if [[ " $ONLY " == *" rot "* ]]; then
  for f in rot90_hw.mp4 rot90_sw.mov; do
    $U clearlogs
    $U goto test/lane/rot >/dev/null
    $U open "$f" >/dev/null; sleep 2.5
    "$A" shell input tap 870 400; sleep 0.3
    $U ctl =일시정지 >/dev/null 2>&1; sleep 1
    $U shot "LANE-$TAG-rot-${f%%.*}" >/dev/null
    echo "== $f"
    "$A" logcat -d -s ClipPlayer | grep -E "video geometry|decoder=" | sed 's/.*ClipPlayer: //' | cut -c1-110 | head -3
  done
fi

$U crash >/dev/null || FAILED+=("crash-or-anr")
if [ "${#FAILED[@]}" -gt 0 ]; then echo "FAIL $FLOW: ${FAILED[*]}"; exit 1; fi
echo "PASS $FLOW"
