#include "MediaStreams.h"

#include <string>

#include "../export/FfmpegPtr.h"
#include "CodecMap.h"

extern "C" {
#include <libavcodec/codec_desc.h>
#include <libavutil/dict.h>
}

namespace clip {

namespace {
constexpr int64_t kOpenEndedCueMs = 5000;
constexpr AVRational kMillis{1, 1000};

std::string tag(const AVStream *stream, const char *key) {
    const AVDictionaryEntry *entry = av_dict_get(stream->metadata, key, nullptr, 0);
    if (entry == nullptr || entry->value == nullptr) return "";
    std::string value = entry->value;
    return value == "und" ? "" : value;
}

bool isTextSubtitle(AVCodecID id) {
    const AVCodecDescriptor *descriptor = avcodec_descriptor_get(id);
    return descriptor != nullptr && (descriptor->props & AV_CODEC_PROP_TEXT_SUB) != 0 && avcodec_find_decoder(id) != nullptr;
}

StreamKind kindOf(AVMediaType type) {
    switch (type) {
        case AVMEDIA_TYPE_VIDEO: return StreamKind::Video;
        case AVMEDIA_TYPE_AUDIO: return StreamKind::Audio;
        case AVMEDIA_TYPE_SUBTITLE: return StreamKind::Subtitle;
        default: return StreamKind::Other;
    }
}

std::string rectText(const AVSubtitleRect *rect) {
    if (rect->type == SUBTITLE_ASS && rect->ass != nullptr) return assEventText(rect->ass);
    if (rect->type == SUBTITLE_TEXT && rect->text != nullptr) return rect->text;
    return "";
}
}

std::vector<StreamInfo> probeStreams(const AVFormatContext *fmt) {
    std::vector<StreamInfo> streams;
    for (unsigned i = 0; i < fmt->nb_streams; ++i) {
        const AVStream *stream = fmt->streams[i];
        StreamKind kind = kindOf(stream->codecpar->codec_type);
        AVCodecID id = stream->codecpar->codec_id;
        bool playable = kind == StreamKind::Subtitle ? isTextSubtitle(id) : avcodec_find_decoder(id) != nullptr;
        streams.push_back({static_cast<int>(i), kind, playable, tag(stream, "language"), tag(stream, "title"),
                           (stream->disposition & AV_DISPOSITION_DEFAULT) != 0,
                           (stream->disposition & AV_DISPOSITION_FORCED) != 0});
    }
    return streams;
}

bool canShow(AVCodecID video) { return mediaCodecMimeFor(video) != nullptr || avcodec_find_decoder(video) != nullptr; }

int64_t lengthMs(const AVFormatContext *fmt) { return fmt->duration > 0 ? fmt->duration / 1000 : 0; }

std::optional<int64_t> videoLengthMs(const std::string &path) {
    InputPtr input = openInput(path);
    if (!input) return std::nullopt;
    int video = av_find_best_stream(input.get(), AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
    if (video < 0 || !canShow(input->streams[video]->codecpar->codec_id)) return std::nullopt;
    return lengthMs(input.get());
}

void SubtitleDecoders::open(const AVFormatContext *fmt, const TrackTable &tracks) {
    close();
    for (const StreamInfo &track : tracks.tracks()) {
        if (tracks.route(track.index) != PacketRoute::Subtitle) continue;
        const AVStream *stream = fmt->streams[track.index];
        const AVCodec *codec = avcodec_find_decoder(stream->codecpar->codec_id);
        AVCodecContext *context = avcodec_alloc_context3(codec);
        if (context == nullptr) continue;
        avcodec_parameters_to_context(context, stream->codecpar);
        context->pkt_timebase = stream->time_base;
        if (avcodec_open2(context, codec, nullptr) != 0) {
            avcodec_free_context(&context);
            continue;
        }
        decoders_[track.index] = Decoder{context, stream->time_base};
    }
}

void SubtitleDecoders::decode(const AVPacket *packet, SubtitleCues *cues) {
    auto found = decoders_.find(packet->stream_index);
    if (found == decoders_.end() || packet->pts == AV_NOPTS_VALUE) return;
    AVSubtitle subtitle{};
    int gotSubtitle = 0;
    if (avcodec_decode_subtitle2(found->second.context, &subtitle, &gotSubtitle, packet) < 0 || !gotSubtitle) return;
    std::string text;
    for (unsigned i = 0; i < subtitle.num_rects; ++i) {
        std::string line = rectText(subtitle.rects[i]);
        if (line.empty()) continue;
        if (!text.empty()) text += '\n';
        text += line;
    }
    int64_t packetMs = av_rescale_q(packet->pts, found->second.timeBase, kMillis);
    int64_t startMs = packetMs + subtitle.start_display_time;
    int64_t endMs = subtitle.end_display_time > subtitle.start_display_time ? packetMs + subtitle.end_display_time
                                                                             : startMs + kOpenEndedCueMs;
    cues->add(packet->stream_index, {startMs, endMs, text});
    avsubtitle_free(&subtitle);
}

void SubtitleDecoders::close() {
    for (auto &entry : decoders_) avcodec_free_context(&entry.second.context);
    decoders_.clear();
}

}
