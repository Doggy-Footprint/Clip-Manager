#!/usr/bin/env bash
set -euo pipefail
out="$1"
viewer_kinds="$2"
export SVT_LOG=1
ff() { ffmpeg -hide_banner -loglevel error -y "$@"; }
make() {
    local format="$1" name="$2"
    shift 2
    mkdir -p "$out/$format"
    ff -f lavfi -i "testsrc2=size=320x240:rate=25:duration=1" -f lavfi -i "sine=frequency=440:sample_rate=48000:duration=1" \
        -pix_fmt yuv420p "$@" "$out/$format/$name"
}
both=(-c:v libx264 -c:a aac)
for name in clip.mp4 clip.mov clip.3gp; do make mov "$name" "${both[@]}"; done
make mov song.m4a -vn -c:a aac
make matroska clip.mkv "${both[@]}"
make matroska clip.webm -c:v libvpx -c:a libopus
for name in clip.ts clip.m2ts clip.mts; do make mpegts "$name" "${both[@]}"; done
make avi clip.avi -c:v mpeg4 -c:a libmp3lame
make flv clip.flv "${both[@]}"
make asf clip.wmv -c:v wmv2 -c:a wmav2
make mpeg clip.mpg -c:v mpeg2video -c:a mp2 -f vob
make ogg song.ogg -vn -c:a flac
make ogg song.opus -vn -c:a libopus
make rm clip.rm -c:v rv10 -c:a ac3
make mxf clip.mxf -c:v mpeg2video -c:a pcm_s16le
make wtv clip.wtv -c:v mpeg2video -c:a mp2
make dv clip.dv -s 720x576 -c:v dvvideo -c:a pcm_s16le -ac 2
make ivf clip.ivf -an -c:v libvpx
make obu clip.obu -an -c:v libsvtav1
make h264 clip.h264 -an -c:v libx264
make hevc clip.hevc -an -c:v libx265 -x265-params log-level=none
make m4v clip.m4v -an -c:v mpeg4 -f m4v
make mpegvideo clip.m2v -an -c:v mpeg2video
make mp3 song.mp3 -vn -c:a libmp3lame
make aac song.aac -vn -c:a aac
make loas song.latm -vn -c:a aac -f latm
make flac song.flac -vn -c:a flac
make wav song.wav -vn -c:a pcm_s16le
make w64 song.w64 -vn -c:a pcm_s16le
make aiff song.aiff -vn -c:a pcm_s16be
make caf song.caf -vn -c:a pcm_s16le
make ac3 song.ac3 -vn -c:a ac3
make eac3 song.eac3 -vn -c:a eac3
make dts song.dts -vn -ac 2 -c:a dca -strict -2
mkdir -p "$out/amr" "$out/srt" "$out/ass" "$out/withSubtitles"
python3 -I - "$out" <<'PY'
import sys
open(f"{sys.argv[1]}/amr/song.amr", "wb").write(b"#!AMR\n" + (b"\x3c" + bytes(31)) * 50)
PY
printf '1\n00:00:00,000 --> 00:00:01,000\nHELLO\n\n' > "$out/srt/words.srt"
ff -i "$out/srt/words.srt" "$out/ass/words.ass"
ff -f lavfi -i "testsrc2=size=64x48:rate=1:duration=1" -pix_fmt yuvj420p -frames:v 1 "$out/withSubtitles/frame.jpg"
python3 -I - "$out/withSubtitles" <<'PY'
import struct, sys
folder = sys.argv[1]
def chunk(name, body): return name + struct.pack("<I", len(body)) + body + b"\0" * (len(body) % 2)
def group(name, *parts): return chunk(b"LIST", name + b"".join(parts))
def stream(kind, codec, body):
    return group(b"strl", chunk(b"strh", kind + codec + struct.pack("<IHHIIIIIIIIhhhh", 0, 0, 0, 0, 1, 1, 0, 1, 0, 0, 0, 0, 0, 64, 48)), chunk(b"strf", body))
picture = open(f"{folder}/frame.jpg", "rb").read()
words = open(f"{folder}/../srt/words.srt", "rb").read()
title = "Korean\0".encode("utf-16-le")
subtitle = b"GAB2\0" + struct.pack("<HI", 2, len(title)) + title + struct.pack("<HI", 4, len(words)) + words
header = chunk(b"avih", struct.pack("<14I", 1000000, 0, 0, 0, 1, 0, 2, 0, 64, 48, 0, 0, 0, 0))
video = stream(b"vids", b"MJPG", struct.pack("<IiiHH4sIiiII", 40, 64, 48, 1, 24, b"MJPG", 64 * 48 * 3, 0, 0, 0, 0))
movie = group(b"movi", chunk(b"00dc", picture), chunk(b"01tx", subtitle), *[chunk(b"00dc", picture)] * 2)
body = b"AVI " + group(b"hdrl", header, video, stream(b"txts", b"\0\0\0\0", b"")) + movie
open(f"{folder}/clip.avi", "wb").write(chunk(b"RIFF", body))
PY
rm "$out/withSubtitles/frame.jpg"
extensions="$(sed -nE 's/^ *(VIDEO|AUDIO)\(setOf\((.*)\)\),$/\2/p' "$viewer_kinds" | tr -d '",')"
test "$(wc -w <<< "$extensions")" -ge 18
for extension in $extensions; do
    compgen -G "$out/*/*.$extension" > /dev/null || { echo "no sample for .$extension" >&2; exit 1; }
done
