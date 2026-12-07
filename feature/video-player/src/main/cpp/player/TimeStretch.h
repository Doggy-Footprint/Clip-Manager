#pragma once

#include <cstdint>
#include <optional>
#include <vector>

namespace clip {

class TimeStretch {
public:
    TimeStretch(int sampleRate, int channels);

    void setSpeed(double speed);
    void reset();
    void process(const int16_t *input, int frames, std::vector<int16_t> *output);
    double bufferedSeconds() const;

private:
    int frames() const;
    bool step(std::vector<int16_t> *output);
    int bestStart(int from, int to, int natural) const;
    int mostSimilar(int from, int to, int step, int natural) const;
    void discardConsumed();

    int sampleRate_;
    int channels_;
    int hop_;
    int window_;
    int tolerance_;
    double speed_ = 1.0;
    std::vector<float> fade_;
    std::vector<float> input_;
    std::vector<float> mono_;
    std::vector<float> tail_;
    double analysis_ = 0.0;
    std::optional<int> previous_;
};

}
