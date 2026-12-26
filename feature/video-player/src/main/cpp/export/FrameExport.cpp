#include "Export.h"
#include "MediaOutput.h"
#include "UprightScaler.h"
#include "VideoFrames.h"

namespace clip {

namespace {

constexpr int kJpegQuality = 3;
constexpr int64_t kSameFrameMs = 1;

FramePtr jpegPicture(const RgbImage &image) {
    FramePtr picture(av_frame_alloc());
    picture->width = image.width;
    picture->height = image.height;
    picture->format = AV_PIX_FMT_YUVJ420P;
    picture->color_range = AVCOL_RANGE_JPEG;
    picture->pts = 0;
    picture->quality = kJpegQuality * FF_QP2LAMBDA;
    if (av_frame_get_buffer(picture.get(), 0) < 0) return nullptr;
    ScalerPtr converter(sws_getContext(image.width, image.height, AV_PIX_FMT_RGB24, image.width, image.height,
                                       AV_PIX_FMT_YUVJ420P, SWS_BICUBIC | SWS_ACCURATE_RND, nullptr, nullptr, nullptr));
    if (!converter) return nullptr;
    const uint8_t *planes[4] = {image.pixels.data(), nullptr, nullptr, nullptr};
    int strides[4] = {image.stride(), 0, 0, 0};
    sws_scale(converter.get(), planes, strides, 0, image.height, picture->data, picture->linesize);
    return picture;
}

ExportStatus writeJpeg(const RgbImage &image, const std::string &target) {
    FramePtr picture = jpegPicture(image);
    if (!picture) return ExportStatus::WriteFailed;
    MediaOutput output(target, "mjpeg", "mjpeg");
    if (AVCodecContext *encoder = output.encoder()) {
        encoder->width = image.width;
        encoder->height = image.height;
        encoder->pix_fmt = AV_PIX_FMT_YUVJ420P;
        encoder->color_range = AVCOL_RANGE_JPEG;
        encoder->time_base = AVRational{1, 1};
        encoder->flags |= AV_CODEC_FLAG_QSCALE;
        encoder->global_quality = kJpegQuality * FF_QP2LAMBDA;
    }
    if (!output.start() || !output.write(picture.get())) return output.status();
    return output.finish();
}

}

ExportStatus exportFrame(const std::string &source, int64_t positionMs, int maxSide, const std::string &target,
                         const KeepGoing &keepGoing) {
    VideoFrames frames(source);
    frames.startAt(positionMs);
    UprightScaler scaler(frames.counterClockwiseDegrees(), maxSide);
    FramePtr shown(av_frame_alloc());
    AVRational sampleAspectRatio{1, 1};
    while (frames.next()) {
        if (!keepGoing(0)) return ExportStatus::Cancelled;
        if (shown->width > 0 && frames.frameMs() > positionMs + kSameFrameMs) break;
        sampleAspectRatio = frames.sampleAspectRatio();
        av_frame_unref(shown.get());
        av_frame_move_ref(shown.get(), frames.frame());
    }
    if (frames.status() != ExportStatus::Done) return frames.status();
    if (shown->width == 0) return ExportStatus::Unreadable;
    return writeJpeg(scaler.render(shown.get(), sampleAspectRatio), target);
}

}
