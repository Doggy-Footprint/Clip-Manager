#!/usr/bin/env bash
set -euo pipefail
FLOW=DL50; source "$(dirname "$0")/common.sh"
fresh_dir
"$A" push "$FX/huge-dictionary.7z" "$D/huge-dictionary.7z" >/dev/null
$U clearlogs
$U goto test/dl50
$U open huge-dictionary.7z; sleep 3
$U shot "DL50-$TAG-open-archive" >/dev/null
if ! $U crash >/dev/null; then
  "$A" logcat -b crash -d | grep -m3 -E "FATAL EXCEPTION|OutOfMemoryError|at org.tukaani" || true
  fail "the app crashed opening the archive"
fi
expect "=a.txt"
$U open a.txt; sleep 4
$U shot "DL50-$TAG-open-entry" >/dev/null
$U crash || fail "the app crashed opening an entry whose dictionary outgrows the heap"
echo "memory message shown: $($U has "메모리가 부족해")"
pass
