#include "Player.h"

#include <android/native_window_jni.h>

#include <algorithm>
#include <chrono>
#include <cmath>

#include "CodecMap.h"
#include "DisplayGeometry.h"
#include "PlayerLog.h"

extern "C" {
#include <libavutil/display.h>
}

namespace clip {

namespace {
constexpr std::chrono::milliseconds kSurfaceApplyTimeout{500};
constexpr double kMinSpeed = 0.25;
constexpr double kMaxSpeed = 2.0;
constexpr int kFallbackSampleRate = 44100;

const char *kindName(StreamKind kind) { return kind == StreamKind::Audio ? "audio" : "subtitle"; }

double displayMatrixRotation(const AVStream *stream) {
    size_t size = 0;
    const uint8_t *matrix = av_stream_get_side_data(stream, AV_PKT_DATA_DISPLAYMATRIX, &size);
    if (matrix == nullptr || size < 9 * sizeof(int32_t)) return NAN;
    return av_display_rotation_get(reinterpret_cast<const int32_t *>(matrix));
}

int64_t streamEndMs(const AVStream *stream, const MediaTimeline &timeline, int64_t containerDurationMs) {
    if (stream->start_time == AV_NOPTS_VALUE || stream->duration == AV_NOPTS_VALUE) return containerDurationMs;
    double endSeconds = (stream->start_time + stream->duration) * av_q2d(stream->time_base);
    return static_cast<int64_t>(timeline.positionSeconds(endSeconds) * 1000);
}

double millis(std::chrono::steady_clock::duration duration) {
    return std::chrono::duration<double, std::milli>(duration).count();
}
}

Player::Player(JavaVM *vm) : vm_(vm) {}

Player::~Player() { release(); }

bool Player::open(const std::string &path) {
    if (avformat_open_input(&fmt_, path.c_str(), nullptr, nullptr) != 0) {
        return false;
    }
    if (avformat_find_stream_info(fmt_, nullptr) < 0) {
        avformat_close_input(&fmt_);
        return false;
    }
    int videoStream = av_find_best_stream(fmt_, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
    std::optional<VideoSource> video = videoStream >= 0 ? describeVideo(videoStream) : std::nullopt;
    if (!video) {
        avformat_close_input(&fmt_);
        return false;
    }
    int audioStream = openTracks(videoStream);

    durationMs_ = fmt_->duration > 0 ? fmt_->duration / 1000 : 0;
    playback_.timeline = MediaTimeline(fmt_->start_time != AV_NOPTS_VALUE ? fmt_->start_time : 0);
    video->durationMs = durationMs_;
    video->endMs = streamEndMs(fmt_->streams[videoStream], playback_.timeline, durationMs_);
    LOGI("timeline start_us=%lld duration_ms=%lld video_end_ms=%lld",
         static_cast<long long>(playback_.timeline.streamMicros(0)), static_cast<long long>(durationMs_),
         static_cast<long long>(video->endMs));
    startThreads(videoStream, *video, audioStream);
    return true;
}

std::optional<VideoSource> Player::describeVideo(int videoStream) {
    AVStream *stream = fmt_->streams[videoStream];
    const AVCodecParameters *params = stream->codecpar;
    AVRational sar = av_guess_sample_aspect_ratio(fmt_, stream, nullptr);
    DisplayGeometry geometry = displayGeometry(params->width, params->height, sar.num, sar.den,
                                               displayMatrixRotation(stream));
    videoWidth_ = geometry.width;
    videoHeight_ = geometry.height;
    int rotation = geometry.clockwiseDegrees;
    viewRotation_ = VideoWindow::rotatesBuffers() ? 0 : rotation;
    LOGI("video geometry coded=%dx%d display=%dx%d rotation=%d view_rotation=%d", params->width, params->height,
         videoWidth_, videoHeight_, rotation, viewRotation_);
    if (!mediaCodecMimeFor(params->codec_id) && !avcodec_find_decoder(params->codec_id)) return std::nullopt;
    return VideoSource{params, stream->time_base, isMpegTs(fmt_), rotation, viewRotation_, 0, 0};
}

int Player::openTracks(int videoStream) {
    tracks_ = TrackTable(videoStream, probeStreams(fmt_));
    for (const StreamInfo &track : tracks_.tracks()) {
        LOGI("track stream=%d kind=%s playable=%d default=%d forced=%d language=%s title=%s", track.index,
             kindName(track.kind), track.playable ? 1 : 0, track.isDefault ? 1 : 0, track.forced ? 1 : 0,
             track.language.c_str(), track.title.c_str());
    }
    int audioStream = tracks_.initialAudio(av_find_best_stream(fmt_, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0));
    audioTrack_.select(audioStream);
    subtitleDecoders_.open(fmt_, tracks_);
    return audioStream;
}

void Player::startThreads(int videoStream, const VideoSource &video, int audioStream) {
    bool hasAudio = audioStream >= 0;
    playback_.clock.set(0.0);
    playback_.end.emplace(hasAudio);
    demuxer_.emplace(playback_, fmt_, videoStream, hasAudio, tracks_, subtitleDecoders_, subtitleCues_);
    video_.emplace(playback_, window_, video);
    if (hasAudio) {
        int sampleRate = fmt_->streams[audioStream]->codecpar->sample_rate;
        audio_.emplace(playback_, audioOutput_, audioTrack_, vm_, fmt_,
                       sampleRate > 0 ? sampleRate : kFallbackSampleRate);
    }
    opened_ = true;
    playback_.running = true;
    demuxThread_ = std::thread([this] { demuxer_->run(); });
    videoThread_ = std::thread([this] { video_->run(); });
    if (hasAudio) audioThread_ = std::thread([this] { audio_->run(); });
}

void Player::setSurface(JNIEnv *env, jobject surface) {
    ANativeWindow *newWindow = surface != nullptr ? ANativeWindow_fromSurface(env, surface) : nullptr;
    window_.set(newWindow);
    playback_.surfaceChanged = true;
    playback_.wake.notify();
    auto start = std::chrono::steady_clock::now();
    bool applied = playback_.wake.waitFor(kSurfaceApplyTimeout, [this] { return !opened_ || !playback_.surfaceChanged; });
    LOGI("surface set window=%d applied=%d wait_ms=%.1f", newWindow != nullptr ? 1 : 0, applied ? 1 : 0,
         millis(std::chrono::steady_clock::now() - start));
}

void Player::play() {
    if (!opened_) return;
    playback_.playing = true;
    playback_.clock.resume();
    audioOutput_.start();
    playback_.wake.notify();
}

void Player::pause() {
    if (!opened_) return;
    playback_.playing = false;
    playback_.clock.pause();
    audioOutput_.stop();
    playback_.wake.notify();
}

bool Player::isPlaying() const { return playback_.playing; }

bool Player::isSeeking() const { return opened_ && playback_.seeks.isSeeking(); }

bool Player::isEnded() const {
    return opened_ && playback_.end->ended(playback_.seeks.generation(), playback_.clock.get());
}

void Player::seekTo(int64_t positionMs, SeekMode mode) {
    if (!opened_) return;
    uint64_t generation = playback_.seeks.request(positionMs, mode);
    playback_.wake.notify();
    LOGI("seek request generation=%llu positionMs=%lld mode=%d",
         static_cast<unsigned long long>(generation), static_cast<long long>(positionMs), static_cast<int>(mode));
}

void Player::setSpeed(double speed) {
    if (!std::isfinite(speed)) return;
    double clamped = std::clamp(speed, kMinSpeed, kMaxSpeed);
    playback_.clock.setRate(clamped);
    LOGI("playback speed set speed=%.2f", clamped);
}

int64_t Player::positionMs() const {
    if (!opened_) return 0;
    if (isEnded()) return std::max(durationMs_, playback_.positionMs.load());
    return playback_.seeks.positionMs(playback_.positionMs.load());
}

int64_t Player::durationMs() const { return opened_ ? durationMs_ : 0; }

int Player::videoWidth() const { return opened_ ? videoWidth_ : 0; }

int Player::videoHeight() const { return opened_ ? videoHeight_ : 0; }

int Player::viewRotation() const { return opened_ ? viewRotation_ : 0; }

const std::vector<StreamInfo> &Player::tracks() const { return tracks_.tracks(); }

int Player::audioTrack() const { return opened_ ? audioTrack_.selected() : -1; }

bool Player::selectAudioTrack(int streamIndex) {
    bool accepted = opened_ && tracks_.isPlayableAudio(streamIndex);
    if (accepted) audioTrack_.select(streamIndex);
    LOGI("audio track select stream=%d accepted=%d", streamIndex, accepted ? 1 : 0);
    return accepted;
}

std::string Player::subtitleText(int streamIndex, int64_t positionMs) const {
    return opened_ ? subtitleCues_.textAt(streamIndex, playback_.timeline.streamMs(positionMs)) : "";
}

void Player::release() {
    if (!opened_ && !playback_.running) return;
    playback_.running = false;
    playback_.playing = false;
    playback_.wake.notify();
    if (demuxThread_.joinable()) demuxThread_.join();
    if (videoThread_.joinable()) videoThread_.join();
    if (audioThread_.joinable()) audioThread_.join();

    if (video_) video_->closeDecoder();
    subtitleDecoders_.close();
    audioOutput_.close();
    window_.set(nullptr);
    if (fmt_) avformat_close_input(&fmt_);
    opened_ = false;
}

}
