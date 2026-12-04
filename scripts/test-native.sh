#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

PLAYER_DIR="$REPO_ROOT/core/player/src/main/cpp/player"
TEST_DIR="$REPO_ROOT/core/player/src/main/cpp/test"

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
    ffmpeg_flags="$(pkg-config --cflags --libs libavformat libavcodec libswresample libavutil)"
    c++ -std=c++17 -O2 -pthread -I "$PLAYER_DIR" "${sources[@]}" $ffmpeg_flags -o "$TMP_DIR/$name"
}

channel_switch_fixture() {
    local out="$TMP_DIR/channel_switch.ts"
    ffmpeg -hide_banner -loglevel error -f lavfi -i "sine=frequency=440:duration=5" -ac 6 -c:a ac3 -f mpegts "$TMP_DIR/surround.ts"
    ffmpeg -hide_banner -loglevel error -f lavfi -i "sine=frequency=440:duration=5" -ac 2 -c:a ac3 -output_ts_offset 5 -f mpegts "$TMP_DIR/stereo.ts"
    cat "$TMP_DIR/surround.ts" "$TMP_DIR/stereo.ts" > "$out"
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
build_ffmpeg_test audio_decoder_test AudioDecoder.cpp
"$TMP_DIR/audio_decoder_test" "$(channel_switch_fixture)"
build_ffmpeg_test packet_queue_test
"$TMP_DIR/packet_queue_test"
