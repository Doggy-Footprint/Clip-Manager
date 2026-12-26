#include <algorithm>
#include <functional>

#include "Export.h"
#include "GifPalette.h"
#include "MediaOutput.h"
#include "UprightScaler.h"
#include "VideoFrames.h"

namespace clip {

namespace {

constexpr int64_t kSameFrameMs = 1;
constexpr int64_t kColorSamples = 256;
constexpr int64_t kLongestFullySampledMs = 30'000;
constexpr double kSampledColorShare = 0.3;
constexpr double kKeyframeColorShare = 0.1;

struct Sampling {
    int64_t startMs;
    int64_t endMs;
    int64_t intervalMs;
};

using ImageSink = std::function<bool(const RgbImage &)>;

ExportStatus sampleImages(VideoFrames &frames, UprightScaler &scaler, const Sampling &sampling, const ImageSink &sink,
                          const KeepGoing &keepGoing) {
    FramePtr shown(av_frame_alloc());
    AVRational sampleAspectRatio{1, 1};
    int64_t dueMs = sampling.startMs;
    auto emitUntil = [&](int64_t limitMs) {
        for (; dueMs < std::min(limitMs, sampling.endMs); dueMs += sampling.intervalMs) {
            double fraction = static_cast<double>(dueMs - sampling.startMs) / (sampling.endMs - sampling.startMs);
            if (!keepGoing(fraction)) return ExportStatus::Cancelled;
            if (!sink(scaler.render(shown.get(), sampleAspectRatio))) return ExportStatus::WriteFailed;
        }
        return ExportStatus::Done;
    };
    frames.startAt(sampling.startMs);
    while (dueMs < sampling.endMs && frames.next()) {
        if (!keepGoing(static_cast<double>(dueMs - sampling.startMs) / (sampling.endMs - sampling.startMs))) {
            return ExportStatus::Cancelled;
        }
        if (shown->width > 0) {
            ExportStatus emitted = emitUntil(frames.frameMs() - kSameFrameMs);
            if (emitted != ExportStatus::Done) return emitted;
        }
        sampleAspectRatio = frames.sampleAspectRatio();
        av_frame_unref(shown.get());
        av_frame_move_ref(shown.get(), frames.frame());
    }
    if (frames.status() != ExportStatus::Done) return frames.status();
    if (shown->width == 0) return ExportStatus::Unreadable;
    return emitUntil(sampling.endMs);
}

bool writeGifFrame(MediaOutput &output, const GifPalette &palette, const RgbImage &image, int64_t number) {
    FramePtr picture(av_frame_alloc());
    picture->width = image.width;
    picture->height = image.height;
    picture->format = AV_PIX_FMT_PAL8;
    picture->pts = number;
    if (av_frame_get_buffer(picture.get(), 0) < 0) return false;
    std::copy(palette.argb().begin(), palette.argb().end(), reinterpret_cast<uint32_t *>(picture->data[1]));
    palette.draw(image, picture->data[0], picture->linesize[0]);
    return output.write(picture.get());
}

bool startGif(MediaOutput &output, const RgbImage &first, int framesPerSecond) {
    if (AVCodecContext *encoder = output.encoder()) {
        encoder->width = first.width;
        encoder->height = first.height;
        encoder->pix_fmt = AV_PIX_FMT_PAL8;
        encoder->time_base = AVRational{1, framesPerSecond};
        encoder->framerate = AVRational{framesPerSecond, 1};
    }
    return output.start();
}

}

ExportStatus exportGif(const std::string &source, const GifClip &clip, const std::string &target,
                       const KeepGoing &keepGoing) {
    VideoFrames frames(source);
    if (frames.status() != ExportStatus::Done) return frames.status();
    int64_t intervalMs = 1000 / clip.framesPerSecond;
    int64_t endMs = std::max(clip.endMs == kUntilTheEnd ? frames.durationMs() : clip.endMs, clip.startMs + intervalMs);
    bool keyframesTellTheColors = endMs - clip.startMs > kLongestFullySampledMs;
    double colorShare = keyframesTellTheColors ? kKeyframeColorShare : kSampledColorShare;
    UprightScaler scaler(frames.counterClockwiseDegrees(), clip.maxSide);

    ColorHistogram histogram;
    frames.decodeOnlyKeyframes(keyframesTellTheColors);
    ExportStatus sampled = sampleImages(
            frames, scaler, Sampling{clip.startMs, endMs, std::max(intervalMs, (endMs - clip.startMs) / kColorSamples)},
            [&](const RgbImage &image) {
                histogram.add(image);
                return true;
            },
            [&](double fraction) { return keepGoing(fraction * colorShare); });
    if (sampled != ExportStatus::Done) return sampled;

    GifPalette palette(histogram);
    frames.decodeOnlyKeyframes(false);
    MediaOutput output(target, "gif", "gif");
    int64_t written = 0;
    ExportStatus drawn = sampleImages(
            frames, scaler, Sampling{clip.startMs, endMs, intervalMs},
            [&](const RgbImage &image) {
                if (written == 0 && !startGif(output, image, clip.framesPerSecond)) return false;
                return writeGifFrame(output, palette, image, written++);
            },
            [&](double fraction) { return keepGoing(colorShare + fraction * (1 - colorShare)); });
    if (output.status() != ExportStatus::Done) return output.status();
    return drawn == ExportStatus::Done ? output.finish() : drawn;
}

}
