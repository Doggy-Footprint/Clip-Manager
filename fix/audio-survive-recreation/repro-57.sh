#!/usr/bin/env bash
set -uo pipefail
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
U="$H/bin/ui"
A="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.doggy.clip_manager
TAG="${1:-run}"
SHOTS="$(dirname "$0")/shots"
mkdir -p "$SHOTS"
shot() { $U shot "57-$TAG-$1" >/dev/null; cp "$H/shots/57-$TAG-$1.png" "$SHOTS/"; }
elapsed() { $U dump | grep -oE "'[0-9]:[0-9]{2}'" | head -1 | tr -d "'" | awk -F: '{print $1*60+$2}'; }
speed() { $U dump | grep -oE "'[0-9.]+x'" | head -1 | tr -d "'"; }
playing() { [ "$($U has =일시정지)" = yes ] && echo playing || echo paused; }
state() { echo "title=$($U has "Long Tone" | sed 's/yes/Long Tone/;s/no/-/') elapsed=$(elapsed)s speed=$(speed) $(playing)"; }
restore() { "$A" shell cmd uimode night no >/dev/null; }
trap restore EXIT
rc=0
"$A" shell cmd uimode night no >/dev/null
$U reset >/dev/null
$U clearlogs
$U goto test/audio_long >/dev/null
$U open long_tone_90s.mp3 >/dev/null; sleep 1.5
$U tap "=재생 속도" >/dev/null; sleep 0.6
$U tap "=1.5x" >/dev/null; sleep 8
before="$(elapsed)"
echo "before dark mode: $(state)"
"$A" shell cmd uimode night yes >/dev/null; sleep 3
after="$(elapsed)"; sp="$(speed)"; pl="$(playing)"
echo "after dark mode:  $(state)"
shot dark
if [ -z "$after" ] || [ "$after" -lt "$before" ] || [ "$sp" != "1.5x" ] || [ "$pl" != playing ]; then
  echo "FAIL dark mode: ${before}s at 1.5x playing -> ${after:-none}s at ${sp:-none} $pl"; rc=1
else
  echo "PASS dark mode: ${before}s -> ${after}s, still 1.5x and playing"
fi
"$A" shell cmd uimode night no >/dev/null; sleep 3

$U tap "=재생 속도" >/dev/null; sleep 0.6
$U tap "=1.25x" >/dev/null; sleep 6
$U tap "=일시정지" >/dev/null; sleep 1
paused_at="$(elapsed)"; sp0="$(speed)"
echo "paused before process death: $(state)"
"$A" shell input keyevent KEYCODE_HOME; sleep 2
"$A" shell am kill "$PKG"; sleep 1
pid="$("$A" shell pidof "$PKG" | tr -d '\r')"
[ -n "$pid" ] && "$A" shell run-as "$PKG" kill -9 "$pid"; sleep 2
pid="$("$A" shell pidof "$PKG" | tr -d '\r')"
echo "process after kill: ${pid:-gone}"
[ -z "$pid" ] || { echo "FAIL setup: process survived the kill"; rc=1; }
$U resume; sleep 3
back="$(elapsed)"; sp="$(speed)"; pl="$(playing)"
echo "after process death: $(state)"
shot process-death
if [ -z "$back" ] || [ "$back" -lt "$paused_at" ] || [ "$sp" != "$sp0" ] || [ "$pl" != paused ]; then
  echo "FAIL process death: paused at ${paused_at}s ${sp0} -> ${back:-none}s at ${sp:-none} $pl"; rc=1
else
  echo "PASS process death: paused at ${paused_at}s ${sp0} -> ${back}s ${sp} $pl"
fi
$U tap =뒤로 >/dev/null; sleep 1
$U crash || rc=1
exit $rc
