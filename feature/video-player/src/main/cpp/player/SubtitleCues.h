#pragma once

#include <cstdint>
#include <map>
#include <mutex>
#include <set>
#include <string>
#include <tuple>

namespace clip {

struct SubtitleCue {
    int64_t startMs;
    int64_t endMs;
    std::string text;

    bool operator<(const SubtitleCue &other) const {
        return std::tie(startMs, endMs, text) < std::tie(other.startMs, other.endMs, other.text);
    }
};

class SubtitleCues {
public:
    void add(int streamIndex, SubtitleCue cue);
    std::string textAt(int streamIndex, int64_t positionMs) const;

private:
    mutable std::mutex mutex_;
    std::map<int, std::set<SubtitleCue>> cues_;
};

std::string assEventText(const std::string &event);

}
