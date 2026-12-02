#pragma once

#include <cstdint>
#include <optional>
#include <set>

namespace clip {

class DecodeTimestamps {
public:
    static constexpr int64_t kMaxReorderMicros = 1'000'000;

    int64_t input(std::optional<int64_t> ptsMicros, std::optional<int64_t> dtsMicros) {
        if (!ptsMicros) guessing_ = true;
        last_ = ptsMicros ? *ptsMicros : dtsMicros ? *dtsMicros : last_;
        slots_.insert(last_);
        undecoded_.insert(last_);
        return last_;
    }

    int64_t output(int64_t codecMicros) {
        eraseOne(undecoded_, codecMicros);
        while (!undecoded_.empty() && *undecoded_.begin() < codecMicros - kMaxReorderMicros) {
            undecoded_.erase(undecoded_.begin());
            if (!slots_.empty()) slots_.erase(slots_.begin());
        }
        if (!guessing_ || slots_.empty()) {
            eraseOne(slots_, codecMicros);
            return codecMicros;
        }
        int64_t shown = *slots_.begin();
        slots_.erase(slots_.begin());
        return shown;
    }

    void flush() {
        slots_.clear();
        undecoded_.clear();
    }

private:
    static void eraseOne(std::multiset<int64_t> &values, int64_t value) {
        auto found = values.find(value);
        if (found != values.end()) values.erase(found);
    }

    std::multiset<int64_t> slots_;
    std::multiset<int64_t> undecoded_;
    int64_t last_ = 0;
    bool guessing_ = false;
};

}
