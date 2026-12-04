#!/usr/bin/env bash
set -euo pipefail
export ANDROID_SERIAL=emulator-5554
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
FLOW=R31; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.doggy.clip_manager
OUT="${OUT:-/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/shots}"; mkdir -p "$OUT"
FIX=/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/fixtures
shot() { "$A" exec-out screencap -p > "$OUT/$1.png"; echo "$OUT/$1.png"; }
die_in_background() {
  "$A" shell input keyevent KEYCODE_HOME; sleep 2
  "$A" shell am kill "$PKG"; sleep 1
  if [ -n "$("$A" shell pidof "$PKG" | tr -d '\r')" ]; then fail "process survived am kill"; fi
  echo "process killed in the background"
  $U resume; sleep 2
}
trap '"$A" shell rm -rf /sdcard/test/r31 >/dev/null 2>&1 || true' EXIT
mkdir -p "$FIX"
python3 -I - "$FIX/pack.zip" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1], "w") as z:
    z.writestr("docs/", "")
    z.writestr("docs/inner/", "")
    z.writestr("docs/inner/x.txt", "x")
    z.writestr("docs/readme.txt", "r")
PY
"$A" shell 'rm -rf /sdcard/test/r31; mkdir -p /sdcard/test/r31/Movies; echo v > /sdcard/test/r31/Movies/clip-one.txt; echo v > /sdcard/test/r31/Movies/other.txt'
"$A" push "$FIX/pack.zip" /sdcard/test/r31/Movies/pack.zip >/dev/null
bad=0
check() { if [ "$($U has "$2")" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1"; bad=1; fi; }
$U clearlogs
$U goto test/r31/Movies
$U tap =검색; sleep 0.8
$U text clip; sleep 2; $U key KEYCODE_ENTER; sleep 0.6
shot "R31-$TAG-1-search-before-death"
die_in_background
shot "R31-$TAG-2-search-after-death"
check "search result clip-one.txt is back" "=clip-one.txt" yes
check "search field still holds clip" "=clip" yes
$U goto test/r31/Movies
$U tap =pack.zip; sleep 1.5
$U tap =docs; sleep 1
shot "R31-$TAG-3-archive-before-death"
die_in_background
sleep 1
shot "R31-$TAG-4-archive-after-death"
check "archive inner folder inner is back" "=inner" yes
check "archive file readme.txt is back" "=readme.txt" yes
[ "$bad" = 0 ] || fail "place lost across process death"
pass
