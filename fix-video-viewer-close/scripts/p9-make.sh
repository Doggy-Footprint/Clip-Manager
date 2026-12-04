#!/usr/bin/env bash
set -euo pipefail
OUT="$1"
mkdir -p "$OUT"
cd "$OUT"
F=(ffmpeg -hide_banner -loglevel error -y)
"${F[@]}" -f lavfi -i "color=c=black:size=720x1280:rate=30" -vf "drawbox=x=0:y=0:w=120:h=1280:color=red:t=fill,drawbox=x=240:y=0:w=120:h=1280:color=green:t=fill,drawbox=x=480:y=0:w=120:h=1280:color=blue:t=fill,drawbox=x=0:y=0:w=200:h=200:color=yellow:t=fill,drawbox=x=330:y=300:w=60:h=700:color=white:t=fill,drawbox=x=310:y=300:w=100:h=40:color=white:t=fill,drawbox=x=270:y=340:w=180:h=40:color=white:t=fill,drawbox=x=230:y=380:w=260:h=40:color=white:t=fill" -t 30 -c:v libx264 -pix_fmt yuv420p portrait_src.mp4
"${F[@]}" -i portrait_src.mp4 -vf transpose=2 -c:v libx264 -pix_fmt yuv420p stored_ccw.mp4
"${F[@]}" -display_rotation -90 -i stored_ccw.mp4 -c copy rot_phone_cw90.mp4
"${F[@]}" -i portrait_src.mp4 -vf transpose=1 -c:v libx264 -pix_fmt yuv420p stored_cw.mp4
"${F[@]}" -display_rotation 90 -i stored_cw.mp4 -c copy rot_ccw90_like_fixture.mp4
"${F[@]}" -f lavfi -i "testsrc2=size=1280x720:rate=30" -t 30 -c:v libx264 -crf 34 -preset veryfast -pix_fmt yuv420p land.mp4
"${F[@]}" -display_rotation 90 -i land.mp4 -c copy fixture_rot90.mp4
for f in rot_phone_cw90.mp4 rot_ccw90_like_fixture.mp4 fixture_rot90.mp4; do
  echo "== $f"
  ffprobe -v error -select_streams v:0 -show_entries stream=width,height:stream_side_data=rotation -of compact "$f"
done
for f in portrait_src stored_ccw stored_cw land; do "${F[@]}" -ss 1 -i $f.mp4 -frames:v 1 $f.png; done
"${F[@]}" -ss 1 -i fixture_rot90.mp4 -frames:v 1 fixture_rot90_ffmpeg_autorotate.png
"${F[@]}" -ss 1 -i rot_phone_cw90.mp4 -frames:v 1 rot_phone_cw90_ffmpeg_autorotate.png
"${F[@]}" -ss 1 -i rot_ccw90_like_fixture.mp4 -frames:v 1 rot_ccw90_ffmpeg_autorotate.png
