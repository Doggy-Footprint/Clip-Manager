#include "SubtitleCues.h"

namespace clip {

namespace {
constexpr int kAssFieldsBeforeText = 8;
constexpr const char *kBlank = " \n";

std::string trimmed(const std::string &text) {
    size_t first = text.find_first_not_of(kBlank);
    if (first == std::string::npos) return "";
    return text.substr(first, text.find_last_not_of(kBlank) - first + 1);
}
}

void SubtitleCues::add(int streamIndex, SubtitleCue cue) {
    if (cue.text.empty() || cue.endMs <= cue.startMs) return;
    std::lock_guard<std::mutex> lock(mutex_);
    cues_[streamIndex].insert(std::move(cue));
}

std::string SubtitleCues::textAt(int streamIndex, int64_t positionMs) const {
    std::lock_guard<std::mutex> lock(mutex_);
    auto stream = cues_.find(streamIndex);
    if (stream == cues_.end()) return "";
    std::string text;
    for (const SubtitleCue &cue : stream->second) {
        if (cue.startMs > positionMs) break;
        if (cue.endMs <= positionMs) continue;
        if (!text.empty()) text += '\n';
        text += cue.text;
    }
    return text;
}

std::string assEventText(const std::string &event) {
    size_t start = 0;
    for (int field = 0; field < kAssFieldsBeforeText; ++field) {
        size_t comma = event.find(',', start);
        if (comma == std::string::npos) return "";
        start = comma + 1;
    }
    std::string text;
    bool inOverride = false;
    for (size_t i = start; i < event.size(); ++i) {
        char c = event[i];
        if (inOverride) {
            inOverride = c != '}';
            continue;
        }
        if (c == '{') {
            inOverride = true;
            continue;
        }
        char next = i + 1 < event.size() ? event[i + 1] : '\0';
        if (c == '\\' && (next == 'N' || next == 'n' || next == 'h')) {
            text += next == 'h' ? ' ' : '\n';
            ++i;
            continue;
        }
        text += c;
    }
    return trimmed(text);
}

}
