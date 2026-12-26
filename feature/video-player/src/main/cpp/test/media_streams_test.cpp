#include "MediaStreams.h"

#include <cassert>
#include <cstdio>
#include <optional>
#include <vector>

using clip::StreamInfo;
using clip::StreamKind;

namespace {

std::vector<StreamInfo> probe(const char *path) {
    AVFormatContext *fmt = nullptr;
    assert(avformat_open_input(&fmt, path, nullptr, nullptr) == 0);
    assert(avformat_find_stream_info(fmt, nullptr) >= 0);
    std::vector<StreamInfo> streams = clip::probeStreams(fmt);
    avformat_close_input(&fmt);
    return streams;
}

void subtitleTracksCarryTheirLanguageAndWhetherToShowThem(const char *path) {
    std::vector<StreamInfo> streams = probe(path);
    assert(streams.size() == 4);

    const StreamInfo &plain = streams[1];
    assert(plain.kind == StreamKind::Subtitle && plain.language == "eng");
    assert(!plain.isDefault && !plain.forced);

    const StreamInfo &preferred = streams[2];
    assert(preferred.kind == StreamKind::Subtitle && preferred.language == "kor");
    assert(preferred.isDefault && !preferred.forced);

    const StreamInfo &signs = streams[3];
    assert(signs.kind == StreamKind::Subtitle && signs.language == "eng");
    assert(!signs.isDefault && signs.forced);
}

void aVideoIsMeasuredWithoutPlayingIt(const char *video, const char *sound) {
    std::optional<int64_t> length = clip::videoLengthMs(video);
    assert(length && *length >= 1900 && *length <= 2100);
    assert(!clip::videoLengthMs(sound));
    assert(!clip::videoLengthMs("missing.mp4"));
}

}

int main(int argc, char **argv) {
    assert(argc == 3);
    subtitleTracksCarryTheirLanguageAndWhetherToShowThem(argv[1]);
    aVideoIsMeasuredWithoutPlayingIt(argv[1], argv[2]);
    std::puts("MediaStreams tests: all passed");
    return 0;
}
