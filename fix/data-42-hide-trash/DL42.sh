#!/usr/bin/env bash
set -euo pipefail
FLOW=DL42; source "$(dirname "$0")/common.sh"
fresh_dir
"$A" shell "echo victim > '$D/victim.txt'"
$U clearlogs
$U goto test/dl42
$U tap "=victim.txt 메뉴"; sleep 0.5; $U tap =삭제; sleep 1.5
expect "휴지통으로 옮겼습니다"
"$A" shell ls -d /sdcard/.clip_trash >/dev/null 2>&1 || fail "no .clip_trash at the storage root"
$U goto ""
$U tap =더보기; sleep 0.5; $U tap "=숨김 파일 표시"; sleep 1.5
if $U reveal .clip_trash >/dev/null 2>&1; then
  $U shot "DL42-$TAG-trash-listed" >/dev/null
  fail ".clip_trash is listed and can be deleted while hidden files are shown"
fi
$U reveal .android >/dev/null 2>&1 || true
$U shot "DL42-$TAG-hidden-shown" >/dev/null
pass
