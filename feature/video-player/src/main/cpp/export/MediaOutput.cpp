#include "MediaOutput.h"

#include <cerrno>

namespace clip {

MediaOutput::MediaOutput(const std::string &path, const char *format, const char *encoder) : path_(path) {
    const AVCodec *codec = avcodec_find_encoder_by_name(encoder);
    if (codec == nullptr) {
        error_ = AVERROR_ENCODER_NOT_FOUND;
        return;
    }
    encoder_.reset(avcodec_alloc_context3(codec));
    succeeded(avformat_alloc_output_context2(&output_, nullptr, format, path.c_str()));
}

MediaOutput::~MediaOutput() { close(); }

bool MediaOutput::start() {
    if (error_ < 0) return false;
    if (output_->oformat->flags & AVFMT_GLOBALHEADER) encoder_->flags |= AV_CODEC_FLAG_GLOBAL_HEADER;
    if (!succeeded(avcodec_open2(encoder_.get(), nullptr, nullptr))) return false;
    AVStream *stream = avformat_new_stream(output_, nullptr);
    if (!succeeded(stream != nullptr ? 0 : AVERROR(ENOMEM))) return false;
    stream->time_base = encoder_->time_base;
    stream->avg_frame_rate = encoder_->framerate;
    return succeeded(avcodec_parameters_from_context(stream->codecpar, encoder_.get())) &&
           succeeded(avio_open(&output_->pb, path_.c_str(), AVIO_FLAG_WRITE)) &&
           succeeded(avformat_write_header(output_, nullptr));
}

bool MediaOutput::write(const AVFrame *frame) {
    if (error_ < 0 || !succeeded(avcodec_send_frame(encoder_.get(), frame))) return false;
    while (true) {
        int received = avcodec_receive_packet(encoder_.get(), packet_.get());
        if (received == AVERROR(EAGAIN) || received == AVERROR_EOF) return true;
        if (!succeeded(received)) return false;
        packet_->stream_index = 0;
        av_packet_rescale_ts(packet_.get(), encoder_->time_base, output_->streams[0]->time_base);
        if (!succeeded(av_interleaved_write_frame(output_, packet_.get()))) return false;
    }
}

ExportStatus MediaOutput::finish() {
    if (write(nullptr)) succeeded(av_write_trailer(output_));
    close();
    return status();
}

ExportStatus MediaOutput::status() const {
    if (error_ >= 0) return ExportStatus::Done;
    return error_ == AVERROR(ENOSPC) || error_ == AVERROR(EDQUOT) ? ExportStatus::NoSpace : ExportStatus::WriteFailed;
}

bool MediaOutput::succeeded(int result) {
    if (result < 0 && error_ >= 0) error_ = result;
    return result >= 0;
}

void MediaOutput::close() {
    if (output_ == nullptr) return;
    if (output_->pb != nullptr) succeeded(avio_closep(&output_->pb));
    avformat_free_context(output_);
    output_ = nullptr;
}

}
