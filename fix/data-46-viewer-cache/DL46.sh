#!/usr/bin/env bash
set -euo pipefail
FLOW=DL46; source "$(dirname "$0")/common.sh"
fresh_dir
"$A" push "$FX/photos.zip" "$D/photos.zip" >/dev/null
copies() { "$A" shell run-as com.doggy.clip_manager sh -c "'find cache/viewer_cache -type f 2>/dev/null | wc -l'" | tr -d '\r '; }
view_once() {
  $U open a.jpg; sleep 2.5
  $U back; sleep 1.5
}
$U clearlogs
$U goto test/dl46
$U open photos.zip; sleep 2
view_once
$U shot "DL46-$TAG-viewed" >/dev/null
view_once
first_run="$(copies)"
$U goto test/dl46
$U open photos.zip; sleep 2
view_once
second_run="$(copies)"
echo "cached copies: $first_run after opening a.jpg twice, $second_run after a restart and one more open"
[ "$first_run" = 1 ] || fail "opening the same entry twice left $first_run copies"
[ "$second_run" = 1 ] || fail "a new run kept copies from the last one ($second_run)"
pass
