#!/usr/bin/env bash
set -euo pipefail
FLOW=DL48; source "$(dirname "$0")/common.sh"
fresh_dir
"$A" shell "mkdir -p '$D/src' '$D/dst'; echo old > '$D/src/old.txt'; touch -t 202001011200 '$D/src/old.txt'"
$U clearlogs
$U goto test/dl48/src
copy_to old.txt dl48 dst
$U shot "DL48-$TAG-pasted" >/dev/null
src="$("$A" shell stat -c %y "$D/src/old.txt" | tr -d '\r')"
dst="$("$A" shell stat -c %y "$D/dst/old.txt" | tr -d '\r')"
echo "source modified $src, copy modified $dst"
[ "${src%%.*}" = "${dst%%.*}" ] || fail "the copy has a new modified time"
pass
