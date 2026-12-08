#include "VideoWindow.h"

#include <dlfcn.h>

#include <cstdint>

namespace clip {

namespace {

using SetBuffersTransformFn = int32_t (*)(ANativeWindow *, int32_t);

SetBuffersTransformFn setBuffersTransform() {
    static SetBuffersTransformFn fn = [] {
        void *android = dlopen("libandroid.so", RTLD_NOW);
        return android != nullptr
                       ? reinterpret_cast<SetBuffersTransformFn>(dlsym(android, "ANativeWindow_setBuffersTransform"))
                       : nullptr;
    }();
    return fn;
}

int32_t windowTransformFor(int clockwiseDegrees) {
    switch (clockwiseDegrees) {
        case 90: return ANATIVEWINDOW_TRANSFORM_ROTATE_90;
        case 180: return ANATIVEWINDOW_TRANSFORM_ROTATE_180;
        case 270: return ANATIVEWINDOW_TRANSFORM_ROTATE_270;
        default: return ANATIVEWINDOW_TRANSFORM_IDENTITY;
    }
}

}

bool VideoWindow::rotatesBuffers() { return setBuffersTransform() != nullptr; }

void VideoWindow::rotateBuffers(ANativeWindow *window, int clockwiseDegrees) {
    SetBuffersTransformFn transform = setBuffersTransform();
    if (transform != nullptr) transform(window, windowTransformFor(clockwiseDegrees));
}

}
