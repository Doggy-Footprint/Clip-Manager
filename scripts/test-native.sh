#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

PLAYER_DIR="$REPO_ROOT/feature/video-player/src/main/cpp/player"
TEST_DIR="$REPO_ROOT/feature/video-player/src/main/cpp/test"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

run_test() {
    local name="$1"
    shift
    local sources=("$TEST_DIR/$name.cpp")
    for impl in "$@"; do
        sources+=("$PLAYER_DIR/$impl")
    done
    for source in "${sources[@]}"; do
        if [ ! -f "$source" ]; then
            echo "test-native.sh: missing source: $source" >&2
            exit 1
        fi
    done
    c++ -std=c++17 -O2 -pthread -I "$PLAYER_DIR" "${sources[@]}" -o "$TMP_DIR/$name"
    "$TMP_DIR/$name"
}

build_ffmpeg_test() {
    local name="$1"
    shift
    local sources=("$TEST_DIR/$name.cpp")
    for impl in "$@"; do
        sources+=("$PLAYER_DIR/$impl")
    done
    local ffmpeg_flags
    ffmpeg_flags="$(pkg-config --cflags --libs libavformat libavcodec libswresample libswscale libavutil)"
    c++ -std=c++17 -O2 -pthread -I "$PLAYER_DIR" "${sources[@]}" $ffmpeg_flags -o "$TMP_DIR/$name"
}

channel_switch_fixture() {
    local out="$TMP_DIR/channel_switch.ts"
    ffmpeg -hide_banner -loglevel error -f lavfi -i "sine=frequency=440:duration=5" -ac 6 -c:a ac3 -f mpegts "$TMP_DIR/surround.ts"
    ffmpeg -hide_banner -loglevel error -f lavfi -i "sine=frequency=440:duration=5" -ac 2 -c:a ac3 -output_ts_offset 5 -f mpegts "$TMP_DIR/stereo.ts"
    cat "$TMP_DIR/surround.ts" "$TMP_DIR/stereo.ts" > "$out"
    echo "$out"
}

subtitle_dispositions_fixture() {
    local out="$TMP_DIR/subtitle_dispositions.mkv"
    printf '1\n00:00:01,000 --> 00:00:02,000\nENGLISH\n' > "$TMP_DIR/plain.srt"
    printf '1\n00:00:01,000 --> 00:00:02,000\nKOREAN\n' > "$TMP_DIR/preferred.srt"
    printf '1\n00:00:01,000 --> 00:00:02,000\nSIGNS\n' > "$TMP_DIR/signs.srt"
    ffmpeg -hide_banner -loglevel error -f lavfi -i "testsrc2=size=160x120:rate=10:duration=2" \
        -i "$TMP_DIR/plain.srt" -i "$TMP_DIR/preferred.srt" -i "$TMP_DIR/signs.srt" -map 0 -map 1 -map 2 -map 3 \
        -c:v mpeg4 -c:s srt -metadata:s:s:0 language=eng -metadata:s:s:1 language=kor -metadata:s:s:2 language=eng \
        -disposition:s:0 0 -disposition:s:1 default -disposition:s:2 forced "$out"
    echo "$out"
}

keyframe_index_fixture() {
    local out="$TMP_DIR/keyframe_index.ts"
    ffmpeg -hide_banner -loglevel error -f lavfi -i "testsrc2=size=160x120:rate=10:duration=4" \
        -f lavfi -i "sine=frequency=440:duration=4" -c:v mpeg2video -g 10 -c:a aac -f mpegts "$out"
    echo "$out"
}

run_test seek_controller_test
run_test seek_landing_test
run_test disposable_pictures_test
run_test clock_test
run_test time_stretch_test TimeStretch.cpp
run_test tracks_test
run_test subtitle_cues_test SubtitleCues.cpp
run_test utf16_test
run_test display_geometry_test
run_test audio_writer_test
run_test frame_pacer_test
run_test media_timeline_test
run_test decode_timestamps_test
run_test playback_end_test
run_test first_output_watchdog_test
build_ffmpeg_test audio_decoder_test AudioDecoder.cpp
"$TMP_DIR/audio_decoder_test" "$(channel_switch_fixture)"
build_ffmpeg_test packet_queue_test
"$TMP_DIR/packet_queue_test"
build_ffmpeg_test seek_start_gate_test
"$TMP_DIR/seek_start_gate_test"
build_ffmpeg_test keyframe_index_test KeyframeIndex.cpp
"$TMP_DIR/keyframe_index_test" "$(keyframe_index_fixture)"
build_ffmpeg_test media_streams_test MediaStreams.cpp SubtitleCues.cpp
"$TMP_DIR/media_streams_test" "$(subtitle_dispositions_fixture)" "$TMP_DIR/stereo.ts"
run_test gif_palette_test ../export/GifPalette.cpp
build_ffmpeg_test media_export_test AudioDecoder.cpp KeyframeIndex.cpp ../export/FrameExport.cpp ../export/GifExport.cpp \
    ../export/GifPalette.cpp ../export/MediaOutput.cpp ../export/Mp3Export.cpp ../export/UprightScaler.cpp ../export/VideoFrames.cpp
bash "$TEST_DIR/media_export_fixtures.sh" "$TMP_DIR/media"
mkdir "$TMP_DIR/exports"
"$TMP_DIR/media_export_test" "$TMP_DIR/media" "$TMP_DIR/exports"
build_ffmpeg_test media_input_test
bash "$TEST_DIR/media_input_fixtures.sh" "$TMP_DIR/formats" \
    "$REPO_ROOT/core/model/src/main/java/com/doggy/clip_manager/core/model/ViewerKind.kt"
"$TMP_DIR/media_input_test" "$TMP_DIR/formats"
