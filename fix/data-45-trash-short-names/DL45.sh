#!/usr/bin/env bash
set -euo pipefail
FLOW=DL45; source "$(dirname "$0")/common.sh"
NAME="$(python3 -c 'print("가" * 80 + ".txt")')"
fresh_dir
"$A" shell "echo long > '$D/$NAME'"
$U clearlogs
$U goto test/dl45
$U tap "=$NAME 메뉴"; sleep 0.5; $U tap =삭제; sleep 2
$U shot "DL45-$TAG-after-delete" >/dev/null
expect "휴지통으로 옮겼습니다"
"$A" shell "ls '$D/$NAME'" >/dev/null 2>&1 && fail "the file is still in place"
$U tap "=실행 취소"; sleep 2
"$A" shell "ls '$D/$NAME'" >/dev/null 2>&1 || fail "undo did not bring the file back"
[ "$("$A" shell "cat '$D/$NAME'" | tr -d '\r')" = long ] || fail "restored file lost its content"
pass
