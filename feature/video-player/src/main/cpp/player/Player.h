#pragma once

#include <jni.h>

#include <atomic>
#include <cstdint>
#include <optional>
#include <string>
#include <thread>
#include <vector>

extern "C" {
#include <libavformat/avformat.h>
}

#include "AudioOutput.h"
#include "AudioRenderer.h"
#include "Demuxer.h"
#include "MediaStreams.h"
#include "Playback.h"
#include "SeekController.h"
#include "SubtitleCues.h"
#include "Tracks.h"
#include "VideoRenderer.h"
#include "VideoWindow.h"

namespace clip {

class Player {
public:
    explicit Player(JavaVM *vm);
    ~Player();

    bool open(const std::string &path);
    void inheritDecoderChoice(const Player &previous);
    void setSurface(JNIEnv *env, jobject surface);
    void play();
    void pause();
    bool isPlaying() const;
    bool isSeeking() const;
    bool isEnded() const;
    void seekTo(int64_t positionMs, SeekMode mode);
    void setSpeed(double speed);
    int64_t positionMs() const;
    int64_t durationMs() const;
    int videoWidth() const;
    int videoHeight() const;
    int viewRotation() const;
    const std::vector<StreamInfo> &tracks() const;
    int audioTrack() const;
    bool selectAudioTrack(int streamIndex);
    std::string subtitleText(int streamIndex, int64_t positionMs) const;
    void release();

private:
    std::optional<VideoSource> describeVideo(int videoStream);
    int openTracks(int videoStream);
    void startThreads(int videoStream, const VideoSource &video, int audioStream);

    JavaVM *vm_;

    AVFormatContext *fmt_ = nullptr;
    TrackTable tracks_;
    AudioTrackSelector audioTrack_;
    SubtitleDecoders subtitleDecoders_;
    SubtitleCues subtitleCues_;

    Playback playback_;
    VideoWindow window_;
    AudioOutput audioOutput_;
    std::atomic<bool> opened_{false};

    int64_t durationMs_ = 0;
    int videoWidth_ = 0;
    int videoHeight_ = 0;
    int viewRotation_ = 0;

    std::optional<Demuxer> demuxer_;
    std::optional<VideoRenderer> video_;
    std::optional<AudioRenderer> audio_;
    std::thread demuxThread_;
    std::thread videoThread_;
    std::thread audioThread_;
};

}
