#!/usr/bin/env bash
set -euo pipefail
OUT="$1"
mkdir -p "$OUT"
F=(ffmpeg -hide_banner -loglevel error -y)
"${F[@]}" -f lavfi -i "testsrc2=size=1920x1080:rate=30" -f lavfi -i "sine=frequency=440:sample_rate=48000" -t 90 -c:v libx264 -crf 34 -preset veryfast -g 60 -pix_fmt yuv420p -c:a aac -b:a 96k "$OUT/a_long_90s.mp4"
"${F[@]}" -f lavfi -i "testsrc2=size=1280x720:rate=30" -f lavfi -i "sine=frequency=660:sample_rate=48000" -t 20 -c:v libx264 -crf 34 -preset veryfast -pix_fmt yuv420p -c:a aac -b:a 96k "$OUT/b_short_20s.mp4"
cp $SCRATCH/p9/out/rot_phone_cw90.mp4 $SCRATCH/p9/out/rot_ccw90_like_fixture.mp4 $SCRATCH/p9/out/fixture_rot90.mp4 "$OUT/"
ls -la "$OUT"
