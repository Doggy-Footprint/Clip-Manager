#!/usr/bin/env bash
set -euo pipefail
FLOW=DL47; source "$(dirname "$0")/common.sh"
fresh_dir
"$A" push "$FX/cp949.zip" "$D/cp949.zip" >/dev/null
$U clearlogs
$U goto test/dl47
$U open cp949.zip; sleep 2.5
$U shot "DL47-$TAG-listing" >/dev/null
echo "rows: $($U rows | tr '\n' ' ')"
expect "=한글.txt"
expect "=사진"
pass
