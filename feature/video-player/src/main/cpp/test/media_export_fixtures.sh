#!/usr/bin/env bash
set -euo pipefail
out="$1"
mkdir -p "$out"
ff() { ffmpeg -hide_banner -loglevel error -y "$@"; }
numbers="color=black:size=160x120:rate=25:duration=4,format=yuv420p,geq=lum='40+20*if(lt(X,W/2),floor(N/10),mod(N,10))':cb=128:cr=128"
ff -f lavfi -i "$numbers" -c:v libx264 -crf 10 -g 30 -bf 3 -sc_threshold 0 "$out/numbered.mp4"
ff -i "$out/numbered.mp4" -c copy "$out/numbered.ts"
ff -i "$out/numbered.mp4" -c copy "$out/numbered.mkv"
ff -f lavfi -i "color=red:size=320x90:rate=10:duration=1" -f lavfi -i "color=blue:size=320x90:rate=10:duration=1" \
    -filter_complex "vstack" -pix_fmt yuv420p -c:v libx264 "$out/upright.mp4"
ff -display_rotation:v:0 -90 -i "$out/upright.mp4" -c copy "$out/turned.mp4"
green="color=0x28B43C:size=1280x720:rate=10:duration=1,format=gbrp,scale=out_color_matrix=bt709:out_range=tv,format=yuv420p"
ff -f lavfi -i "$green" -c:v libx264 -crf 5 -colorspace bt709 -color_primaries bt709 -color_trc bt709 "$out/hd_green.mp4"
ff -f lavfi -i "$green,setparams=colorspace=unknown" -c:v libx264 -crf 5 "$out/hd_green_untagged.mp4"
ff -f lavfi -i "color=red:size=4096x2160:rate=10:duration=0.1" -pix_fmt yuv420p -c:v libx264 "$out/cinema.mp4"
ff -f lavfi -i "color=red:size=64x64:rate=10:duration=20" -f lavfi -i "color=blue:size=64x64:rate=10:duration=20" \
    -filter_complex "concat" -pix_fmt yuv420p -c:v libx264 -g 50 "$out/long_halves.mp4"
ff -f lavfi -i "testsrc2=size=320x240:rate=25:duration=2" -pix_fmt yuv420p -c:v libx264 "$out/detailed.mp4"
ff -f lavfi -i "color=black:size=64x64:rate=10:duration=5" -f lavfi -i "sine=frequency=440:sample_rate=48000:duration=5" \
    -f lavfi -i "sine=frequency=880:sample_rate=48000:duration=5" -map 0 -map 1 -map 2 -pix_fmt yuv420p -c:v libx264 -ac 2 -c:a aac \
    "$out/two_languages.mp4"
ff -f lavfi -i "sine=frequency=440:sample_rate=96000:duration=2" -c:a pcm_s24le "$out/mono_96k.wav"
ff -f lavfi -i "sine=frequency=440:sample_rate=7000:duration=2" -ac 6 "$out/surround_7k.wav"
printf 'this is not a video' > "$out/not_media.mp4"
