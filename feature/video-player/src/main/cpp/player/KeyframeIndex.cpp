#include "KeyframeIndex.h"

#include <algorithm>
#include <cstring>
#include <iterator>

namespace clip {

bool isMpegTs(const AVFormatContext *fmt) {
    return fmt->iformat && fmt->iformat->name && std::strstr(fmt->iformat->name, "mpegts");
}

void KeyframeIndex::record(const AVPacket *packet) {
    if (!(packet->flags & AV_PKT_FLAG_KEY) || packet->pos < 0) return;
    int64_t pts = packet->pts != AV_NOPTS_VALUE ? packet->pts : packet->dts;
    if (pts == AV_NOPTS_VALUE) return;
    index_[pts] = packet->pos;
    if (lastPts_ != AV_NOPTS_VALUE && pts > lastPts_) {
        maxInterval_ = std::max(maxInterval_, pts - lastPts_);
    }
    lastPts_ = pts;
}

std::optional<KeyframeEntry> KeyframeIndex::findAtOrBefore(AVFormatContext *fmt, int streamIndex, int64_t requestedPts,
                                                           const std::function<bool()> &abandoned) {
    AVStream *stream = fmt->streams[streamIndex];
    int64_t startPts = stream->start_time != AV_NOPTS_VALUE ? stream->start_time : 0;
    int64_t targetPts = std::max(requestedPts, startPts);
    auto it = index_.upper_bound(targetPts);
    if (it != index_.begin()) {
        auto prev = std::prev(it);
        bool nextKnown = it != index_.end() && it->first - prev->first <= maxInterval_;
        if (maxInterval_ > 0 && (nextKnown || targetPts - prev->first <= maxInterval_)) {
            return KeyframeEntry{prev->first, prev->second};
        }
    }

    int64_t window = maxInterval_ > 0 ? maxInterval_ : av_rescale_q(2, AVRational{1, 1}, stream->time_base);
    AVPacket *packet = av_packet_alloc();
    std::optional<KeyframeEntry> best;
    while (!abandoned()) {
        int64_t probeFrom = std::max(startPts, targetPts - window);
        if (probeFrom == startPts) {
            av_seek_frame(fmt, streamIndex, 0, AVSEEK_FLAG_BYTE);
        } else {
            av_seek_frame(fmt, streamIndex, probeFrom, AVSEEK_FLAG_BACKWARD);
        }
        lastPts_ = AV_NOPTS_VALUE;
        while (av_read_frame(fmt, packet) >= 0) {
            bool isVideo = packet->stream_index == streamIndex;
            int64_t pts = packet->pts != AV_NOPTS_VALUE ? packet->pts : packet->dts;
            if (isVideo) record(packet);
            av_packet_unref(packet);
            if (!isVideo || pts == AV_NOPTS_VALUE) continue;
            if (pts > targetPts) break;
            if (abandoned()) break;
        }
        auto found = index_.upper_bound(targetPts);
        if (found != index_.begin() && std::prev(found)->first >= probeFrom) {
            best = KeyframeEntry{std::prev(found)->first, std::prev(found)->second};
            break;
        }
        if (probeFrom == startPts) break;
        window *= 2;
    }
    av_packet_free(&packet);
    lastPts_ = AV_NOPTS_VALUE;
    return best;
}

}
