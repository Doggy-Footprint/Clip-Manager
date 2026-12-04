#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")" && mkdir -p fixtures && cd fixtures
SRC="testsrc=size=1280x720:rate=30:duration=40:decimals=2"
TONE="sine=frequency=660:beep_factor=4:sample_rate=48000:duration=40"
X264="-c:v libx264 -preset veryfast -g 180 -keyint_min 180 -sc_threshold 0 -pix_fmt yuv420p"
ffmpeg -y -f lavfi -i "$SRC" -f lavfi -i "$TONE" $X264 -bf 2 -c:a aac -b:a 128k -ac 2 -movflags +faststart seek_gop6s.mp4
ffmpeg -y -f lavfi -i "$SRC" -f lavfi -i "$TONE" -c:v mpeg1video -q:v 4 -g 180 -bf 2 -c:a mp2 -b:a 128k seek_gop6s_sw.mkv
ffmpeg -y -f lavfi -i "$SRC" $X264 -bf 0 -an seek_gop6s_bf0.mp4
ffmpeg -y -f lavfi -i "$SRC" $X264 -bf 2 -an seek_gop6s_bf2.mp4
