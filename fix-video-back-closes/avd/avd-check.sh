#!/usr/bin/env bash
set -uo pipefail
TAG="$1"; APK="$2"; shift 2
export ANDROID_SERIAL=emulator-5554
export HARNESS=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
HERE="$(cd "$(dirname "$0")" && pwd)"
A="$HOME/Library/Android/sdk/platform-tools/adb"
"$A" install -r "$APK" | tail -1
for repro in "$@"; do
  bash "$HERE/$repro.sh" "$TAG" 2>&1 | grep -E "^(PASS|FAIL)|position" || true
done
bash "$HARNESS/bin/run-flows.sh" "$TAG" ${FLOWS:-P6 G1 G5 P3 P14 R4 R5}
