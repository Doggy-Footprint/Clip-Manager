#!/usr/bin/env bash
set -uo pipefail
F=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer/flows
S=/private/tmp/claude-501/s/711121420236/scratchpad/audio
TAG="${1:?tag}"
shift
flows=("${@:-A1-tags-artwork A2-time-labels A3-audio-next A5-background A6-speed-repeat R2-audio-survives-layout}")
mkdir -p "$S/flow-logs"
for f in ${flows[@]}; do
  out="$(bash "$F/$f.sh" "$TAG" 2>&1)"
  echo "$out" > "$S/flow-logs/$f-$TAG.log"
  echo "$out" | grep -E "^(PASS|FAIL)|labels:|after |before " | sed "s/^/[$f] /"
  echo "$out" | grep -qE "^(PASS|FAIL)" || echo "[$f] NO VERDICT: $(echo "$out" | tail -1)"
done
