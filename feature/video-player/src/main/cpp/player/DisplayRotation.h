#pragma once

#include <cmath>
#include <cstdint>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavutil/display.h>
}

namespace clip {

inline double displayMatrixRotation(const AVStream *stream) {
    size_t size = 0;
#if LIBAVCODEC_VERSION_INT >= AV_VERSION_INT(60, 31, 100)
    const AVPacketSideData *found = av_packet_side_data_get(
            stream->codecpar->coded_side_data, stream->codecpar->nb_coded_side_data, AV_PKT_DATA_DISPLAYMATRIX);
    const uint8_t *matrix = found != nullptr ? found->data : nullptr;
    if (found != nullptr) size = found->size;
#else
    const uint8_t *matrix = av_stream_get_side_data(stream, AV_PKT_DATA_DISPLAYMATRIX, &size);
#endif
    if (matrix == nullptr || size < 9 * sizeof(int32_t)) return NAN;
    return av_display_rotation_get(reinterpret_cast<const int32_t *>(matrix));
}

}
