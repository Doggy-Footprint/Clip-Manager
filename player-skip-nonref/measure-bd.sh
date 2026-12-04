#!/usr/bin/env bash
set -uo pipefail
S="$1"
HERE="$(cd "$(dirname "$0")" && pwd)"
export TAP_XY="${TAP_XY:-643 1787}"
D=/sdcard/Download/ClipTest/실기기/동영상
for round in 1 2; do
  if [ "$round" = 1 ]; then builds="B-gate-pipeline D-skip-nonref"; else builds="D-skip-nonref B-gate-pipeline"; fi
  for file in "$D/HEVC_1080p_60fps.mp4:1080p" "$D/HEVC_10bit_4K_HDR.mp4:4k" "/sdcard/test/seek/seek_gop6s.mp4:h264gop6"; do
    path="${file%%:*}"; name="${file##*:}"
    for build in $builds; do
      tag="s21-$name-${build%%-*}-r$round"
      echo "== $tag $(date +%T)"
      "$HERE/measure-landing.sh" "$S" "$HERE/apk-$build.apk" "$path" "$tag" | grep -v Success
    done
  done
done
python3 -I /private/tmp/claude-501/s/711121420236/scratchpad/seek/analysis/summarize.py "$HERE"/measure/s21-*-r[12].log
