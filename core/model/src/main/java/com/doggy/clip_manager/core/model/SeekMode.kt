package com.doggy.clip_manager.core.model

enum class SeekMode(val nativeValue: Int) {
    SCRUB(-1),
    KEYFRAME(0),
    EXACT(1)
}
