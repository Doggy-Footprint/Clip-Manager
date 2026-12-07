#include "AudioOutput.h"

#include <android/api-level.h>
#include <android/log.h>
#include <dlfcn.h>
#include <time.h>

#include <algorithm>

#define LOG_TAG "ClipPlayer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace clip {

namespace {
constexpr int64_t kWriteTimeoutNanos = 100'000'000LL;

using CreateStreamBuilderFn = aaudio_result_t (*)(AAudioStreamBuilder **);
using SetDirectionFn = void (*)(AAudioStreamBuilder *, aaudio_direction_t);
using SetSampleRateFn = void (*)(AAudioStreamBuilder *, int32_t);
using SetChannelCountFn = void (*)(AAudioStreamBuilder *, int32_t);
using SetFormatFn = void (*)(AAudioStreamBuilder *, aaudio_format_t);
using SetPerformanceModeFn = void (*)(AAudioStreamBuilder *, aaudio_performance_mode_t);
using OpenStreamFn = aaudio_result_t (*)(AAudioStreamBuilder *, AAudioStream **);
using DeleteBuilderFn = aaudio_result_t (*)(AAudioStreamBuilder *);
using RequestStartFn = aaudio_result_t (*)(AAudioStream *);
using RequestStopFn = aaudio_result_t (*)(AAudioStream *);
using CloseStreamFn = aaudio_result_t (*)(AAudioStream *);
using WriteFn = aaudio_result_t (*)(AAudioStream *, const void *, int32_t, int64_t);
using GetTimestampFn = aaudio_result_t (*)(AAudioStream *, clockid_t, int64_t *, int64_t *);
using GetFramesWrittenFn = int64_t (*)(AAudioStream *);

struct AAudioApi {
    CreateStreamBuilderFn createStreamBuilder;
    SetDirectionFn setDirection;
    SetSampleRateFn setSampleRate;
    SetChannelCountFn setChannelCount;
    SetFormatFn setFormat;
    SetPerformanceModeFn setPerformanceMode;
    OpenStreamFn openStream;
    DeleteBuilderFn deleteBuilder;
    RequestStartFn requestStart;
    RequestStopFn requestStop;
    CloseStreamFn closeStream;
    WriteFn write;
    GetTimestampFn getTimestamp;
    GetFramesWrittenFn getFramesWritten;
};

bool loadAAudioApi(void *lib, AAudioApi *api) {
    api->createStreamBuilder = reinterpret_cast<CreateStreamBuilderFn>(dlsym(lib, "AAudio_createStreamBuilder"));
    api->setDirection = reinterpret_cast<SetDirectionFn>(dlsym(lib, "AAudioStreamBuilder_setDirection"));
    api->setSampleRate = reinterpret_cast<SetSampleRateFn>(dlsym(lib, "AAudioStreamBuilder_setSampleRate"));
    api->setChannelCount = reinterpret_cast<SetChannelCountFn>(dlsym(lib, "AAudioStreamBuilder_setChannelCount"));
    api->setFormat = reinterpret_cast<SetFormatFn>(dlsym(lib, "AAudioStreamBuilder_setFormat"));
    api->setPerformanceMode = reinterpret_cast<SetPerformanceModeFn>(dlsym(lib, "AAudioStreamBuilder_setPerformanceMode"));
    api->openStream = reinterpret_cast<OpenStreamFn>(dlsym(lib, "AAudioStreamBuilder_openStream"));
    api->deleteBuilder = reinterpret_cast<DeleteBuilderFn>(dlsym(lib, "AAudioStreamBuilder_delete"));
    api->requestStart = reinterpret_cast<RequestStartFn>(dlsym(lib, "AAudioStream_requestStart"));
    api->requestStop = reinterpret_cast<RequestStopFn>(dlsym(lib, "AAudioStream_requestStop"));
    api->closeStream = reinterpret_cast<CloseStreamFn>(dlsym(lib, "AAudioStream_close"));
    api->write = reinterpret_cast<WriteFn>(dlsym(lib, "AAudioStream_write"));
    api->getTimestamp = reinterpret_cast<GetTimestampFn>(dlsym(lib, "AAudioStream_getTimestamp"));
    api->getFramesWritten = reinterpret_cast<GetFramesWrittenFn>(dlsym(lib, "AAudioStream_getFramesWritten"));
    return api->createStreamBuilder && api->setDirection && api->setSampleRate && api->setChannelCount &&
           api->setFormat && api->setPerformanceMode && api->openStream && api->deleteBuilder &&
           api->requestStart && api->requestStop && api->closeStream && api->write;
}

AAudioApi *g_api = nullptr;
}

bool AudioOutput::open(JavaVM *vm, int sampleRate, int channels) {
    std::lock_guard<std::mutex> lock(mutex_);
    vm_ = vm;
    sampleRate_ = sampleRate;
    channels_ = channels;
    return openLocked();
}

bool AudioOutput::reopen() {
    std::lock_guard<std::mutex> lock(mutex_);
    closeLocked();
    bool opened = openLocked();
    LOGI("audio output reopen ok=%d aaudio=%d started=%d", opened ? 1 : 0, usingAAudio_ ? 1 : 0, wantStarted_ ? 1 : 0);
    return opened;
}

bool AudioOutput::openLocked() {
    if (android_get_device_api_level() >= 26 && openAAudio()) {
        usingAAudio_ = true;
    } else {
        usingAAudio_ = false;
        JNIEnv *jni = env();
        if (jni == nullptr || !openAudioTrack(jni)) return false;
    }
    if (wantStarted_) startLocked();
    return true;
}

bool AudioOutput::openAAudio() {
    aaudioLib_ = dlopen("libaaudio.so", RTLD_NOW);
    if (!aaudioLib_) return false;

    static AAudioApi api;
    if (!loadAAudioApi(aaudioLib_, &api)) {
        closeAAudio();
        return false;
    }
    g_api = &api;

    AAudioStreamBuilder *builder = nullptr;
    if (api.createStreamBuilder(&builder) != AAUDIO_OK || builder == nullptr) {
        closeAAudio();
        return false;
    }
    api.setDirection(builder, AAUDIO_DIRECTION_OUTPUT);
    api.setSampleRate(builder, sampleRate_);
    api.setChannelCount(builder, channels_);
    api.setFormat(builder, AAUDIO_FORMAT_PCM_I16);
    api.setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    aaudio_result_t opened = api.openStream(builder, &stream_);
    api.deleteBuilder(builder);
    if (opened != AAUDIO_OK || stream_ == nullptr) {
        stream_ = nullptr;
        closeAAudio();
        return false;
    }
    return true;
}

void AudioOutput::closeAAudio() {
    if (stream_ && g_api) g_api->closeStream(stream_);
    stream_ = nullptr;
    if (aaudioLib_) dlclose(aaudioLib_);
    aaudioLib_ = nullptr;
}

bool AudioOutput::openAudioTrack(JNIEnv *env) {
    jclass audioTrackClass = env->FindClass("android/media/AudioTrack");
    if (!audioTrackClass) {
        env->ExceptionClear();
        return false;
    }
    jmethodID minBufferSizeMethod = env->GetStaticMethodID(
            audioTrackClass, "getMinBufferSize", "(III)I");
    jint channelConfig = channels_ >= 2 ? 12 : 4;
    jint encoding = 2;
    jint minBufferSize = env->CallStaticIntMethod(
            audioTrackClass, minBufferSizeMethod, sampleRate_, channelConfig, encoding);
    if (minBufferSize <= 0) minBufferSize = 4096;

    jmethodID ctor = env->GetMethodID(audioTrackClass, "<init>", "(IIIIII)V");
    jobject local = env->NewObject(
            audioTrackClass, ctor, 3, sampleRate_, channelConfig, encoding, minBufferSize * 2, 1);
    env->DeleteLocalRef(audioTrackClass);
    if (!local) {
        env->ExceptionClear();
        return false;
    }
    track_ = env->NewGlobalRef(local);
    env->DeleteLocalRef(local);

    jclass trackClass = env->GetObjectClass(track_);
    writeMethod_ = env->GetMethodID(trackClass, "write", "([SII)I");
    playMethod_ = env->GetMethodID(trackClass, "play", "()V");
    stopMethod_ = env->GetMethodID(trackClass, "stop", "()V");
    releaseMethod_ = env->GetMethodID(trackClass, "release", "()V");
    env->DeleteLocalRef(trackClass);
    return true;
}

JNIEnv *AudioOutput::env() const {
    JNIEnv *jni = nullptr;
    if (vm_ == nullptr || vm_->GetEnv(reinterpret_cast<void **>(&jni), JNI_VERSION_1_6) != JNI_OK) return nullptr;
    return jni;
}

SinkWrite AudioOutput::write(const int16_t *data, int frames) {
    if (usingAAudio_) {
        if (!stream_ || !g_api) return {SinkStatus::Unavailable, 0};
        aaudio_result_t written = g_api->write(stream_, data, frames, kWriteTimeoutNanos);
        if (written >= 0) return {SinkStatus::Written, written};
        LOGW("audio output write failed result=%d", written);
        return {SinkStatus::Disconnected, 0};
    }
    JNIEnv *jni = env();
    if (!track_ || jni == nullptr) return {SinkStatus::Unavailable, 0};
    int samples = frames * channels_;
    jshortArray array = jni->NewShortArray(samples);
    jni->SetShortArrayRegion(array, 0, samples, reinterpret_cast<const jshort *>(data));
    jint written = jni->CallIntMethod(track_, writeMethod_, array, 0, samples);
    jni->DeleteLocalRef(array);
    if (written >= 0) return {SinkStatus::Written, written / channels_};
    LOGW("audio output write failed result=%d", written);
    return {SinkStatus::Disconnected, 0};
}

std::optional<int64_t> AudioOutput::queuedFrames() const {
    if (!usingAAudio_ || !stream_ || !g_api || !g_api->getTimestamp || !g_api->getFramesWritten) return std::nullopt;
    int64_t presentedFrame = 0;
    int64_t presentedNanos = 0;
    if (g_api->getTimestamp(stream_, CLOCK_MONOTONIC, &presentedFrame, &presentedNanos) != AAUDIO_OK) return std::nullopt;
    timespec now{};
    clock_gettime(CLOCK_MONOTONIC, &now);
    int64_t nowNanos = static_cast<int64_t>(now.tv_sec) * 1'000'000'000LL + now.tv_nsec;
    int64_t playingFrame = presentedFrame + (nowNanos - presentedNanos) * sampleRate_ / 1'000'000'000LL;
    return std::clamp<int64_t>(g_api->getFramesWritten(stream_) - playingFrame, 0, sampleRate_);
}

void AudioOutput::start() {
    std::lock_guard<std::mutex> lock(mutex_);
    wantStarted_ = true;
    startLocked();
}

void AudioOutput::startLocked() {
    if (usingAAudio_) {
        if (stream_ && g_api) g_api->requestStart(stream_);
    } else if (JNIEnv *jni = track_ ? env() : nullptr) {
        jni->CallVoidMethod(track_, playMethod_);
    }
}

void AudioOutput::stop() {
    std::lock_guard<std::mutex> lock(mutex_);
    wantStarted_ = false;
    if (usingAAudio_) {
        if (stream_ && g_api) g_api->requestStop(stream_);
    } else if (JNIEnv *jni = track_ ? env() : nullptr) {
        jni->CallVoidMethod(track_, stopMethod_);
    }
}

void AudioOutput::close() {
    std::lock_guard<std::mutex> lock(mutex_);
    closeLocked();
}

void AudioOutput::closeLocked() {
    closeAAudio();
    if (!track_) return;
    if (JNIEnv *jni = env()) {
        jni->CallVoidMethod(track_, releaseMethod_);
        jni->DeleteGlobalRef(track_);
    }
    track_ = nullptr;
}

}
