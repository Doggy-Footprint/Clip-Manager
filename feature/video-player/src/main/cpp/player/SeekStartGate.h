#pragma once

#include <cstdint>
#include <optional>

extern "C" {
#include <libavutil/avutil.h>
#include <libavutil/mathematics.h>
}

namespace clip {

class SeekStartGate {
public:
    explicit SeekStartGate(AVRational videoTimeBase) : videoTimeBase_(videoTimeBase) {}

    void restart(std::optional<int64_t> exactStartMicros) {
        awaitingKeyframe_ = true;
        firstKeyframePts_ = AV_NOPTS_VALUE;
        exactStartMicros_ = exactStartMicros;
    }

    bool admitVideo(bool keyframe, int64_t pts, int64_t dts) {
        if (!awaitingKeyframe_) return true;
        if (!keyframe) return false;
        awaitingKeyframe_ = false;
        firstKeyframePts_ = pts != AV_NOPTS_VALUE ? pts : dts;
        return true;
    }

    bool admitAudio(int64_t pts, AVRational timeBase) {
        bool beforeStart = exactStartMicros_
                                   ? isBefore(pts, timeBase, *exactStartMicros_, AVRational{1, AV_TIME_BASE})
                                   : awaitingKeyframe_ || isBefore(pts, timeBase, firstKeyframePts_, videoTimeBase_);
        if (beforeStart) return false;
        firstKeyframePts_ = AV_NOPTS_VALUE;
        return true;
    }

private:
    static bool isBefore(int64_t pts, AVRational timeBase, int64_t startPts, AVRational startTimeBase) {
        return pts != AV_NOPTS_VALUE && startPts != AV_NOPTS_VALUE &&
               av_compare_ts(pts, timeBase, startPts, startTimeBase) < 0;
    }

    AVRational videoTimeBase_;
    bool awaitingKeyframe_ = false;
    int64_t firstKeyframePts_ = AV_NOPTS_VALUE;
    std::optional<int64_t> exactStartMicros_;
};

}
