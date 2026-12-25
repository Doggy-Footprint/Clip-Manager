#pragma once

#include <cstdint>
#include <functional>
#include <string>

namespace clip {

enum class ExportStatus { Done, Cancelled, Unreadable, NothingToExport, NoSpace, WriteFailed };

using KeepGoing = std::function<bool(double fraction)>;

constexpr int64_t kUntilTheEnd = -1;

struct GifClip {
    int64_t startMs;
    int64_t endMs;
    int maxSide;
    int framesPerSecond;
};

constexpr int kDefaultAudioStream = -1;

ExportStatus exportFrame(const std::string &source, int64_t positionMs, int maxSide, const std::string &target,
                         const KeepGoing &keepGoing);

ExportStatus exportGif(const std::string &source, const GifClip &clip, const std::string &target,
                       const KeepGoing &keepGoing);

ExportStatus exportMp3(const std::string &source, int audioStream, const std::string &target,
                       const KeepGoing &keepGoing);

}
