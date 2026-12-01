package com.doggy.clip_manager.feature.editor

internal val TEXT_PALETTE: List<Long> = listOf(
    0xffffffff,
    0xff000000,
    0xffff3b30,
    0xffff9500,
    0xffffd60a,
    0xff34c759,
    0xff0a84ff,
    0xffbf5af2,
)

internal fun backgroundOf(colorArgb: Long): Long = (colorArgb and 0xffffffL) or 0x80000000L
