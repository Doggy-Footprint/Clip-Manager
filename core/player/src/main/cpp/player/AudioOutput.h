#pragma once

#include <cstdint>
#include <jni.h>
#include <mutex>
#include <optional>

#include <aaudio/AAudio.h>

#include "AudioWriter.h"

namespace clip {

class AudioOutput {
public:
    bool open(JavaVM *vm, int sampleRate, int channels);
    SinkWrite write(const int16_t *data, int frames);
    std::optional<int64_t> queuedFrames() const;
    bool reopen();
    void start();
    void stop();
    void close();
    ~AudioOutput() { close(); }

private:
    bool openLocked();
    void startLocked();
    void closeLocked();
    bool openAAudio();
    void closeAAudio();
    bool openAudioTrack(JNIEnv *env);
    JNIEnv *env() const;

    std::mutex mutex_;
    JavaVM *vm_ = nullptr;
    int sampleRate_ = 0;
    int channels_ = 0;
    bool wantStarted_ = false;

    void *aaudioLib_ = nullptr;
    AAudioStream *stream_ = nullptr;

    jobject track_ = nullptr;
    jmethodID writeMethod_ = nullptr;
    jmethodID playMethod_ = nullptr;
    jmethodID stopMethod_ = nullptr;
    jmethodID releaseMethod_ = nullptr;

    bool usingAAudio_ = false;
};

}
