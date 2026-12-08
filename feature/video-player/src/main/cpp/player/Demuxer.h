#pragma once

#include <cstdint>

extern "C" {
#include <libavformat/avformat.h>
}

#include "KeyframeIndex.h"
#include "MediaStreams.h"
#include "Playback.h"
#include "SeekController.h"
#include "SeekStartGate.h"
#include "SubtitleCues.h"
#include "Tracks.h"

namespace clip {

class Demuxer {
public:
    Demuxer(Playback &playback, AVFormatContext *fmt, int videoStream, bool hasAudio, const TrackTable &tracks,
            SubtitleDecoders &subtitles, SubtitleCues &cues);
    Demuxer(const Demuxer &) = delete;
    Demuxer &operator=(const Demuxer &) = delete;

    void run();

private:
    void executeSeek(const SeekRequest &request);
    bool queuesFull() const;
    void waitForRoom();
    void readPacket();
    void endStream(int readResult);
    void route(AVPacket *packet);
    void routeVideo(AVPacket *packet);
    void routeAudio(AVPacket *packet);

    Playback &playback_;
    AVFormatContext *fmt_;
    int videoStream_;
    AVRational videoTimeBase_;
    bool isMpegTs_;
    bool hasAudio_;
    const TrackTable &tracks_;
    SubtitleDecoders &subtitles_;
    SubtitleCues &cues_;
    KeyframeIndex keyframes_;
    SeekStartGate start_;
    uint64_t generation_ = 0;
    bool endOfStreamQueued_ = false;
};

bool isMpegTs(const AVFormatContext *fmt);

}
