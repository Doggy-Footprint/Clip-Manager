#include "../export/Export.h"

#include <sys/resource.h>
#include <sys/stat.h>

#include <algorithm>
#include <cassert>
#include <cmath>
#include <csignal>
#include <cstdio>
#include <functional>
#include <string>
#include <vector>

#include "../export/FfmpegPtr.h"

using clip::ExportStatus;
using clip::GifClip;

namespace {

constexpr double kGrayOfZero = (40 - 16) * 255 / 219.0;
constexpr double kGrayPerDigit = 20 * 255 / 219.0;
constexpr int kNumberedFrames = 100;
constexpr int kBlock = 8;

struct Rgb {
    int red;
    int green;
    int blue;
};

struct Picture {
    int width;
    int height;
    int64_t atMs;
    std::vector<uint8_t> rgb;

    Rgb at(double x, double y) const {
        int left = static_cast<int>(x * width) - kBlock / 2;
        int top = static_cast<int>(y * height) - kBlock / 2;
        int sums[3] = {};
        for (int i = 0; i < kBlock * kBlock * 3; ++i) {
            int row = top + i / (kBlock * 3);
            sums[i % 3] += rgb[(static_cast<size_t>(row) * width + left) * 3 + i % (kBlock * 3)];
        }
        return {sums[0] / (kBlock * kBlock), sums[1] / (kBlock * kBlock), sums[2] / (kBlock * kBlock)};
    }
};

struct Media {
    int64_t durationMs = 0;
    std::vector<Picture> pictures;
    int sampleRate = 0;
    int channels = 0;
    std::vector<float> firstChannel;
};

std::string fixtures;
std::string results;

std::string source(const char *name) { return fixtures + "/" + name; }

std::string target(const char *name) {
    std::string path = results + "/" + name;
    std::remove(path.c_str());
    return path;
}

bool always(double) { return true; }

Picture pictureOf(const AVFrame *frame, AVRational timeBase) {
    int64_t atMs = av_rescale_q(frame->best_effort_timestamp, timeBase, AVRational{1, 1000});
    Picture picture{frame->width, frame->height, atMs, std::vector<uint8_t>(static_cast<size_t>(frame->width) * frame->height * 3)};
    clip::ScalerPtr scaler(sws_getContext(frame->width, frame->height, static_cast<AVPixelFormat>(frame->format), frame->width,
                                          frame->height, AV_PIX_FMT_RGB24, SWS_BICUBIC | SWS_ACCURATE_RND, nullptr, nullptr, nullptr));
    assert(scaler);
    uint8_t *planes[4] = {picture.rgb.data(), nullptr, nullptr, nullptr};
    int strides[4] = {frame->width * 3, 0, 0, 0};
    sws_scale(scaler.get(), frame->data, frame->linesize, 0, frame->height, planes, strides);
    return picture;
}

Media contentOf(const std::string &path) {
    AVFormatContext *saved = nullptr;
    assert(avformat_open_input(&saved, path.c_str(), nullptr, nullptr) == 0);
    clip::InputPtr input(saved);
    assert(avformat_find_stream_info(saved, nullptr) >= 0 && input->nb_streams == 1);
    AVStream *stream = input->streams[0];
    const AVCodec *decoder = avcodec_find_decoder(stream->codecpar->codec_id);
    clip::CodecPtr codec(avcodec_alloc_context3(decoder));
    avcodec_parameters_to_context(codec.get(), stream->codecpar);
    assert(avcodec_open2(codec.get(), decoder, nullptr) == 0);
    Media media;
    media.durationMs = input->duration / 1000;
    clip::PacketPtr packet(av_packet_alloc());
    clip::FramePtr frame(av_frame_alloc());
    bool more = true;
    while (more) {
        more = av_read_frame(input.get(), packet.get()) >= 0;
        avcodec_send_packet(codec.get(), more ? packet.get() : nullptr);
        av_packet_unref(packet.get());
        while (avcodec_receive_frame(codec.get(), frame.get()) == 0) {
            if (codec->codec_type == AVMEDIA_TYPE_VIDEO) {
                media.pictures.push_back(pictureOf(frame.get(), stream->time_base));
                continue;
            }
            assert(av_get_bytes_per_sample(static_cast<AVSampleFormat>(frame->format)) == sizeof(float));
            const auto *samples = reinterpret_cast<const float *>(frame->data[0]);
            media.firstChannel.insert(media.firstChannel.end(), samples, samples + frame->nb_samples);
            media.sampleRate = frame->sample_rate;
            media.channels = frame->ch_layout.nb_channels;
        }
    }
    return media;
}

int shownNumber(const Picture &picture) {
    auto digitAt = [&](double x) {
        return static_cast<int>(std::lround((picture.at(x, 0.5).green - kGrayOfZero) / kGrayPerDigit));
    };
    return digitAt(0.25) * 10 + digitAt(0.75);
}

double pitchOf(const Media &media) {
    size_t from = media.firstChannel.size() / 4;
    size_t to = media.firstChannel.size() * 3 / 4;
    int rises = 0;
    for (size_t i = from + 1; i < to; ++i) {
        if (media.firstChannel[i - 1] < 0 && media.firstChannel[i] >= 0) ++rises;
    }
    return rises * static_cast<double>(media.sampleRate) / (to - from);
}

bool near(int value, int wanted) { return std::abs(value - wanted) <= 12; }

bool looksRed(Rgb color) { return color.red > 180 && color.green < 80 && color.blue < 80; }

bool looksBlue(Rgb color) { return color.blue > 180 && color.red < 80 && color.green < 80; }

void theBundledLibrariesHaveEveryEncoderAndFormat() {
    for (const char *encoder : {"mjpeg", "gif", "libmp3lame"}) {
        std::printf("  encoder %s: %s\n", encoder, avcodec_find_encoder_by_name(encoder) ? "found" : "missing");
        assert(avcodec_find_encoder_by_name(encoder) != nullptr);
    }
    for (const char *format : {"mjpeg", "gif", "mp3"}) {
        std::printf("  format %s: %s\n", format, av_guess_format(format, nullptr, nullptr) ? "found" : "missing");
        assert(av_guess_format(format, nullptr, nullptr) != nullptr);
    }
}

void theSavedFrameIsTheOneShownAtThatPosition() {
    for (const char *name : {"numbered.mp4", "numbered.ts", "numbered.mkv"}) {
        for (int number = 0; number < kNumberedFrames; ++number) {
            int64_t shownAtMs = static_cast<int64_t>(number / 25.0 * 1000);
            std::string jpeg = target("frame.jpg");
            assert(clip::exportFrame(source(name), shownAtMs, 1280, jpeg, always) == ExportStatus::Done);
            Media saved = contentOf(jpeg);
            assert(saved.pictures.size() == 1);
            int found = shownNumber(saved.pictures[0]);
            if (found != number) std::printf("  %s at %lld ms: wanted frame %d, got %d\n", name, static_cast<long long>(shownAtMs), number, found);
            assert(found == number);
        }
    }
}

void aPositionRoundedDownByAMillisecondStillFindsItsFrame() {
    std::string jpeg = target("rounded.jpg");
    assert(clip::exportFrame(source("numbered.mp4"), 1'239, 1280, jpeg, always) == ExportStatus::Done);
    assert(shownNumber(contentOf(jpeg).pictures.at(0)) == 31);
    assert(clip::exportFrame(source("numbered.mp4"), 1'238, 1280, jpeg, always) == ExportStatus::Done);
    assert(shownNumber(contentOf(jpeg).pictures.at(0)) == 30);
}

void aPositionPastTheEndSavesTheLastFrame() {
    std::string jpeg = target("last.jpg");
    assert(clip::exportFrame(source("numbered.mp4"), 60'000, 1280, jpeg, always) == ExportStatus::Done);
    assert(shownNumber(contentOf(jpeg).pictures.at(0)) == kNumberedFrames - 1);
}

void aTurnedVideoIsSavedUprightAndNoLargerThanAsked() {
    std::string jpeg = target("turned.jpg");
    assert(clip::exportFrame(source("turned.mp4"), 0, 160, jpeg, always) == ExportStatus::Done);
    Picture frame = contentOf(jpeg).pictures.at(0);
    assert(frame.width == 90 && frame.height == 160);
    assert(looksBlue(frame.at(0.2, 0.5)) && looksRed(frame.at(0.8, 0.5)));

    std::string gif = target("turned.gif");
    assert(clip::exportGif(source("turned.mp4"), GifClip{0, 500, 160, 10}, gif, always) == ExportStatus::Done);
    Picture first = contentOf(gif).pictures.at(0);
    assert(first.width == 90 && first.height == 160);
    assert(looksBlue(first.at(0.2, 0.5)) && looksRed(first.at(0.8, 0.5)));
}

void aSceneKeepsTheSizeOfTheVideoUpToTheLargestSide() {
    std::string jpeg = target("scene.jpg");
    assert(clip::exportFrame(source("cinema.mp4"), 0, 3840, jpeg, always) == ExportStatus::Done);
    Picture large = contentOf(jpeg).pictures.at(0);
    assert(large.width == 3840 && large.height == 2025);
    assert(looksRed(large.at(0.9, 0.9)));
    assert(clip::exportFrame(source("numbered.mp4"), 0, 3840, jpeg, always) == ExportStatus::Done);
    Picture small = contentOf(jpeg).pictures.at(0);
    assert(small.width == 160 && small.height == 120);
}

void highDefinitionColorsSurvive() {
    for (const char *name : {"hd_green.mp4", "hd_green_untagged.mp4"}) {
        std::string jpeg = target("hd.jpg");
        assert(clip::exportFrame(source(name), 0, 1280, jpeg, always) == ExportStatus::Done);
        Rgb green = contentOf(jpeg).pictures.at(0).at(0.5, 0.5);
        std::printf("  %s: %d %d %d\n", name, green.red, green.green, green.blue);
        assert(near(green.red, 40) && near(green.green, 180) && near(green.blue, 60));
    }
}

void aGifHoldsTheAskedRangeAtTheAskedRate() {
    std::string gif = target("range.gif");
    assert(clip::exportGif(source("numbered.mp4"), GifClip{1000, 4000, 80, 10}, gif, always) == ExportStatus::Done);
    Media media = contentOf(gif);
    std::printf("  gif: %zu frames, %lld ms, %dx%d\n", media.pictures.size(), static_cast<long long>(media.durationMs),
                media.pictures[0].width, media.pictures[0].height);
    assert(media.pictures.size() == 30);
    assert(media.durationMs == 3000);
    assert(media.pictures[0].width == 80 && media.pictures[0].height == 60);
    for (size_t i = 0; i < media.pictures.size(); ++i) {
        assert(media.pictures[i].atMs == static_cast<int64_t>(i) * 100);
        int sampledFrame = 25 + static_cast<int>(i * 5 / 2);
        int found = shownNumber(media.pictures[i]);
        if (std::abs(found - sampledFrame) > 1) std::printf("  gif frame %zu: wanted source frame %d, got %d\n", i, sampledFrame, found);
        assert(std::abs(found - sampledFrame) <= 1);
    }
}

void aGifOfTheWholeVideoIsAsLongAsTheVideo() {
    std::string gif = target("whole.gif");
    assert(clip::exportGif(source("numbered.ts"), GifClip{0, clip::kUntilTheEnd, 80, 10}, gif, always) == ExportStatus::Done);
    Media media = contentOf(gif);
    assert(std::llabs(media.durationMs - 4000) <= 100);
    assert(std::abs(shownNumber(media.pictures.back()) - (kNumberedFrames - 1)) <= 3);
}

void aLongVideoKeepsItsColorsWhenOnlyKeyframesAreSampled() {
    std::string gif = target("long.gif");
    assert(clip::exportGif(source("long_halves.mp4"), GifClip{0, clip::kUntilTheEnd, 64, 10}, gif, always) == ExportStatus::Done);
    Media media = contentOf(gif);
    assert(media.pictures.size() == 400);
    assert(looksRed(media.pictures[100].at(0.5, 0.5)));
    assert(looksBlue(media.pictures[300].at(0.5, 0.5)));
}

void soundIsSavedWithItsLengthPitchAndChannels() {
    std::string mp3 = target("sound.mp3");
    assert(clip::exportMp3(source("two_languages.mp4"), clip::kDefaultAudioStream, mp3, always) == ExportStatus::Done);
    Media first = contentOf(mp3);
    std::printf("  mp3: %lld ms, %.0f Hz, %d channels at %d\n", static_cast<long long>(first.durationMs), pitchOf(first), first.channels, first.sampleRate);
    assert(std::llabs(first.durationMs - 5000) <= 100);
    assert(std::fabs(pitchOf(first) - 440) < 5);
    assert(first.channels == 2 && first.sampleRate == 48000);

    assert(clip::exportMp3(source("two_languages.mp4"), 2, mp3, always) == ExportStatus::Done);
    assert(std::fabs(pitchOf(contentOf(mp3)) - 880) < 5);
}

void aWavOfAnyRateOrChannelCountBecomesAnMp3() {
    std::string mp3 = target("wav.mp3");
    assert(clip::exportMp3(source("mono_96k.wav"), clip::kDefaultAudioStream, mp3, always) == ExportStatus::Done);
    Media mono = contentOf(mp3);
    assert(mono.channels == 1 && mono.sampleRate == 48000 && std::fabs(pitchOf(mono) - 440) < 5);

    assert(clip::exportMp3(source("surround_7k.wav"), clip::kDefaultAudioStream, mp3, always) == ExportStatus::Done);
    Media surround = contentOf(mp3);
    assert(surround.channels == 2 && surround.sampleRate == 8000 && std::fabs(pitchOf(surround) - 440) < 5);
}

void aFileWithNothingToSaveSaysSo() {
    std::string out = target("nothing");
    assert(clip::exportMp3(source("numbered.mp4"), clip::kDefaultAudioStream, out, always) == ExportStatus::NothingToExport);
    assert(clip::exportFrame(source("mono_96k.wav"), 0, 320, out, always) == ExportStatus::NothingToExport);
    assert(clip::exportGif(source("mono_96k.wav"), GifClip{0, 1000, 320, 10}, out, always) == ExportStatus::NothingToExport);
}

void aFileThatIsNotMediaIsUnreadable() {
    std::string out = target("unreadable");
    for (const std::string &broken : {source("not_media.mp4"), source("missing.mp4")}) {
        assert(clip::exportMp3(broken, clip::kDefaultAudioStream, out, always) == ExportStatus::Unreadable);
        assert(clip::exportFrame(broken, 0, 320, out, always) == ExportStatus::Unreadable);
        assert(clip::exportGif(broken, GifClip{0, 1000, 320, 10}, out, always) == ExportStatus::Unreadable);
    }
}

void progressMovesForwardAndStoppingEndsTheJob() {
    std::vector<double> seen;
    auto watching = [&](double fraction) {
        seen.push_back(fraction);
        return true;
    };
    assert(clip::exportGif(source("numbered.mp4"), GifClip{0, 3000, 80, 10}, target("p.gif"), watching) == ExportStatus::Done);
    assert(std::is_sorted(seen.begin(), seen.end()) && seen.front() >= 0 && seen.back() > 0.9 && seen.back() <= 1);
    seen.clear();
    assert(clip::exportMp3(source("two_languages.mp4"), clip::kDefaultAudioStream, target("p.mp3"), watching) == ExportStatus::Done);
    assert(std::is_sorted(seen.begin(), seen.end()) && seen.back() > 0.9 && seen.back() <= 1);

    auto untilHalf = [](double fraction) { return fraction < 0.5; };
    assert(clip::exportGif(source("numbered.mp4"), GifClip{0, 3000, 80, 10}, target("c.gif"), untilHalf) == ExportStatus::Cancelled);
    assert(clip::exportMp3(source("two_languages.mp4"), clip::kDefaultAudioStream, target("c.mp3"), untilHalf) == ExportStatus::Cancelled);
    auto never = [](double) { return false; };
    assert(clip::exportFrame(source("numbered.mp4"), 2000, 320, target("c.jpg"), never) == ExportStatus::Cancelled);
}

void aTargetThatCannotBeWrittenFails() {
    std::string nowhere = results + "/no_such_folder/out";
    assert(clip::exportFrame(source("numbered.mp4"), 0, 320, nowhere, always) == ExportStatus::WriteFailed);
    assert(clip::exportGif(source("numbered.mp4"), GifClip{0, 1000, 320, 10}, nowhere, always) == ExportStatus::WriteFailed);
    assert(clip::exportMp3(source("two_languages.mp4"), clip::kDefaultAudioStream, nowhere, always) == ExportStatus::WriteFailed);
}

template <typename Work>
ExportStatus withStorageFor(int64_t bytes, Work work) {
    rlimit usual{};
    getrlimit(RLIMIT_FSIZE, &usual);
    rlimit tight = usual;
    tight.rlim_cur = static_cast<rlim_t>(bytes);
    assert(setrlimit(RLIMIT_FSIZE, &tight) == 0);
    ExportStatus status = work();
    setrlimit(RLIMIT_FSIZE, &usual);
    return status;
}

int64_t sizeOf(const std::string &path) {
    struct stat info {};
    assert(stat(path.c_str(), &info) == 0);
    return info.st_size;
}

void storageThatFillsUpFailsEvenOnTheLastByte() {
    std::signal(SIGXFSZ, SIG_IGN);
    std::string out = target("full");
    std::vector<std::function<ExportStatus()>> exports = {
            [&] { return clip::exportFrame(source("detailed.mp4"), 0, 320, out, always); },
            [&] { return clip::exportGif(source("detailed.mp4"), GifClip{0, 1000, 320, 10}, out, always); },
            [&] { return clip::exportMp3(source("two_languages.mp4"), clip::kDefaultAudioStream, out, always); },
    };
    for (const auto &work : exports) {
        std::remove(out.c_str());
        assert(work() == ExportStatus::Done);
        int64_t size = sizeOf(out);
        std::remove(out.c_str());
        assert(withStorageFor(size, work) == ExportStatus::Done);
        for (int64_t limit : {size - 1, size / 2, int64_t{0}}) {
            std::remove(out.c_str());
            assert(withStorageFor(limit, work) == ExportStatus::WriteFailed);
        }
    }
}

}

int main(int argc, char **argv) {
    assert(argc == 3);
    fixtures = argv[1];
    results = argv[2];
    av_log_set_level(AV_LOG_FATAL);
    theBundledLibrariesHaveEveryEncoderAndFormat();
    theSavedFrameIsTheOneShownAtThatPosition();
    aPositionRoundedDownByAMillisecondStillFindsItsFrame();
    aPositionPastTheEndSavesTheLastFrame();
    aTurnedVideoIsSavedUprightAndNoLargerThanAsked();
    aSceneKeepsTheSizeOfTheVideoUpToTheLargestSide();
    highDefinitionColorsSurvive();
    aGifHoldsTheAskedRangeAtTheAskedRate();
    aGifOfTheWholeVideoIsAsLongAsTheVideo();
    aLongVideoKeepsItsColorsWhenOnlyKeyframesAreSampled();
    soundIsSavedWithItsLengthPitchAndChannels();
    aWavOfAnyRateOrChannelCountBecomesAnMp3();
    aFileWithNothingToSaveSaysSo();
    aFileThatIsNotMediaIsUnreadable();
    progressMovesForwardAndStoppingEndsTheJob();
    aTargetThatCannotBeWrittenFails();
    storageThatFillsUpFailsEvenOnTheLastByte();
    std::puts("MediaExport tests: all passed");
    return 0;
}
