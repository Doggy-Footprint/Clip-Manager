#!/usr/bin/env bash
set -euo pipefail
FLOW=DL32; source "$(dirname "$0")/common.sh"
"$A" shell mkdir -p "$D" >/dev/null
if [ "$("$A" shell stat -c %s "$D/big.tar.gz" 2>/dev/null | tr -d '\r')" != "$(stat -f %z "$FX/big.tar.gz")" ]; then
  "$A" push "$FX/big.tar.gz" "$D/big.tar.gz" >/dev/null
fi
trap - EXIT
read_mb() {
  local pid
  pid="$("$A" shell pidof com.doggy.clip_manager | tr -d '\r')"
  "$A" shell run-as com.doggy.clip_manager cat "/proc/$pid/io" | awk '/^rchar/ { printf "%d", $2 / 1048576 }'
}
$U clearlogs
$U goto test/dl32
$U tap "=big.tar.gz"
open_s="$(seconds_until "=sub")"
r0="$(read_mb)"
$U tap "=sub"
in_s="$(seconds_until "=a.txt")"
r1="$(read_mb)"
$U shot "DL32-$TAG-inside-sub" >/dev/null
$U back
out_s="$(seconds_until "=big.bin")"
r2="$(read_mb)"
echo "seconds until shown: open archive $open_s, into sub $in_s, back out $out_s"
echo "MB the app read: into sub $((r1 - r0)), back out $((r2 - r1))"
[ $((r1 - r0)) -lt 50 ] || fail "entering a folder inside the archive read $((r1 - r0)) MB"
[ $((r2 - r1)) -lt 50 ] || fail "leaving a folder inside the archive read $((r2 - r1)) MB"
pass
