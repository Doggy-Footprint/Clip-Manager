#pragma once

#include <android/native_window.h>
#include <jni.h>
#include <media/NdkMediaCodec.h>

#include <atomic>
#include <map>
#include <optional>
#include <chrono>
#include <string>
#include <thread>
#include <vector>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavcodec/bsf.h>
#include <libavformat/avformat.h>
#include <libswscale/swscale.h>
}

#include "AudioOutput.h"
#include "Clock.h"
#include "DecodeTimestamps.h"
#include "DisposablePictures.h"
#include "FramePacer.h"
#include "MediaStreams.h"
#include "MediaTimeline.h"
#include "PacketQueue.h"
#include "PlaybackEnd.h"
#include "SeekController.h"
#include "SeekLanding.h"
#include "SubtitleCues.h"
#include "Tracks.h"
#include "Wakeup.h"

namespace clip {

class Player {
public:
    explicit Player(JavaVM *vm);
    ~Player();

    bool open(const std::string &path);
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
    const std::vector<StreamInfo> &tracks() const;
    int audioTrack() const;
    bool selectAudioTrack(int streamIndex);
    std::string subtitleText(int streamIndex, int64_t positionMs) const;
    void release();

private:
    struct AudioHost;

    struct LandingWork {
        int inputsQueued = 0;
        int outputsDequeued = 0;
        int outputsUnrendered = 0;
        int maxInFlight = 0;
        int inputTimeouts = 0;
        int outputTimeouts = 0;
        std::chrono::steady_clock::duration inputWait{};
        std::chrono::steady_clock::duration outputWait{};
        std::chrono::steady_clock::duration flush{};
        int framesDecoded = 0;
        int framesHeld = 0;
        int disposableSkipped = 0;
    };

    void demuxLoop();
    void videoLoop();
    void audioLoop();

    void executeSeek(const SeekRequest &request);
    void beginLanding(uint64_t generation);
    void land(double pts, uint64_t generation);
    bool awaitFrameDemand(uint64_t generation);
    bool queuesFull() const;
    bool skipsDisposable(const AVPacket *packet) const;
    struct KeyframeEntry { int64_t pts; int64_t pos; };
    std::optional<KeyframeEntry> findKeyframeAtOrBefore(int64_t targetPts, uint64_t generation);
    void recordVideoPacket(const AVPacket *packet);
    bool initVideoDecoder(AVCodecParameters *params);
    void closeVideoDecoder();
    void renderHwFrame(AVPacket *packet, uint64_t generation);
    void feedAndDrainHw(AVPacket *packet, uint64_t generation);
    bool queueHwInput(AVPacket *packet);
    ssize_t dequeueHwInput(int64_t timeoutUs);
    ssize_t dequeueHwOutput(AMediaCodecBufferInfo *info, int64_t timeoutUs);
    void releaseHwOutput(ssize_t index, bool render);
    bool drainHwOutput(uint64_t generation, int64_t timeoutUs);
    bool drainReadyHwOutputs(uint64_t generation);
    void endHwStream(uint64_t generation);
    void releaseHeldHwOutput();
    bool hwDecoderStalled();
    void renderSwFrame(AVFrame *frame);

    JavaVM *vm_;

    AVFormatContext *fmt_ = nullptr;
    int videoStreamIndex_ = -1;
    AVRational videoTimeBase_{1, 1};
    TrackTable tracks_;
    AudioTrackSelector audioTrack_;
    SubtitleDecoders subtitleDecoders_;
    SubtitleCues subtitleCues_;

    Wakeup wake_;
    PacketQueue videoQueue_{wake_};
    PacketQueue audioQueue_{wake_};
    SeekController seekController_;
    Clock clock_;

    std::atomic<bool> opened_{false};
    std::atomic<bool> running_{false};
    std::atomic<bool> playing_{false};
    std::atomic<bool> pendingImmediateFrame_{false};
    std::atomic<bool> surfaceChanged_{false};
    std::atomic<int64_t> positionMs_{0};
    SeekLanding landing_{SeekMode::Exact, 0, 0};
    std::optional<PlaybackEnd> playbackEnd_;
    DisposablePictures disposablePictures_;
    int64_t videoEndMs_ = 0;
    uint64_t landingGeneration_ = 0;
    LandingWork landingWork_;
    FramePacer pacer_{clock_, seekController_, running_, playing_};
    int64_t durationMs_ = 0;
    MediaTimeline timeline_;
    int videoWidth_ = 0;
    int videoHeight_ = 0;
    int videoRotation_ = 0;
    std::chrono::steady_clock::time_point seekStart_{};

    std::thread demuxThread_;
    std::thread videoThread_;
    std::thread audioThread_;

    std::mutex windowMutex_;
    ANativeWindow *window_ = nullptr;

    AVCodecParameters *videoParams_ = nullptr;

    bool isMpegTs_ = false;
    std::map<int64_t, int64_t> keyframeIndex_;
    int64_t maxKeyframeInterval_ = 0;
    int64_t lastKeyframePts_ = AV_NOPTS_VALUE;
    bool awaitingVideoKeyframe_ = false;
    int64_t firstKeyframePts_ = AV_NOPTS_VALUE;
    int64_t exactAudioStartMicros_ = AV_NOPTS_VALUE;
    bool useHwDecoder_ = false;
    bool hwDecoderDisabled_ = false;
    bool hwOutputSeen_ = false;
    bool hwInputQueued_ = false;
    bool hwStreamEnded_ = false;
    ssize_t heldHwOutput_ = -1;
    std::chrono::steady_clock::duration hwTimeWithoutOutput_{};
    DecodeTimestamps decodeTimestamps_;
    AMediaCodec *videoCodec_ = nullptr;
    AVCodecContext *videoCtx_ = nullptr;
    AVBSFContext *bsf_ = nullptr;
    struct SwsContext *sws_ = nullptr;
    std::vector<uint8_t> unturnedRgba_;

    bool hasAudio_ = false;
    int audioOutputRate_ = 0;
    AudioOutput audioOutput_;
};

}
