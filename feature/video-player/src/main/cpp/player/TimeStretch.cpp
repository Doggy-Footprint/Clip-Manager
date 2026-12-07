#include "TimeStretch.h"

#include <algorithm>
#include <cmath>
#include <limits>

namespace clip {

namespace {
constexpr double kHopSeconds = 0.015;
constexpr double kToleranceSeconds = 0.010;
constexpr int kCoarseStep = 4;
constexpr double kPi = 3.14159265358979323846;

int16_t toPcm(float sample) {
    return static_cast<int16_t>(std::clamp(std::lround(sample), -32768L, 32767L));
}
}

TimeStretch::TimeStretch(int sampleRate, int channels)
    : sampleRate_(sampleRate),
      channels_(channels),
      hop_(static_cast<int>(sampleRate * kHopSeconds)),
      window_(2 * hop_),
      tolerance_(static_cast<int>(sampleRate * kToleranceSeconds)),
      fade_(window_),
      tail_(static_cast<size_t>(hop_) * channels) {
    for (int i = 0; i < window_; ++i) {
        fade_[i] = static_cast<float>(0.5 - 0.5 * std::cos(2.0 * kPi * i / window_));
    }
}

void TimeStretch::setSpeed(double speed) { speed_ = speed; }

void TimeStretch::reset() {
    input_.clear();
    mono_.clear();
    std::fill(tail_.begin(), tail_.end(), 0.0f);
    analysis_ = 0.0;
    previous_.reset();
}

double TimeStretch::bufferedSeconds() const { return (frames() - analysis_) / sampleRate_; }

int TimeStretch::frames() const { return static_cast<int>(mono_.size()); }

void TimeStretch::process(const int16_t *input, int frames, std::vector<int16_t> *output) {
    input_.insert(input_.end(), input, input + static_cast<size_t>(frames) * channels_);
    for (int i = 0; i < frames; ++i) {
        float sum = 0.0f;
        for (int c = 0; c < channels_; ++c) sum += input[i * channels_ + c];
        mono_.push_back(sum / channels_);
    }
    while (step(output)) {
    }
    discardConsumed();
}

bool TimeStretch::step(std::vector<int16_t> *output) {
    int available = frames();
    int nominal = static_cast<int>(std::lround(analysis_));
    int start = nominal;
    if (previous_) {
        int natural = *previous_ + hop_;
        if (std::abs(natural - nominal) <= tolerance_) {
            start = natural;
        } else {
            int from = std::max(0, nominal - tolerance_);
            int to = nominal + tolerance_;
            if (to + window_ > available || natural + hop_ > available) return false;
            start = bestStart(from, to, natural);
        }
    }
    if (start + window_ > available) return false;

    const float *segment = input_.data() + static_cast<size_t>(start) * channels_;
    const float *second = segment + static_cast<size_t>(hop_) * channels_;
    for (int j = 0; j < hop_; ++j) {
        for (int c = 0; c < channels_; ++c) {
            int k = j * channels_ + c;
            output->push_back(toPcm(tail_[k] + segment[k] * fade_[j]));
            tail_[k] = second[k] * fade_[hop_ + j];
        }
    }
    previous_ = start;
    analysis_ += speed_ * hop_;
    return true;
}

int TimeStretch::bestStart(int from, int to, int natural) const {
    int coarse = mostSimilar(from, to, kCoarseStep, natural);
    return mostSimilar(std::max(from, coarse - kCoarseStep), std::min(to, coarse + kCoarseStep), 1, natural);
}

int TimeStretch::mostSimilar(int from, int to, int step, int natural) const {
    const float *target = mono_.data() + natural;
    int best = from;
    float bestScore = -std::numeric_limits<float>::infinity();
    for (int start = from; start <= to; start += step) {
        const float *candidate = mono_.data() + start;
        float dot = 0.0f;
        float energy = 0.0f;
        for (int j = 0; j < hop_; j += step) {
            dot += target[j] * candidate[j];
            energy += candidate[j] * candidate[j];
        }
        float score = dot / std::sqrt(std::max(energy, 1.0f));
        if (score > bestScore) {
            bestScore = score;
            best = start;
        }
    }
    return best;
}

void TimeStretch::discardConsumed() {
    int keep = static_cast<int>(analysis_) - tolerance_;
    if (previous_) keep = std::min(keep, *previous_ + hop_);
    int drop = std::clamp(keep, 0, frames());
    if (drop == 0) return;
    input_.erase(input_.begin(), input_.begin() + static_cast<size_t>(drop) * channels_);
    mono_.erase(mono_.begin(), mono_.begin() + drop);
    analysis_ -= drop;
    if (previous_) *previous_ -= drop;
}

}
