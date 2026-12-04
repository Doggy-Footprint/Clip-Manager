#pragma once

#include <cstddef>
#include <cstdint>
#include <optional>

namespace clip {

enum class NalCodec { Other, H264, Hevc };

class DisposablePictures {
public:
    DisposablePictures() = default;

    DisposablePictures(NalCodec codec, const uint8_t *extradata, size_t extradataSize) {
        bool annexB = extradataSize < 3 || (extradata[0] == 0 && extradata[1] == 0 && extradata[2] <= 1);
        if (codec == NalCodec::H264) {
            if (annexB || (extradataSize >= kAvcCHeaderSize && extradata[0] == 1)) {
                codec_ = codec;
                lengthSize_ = annexB ? 0 : (extradata[4] & 3) + 1;
            }
        } else if (codec == NalCodec::Hevc) {
            std::optional<int> layers =
                    annexB ? spsTemporalLayers(extradata, extradataSize) : hvcCTemporalLayers(extradata, extradataSize);
            if (layers) {
                codec_ = codec;
                lengthSize_ = annexB ? 0 : (extradata[21] & 3) + 1;
                highestTemporalId_ = *layers - 1;
            }
        }
    }

    bool matches(const uint8_t *packet, size_t packetSize) const {
        if (codec_ == NalCodec::Other) return false;
        NalReader nals(packet, packetSize, lengthSize_);
        bool sawPicture = false;
        while (std::optional<Nal> nal = nals.next()) {
            switch (roleOf(*nal)) {
                case NalRole::DisposableSlice: sawPicture = true; break;
                case NalRole::Neutral: break;
                case NalRole::Needed: return false;
            }
        }
        return sawPicture && nals.intact();
    }

private:
    static constexpr size_t kAvcCHeaderSize = 7;
    static constexpr size_t kHvcCHeaderSize = 23;

    enum class NalRole { DisposableSlice, Neutral, Needed };

    struct Nal {
        const uint8_t *data;
        size_t size;
    };

    class NalReader {
    public:
        NalReader(const uint8_t *data, size_t size, int lengthSize)
            : data_(data), size_(size), lengthSize_(static_cast<size_t>(lengthSize)) {}

        std::optional<Nal> next() {
            if (lengthSize_ == 0) {
                size_t start = startCodeFrom(pos_);
                if (start == size_) return std::nullopt;
                size_t begin = start + 3;
                pos_ = startCodeFrom(begin);
                return Nal{data_ + begin, pos_ - begin};
            }
            if (pos_ == size_) return std::nullopt;
            if (size_ - pos_ < lengthSize_) return broken();
            size_t length = 0;
            for (size_t i = 0; i < lengthSize_; ++i) length = length << 8 | data_[pos_++];
            if (length > size_ - pos_) return broken();
            Nal nal{data_ + pos_, length};
            pos_ += length;
            return nal;
        }

        bool intact() const { return intact_; }

    private:
        size_t startCodeFrom(size_t from) const {
            for (size_t i = from; i + 3 <= size_; ++i) {
                if (data_[i] == 0 && data_[i + 1] == 0 && data_[i + 2] == 1) return i;
            }
            return size_;
        }

        std::optional<Nal> broken() {
            intact_ = false;
            return std::nullopt;
        }

        const uint8_t *data_;
        size_t size_;
        size_t lengthSize_;
        size_t pos_ = 0;
        bool intact_ = true;
    };

    static std::optional<int> hvcCTemporalLayers(const uint8_t *hvcC, size_t size) {
        if (size < kHvcCHeaderSize) return std::nullopt;
        int layers = (hvcC[21] >> 3) & 7;
        return layers > 0 ? std::optional<int>(layers) : std::nullopt;
    }

    static std::optional<int> spsTemporalLayers(const uint8_t *annexB, size_t size) {
        NalReader nals(annexB, size, 0);
        while (std::optional<Nal> nal = nals.next()) {
            if (nal->size >= 3 && ((nal->data[0] >> 1) & 0x3F) == 33) return ((nal->data[2] >> 1) & 7) + 1;
        }
        return std::nullopt;
    }

    NalRole roleOf(Nal nal) const { return codec_ == NalCodec::H264 ? h264Role(nal) : hevcRole(nal); }

    static NalRole h264Role(Nal nal) {
        if (nal.size < 1 || (nal.data[0] & 0x80)) return NalRole::Needed;
        int type = nal.data[0] & 0x1F;
        int refIdc = (nal.data[0] >> 5) & 3;
        if (type == 7 || type == 8 || type == 13 || type == 15) return NalRole::Needed;
        bool slice = (type >= 1 && type <= 5) || type == 20 || type == 21;
        if (!slice) return NalRole::Neutral;
        return refIdc == 0 ? NalRole::DisposableSlice : NalRole::Needed;
    }

    NalRole hevcRole(Nal nal) const {
        if (nal.size < 2 || (nal.data[0] & 0x80) || (nal.data[1] & 7) == 0) return NalRole::Needed;
        int type = (nal.data[0] >> 1) & 0x3F;
        int layer = ((nal.data[0] & 1) << 5) | (nal.data[1] >> 3);
        int temporalId = (nal.data[1] & 7) - 1;
        if (type == 32 || type == 33 || type == 34) return NalRole::Needed;
        bool slice = type < 32;
        if (!slice) return NalRole::Neutral;
        bool subLayerNonReference = type <= 14 && type % 2 == 0;
        return subLayerNonReference && layer == 0 && temporalId == highestTemporalId_ ? NalRole::DisposableSlice
                                                                                       : NalRole::Needed;
    }

    NalCodec codec_ = NalCodec::Other;
    int lengthSize_ = 0;
    int highestTemporalId_ = 0;
};

}
