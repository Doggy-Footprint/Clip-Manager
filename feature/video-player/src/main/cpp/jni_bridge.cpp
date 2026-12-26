#include <jni.h>

#include <optional>
#include <string>
#include <vector>

#include "player/MediaStreams.h"
#include "player/Player.h"
#include "player/Utf16.h"

namespace {
JavaVM *g_vm = nullptr;
constexpr int kTrackIdFields = 5;
constexpr int kTrackLabelFields = 2;
constexpr jlong kNoVideo = -1;

clip::Player *playerOf(jlong handle) { return reinterpret_cast<clip::Player *>(handle); }

jstring javaString(JNIEnv *env, const std::string &utf8) {
    std::u16string utf16 = clip::utf8ToUtf16(utf8);
    return env->NewString(reinterpret_cast<const jchar *>(utf16.data()), static_cast<jsize>(utf16.size()));
}
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *             ) {
    g_vm = vm;
    return JNI_VERSION_1_6;
}

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeOpen(JNIEnv *env, jobject, jstring path) {
    const char *pathChars = env->GetStringUTFChars(path, nullptr);
    auto *player = new clip::Player(g_vm);
    bool ok = player->open(pathChars);
    env->ReleaseStringUTFChars(path, pathChars);
    if (!ok) {
        delete player;
        return 0;
    }
    return reinterpret_cast<jlong>(player);
}

JNIEXPORT jlong JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeLengthMs(JNIEnv *env, jobject, jstring path) {
    const char *pathChars = env->GetStringUTFChars(path, nullptr);
    std::optional<int64_t> length = clip::videoLengthMs(pathChars);
    env->ReleaseStringUTFChars(path, pathChars);
    return length.value_or(kNoVideo);
}

JNIEXPORT void JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeInheritDecoderChoice(JNIEnv *, jobject, jlong handle, jlong previous) {
    playerOf(handle)->inheritDecoderChoice(*playerOf(previous));
}

JNIEXPORT void JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeSetSurface(JNIEnv *env, jobject, jlong handle, jobject surface) {
    reinterpret_cast<clip::Player *>(handle)->setSurface(env, surface);
}

JNIEXPORT void JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativePlay(JNIEnv *, jobject, jlong handle) {
    reinterpret_cast<clip::Player *>(handle)->play();
}

JNIEXPORT void JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativePause(JNIEnv *, jobject, jlong handle) {
    reinterpret_cast<clip::Player *>(handle)->pause();
}

JNIEXPORT jboolean JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeIsPlaying(JNIEnv *, jobject, jlong handle) {
    return reinterpret_cast<clip::Player *>(handle)->isPlaying();
}

JNIEXPORT jboolean JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeIsSeeking(JNIEnv *, jobject, jlong handle) {
    return reinterpret_cast<clip::Player *>(handle)->isSeeking();
}

JNIEXPORT jboolean JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeIsEnded(JNIEnv *, jobject, jlong handle) {
    return playerOf(handle)->isEnded();
}

JNIEXPORT void JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeSeekTo(JNIEnv *, jobject, jlong handle, jlong positionMs, jint mode) {
    reinterpret_cast<clip::Player *>(handle)->seekTo(positionMs, static_cast<clip::SeekMode>(mode));
}

JNIEXPORT void JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeSetSpeed(JNIEnv *, jobject, jlong handle, jfloat speed) {
    reinterpret_cast<clip::Player *>(handle)->setSpeed(speed);
}

JNIEXPORT jlong JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativePositionMs(JNIEnv *, jobject, jlong handle) {
    return reinterpret_cast<clip::Player *>(handle)->positionMs();
}

JNIEXPORT jlong JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeDurationMs(JNIEnv *, jobject, jlong handle) {
    return reinterpret_cast<clip::Player *>(handle)->durationMs();
}

JNIEXPORT jint JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeVideoWidth(JNIEnv *, jobject, jlong handle) {
    return reinterpret_cast<clip::Player *>(handle)->videoWidth();
}

JNIEXPORT jint JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeVideoHeight(JNIEnv *, jobject, jlong handle) {
    return reinterpret_cast<clip::Player *>(handle)->videoHeight();
}

JNIEXPORT jint JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeViewRotation(JNIEnv *, jobject, jlong handle) {
    return reinterpret_cast<clip::Player *>(handle)->viewRotation();
}

JNIEXPORT jintArray JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeTrackIds(JNIEnv *env, jobject, jlong handle) {
    const std::vector<clip::StreamInfo> &tracks = playerOf(handle)->tracks();
    std::vector<jint> ids;
    ids.reserve(tracks.size() * kTrackIdFields);
    for (const clip::StreamInfo &track : tracks) {
        ids.push_back(track.index);
        ids.push_back(track.kind == clip::StreamKind::Audio ? 0 : 1);
        ids.push_back(track.playable ? 1 : 0);
        ids.push_back(track.isDefault ? 1 : 0);
        ids.push_back(track.forced ? 1 : 0);
    }
    jintArray array = env->NewIntArray(static_cast<jsize>(ids.size()));
    if (array != nullptr) env->SetIntArrayRegion(array, 0, static_cast<jsize>(ids.size()), ids.data());
    return array;
}

JNIEXPORT jobjectArray JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeTrackLabels(JNIEnv *env, jobject, jlong handle) {
    const std::vector<clip::StreamInfo> &tracks = playerOf(handle)->tracks();
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray array = env->NewObjectArray(static_cast<jsize>(tracks.size() * kTrackLabelFields), stringClass, nullptr);
    env->DeleteLocalRef(stringClass);
    if (array == nullptr) return nullptr;
    for (size_t i = 0; i < tracks.size(); ++i) {
        const std::string *labels[kTrackLabelFields] = {&tracks[i].language, &tracks[i].title};
        for (int field = 0; field < kTrackLabelFields; ++field) {
            jstring label = javaString(env, *labels[field]);
            env->SetObjectArrayElement(array, static_cast<jsize>(i * kTrackLabelFields + field), label);
            env->DeleteLocalRef(label);
        }
    }
    return array;
}

JNIEXPORT jint JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeAudioTrack(JNIEnv *, jobject, jlong handle) {
    return playerOf(handle)->audioTrack();
}

JNIEXPORT jboolean JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeSelectAudioTrack(JNIEnv *, jobject, jlong handle, jint streamIndex) {
    return playerOf(handle)->selectAudioTrack(streamIndex);
}

JNIEXPORT jstring JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeSubtitleText(JNIEnv *env, jobject, jlong handle, jint streamIndex, jlong positionMs) {
    std::string text = playerOf(handle)->subtitleText(streamIndex, positionMs);
    return text.empty() ? nullptr : javaString(env, text);
}

JNIEXPORT void JNICALL
Java_com_doggy_clip_1manager_feature_videoplayer_engine_NativePlayer_nativeRelease(JNIEnv *, jobject, jlong handle) {
    delete reinterpret_cast<clip::Player *>(handle);
}

}
