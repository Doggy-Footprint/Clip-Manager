#!/usr/bin/env bash
set -euo pipefail
FLOW=DL49; source "$(dirname "$0")/common.sh"
fresh_dir
"$A" shell "echo payload > '$D/src.txt'"
$U clearlogs
$U goto test/dl49
$U longtap "=src.txt"; sleep 0.8
$U tap "=복사"; sleep 0.8
$U tap "=내장 저장소"; sleep 1
$U open Android; sleep 1
$U open data; sleep 1
$U tap "=붙여넣기"; seconds_until "실패 " 12 >/dev/null
$U shot "DL49-$TAG-paste-denied" >/dev/null
message="$($U dump | grep -oE "'[^']*실패 [^']*'" | head -1 || true)"
echo "message: $message"
[ -n "$message" ] || fail "no failure message after pasting into Android/data"
if echo "$message" | grep -qE '[A-Za-z]'; then fail "the failure shows raw text: $message"; fi
pass
