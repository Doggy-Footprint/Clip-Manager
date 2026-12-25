#pragma once

extern "C" {
#include <libavformat/avformat.h>
}

#include <cstdint>
#include <functional>
#include <map>
#include <optional>

namespace clip {

bool isMpegTs(const AVFormatContext *fmt);

struct KeyframeEntry {
    int64_t pts;
    int64_t pos;
};

class KeyframeIndex {
public:
    void record(const AVPacket *packet);
    void breakRun() { lastPts_ = AV_NOPTS_VALUE; }
    std::optional<KeyframeEntry> findAtOrBefore(AVFormatContext *fmt, int streamIndex, int64_t targetPts,
                                                const std::function<bool()> &abandoned);

private:
    std::map<int64_t, int64_t> index_;
    int64_t maxInterval_ = 0;
    int64_t lastPts_ = AV_NOPTS_VALUE;
};

}
