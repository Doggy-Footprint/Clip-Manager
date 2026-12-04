#!/usr/bin/env bash
set -euo pipefail
FLOW=DL44; source "$(dirname "$0")/common.sh"
fresh_dir
"$A" shell "mkdir -p '$D/a' '$D/b'; echo from-a > '$D/a/IMG_1.JPG'; echo from-b > '$D/b/img_1.jpg'"
$U clearlogs
$U goto test/dl44/a
copy_to IMG_1.JPG dl44 b
$U shot "DL44-$TAG-after-paste" >/dev/null
if [ "$($U has "=이름 충돌")" != yes ]; then
  fail "no conflict dialog; b holds: $("$A" shell "ls '$D/b'; cat '$D/b/'*" | tr -d '\r' | tr '\n' ' ')"
fi
$U tap "=건너뛰기"; sleep 1.5
[ "$("$A" shell cat "$D/b/img_1.jpg" | tr -d '\r')" = from-b ] || fail "b/img_1.jpg changed after skipping"
pass
