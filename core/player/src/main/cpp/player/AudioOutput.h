#pragma once

#include <cstdint>
#include <jni.h>

#include <aaudio/AAudio.h>

namespace clip {

class AudioOutput {
public:
    bool open(JavaVM *vm, int sampleRate, int channels);
    void write(const int16_t *data, int frames);
    void start();
    void stop();
    void close();
    ~AudioOutput() { close(); }

private:
    bool openAAudio(int sampleRate, int channels);
    bool openAudioTrack(JNIEnv *env, int sampleRate, int channels);

    JavaVM *vm_ = nullptr;

    void *aaudioLib_ = nullptr;
    AAudioStreamBuilder *builder_ = nullptr;
    AAudioStream *stream_ = nullptr;

    jobject track_ = nullptr;
    jmethodID writeMethod_ = nullptr;
    jmethodID playMethod_ = nullptr;
    jmethodID stopMethod_ = nullptr;
    jmethodID releaseMethod_ = nullptr;

    bool usingAAudio_ = false;
};

}
