A="$HOME/Library/Android/sdk/platform-tools/adb"
FX=/private/tmp/claude-501/s/711121420236/scratchpad/data-lane/fx
source /Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/flows/lib.sh
D="/sdcard/test/$(echo "$FLOW" | tr 'A-Z' 'a-z')"
fresh_dir() { "$A" shell "rm -rf '$D'; mkdir -p '$D'" >/dev/null; }
drop_dir() { "$A" shell "rm -rf '$D'" >/dev/null 2>&1 || true; }
trap drop_dir EXIT
seconds_until() {
  local query="$1" limit="${2:-90}" start now
  start=$(python3 -c 'import time; print(time.time())')
  for _ in $(seq 1 "$limit"); do
    if [ "$($U has "$query")" = yes ]; then
      now=$(python3 -c 'import time; print(time.time())')
      python3 -c "print(round($now - $start, 1))"
      return 0
    fi
  done
  echo timeout
}
copy_to() {
  $U longtap "=$1"; sleep 0.8
  $U tap "=복사"; sleep 0.8
  $U tap "=$2"; sleep 1
  $U open "$3"; sleep 1
  $U tap "=붙여넣기"; sleep 2.5
}
