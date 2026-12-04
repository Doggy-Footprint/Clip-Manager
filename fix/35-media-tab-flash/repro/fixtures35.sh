#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
DIR="${HQA_DIR:-test/hqa35}"
F="$HERE/fx35"; mkdir -p "$F"
for i in $(seq -w 1 12); do
  [ -f "$F/hqa_red_$i.mp4" ] || ffmpeg -hide_banner -loglevel error -f lavfi -i color=c=red:s=320x240:d=1 -c:v libx264 -pix_fmt yuv420p "$F/hqa_red_$i.mp4"
  [ -f "$F/hqa_green_$i.png" ] || ffmpeg -hide_banner -loglevel error -f lavfi -i color=c=0x00ff00:s=320x240 -frames:v 1 "$F/hqa_green_$i.png"
done
"$ADB" shell mkdir -p "/sdcard/$DIR"
"$ADB" push "$F/." "/sdcard/$DIR/" >/dev/null
"$ADB" shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1 || true
echo "fixtures in /sdcard/$DIR"
