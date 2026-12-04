#include "Player.h"

#include <android/log.h>
#include <android/native_window_jni.h>
#include <dlfcn.h>

#include <algorithm>
#include <cmath>
#include <cstring>
#include <iterator>
#include <vector>

#include "AudioDecoder.h"
#include "CodecMap.h"
#include "DecoderGate.h"
#include "DisplayGeometry.h"
#include "RotatedRgba.h"
#include "TimeStretch.h"

extern "C" {
#include <libavutil/display.h>
}

#define LOG_TAG "ClipPlayer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace clip {

namespace {
constexpr size_t kMaxQueuedPackets = 256;
constexpr std::chrono::milliseconds kHwFirstOutputTimeout{1000};
constexpr int64_t kHwWaitUs = 10000;
constexpr std::chrono::milliseconds kSurfaceApplyTimeout{500};
constexpr std::chrono::milliseconds kLandingGatePoll{10};
constexpr double kMinSpeed = 0.25;
constexpr double kMaxSpeed = 2.0;
constexpr int kStretchLogSeconds = 5;
constexpr int kAudioChannels = 2;
constexpr int kFallbackSampleRate = 44100;

const char *kindName(StreamKind kind) { return kind == StreamKind::Audio ? "audio" : "subtitle"; }

double displayMatrixRotation(const AVStream *stream) {
    size_t size = 0;
    const uint8_t *matrix = av_stream_get_side_data(stream, AV_PKT_DATA_DISPLAYMATRIX, &size);
    if (matrix == nullptr || size < 9 * sizeof(int32_t)) return NAN;
    return av_display_rotation_get(reinterpret_cast<const int32_t *>(matrix));
}

int32_t windowTransformFor(int clockwiseDegrees) {
    switch (clockwiseDegrees) {
        case 90: return ANATIVEWINDOW_TRANSFORM_ROTATE_90;
        case 180: return ANATIVEWINDOW_TRANSFORM_ROTATE_180;
        case 270: return ANATIVEWINDOW_TRANSFORM_ROTATE_270;
        default: return ANATIVEWINDOW_TRANSFORM_IDENTITY;
    }
}

std::optional<int64_t> microsOf(int64_t ticks, AVRational timeBase) {
    if (ticks == AV_NOPTS_VALUE) return std::nullopt;
    return av_rescale_q(ticks, timeBase, AVRational{1, 1000000});
}

bool isBefore(int64_t pts, AVRational timeBase, int64_t startPts, AVRational startTimeBase) {
    return pts != AV_NOPTS_VALUE && startPts != AV_NOPTS_VALUE && av_compare_ts(pts, timeBase, startPts, startTimeBase) < 0;
}

NalCodec nalCodecOf(AVCodecID id) {
    switch (id) {
        case AV_CODEC_ID_H264: return NalCodec::H264;
        case AV_CODEC_ID_HEVC: return NalCodec::Hevc;
        default: return NalCodec::Other;
    }
}

int64_t streamEndMs(const AVStream *stream, const MediaTimeline &timeline, int64_t containerDurationMs) {
    if (stream->start_time == AV_NOPTS_VALUE || stream->duration == AV_NOPTS_VALUE) return containerDurationMs;
    double endSeconds = (stream->start_time + stream->duration) * av_q2d(stream->time_base);
    return static_cast<int64_t>(timeline.positionSeconds(endSeconds) * 1000);
}

double millis(std::chrono::steady_clock::duration duration) {
    return std::chrono::duration<double, std::milli>(duration).count();
}

using SetBuffersTransformFn = int32_t (*)(ANativeWindow *, int32_t);

SetBuffersTransformFn setBuffersTransform() {
    static SetBuffersTransformFn fn = [] {
        void *android = dlopen("libandroid.so", RTLD_NOW);
        return android != nullptr
                       ? reinterpret_cast<SetBuffersTransformFn>(dlsym(android, "ANativeWindow_setBuffersTransform"))
                       : nullptr;
    }();
    return fn;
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

    videoStreamIndex_ = av_find_best_stream(fmt_, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
    if (videoStreamIndex_ < 0) {
        avformat_close_input(&fmt_);
        return false;
    }
    AVStream *videoStream = fmt_->streams[videoStreamIndex_];
    videoTimeBase_ = videoStream->time_base;
    videoParams_ = videoStream->codecpar;
    AVRational sar = av_guess_sample_aspect_ratio(fmt_, videoStream, nullptr);
    DisplayGeometry geometry = displayGeometry(videoParams_->width, videoParams_->height, sar.num, sar.den,
                                               displayMatrixRotation(videoStream));
    videoWidth_ = geometry.width;
    videoHeight_ = geometry.height;
    videoRotation_ = geometry.clockwiseDegrees;
    LOGI("video geometry coded=%dx%d display=%dx%d rotation=%d", videoParams_->width, videoParams_->height,
         videoWidth_, videoHeight_, videoRotation_);
    isMpegTs_ = fmt_->iformat && fmt_->iformat->name && std::strstr(fmt_->iformat->name, "mpegts");
    if (!mediaCodecMimeFor(videoParams_->codec_id) && !avcodec_find_decoder(videoParams_->codec_id)) {
        avformat_close_input(&fmt_);
        return false;
    }

    tracks_ = TrackTable(videoStreamIndex_, probeStreams(fmt_));
    for (const StreamInfo &track : tracks_.tracks()) {
        LOGI("track stream=%d kind=%s playable=%d default=%d forced=%d language=%s title=%s", track.index,
             kindName(track.kind), track.playable ? 1 : 0, track.isDefault ? 1 : 0, track.forced ? 1 : 0,
             track.language.c_str(), track.title.c_str());
    }
    int audioStream = tracks_.initialAudio(av_find_best_stream(fmt_, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0));
    audioTrack_.select(audioStream);
    hasAudio_ = audioStream >= 0;
    if (hasAudio_) {
        int sampleRate = fmt_->streams[audioStream]->codecpar->sample_rate;
        audioOutputRate_ = sampleRate > 0 ? sampleRate : kFallbackSampleRate;
    }
    subtitleDecoders_.open(fmt_, tracks_);

    durationMs_ = fmt_->duration > 0 ? fmt_->duration / 1000 : 0;
    timeline_ = MediaTimeline(fmt_->start_time != AV_NOPTS_VALUE ? fmt_->start_time : 0);
    videoEndMs_ = streamEndMs(videoStream, timeline_, durationMs_);
    disposablePictures_ = DisposablePictures(nalCodecOf(videoParams_->codec_id), videoParams_->extradata,
                                             static_cast<size_t>(std::max(videoParams_->extradata_size, 0)));
    LOGI("timeline start_us=%lld duration_ms=%lld video_end_ms=%lld",
         static_cast<long long>(timeline_.streamMicros(0)), static_cast<long long>(durationMs_),
         static_cast<long long>(videoEndMs_));
    clock_.set(0.0);
    playbackEnd_.emplace(hasAudio_);
    opened_ = true;
    running_ = true;
    demuxThread_ = std::thread(&Player::demuxLoop, this);
    videoThread_ = std::thread(&Player::videoLoop, this);
    if (hasAudio_) audioThread_ = std::thread(&Player::audioLoop, this);
    return true;
}

bool Player::initVideoDecoder(AVCodecParameters *params) {
    AVCodecID id = params->codec_id;
    const char *mime = mediaCodecMimeFor(id);
    useHwDecoder_ = false;
    hwOutputSeen_ = false;
    hwInputQueued_ = false;
    hwStreamEnded_ = false;
    heldHwOutput_ = -1;
    hwTimeWithoutOutput_ = {};
    decodeTimestamps_.flush();

    if (mime && !hwDecoderDisabled_) {
        bool alreadyAnnexB = fmt_->iformat != nullptr && fmt_->iformat->name != nullptr &&
                              std::strstr(fmt_->iformat->name, "mpegts") != nullptr;
        if ((id == AV_CODEC_ID_H264 || id == AV_CODEC_ID_HEVC) && !alreadyAnnexB) {
            const char *bsfName = id == AV_CODEC_ID_H264 ? "h264_mp4toannexb" : "hevc_mp4toannexb";
            const AVBitStreamFilter *filter = av_bsf_get_by_name(bsfName);
            if (filter && av_bsf_alloc(filter, &bsf_) == 0) {
                avcodec_parameters_copy(bsf_->par_in, params);
                if (av_bsf_init(bsf_) != 0) {
                    av_bsf_free(&bsf_);
                    bsf_ = nullptr;
                }
            }
        }

        AMediaFormat *format = AMediaFormat_new();
        AMediaFormat_setString(format, AMEDIAFORMAT_KEY_MIME, mime);
        AMediaFormat_setInt32(format, AMEDIAFORMAT_KEY_WIDTH, params->width);
        AMediaFormat_setInt32(format, AMEDIAFORMAT_KEY_HEIGHT, params->height);
        if (videoRotation_ != 0) AMediaFormat_setInt32(format, "rotation-degrees", videoRotation_);
        if (id != AV_CODEC_ID_H264 && id != AV_CODEC_ID_HEVC && params->extradata_size > 0) {
            AMediaFormat_setBuffer(format, "csd-0", params->extradata, params->extradata_size);
        }

        videoCodec_ = AMediaCodec_createDecoderByType(mime);
        if (videoCodec_) {
            std::lock_guard<std::mutex> lock(windowMutex_);
            media_status_t status = AMediaCodec_configure(videoCodec_, format, window_, nullptr, 0);
            if (status == AMEDIA_OK && AMediaCodec_start(videoCodec_) == AMEDIA_OK) {
                useHwDecoder_ = true;
            } else {
                AMediaCodec_delete(videoCodec_);
                videoCodec_ = nullptr;
            }
        }
        AMediaFormat_delete(format);
        if (!useHwDecoder_ && bsf_) {
            av_bsf_free(&bsf_);
            bsf_ = nullptr;
        }
    }

    if (!useHwDecoder_) {
        const AVCodec *codec = avcodec_find_decoder(id);
        if (!codec) return false;
        videoCtx_ = avcodec_alloc_context3(codec);
        avcodec_parameters_to_context(videoCtx_, params);
        if (avcodec_open2(videoCtx_, codec, nullptr) != 0) {
            avcodec_free_context(&videoCtx_);
            return false;
        }
    }
    return true;
}

void Player::setSurface(JNIEnv *env, jobject surface) {
    ANativeWindow *newWindow = surface != nullptr ? ANativeWindow_fromSurface(env, surface) : nullptr;
    {
        std::lock_guard<std::mutex> lock(windowMutex_);
        if (window_) ANativeWindow_release(window_);
        window_ = newWindow;
    }
    surfaceChanged_ = true;
    wake_.notify();
    auto start = std::chrono::steady_clock::now();
    bool applied = wake_.waitFor(kSurfaceApplyTimeout, [this] { return !opened_ || !surfaceChanged_; });
    LOGI("surface set window=%d applied=%d wait_ms=%.1f", newWindow != nullptr ? 1 : 0, applied ? 1 : 0,
         millis(std::chrono::steady_clock::now() - start));
}

void Player::play() {
    if (!opened_) return;
    playing_ = true;
    clock_.resume();
    audioOutput_.start();
    wake_.notify();
}

void Player::pause() {
    if (!opened_) return;
    playing_ = false;
    clock_.pause();
    audioOutput_.stop();
    wake_.notify();
}

bool Player::isPlaying() const { return playing_; }

bool Player::isSeeking() const { return opened_ && seekController_.isSeeking(); }

bool Player::isEnded() const { return opened_ && playbackEnd_->ended(seekController_.generation(), clock_.get()); }

void Player::seekTo(int64_t positionMs, SeekMode mode) {
    if (!opened_) return;
    uint64_t generation = seekController_.request(positionMs, mode);
    wake_.notify();
    LOGI("seek request generation=%llu positionMs=%lld mode=%d",
         static_cast<unsigned long long>(generation), static_cast<long long>(positionMs), static_cast<int>(mode));
}

void Player::setSpeed(double speed) {
    if (!std::isfinite(speed)) return;
    double clamped = std::clamp(speed, kMinSpeed, kMaxSpeed);
    clock_.setRate(clamped);
    LOGI("playback speed set speed=%.2f", clamped);
}

int64_t Player::positionMs() const {
    if (!opened_) return 0;
    if (isEnded()) return std::max(durationMs_, positionMs_.load());
    return seekController_.positionMs(positionMs_.load());
}

int64_t Player::durationMs() const { return opened_ ? durationMs_ : 0; }

int Player::videoWidth() const { return opened_ ? videoWidth_ : 0; }

int Player::videoHeight() const { return opened_ ? videoHeight_ : 0; }

const std::vector<StreamInfo> &Player::tracks() const { return tracks_.tracks(); }

int Player::audioTrack() const { return opened_ ? audioTrack_.selected() : -1; }

bool Player::selectAudioTrack(int streamIndex) {
    bool accepted = opened_ && tracks_.isPlayableAudio(streamIndex);
    if (accepted) audioTrack_.select(streamIndex);
    LOGI("audio track select stream=%d accepted=%d", streamIndex, accepted ? 1 : 0);
    return accepted;
}

std::string Player::subtitleText(int streamIndex, int64_t positionMs) const {
    return opened_ ? subtitleCues_.textAt(streamIndex, timeline_.streamMs(positionMs)) : "";
}

void Player::recordVideoPacket(const AVPacket *packet) {
    if (!(packet->flags & AV_PKT_FLAG_KEY) || packet->pos < 0) return;
    int64_t pts = packet->pts != AV_NOPTS_VALUE ? packet->pts : packet->dts;
    if (pts == AV_NOPTS_VALUE) return;
    keyframeIndex_[pts] = packet->pos;
    if (lastKeyframePts_ != AV_NOPTS_VALUE && pts > lastKeyframePts_) {
        maxKeyframeInterval_ = std::max(maxKeyframeInterval_, pts - lastKeyframePts_);
    }
    lastKeyframePts_ = pts;
}

std::optional<Player::KeyframeEntry> Player::findKeyframeAtOrBefore(int64_t targetPts, uint64_t generation) {
    auto it = keyframeIndex_.upper_bound(targetPts);
    if (it != keyframeIndex_.begin()) {
        auto prev = std::prev(it);
        bool nextKnown = it != keyframeIndex_.end() && it->first - prev->first <= maxKeyframeInterval_;
        if (maxKeyframeInterval_ > 0 && (nextKnown || targetPts - prev->first <= maxKeyframeInterval_)) {
            return KeyframeEntry{prev->first, prev->second};
        }
    }

    AVStream *stream = fmt_->streams[videoStreamIndex_];
    int64_t startPts = stream->start_time != AV_NOPTS_VALUE ? stream->start_time : 0;
    int64_t window = maxKeyframeInterval_ > 0
                             ? maxKeyframeInterval_
                             : av_rescale_q(2, AVRational{1, 1}, videoTimeBase_);
    AVPacket *packet = av_packet_alloc();
    std::optional<KeyframeEntry> best;
    while (running_ && !seekController_.isStale(generation)) {
        int64_t probeFrom = std::max(startPts, targetPts - window);
        av_seek_frame(fmt_, videoStreamIndex_, probeFrom, AVSEEK_FLAG_BACKWARD);
        lastKeyframePts_ = AV_NOPTS_VALUE;
        while (av_read_frame(fmt_, packet) >= 0) {
            bool isVideo = packet->stream_index == videoStreamIndex_;
            int64_t pts = packet->pts != AV_NOPTS_VALUE ? packet->pts : packet->dts;
            if (isVideo) recordVideoPacket(packet);
            av_packet_unref(packet);
            if (!isVideo || pts == AV_NOPTS_VALUE) continue;
            if (pts > targetPts) break;
            if (seekController_.isStale(generation)) break;
        }
        auto found = keyframeIndex_.upper_bound(targetPts);
        if (found != keyframeIndex_.begin() && std::prev(found)->first >= probeFrom) {
            best = KeyframeEntry{std::prev(found)->first, std::prev(found)->second};
            break;
        }
        if (probeFrom == startPts) break;
        window *= 2;
    }
    av_packet_free(&packet);
    lastKeyframePts_ = AV_NOPTS_VALUE;
    return best;
}

void Player::executeSeek(const SeekRequest &request) {
    seekStart_ = std::chrono::steady_clock::now();
    bool seeked = false;
    if (isMpegTs_) {
        int64_t targetPts =
                av_rescale_q(timeline_.streamMicros(request.positionMs), AVRational{1, AV_TIME_BASE}, videoTimeBase_);
        auto keyframe = findKeyframeAtOrBefore(targetPts, request.generation);
        if (seekController_.isStale(request.generation)) return;
        if (keyframe) {
            seeked = av_seek_frame(fmt_, videoStreamIndex_, keyframe->pos, AVSEEK_FLAG_BYTE) >= 0;
        }
    }
    if (!seeked) {
        av_seek_frame(fmt_, -1, timeline_.streamMicros(request.positionMs), AVSEEK_FLAG_BACKWARD);
    }
    lastKeyframePts_ = AV_NOPTS_VALUE;
    awaitingVideoKeyframe_ = true;
    firstKeyframePts_ = AV_NOPTS_VALUE;
    exactAudioStartMicros_ =
            request.mode == SeekMode::Exact ? timeline_.streamMicros(request.positionMs) : AV_NOPTS_VALUE;
    videoQueue_.flush();
    audioQueue_.flush();
    pendingImmediateFrame_ = true;
    LOGI("seek executed generation=%llu positionMs=%lld prepare_ms=%lld",
         static_cast<unsigned long long>(request.generation), static_cast<long long>(request.positionMs),
         static_cast<long long>(std::chrono::duration_cast<std::chrono::milliseconds>(
                 std::chrono::steady_clock::now() - seekStart_).count()));
}

void Player::beginLanding(uint64_t generation) {
    SeekRequest request = seekController_.latest();
    landing_ = SeekLanding(request.mode, request.positionMs, videoEndMs_);
    landingGeneration_ = generation;
    landingWork_ = LandingWork{};
    seekController_.markLandingProgress(generation);
}

void Player::land(double pts, uint64_t generation) {
    clock_.set(pts);
    positionMs_ = static_cast<int64_t>(pts * 1000);
    seekController_.markRendered(generation);
    pendingImmediateFrame_ = false;
    wake_.notify();
    auto latencyMs = static_cast<long long>(
            std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - seekStart_).count());
    auto positionMs = static_cast<long long>(positionMs_.load());
    const LandingWork &work = landingWork_;
    if (useHwDecoder_) {
        LOGI("first frame after seek latency_ms=%lld position_ms=%lld decoder=hw flush_ms=%.1f inputs_queued=%d "
             "outputs_unrendered=%d max_in_flight=%d input_timeouts=%d output_timeouts=%d input_wait_ms=%.1f "
             "output_wait_ms=%.1f disposable_skipped=%d",
             latencyMs, positionMs, millis(work.flush), work.inputsQueued, work.outputsUnrendered, work.maxInFlight,
             work.inputTimeouts, work.outputTimeouts, millis(work.inputWait), millis(work.outputWait),
             work.disposableSkipped);
    } else {
        LOGI("first frame after seek latency_ms=%lld position_ms=%lld decoder=sw flush_ms=%.1f frames_decoded=%d "
             "frames_held=%d disposable_skipped=%d",
             latencyMs, positionMs, millis(work.flush), work.framesDecoded, work.framesHeld, work.disposableSkipped);
    }
}

bool Player::awaitFrameDemand(uint64_t generation) {
    auto interrupted = [&] { return !running_ || surfaceChanged_ || seekController_.isStale(generation); };
    wake_.wait([&] { return interrupted() || playing_ || pendingImmediateFrame_; });
    return !interrupted();
}

bool Player::queuesFull() const {
    return videoQueue_.size() >= kMaxQueuedPackets || audioQueue_.size() >= kMaxQueuedPackets;
}

bool Player::skipsDisposable(const AVPacket *packet) const {
    if (!pendingImmediateFrame_ || packet->pts == AV_NOPTS_VALUE) return false;
    double position = timeline_.positionSeconds(packet->pts * av_q2d(videoTimeBase_));
    return landing_.neverDraws(position) &&
           disposablePictures_.matches(packet->data, static_cast<size_t>(packet->size));
}

void Player::demuxLoop() {
    uint64_t currentGeneration = 0;
    bool endOfStreamQueued = false;
    while (running_) {
        auto request = seekController_.take();
        if (request) {
            executeSeek(*request);
            currentGeneration = request->generation;
            endOfStreamQueued = false;
            wake_.notify();
            continue;
        }
        if (endOfStreamQueued || queuesFull()) {
            wake_.wait([&] {
                return !running_ || seekController_.hasPending() || (!endOfStreamQueued && !queuesFull());
            });
            continue;
        }
        AVPacket *packet = av_packet_alloc();
        int ret = av_read_frame(fmt_, packet);
        if (ret < 0) {
            av_packet_free(&packet);
            if (ret != AVERROR_EOF) LOGW("demux read failed rc=%d, ending the stream", ret);
            videoQueue_.push(nullptr, currentGeneration);
            if (hasAudio_) audioQueue_.push(nullptr, currentGeneration);
            endOfStreamQueued = true;
            continue;
        }
        PacketRoute route = tracks_.route(packet->stream_index);
        if (route == PacketRoute::Video) {
            if (isMpegTs_) recordVideoPacket(packet);
            if (awaitingVideoKeyframe_) {
                if (!(packet->flags & AV_PKT_FLAG_KEY)) {
                    av_packet_free(&packet);
                    continue;
                }
                awaitingVideoKeyframe_ = false;
                firstKeyframePts_ = packet->pts != AV_NOPTS_VALUE ? packet->pts : packet->dts;
            }
            videoQueue_.push(packet, currentGeneration);
        } else if (route == PacketRoute::Audio) {
            AVRational audioTimeBase = fmt_->streams[packet->stream_index]->time_base;
            bool beforeStart =
                    exactAudioStartMicros_ != AV_NOPTS_VALUE
                            ? isBefore(packet->pts, audioTimeBase, exactAudioStartMicros_, AVRational{1, AV_TIME_BASE})
                            : awaitingVideoKeyframe_ ||
                                      isBefore(packet->pts, audioTimeBase, firstKeyframePts_, videoTimeBase_);
            if (beforeStart) {
                av_packet_free(&packet);
            } else {
                firstKeyframePts_ = AV_NOPTS_VALUE;
                audioQueue_.push(packet, currentGeneration);
            }
        } else if (route == PacketRoute::Subtitle) {
            subtitleDecoders_.decode(packet, &subtitleCues_);
            av_packet_free(&packet);
        } else {
            av_packet_free(&packet);
        }
    }
}

void Player::renderSwFrame(AVFrame *frame) {
    std::lock_guard<std::mutex> lock(windowMutex_);
    if (!window_) return;
    SetBuffersTransformFn transform = setBuffersTransform();
    int turnHere = transform != nullptr ? 0 : videoRotation_;
    RgbaSize size = rotatedSize(frame->width, frame->height, turnHere);
    ANativeWindow_setBuffersGeometry(window_, size.width, size.height, WINDOW_FORMAT_RGBA_8888);
    if (transform != nullptr) transform(window_, windowTransformFor(videoRotation_));
    ANativeWindow_Buffer buffer;
    int32_t locked = ANativeWindow_lock(window_, &buffer, nullptr);
    if (locked != 0) {
        LOGW("ANativeWindow_lock failed rc=%d frame=%dx%d", locked, frame->width, frame->height);
        return;
    }
    sws_ = sws_getCachedContext(sws_, frame->width, frame->height, static_cast<AVPixelFormat>(frame->format),
                                 frame->width, frame->height, AV_PIX_FMT_RGBA, SWS_BILINEAR, nullptr, nullptr, nullptr);
    auto *windowBits = static_cast<uint8_t *>(buffer.bits);
    if (turnHere == 0) {
        uint8_t *dst[4] = {windowBits, nullptr, nullptr, nullptr};
        int dstStride[4] = {buffer.stride * 4, 0, 0, 0};
        sws_scale(sws_, frame->data, frame->linesize, 0, frame->height, dst, dstStride);
    } else {
        int rowBytes = frame->width * 4;
        unturnedRgba_.resize(static_cast<size_t>(rowBytes) * frame->height);
        uint8_t *dst[4] = {unturnedRgba_.data(), nullptr, nullptr, nullptr};
        int dstStride[4] = {rowBytes, 0, 0, 0};
        sws_scale(sws_, frame->data, frame->linesize, 0, frame->height, dst, dstStride);
        copyRotatedRgba(unturnedRgba_.data(), frame->width, frame->height, rowBytes, windowBits, buffer.stride * 4,
                        turnHere);
    }
    ANativeWindow_unlockAndPost(window_);
}

bool Player::hwDecoderStalled() {
    if (hwOutputSeen_ || !hwInputQueued_ || hwTimeWithoutOutput_ < kHwFirstOutputTimeout) return false;
    LOGI("hw decoder produced no output, falling back to software decoding");
    hwDecoderDisabled_ = true;
    surfaceChanged_ = true;
    return true;
}

ssize_t Player::dequeueHwInput(int64_t timeoutUs) {
    auto start = std::chrono::steady_clock::now();
    ssize_t index = AMediaCodec_dequeueInputBuffer(videoCodec_, timeoutUs);
    landingWork_.inputWait += std::chrono::steady_clock::now() - start;
    if (index == AMEDIACODEC_INFO_TRY_AGAIN_LATER && timeoutUs > 0) ++landingWork_.inputTimeouts;
    return index;
}

ssize_t Player::dequeueHwOutput(AMediaCodecBufferInfo *info, int64_t timeoutUs) {
    auto start = std::chrono::steady_clock::now();
    ssize_t index = AMediaCodec_dequeueOutputBuffer(videoCodec_, info, timeoutUs);
    landingWork_.outputWait += std::chrono::steady_clock::now() - start;
    if (index == AMEDIACODEC_INFO_TRY_AGAIN_LATER && timeoutUs > 0) ++landingWork_.outputTimeouts;
    if (index >= 0) ++landingWork_.outputsDequeued;
    return index;
}

void Player::releaseHwOutput(ssize_t index, bool render) {
    if (!render) ++landingWork_.outputsUnrendered;
    AMediaCodec_releaseOutputBuffer(videoCodec_, index, render);
}

bool Player::drainHwOutput(uint64_t generation, int64_t timeoutUs) {
    AMediaCodecBufferInfo info;
    ssize_t outputIndex = dequeueHwOutput(&info, timeoutUs);
    if (outputIndex == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED) hwOutputSeen_ = true;
    if (outputIndex < 0) {
        return outputIndex == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED ||
               outputIndex == AMEDIACODEC_INFO_OUTPUT_BUFFERS_CHANGED;
    }
    hwOutputSeen_ = true;
    if (info.flags & AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) {
        hwStreamEnded_ = true;
        if (info.size == 0) {
            releaseHwOutput(outputIndex, false);
            return true;
        }
    }
    double pts = timeline_.positionSeconds(decodeTimestamps_.output(info.presentationTimeUs) / 1000000.0);
    bool render = !seekController_.isStale(generation);
    if (render && pendingImmediateFrame_) {
        if (landing_.offer(pts) == FrameLanding::Hold) {
            releaseHeldHwOutput();
            heldHwOutput_ = outputIndex;
            seekController_.markLandingProgress(generation);
            return true;
        }
        releaseHeldHwOutput();
        land(pts, generation);
    } else if (render) {
        render = pacer_.waitFor(pts, generation);
        if (render) {
            positionMs_ = static_cast<int64_t>(pts * 1000);
            seekController_.markRendered(generation);
        }
    }
    releaseHwOutput(outputIndex, render);
    return true;
}

bool Player::drainReadyHwOutputs(uint64_t generation) {
    bool drained = false;
    while (drainHwOutput(generation, 0)) {
        drained = true;
        if (!pendingImmediateFrame_) break;
    }
    return drained;
}

void Player::releaseHeldHwOutput() {
    if (heldHwOutput_ < 0) return;
    releaseHwOutput(heldHwOutput_, false);
    heldHwOutput_ = -1;
}

void Player::endHwStream(uint64_t generation) {
    feedAndDrainHw(nullptr, generation);
    while (!hwStreamEnded_ && awaitFrameDemand(generation)) drainHwOutput(generation, kHwWaitUs);
    std::optional<double> heldPts = hwStreamEnded_ ? landing_.endOfStream() : std::nullopt;
    if (heldPts && !seekController_.isStale(generation)) {
        releaseHwOutput(heldHwOutput_, true);
        heldHwOutput_ = -1;
        land(*heldPts, generation);
    }
    releaseHeldHwOutput();
    if (hwStreamEnded_ && !seekController_.isStale(generation)) playbackEnd_->videoEnded(generation);
}

bool Player::queueHwInput(AVPacket *packet) {
    ssize_t inputIndex = dequeueHwInput(0);
    if (inputIndex < 0) return false;
    if (packet == nullptr) {
        AMediaCodec_queueInputBuffer(videoCodec_, inputIndex, 0, 0, 0, AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM);
    } else {
        size_t bufferSize = 0;
        uint8_t *buffer = AMediaCodec_getInputBuffer(videoCodec_, inputIndex, &bufferSize);
        size_t copySize = std::min(static_cast<size_t>(packet->size), bufferSize);
        std::memcpy(buffer, packet->data, copySize);
        int64_t ptsUs = decodeTimestamps_.input(microsOf(packet->pts, videoTimeBase_),
                                                microsOf(packet->dts, videoTimeBase_));
        AMediaCodec_queueInputBuffer(videoCodec_, inputIndex, 0, copySize, ptsUs, 0);
    }
    ++landingWork_.inputsQueued;
    landingWork_.maxInFlight =
            std::max(landingWork_.maxInFlight, landingWork_.inputsQueued - landingWork_.outputsDequeued);
    return true;
}

void Player::feedAndDrainHw(AVPacket *packet, uint64_t generation) {
    auto feedStart = std::chrono::steady_clock::now();
    auto accountWait = [&] {
        if (hwInputQueued_ && !hwOutputSeen_) {
            auto now = std::chrono::steady_clock::now();
            hwTimeWithoutOutput_ += now - feedStart;
            feedStart = now;
        }
    };
    bool queued = false;
    while (true) {
        if (!running_ || surfaceChanged_ || seekController_.isStale(generation)) return;
        accountWait();
        if (hwDecoderStalled()) return;
        bool moved = !queued && queueHwInput(packet);
        if (moved) {
            queued = true;
            if (!hwInputQueued_) {
                hwInputQueued_ = true;
                feedStart = std::chrono::steady_clock::now();
            }
        }
        if (!awaitFrameDemand(generation)) return;
        moved = drainReadyHwOutputs(generation) || moved;
        if (!moved || !hwOutputSeen_) drainHwOutput(generation, kHwWaitUs);
        if (queued) break;
    }
    accountWait();
    hwDecoderStalled();
}

void Player::renderHwFrame(AVPacket *packet, uint64_t generation) {
    if (bsf_) {
        av_bsf_send_packet(bsf_, packet);
        av_packet_free(&packet);
        AVPacket *filtered = av_packet_alloc();
        while (av_bsf_receive_packet(bsf_, filtered) == 0) {
            feedAndDrainHw(filtered, generation);
            av_packet_unref(filtered);
        }
        av_packet_free(&filtered);
    } else {
        feedAndDrainHw(packet, generation);
        av_packet_free(&packet);
    }
}

void Player::videoLoop() {
    AVFrame *frame = av_frame_alloc();
    AVFrame *held = av_frame_alloc();
    bool decoderReady = false;
    DecoderGate gate;
    while (running_) {
        if (surfaceChanged_.exchange(false)) {
            closeVideoDecoder();
            bool hasWindow;
            {
                std::lock_guard<std::mutex> lock(windowMutex_);
                hasWindow = window_ != nullptr;
            }
            decoderReady = hasWindow && initVideoDecoder(videoParams_);
            gate = DecoderGate{};
            if (decoderReady) {
                int64_t renderedMs = positionMs_.load();
                playbackEnd_->restore(seekController_, renderedMs, std::max(durationMs_, renderedMs), clock_.get());
            }
            wake_.notify();
        }
        if (!decoderReady || (!playing_ && !pendingImmediateFrame_)) {
            wake_.wait([&] {
                return !running_ || surfaceChanged_ || (decoderReady && (playing_ || pendingImmediateFrame_));
            });
            continue;
        }
        std::optional<TaggedPacket> next = videoQueue_.tryPop();
        if (!next) {
            wake_.wait([this] { return !running_ || surfaceChanged_ || !videoQueue_.empty(); });
            continue;
        }
        TaggedPacket tagged = *next;
        AVPacket *packet = tagged.packet;
        bool endOfStream = packet == nullptr;
        if (seekController_.isStale(tagged.generation)) {
            av_packet_free(&packet);
            continue;
        }
        PacketAdmission admission = gate.admit(tagged.generation, !endOfStream && (packet->flags & AV_PKT_FLAG_KEY));
        if (admission == PacketAdmission::Drop) {
            av_packet_free(&packet);
            continue;
        }
        if (tagged.generation != landingGeneration_) {
            beginLanding(tagged.generation);
            av_frame_unref(held);
        }
        if (admission == PacketAdmission::FlushThenFeed) {
            auto flushStart = std::chrono::steady_clock::now();
            if (useHwDecoder_ && videoCodec_) AMediaCodec_flush(videoCodec_);
            hwStreamEnded_ = false;
            heldHwOutput_ = -1;
            decodeTimestamps_.flush();
            if (videoCtx_) avcodec_flush_buffers(videoCtx_);
            landingWork_.flush += std::chrono::steady_clock::now() - flushStart;
        }
        if (!endOfStream && skipsDisposable(packet)) {
            ++landingWork_.disposableSkipped;
            av_packet_free(&packet);
            continue;
        }

        if (useHwDecoder_) {
            if (endOfStream) {
                endHwStream(tagged.generation);
            } else {
                renderHwFrame(packet, tagged.generation);
            }
            continue;
        }

        avcodec_send_packet(videoCtx_, packet);
        av_packet_free(&packet);
        int received = 0;
        while (awaitFrameDemand(tagged.generation) && (received = avcodec_receive_frame(videoCtx_, frame)) == 0) {
            if (seekController_.isStale(tagged.generation)) {
                av_frame_unref(frame);
                continue;
            }
            ++landingWork_.framesDecoded;
            int64_t ticks = frame->best_effort_timestamp;
            double pts = ticks == AV_NOPTS_VALUE ? clock_.get()
                                                 : timeline_.positionSeconds(ticks * av_q2d(videoTimeBase_));
            if (pendingImmediateFrame_) {
                if (landing_.offer(pts) == FrameLanding::Hold) {
                    ++landingWork_.framesHeld;
                    seekController_.markLandingProgress(tagged.generation);
                    av_frame_unref(held);
                    av_frame_move_ref(held, frame);
                    continue;
                }
                av_frame_unref(held);
                renderSwFrame(frame);
                land(pts, tagged.generation);
            } else {
                if (pacer_.waitFor(pts, tagged.generation)) {
                    renderSwFrame(frame);
                    positionMs_ = static_cast<int64_t>(pts * 1000);
                    seekController_.markRendered(tagged.generation);
                }
            }
            av_frame_unref(frame);
        }
        if (received == AVERROR_EOF) {
            std::optional<double> heldPts = landing_.endOfStream();
            if (heldPts && !seekController_.isStale(tagged.generation)) {
                renderSwFrame(held);
                land(*heldPts, tagged.generation);
            }
            av_frame_unref(held);
            if (!seekController_.isStale(tagged.generation)) playbackEnd_->videoEnded(tagged.generation);
        }
    }
    av_frame_free(&held);
    if (frame) av_frame_free(&frame);
}

struct Player::AudioHost {
    Player &player;
    uint64_t generation;

    WriterGate gate() const {
        if (!player.running_ || player.seekController_.isStale(generation)) return WriterGate::Abandon;
        if (!player.playing_ || player.seekController_.landingInProgress(generation)) return WriterGate::Wait;
        return WriterGate::Write;
    }

    void setClock(double mediaSeconds) { player.clock_.set(mediaSeconds); }

    void sleepSeconds(double seconds) const { std::this_thread::sleep_for(std::chrono::duration<double>(seconds)); }

    void awaitGate() const {
        auto opened = [this] { return gate() != WriterGate::Wait; };
        if (player.playing_) {
            player.wake_.waitFor(kLandingGatePoll, opened);
        } else {
            player.wake_.wait([&] { return opened() || player.playing_; });
        }
    }
};

void Player::audioLoop() {
    JNIEnv *env = nullptr;
    bool attached = vm_->AttachCurrentThread(&env, nullptr) == JNI_OK;
    int outSampleRate = audioOutputRate_;
    audioOutput_.open(vm_, outSampleRate, kAudioChannels);
    AudioWriter<AudioOutput> writer(audioOutput_, outSampleRate, kAudioChannels);

    AudioDecoder decoder(outSampleRate, kAudioChannels);
    DecoderGate gate;
    TimeStretch stretch(outSampleRate, kAudioChannels);
    std::vector<int16_t> stretched;
    double loggedSpeed = 0.0;
    int64_t loggedIn = 0;
    int64_t loggedOut = 0;
    int switchedStream = -1;
    std::optional<uint64_t> writtenGeneration;
    double writtenEndSeconds = PlaybackEnd::kNoSamples;
    while (running_) {
        if (!playing_) {
            wake_.wait([this] { return !running_ || playing_; });
            continue;
        }
        std::optional<TaggedPacket> next = audioQueue_.tryPop();
        if (!next) {
            wake_.wait([this] { return !running_ || !audioQueue_.empty(); });
            continue;
        }
        TaggedPacket tagged = *next;
        AVPacket *packet = tagged.packet;
        if (seekController_.isStale(tagged.generation)) {
            av_packet_free(&packet);
            continue;
        }
        bool endOfStream = packet == nullptr;
        AudioAdmission admission = endOfStream ? AudioAdmission::Decode : audioTrack_.admit(packet->stream_index);
        if (admission == AudioAdmission::Drop) {
            av_packet_free(&packet);
            continue;
        }
        if (admission == AudioAdmission::OpenThenDecode) {
            bool opened = decoder.open(fmt_->streams[packet->stream_index]);
            gate = DecoderGate{};
            stretch.reset();
            switchedStream = packet->stream_index;
            LOGI("audio track decoder open stream=%d ok=%d clock_ms=%lld speed=%.2f", packet->stream_index,
                 opened ? 1 : 0, static_cast<long long>(clock_.get() * 1000), clock_.rate());
        }
        if (gate.admitIndependent(tagged.generation) == PacketAdmission::FlushThenFeed) {
            decoder.flush();
            stretch.reset();
        }
        decoder.decode(packet, [&](const int16_t *pcm, int frames, double pts) {
            if (seekController_.isStale(tagged.generation)) return;
            double speed = clock_.rate();
            if (speed != loggedSpeed) {
                stretch.setSpeed(speed);
                loggedSpeed = speed;
                loggedIn = 0;
                loggedOut = 0;
            }
            double mediaStart = timeline_.positionSeconds(pts) - stretch.bufferedSeconds();
            stretched.clear();
            stretch.process(pcm, frames, &stretched);
            int outFrames = static_cast<int>(stretched.size() / kAudioChannels);
            if (outFrames > 0) {
                if (switchedStream >= 0) {
                    LOGI("audio track first write stream=%d pts_ms=%lld clock_ms=%lld", switchedStream,
                         static_cast<long long>(mediaStart * 1000), static_cast<long long>(clock_.get() * 1000));
                    switchedStream = -1;
                }
                AudioHost host{*this, tagged.generation};
                writer.write(host, stretched.data(), outFrames, mediaStart, speed);
                if (!seekController_.isStale(tagged.generation)) {
                    writtenGeneration = tagged.generation;
                    writtenEndSeconds = mediaStart + outFrames * speed / outSampleRate;
                }
            }
            loggedIn += frames;
            loggedOut += outFrames;
            if (loggedIn >= kStretchLogSeconds * outSampleRate) {
                LOGI("audio stretch speed=%.2f in_frames=%lld out_frames=%lld out_per_in=%.3f", speed,
                     static_cast<long long>(loggedIn), static_cast<long long>(loggedOut),
                     static_cast<double>(loggedOut) / loggedIn);
                loggedIn = 0;
                loggedOut = 0;
            }
        });
        av_packet_free(&packet);
        if (endOfStream && !seekController_.isStale(tagged.generation)) {
            playbackEnd_->audioEnded(tagged.generation, writtenGeneration == tagged.generation ? writtenEndSeconds
                                                                                               : PlaybackEnd::kNoSamples);
        }
    }
    if (attached) vm_->DetachCurrentThread();
}

void Player::closeVideoDecoder() {
    useHwDecoder_ = false;
    if (videoCodec_) {
        AMediaCodec_stop(videoCodec_);
        AMediaCodec_delete(videoCodec_);
        videoCodec_ = nullptr;
    }
    if (bsf_) av_bsf_free(&bsf_);
    if (videoCtx_) avcodec_free_context(&videoCtx_);
    if (sws_) {
        sws_freeContext(sws_);
        sws_ = nullptr;
    }
}

void Player::release() {
    if (!opened_ && !running_) return;
    running_ = false;
    playing_ = false;
    wake_.notify();
    if (demuxThread_.joinable()) demuxThread_.join();
    if (videoThread_.joinable()) videoThread_.join();
    if (audioThread_.joinable()) audioThread_.join();

    closeVideoDecoder();
    subtitleDecoders_.close();
    audioOutput_.close();

    {
        std::lock_guard<std::mutex> lock(windowMutex_);
        if (window_) {
            ANativeWindow_release(window_);
            window_ = nullptr;
        }
    }
    if (fmt_) avformat_close_input(&fmt_);
    opened_ = false;
}

}
