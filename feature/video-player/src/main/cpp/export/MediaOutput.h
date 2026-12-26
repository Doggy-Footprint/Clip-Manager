#pragma once

#include <string>

#include "Export.h"
#include "FfmpegPtr.h"

namespace clip {

class MediaOutput {
public:
    MediaOutput(const std::string &path, const char *format, const char *encoder);
    MediaOutput(const MediaOutput &) = delete;
    MediaOutput &operator=(const MediaOutput &) = delete;
    ~MediaOutput();

    AVCodecContext *encoder() const { return encoder_.get(); }
    bool start();
    bool write(const AVFrame *frame);
    ExportStatus finish();
    ExportStatus status() const;

private:
    bool succeeded(int result);
    void close();

    std::string path_;
    AVFormatContext *output_ = nullptr;
    CodecPtr encoder_;
    PacketPtr packet_{av_packet_alloc()};
    int error_ = 0;
};

}
