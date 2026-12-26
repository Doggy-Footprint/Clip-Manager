#include <jni.h>

#include <string>

#include "export/Export.h"

namespace {

std::string utf8Of(JNIEnv *env, jstring text) {
    const char *chars = env->GetStringUTFChars(text, nullptr);
    std::string copy(chars);
    env->ReleaseStringUTFChars(text, chars);
    return copy;
}

clip::KeepGoing askingJava(JNIEnv *env, jobject monitor) {
    jclass type = env->GetObjectClass(monitor);
    jmethodID keepGoing = env->GetMethodID(type, "keepGoing", "(F)Z");
    env->DeleteLocalRef(type);
    return [env, monitor, keepGoing](double fraction) {
        bool wanted = env->CallBooleanMethod(monitor, keepGoing, static_cast<jfloat>(fraction));
        return wanted && !env->ExceptionCheck();
    };
}

}

extern "C" {

JNIEXPORT jint JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativeExporter_nativeSaveFrame(
        JNIEnv *env, jobject, jstring source, jlong positionMs, jint maxSide, jstring target, jobject monitor) {
    return static_cast<jint>(
            clip::exportFrame(utf8Of(env, source), positionMs, maxSide, utf8Of(env, target), askingJava(env, monitor)));
}

JNIEXPORT jint JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativeExporter_nativeSaveGif(
        JNIEnv *env, jobject, jstring source, jlong startMs, jlong endMs, jint maxSide, jint framesPerSecond,
        jstring target, jobject monitor) {
    clip::GifClip clip{startMs, endMs, maxSide, framesPerSecond};
    return static_cast<jint>(
            clip::exportGif(utf8Of(env, source), clip, utf8Of(env, target), askingJava(env, monitor)));
}

JNIEXPORT jint JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativeExporter_nativeSaveMp3(
        JNIEnv *env, jobject, jstring source, jint audioStream, jstring target, jobject monitor) {
    return static_cast<jint>(
            clip::exportMp3(utf8Of(env, source), audioStream, utf8Of(env, target), askingJava(env, monitor)));
}

}
