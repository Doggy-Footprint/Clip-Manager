#!/usr/bin/env bash
set -euo pipefail
export ANDROID_SERIAL=emulator-5554
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
FLOW=R30; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
OUT="${OUT:-/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/shots}"; mkdir -p "$OUT"
shot() { "$A" exec-out screencap -p > "$OUT/$1.png"; echo "$OUT/$1.png"; }
sm() { "$A" shell sm "$@" | tr -d '\r'; }
vol_line() { sm list-volumes public | grep -m1 ' mounted ' || true; }
if [ -z "$(vol_line)" ]; then
  sm set-virtual-disk true >/dev/null
  for i in $(seq 1 20); do d="$(sm list-disks | head -1)"; [ -n "$d" ] && break; sleep 1; done
  [ -n "$d" ] || fail "no virtual disk appeared"
  sm partition "$d" public >/dev/null
  for i in $(seq 1 30); do [ -n "$(vol_line)" ] && break; sleep 1; done
fi
line="$(vol_line)"; VID="$(echo "$line" | awk '{print $1}')"; UUID="$(echo "$line" | awk '{print $3}')"
[ -n "$UUID" ] || fail "no mounted public volume"
cleanup() { sm mount "$VID" >/dev/null 2>&1 || true; sleep 2; "$A" shell rm -rf "/storage/$UUID/0R30Movies" /sdcard/test/r30 >/dev/null 2>&1 || true; }
trap cleanup EXIT
"$A" shell mkdir -p "/storage/$UUID/0R30Movies" /sdcard/test/r30/R30Gone
$U clearlogs
$U goto ""
label="$($U dump | awk -F"'" '{print $2}' | grep -iE "SD card|SD 카드|USB|가상" | head -1)"
[ -n "$label" ] || fail "no storage chip for the volume"
$U tap "=$label"; sleep 1.5
if ! $U wait "=0R30Movies 메뉴" 8 >/dev/null 2>&1; then
  shot "R30-$TAG-0-volume-listing"
  "$A" shell ls -la "/storage/$UUID" || true
  $U dump | awk -F"'" '{print $2}' | grep -v '^$' | head -30
  fail "0R30Movies not listed on the volume"
fi
$U tap "=0R30Movies 메뉴"; sleep 0.8
$U tap "=즐겨찾기에 추가"; sleep 1
$U tap "=내장 저장소"; sleep 1.2
$U open test; sleep 0.8
$U open r30; sleep 0.8
$U tap "=R30Gone 메뉴"; sleep 0.8
$U tap "=즐겨찾기에 추가"; sleep 1
$U goto ""; sleep 1.2
chips_left() { $U swipe 440 204 110 204 400; sleep 0.8; }
expect "=0R30Movies"
chips_left
expect "=R30Gone"
sm unmount "$VID" >/dev/null
if $U wait "0R30Movies 폴더가 없습니다" 10 >/dev/null 2>&1; then unplugged_marked=yes; else unplugged_marked=no; fi
shot "R30-$TAG-1-unplugged"
echo "after unplug, chip marked missing: $unplugged_marked"
"$A" shell rmdir /sdcard/test/r30/R30Gone
chips_left
$U tap "=R30Gone"
if $U wait "=R30Gone 폴더가 없습니다" 4 >/dev/null 2>&1; then told=yes; else told=no; fi
shot "R30-$TAG-2-tapped-vanished"
stayed="$($U has "=Alarms")"
echo "after tapping the vanished folder's chip: stayed at root=$stayed, told=$told"
[ "$unplugged_marked" = yes ] || fail "chip of a folder on the unplugged volume is not marked missing"
[ "$stayed" = yes ] || fail "tapping a vanished bookmark left the current folder"
[ "$told" = yes ] || fail "tapping a vanished bookmark said nothing"
pass
