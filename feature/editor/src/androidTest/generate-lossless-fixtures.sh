#!/usr/bin/env bash
set -euo pipefail

FFMPEG="${FFMPEG:-ffmpeg}"
ASSET_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/assets"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

COLORS="color=c=red:s=176x144:r=15:d=1[a];color=c=green:s=176x144:r=15:d=1[b];color=c=blue:s=176x144:r=15:d=1[c];color=c=white:s=176x144:r=15:d=1[d];[a][b][c][d]concat=n=4:v=1:a=0"

"$FFMPEG" -v error -y -f lavfi -i "$COLORS" -f lavfi -i "sine=frequency=1000:sample_rate=48000:duration=4" \
  -c:v libvpx-vp9 -b:v 100k -g 15 -keyint_min 15 -pix_fmt yuv420p -c:a libopus -ac 2 -b:a 48k \
  "$ASSET_DIR/lossless_vp9_opus.webm"

"$FFMPEG" -v error -y -f lavfi -i "$COLORS" -f lavfi -i "sine=frequency=1000:sample_rate=48000:duration=4" \
  -c:v libvpx -b:v 100k -g 15 -keyint_min 15 -pix_fmt yuv420p -c:a vorbis -strict -2 -ac 2 \
  "$ASSET_DIR/lossless_vp8_vorbis.webm"

python3 -I - "$WORK_DIR/tone.amr" <<'PY'
import sys

FRAMES_PER_SECOND = 50
SECONDS = 4
FRAME_HEADER_MODE_12_2 = 0x3C
FRAME_PAYLOAD_BYTES = 31

with open(sys.argv[1], "wb") as out:
    out.write(b"#!AMR\n")
    for index in range(FRAMES_PER_SECOND * SECONDS):
        out.write(bytes([FRAME_HEADER_MODE_12_2]) + bytes((index + n) % 256 for n in range(FRAME_PAYLOAD_BYTES)))
PY

"$FFMPEG" -v error -y -f lavfi -i "$COLORS" -i "$WORK_DIR/tone.amr" \
  -map 0:v -map 1:a -c:v h263 -b:v 100k -g 15 -c:a copy \
  "$ASSET_DIR/lossless_h263_amr.3gp"

"$FFMPEG" -v error -y -f lavfi -i "$COLORS" \
  -f lavfi -i "sine=frequency=1000:sample_rate=48000:duration=4" \
  -f lavfi -i "sine=frequency=400:sample_rate=48000:duration=4" \
  -map 0:v -map 1:a -map 2:a -c:v libx264 -bf 2 -g 15 -keyint_min 15 -sc_threshold 0 -pix_fmt yuv420p -c:a aac -b:a 48k \
  "$WORK_DIR/upright.mp4"
"$FFMPEG" -v error -y -display_rotation:v:0 90 -i "$WORK_DIR/upright.mp4" -map 0 -c copy \
  "$ASSET_DIR/lossless_portrait_two_audio.mp4"

"$FFMPEG" -v error -y -f lavfi -i "$COLORS" -f lavfi -i "sine=frequency=1000:sample_rate=48000:duration=4" \
  -c:v libsvtav1 -preset 10 -crf 50 -g 15 -pix_fmt yuv420p -c:a aac -b:a 48k \
  "$ASSET_DIR/lossless_av1_aac.mp4"

"$FFMPEG" -v error -y -f lavfi -i "sine=frequency=1000:sample_rate=48000:duration=4" -c:a aac -b:a 48k "$WORK_DIR/tone.m4a"
"$FFMPEG" -v error -y -i "$ASSET_DIR/lossless_portrait_two_audio.mp4" -ss 0.01 -i "$WORK_DIR/tone.m4a" \
  -map 0:v -map 1:a -c copy \
  "$ASSET_DIR/lossless_early_audio.mp4"

"$FFMPEG" -v error -y -ss 0.4 -i "$ASSET_DIR/lossless_portrait_two_audio.mp4" \
  -map 0:v -map 0:a:0 -c copy \
  "$ASSET_DIR/lossless_hidden_start.mp4"
