#pragma once

#include <atomic>
#include <string>
#include <vector>

namespace clip {

enum class StreamKind { Video, Audio, Subtitle, Other };

struct StreamInfo {
    int index;
    StreamKind kind;
    bool playable;
    std::string language;
    std::string title;
    bool isDefault = false;
    bool forced = false;
};

enum class PacketRoute { Video, Audio, Subtitle, Drop };

class TrackTable {
public:
    TrackTable() = default;

    TrackTable(int videoStream, const std::vector<StreamInfo> &streams) : videoStream_(videoStream) {
        for (const StreamInfo &stream : streams) {
            if (stream.kind == StreamKind::Audio || stream.kind == StreamKind::Subtitle) tracks_.push_back(stream);
        }
    }

    const std::vector<StreamInfo> &tracks() const { return tracks_; }

    PacketRoute route(int streamIndex) const {
        if (streamIndex == videoStream_) return PacketRoute::Video;
        for (const StreamInfo &track : tracks_) {
            if (track.index != streamIndex) continue;
            if (!track.playable) return PacketRoute::Drop;
            return track.kind == StreamKind::Audio ? PacketRoute::Audio : PacketRoute::Subtitle;
        }
        return PacketRoute::Drop;
    }

    bool isPlayableAudio(int streamIndex) const { return route(streamIndex) == PacketRoute::Audio; }

    int initialAudio(int preferred) const {
        if (isPlayableAudio(preferred)) return preferred;
        for (const StreamInfo &track : tracks_) {
            if (isPlayableAudio(track.index)) return track.index;
        }
        return -1;
    }

private:
    int videoStream_ = -1;
    std::vector<StreamInfo> tracks_;
};

enum class AudioAdmission { Drop, Decode, OpenThenDecode };

class AudioTrackSelector {
public:
    void select(int streamIndex) { selected_.store(streamIndex); }

    int selected() const { return selected_.load(); }

    AudioAdmission admit(int streamIndex) {
        if (streamIndex != selected_.load()) return AudioAdmission::Drop;
        if (streamIndex == decoding_) return AudioAdmission::Decode;
        decoding_ = streamIndex;
        return AudioAdmission::OpenThenDecode;
    }

private:
    std::atomic<int> selected_{-1};
    int decoding_ = -1;
};

}
