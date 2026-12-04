#!/usr/bin/env bash
set -euo pipefail
OUT="$1"
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
F=(ffmpeg -hide_banner -loglevel error -y)
"${F[@]}" -f lavfi -i "color=c=red@0.0:size=1200x1200,format=rgba" -vf "drawbox=x=200:y=200:w=800:h=800:color=blue@0.6:t=fill,drawbox=x=500:y=0:w=200:h=1200:color=yellow@1.0:t=fill" -frames:v 1 "$OUT/투명배경.png"
python3 -I "$HERE/write_alpha_png.py" "$OUT/alpha_ok.png"
"${F[@]}" -f lavfi -i "smptehdbars=size=800x450" -frames:v 1 "$OUT/bars_src.png"
cwebp -quiet "$OUT/bars_src.png" -o "$OUT/bars.webp"
"${F[@]}" -f lavfi -i "testsrc=size=320x240:rate=10:duration=3" -vf "split[a][b];[a]palettegen[p];[b][p]paletteuse" "$OUT/animated.gif"
"${F[@]}" -f lavfi -i "testsrc=size=640x360" -frames:v 1 "$OUT/exif_src.jpg"
python3 -I -c "import sys;d=open(sys.argv[1],'rb').read();e=bytes.fromhex('FFE100224578696600004D4D002A00000008000101120003000000010006000000000000');open(sys.argv[2],'wb').write(d[:2]+e+d[2:])" "$OUT/exif_src.jpg" "$OUT/exif_rotate90.jpg"
