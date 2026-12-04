#!/usr/bin/env bash
set -euo pipefail
FLOW=DL37; source "$(dirname "$0")/common.sh"
ZIP=/sdcard/dl37_pick.zip
scan() { "$A" shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1 || true; }
finish() { "$A" shell "rm -rf '$D' '$ZIP'" >/dev/null 2>&1 || true; scan; }
trap finish EXIT
fresh_dir
"$A" shell "rm -f '$ZIP'; mkdir -p '$D/a' '$D/b'"
"$A" push "$FX/dup-a.jpg" "$D/a/dup.jpg" >/dev/null
"$A" push "$FX/dup-b.jpg" "$D/b/dup.jpg" >/dev/null
scan; sleep 2
$U clearlogs
$U launch
$U tap "=이미지"; sleep 2.5
$U tap "=선택"; sleep 0.8
thumbs="$($U dump | python3 -c "
import re, sys
for line in sys.stdin:
    if line.startswith('View ') and line.rstrip().endswith(\"'dup.jpg'\"):
        x1, y1, x2, y2 = map(int, re.findall(r'-?\\d+', line.split('[', 1)[1].split(']', 1)[0]))
        print((x1 + x2) // 2, (y1 + y2) // 2)
")"
echo "$thumbs" | while read -r x y; do "$A" shell input tap "$x" "$y" </dev/null; sleep 0.6; done
expect "선택 해제 (2)"
$U tap "=ZIP"; sleep 1
$U settext dl37_pick.zip; sleep 0.4
$U tap "=만들기"; sleep 3
$U shot "DL37-$TAG-after-zip" >/dev/null
"$A" shell ls "$ZIP" >/dev/null 2>&1 || fail "no zip was made; screen shows: $($U dump | grep -ioE "'[^']*(duplicate|실패|오류)[^']*'" | head -2 | tr '\n' ' ')"
rm -rf "$FX/dl37-out"; mkdir -p "$FX/dl37-out"
"$A" pull "$ZIP" "$FX/dl37-out/pick.zip" >/dev/null
echo "zip entries: $(unzip -Z1 "$FX/dl37-out/pick.zip" | tr '\n' ' ')"
[ "$(unzip -Z1 "$FX/dl37-out/pick.zip" | wc -l | tr -d ' ')" = 2 ] || fail "the zip does not hold both pictures"
pass
