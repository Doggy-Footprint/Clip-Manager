#!/usr/bin/env bash
set -uo pipefail
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
U="$H/bin/ui"
A="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.doggy.clip_manager
ticks() {
  local pid; pid="$("$A" shell pidof "$PKG" | tr -d '\r')"
  "$A" shell cat "/proc/$pid/task/$pid/stat" | tr -d '\r' | awk '{print $14 + $15}'
}
$U reset >/dev/null
$U goto test/audio_long >/dev/null
$U open long_tone_90s.mp3 >/dev/null; sleep 3
t0="$(ticks)"; sleep 30; t1="$(ticks)"
echo "$1: main thread cpu over 30 s of playback: $(( t1 - t0 )) ticks (100 per s)"
$U tap =뒤로 >/dev/null
