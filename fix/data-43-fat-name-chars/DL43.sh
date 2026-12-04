#!/usr/bin/env bash
set -euo pipefail
FLOW=DL43; source "$(dirname "$0")/common.sh"
fresh_dir
"$A" shell "echo plain > '$D/plain.txt'"
$U clearlogs
$U goto test/dl43
$U tap "=plain.txt 메뉴"; sleep 0.5
$U tap "=이름 바꾸기"; sleep 1
$U settext "a:b.txt"; sleep 0.5
$U tap =확인; sleep 2
$U shot "DL43-$TAG-rename-colon" >/dev/null
echo "files now: $("$A" shell ls "$D" | tr -d '\r' | tr '\n' ' ')"
expect "쓸 수 없습니다"
"$A" shell ls "$D/plain.txt" >/dev/null 2>&1 || fail "plain.txt was renamed"
pass
