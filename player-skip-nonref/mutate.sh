#!/usr/bin/env bash
set -uo pipefail
SRC=/Users/hwansu/toy-projects/clip-manager/.claude/worktrees/agent-ab1e23114604903eb/core/player/src/main/cpp
WORK=/private/tmp/claude-501/s/711121420236/scratchpad/nonref-work/mut
run() {
  local name="$1" file="$2" test="$3" from="$4" to="$5"
  rm -rf "$WORK"; mkdir -p "$WORK"; cp -R "$SRC/player" "$WORK/player"
  python3 -I - "$WORK/player/$file" "$from" "$to" <<'EOF'
import sys
p, a, b = sys.argv[1:]
t = open(p).read()
assert a in t, "pattern missing: " + a
open(p, "w").write(t.replace(a, b, 1))
EOF
  if c++ -std=c++17 -O1 -I "$WORK/player" "$SRC/test/$test.cpp" -o "$WORK/t" 2>/dev/null && "$WORK/t" >/dev/null 2>&1; then
    echo "SURVIVED $name"
  else
    echo "caught   $name"
  fi
}
run first-vcl-decides DisposablePictures.h disposable_pictures_test "case NalRole::DisposableSlice: sawPicture = true; break;" "case NalRole::DisposableSlice: return nals.intact();"
run no-param-set-check DisposablePictures.h disposable_pictures_test "if (type == 7 || type == 8 || type == 13 || type == 15) return NalRole::Needed;" ""
run hevc-no-param-set-check DisposablePictures.h disposable_pictures_test "if (type == 32 || type == 33 || type == 34) return NalRole::Needed;" ""
run any-temporal-id DisposablePictures.h disposable_pictures_test "temporalId == highestTemporalId_" "temporalId >= 0"
run any-layer DisposablePictures.h disposable_pictures_test "layer == 0 &&" ""
run unknown-layers-as-one DisposablePictures.h disposable_pictures_test "return layers > 0 ? std::optional<int>(layers) : std::nullopt;" "return layers > 0 ? layers : 1;"
run ignore-truncation DisposablePictures.h disposable_pictures_test "return sawPicture && nals.intact();" "return sawPicture;"
run fixed-length-four DisposablePictures.h disposable_pictures_test "lengthSize_ = annexB ? 0 : (extradata[4] & 3) + 1;" "lengthSize_ = annexB ? 0 : 4;"
run no-end-guard SeekLanding.h seek_landing_test "isBeforeTarget(positionSeconds) && positionSeconds * 1000.0 < streamEndMs_ - kFinalStretchMs" "isBeforeTarget(positionSeconds)"
run never-skip SeekLanding.h seek_landing_test "return isBeforeTarget(positionSeconds) && positionSeconds" "return false && positionSeconds"
run skip-at-target SeekLanding.h seek_landing_test "return isBeforeTarget(positionSeconds) && positionSeconds * 1000.0 < streamEndMs_" "return positionSeconds * 1000.0 < streamEndMs_"
rm -rf "$WORK"
