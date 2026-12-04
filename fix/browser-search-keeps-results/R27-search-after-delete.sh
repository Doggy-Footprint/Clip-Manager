#!/usr/bin/env bash
set -euo pipefail
export ANDROID_SERIAL=emulator-5554
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
FLOW=R27; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
OUT="${OUT:-/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/shots}"; mkdir -p "$OUT"
shot() { "$A" exec-out screencap -p > "$OUT/$1.png"; echo "$OUT/$1.png"; }
visible_hits() { $U dump | grep -oE "'hit_[0-9]{2}_[0-9]\.txt'" | tr -d "'" | tr '\n' ' '; }
trap '"$A" shell rm -rf /sdcard/test/r27 >/dev/null 2>&1 || true' EXIT
"$A" shell 'rm -rf /sdcard/test/r27; for d in $(seq -w 1 20); do mkdir -p /sdcard/test/r27/d$d; for f in $(seq 1 8); do echo x > /sdcard/test/r27/d$d/hit_${d}_$f.txt; done; done'
$U clearlogs
$U goto test/r27
$U tap =검색; sleep 0.8
$U text hit; sleep 4; $U key KEYCODE_ENTER; sleep 0.6
for i in 1 2 3 4 5; do $U swipe 280 650 280 250 400; sleep 0.5; done
sleep 1
before="$(visible_hits)"
echo "visible before delete: $before"
target="$(echo "$before" | awk '{print $3}')"
[ -n "$target" ] || fail "no search result visible after scrolling"
echo "deleting $target"
shot "R27-$TAG-1-scrolled"
$U tap "=$target 메뉴"; sleep 0.8
$U tap "=삭제"
sleep 0.4
during="$(visible_hits)"
shot "R27-$TAG-2-just-after-delete"
sleep 3
after="$(visible_hits)"
shot "R27-$TAG-3-settled"
echo "visible right after delete: $during"
echo "visible once settled: $after"
first_before="$(echo "$before" | awk '{print $1}')"
echo "$after" | grep -qw "$target" && fail "deleted $target still listed"
echo "$after" | grep -qw "hit_01_1.txt" && [ "$first_before" != "hit_01_1.txt" ] && fail "results jumped back to the top"
[ -n "$during" ] || fail "results went blank right after the delete"
echo "$after" | grep -qw "$first_before" || fail "the rows that were on screen ($first_before ...) are gone"
pass
