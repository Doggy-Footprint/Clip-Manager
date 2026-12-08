#pragma once

#include <android/native_window.h>

#include <mutex>

namespace clip {

class VideoWindow {
public:
    static bool rotatesBuffers();
    static void rotateBuffers(ANativeWindow *window, int clockwiseDegrees);

    void set(ANativeWindow *window) {
        std::lock_guard<std::mutex> lock(mutex_);
        if (window_) ANativeWindow_release(window_);
        window_ = window;
    }

    bool present() {
        std::lock_guard<std::mutex> lock(mutex_);
        return window_ != nullptr;
    }

    template <typename Use>
    auto use(Use use) {
        std::lock_guard<std::mutex> lock(mutex_);
        return use(window_);
    }

private:
    std::mutex mutex_;
    ANativeWindow *window_ = nullptr;
};

}
