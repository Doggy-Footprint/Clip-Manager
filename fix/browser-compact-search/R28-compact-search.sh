#!/usr/bin/env bash
set -euo pipefail
export ANDROID_SERIAL=emulator-5554
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
FLOW=R28; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
OUT="${OUT:-/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/shots}"; mkdir -p "$OUT"
shot() { "$A" exec-out screencap -p > "$OUT/$1.png"; echo "$OUT/$1.png"; }
restore() { "$A" shell wm size reset >/dev/null 2>&1 || true; "$A" shell rm -rf /sdcard/test/r28 >/dev/null 2>&1 || true; }
trap restore EXIT
"$A" shell 'rm -rf /sdcard/test/r28; mkdir -p /sdcard/test/r28/inner; echo a > /sdcard/test/r28/alpha.txt; echo b > /sdcard/test/r28/beta.txt; echo c > /sdcard/test/r28/inner/alpha2.txt'
density="$("$A" shell wm density | grep -oE '[0-9]+' | tail -1)"
read -r w h <<<"$("$A" shell wm size | grep -oE '[0-9]+x[0-9]+' | head -1 | tr x ' ')"
long=$(( w > h ? w : h ))
thin=$(( 400 * density / 160 ))
echo "density=$density physical=${w}x${h} thin height=${thin}px"
$U clearlogs
$U goto test/r28
$U tap =검색; sleep 0.8
$U text alpha; sleep 2.5; $U key KEYCODE_ENTER; sleep 0.6
expect "=alpha2.txt"
shot "R28-$TAG-1-wide-search"
"$A" shell wm size "${long}x${thin}"; sleep 2.5
shot "R28-$TAG-2-thin"
thin_field="$($U has "=검색 닫기")"
thin_result="$($U has "=alpha2.txt")"
echo "thin: search field shown=$thin_field, nested result shown=$thin_result"
$U back; sleep 1.2
shot "R28-$TAG-3-thin-after-back"
thin_folder="$($U has "=beta.txt")"
echo "thin after Back: still in r28=$thin_folder"
"$A" shell wm size reset; sleep 2.5
shot "R28-$TAG-4-wide-again"
revived="$($U has "=검색 닫기")"
in_r28="$($U has "=beta.txt")"
echo "wide again: search revived=$revived, still in r28=$in_r28"
[ "$thin_field" = yes ] || fail "the search field vanished on the thin side"
[ "$thin_result" = yes ] || fail "the search results vanished on the thin side"
[ "$thin_folder" = yes ] || fail "Back on the thin side left the folder instead of closing the search"
[ "$revived" = no ] || fail "the closed search came back when the side widened"
[ "$in_r28" = yes ] || fail "the side widened in another folder"
pass
