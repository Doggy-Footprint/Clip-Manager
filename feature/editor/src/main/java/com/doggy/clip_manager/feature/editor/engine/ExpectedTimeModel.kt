package com.doggy.clip_manager.feature.editor.engine

import kotlin.math.roundToLong

class ExpectedTimeModel(
    private val store: CoefficientStore,
    private val defaults: Map<CutMode, Double> = FRESH_INSTALL_MS_PER_OUTPUT_SECOND,
    private val fixedOverheadMs: Long = DEFAULT_FIXED_OVERHEAD_MS,
    private val alpha: Double = 0.3,
) {
    fun expectedMs(mode: CutMode, outputDurationUs: Long, width: Int, height: Int): Long {
        val coefficient = store.get(mode) ?: defaults.getValue(mode)
        return fixedOverheadMs + (coefficient * outputSeconds(outputDurationUs) * areaRatio(width, height)).roundToLong()
    }

    fun record(mode: CutMode, outputDurationUs: Long, width: Int, height: Int, actualMs: Long) {
        if (outputDurationUs <= 0 || width <= 0 || height <= 0) return
        val actualCoefficient = (actualMs - fixedOverheadMs).coerceAtLeast(0) / (outputSeconds(outputDurationUs) * areaRatio(width, height))
        val previous = store.get(mode) ?: defaults.getValue(mode)
        store.put(mode, alpha * actualCoefficient + (1 - alpha) * previous)
    }

    private fun outputSeconds(outputDurationUs: Long): Double = outputDurationUs / 1_000_000.0

    private fun areaRatio(width: Int, height: Int): Double =
        (width.toDouble() * height.toDouble()) / (1920.0 * 1080.0)

    private companion object {
        const val DEFAULT_FIXED_OVERHEAD_MS = 2_000L
        const val S21PLUS_PRECISE_MS_PER_OUTPUT_SECOND = 25.5
        const val FRESH_INSTALL_ASSUMED_SLOWDOWN_VS_S21PLUS = 10.0
        const val FRESH_INSTALL_PRECISE_MS_PER_OUTPUT_SECOND =
            S21PLUS_PRECISE_MS_PER_OUTPUT_SECOND * FRESH_INSTALL_ASSUMED_SLOWDOWN_VS_S21PLUS
        const val FRESH_INSTALL_FAST_MS_PER_OUTPUT_SECOND = 150.0
        val FRESH_INSTALL_MS_PER_OUTPUT_SECOND = mapOf(
            CutMode.FAST to FRESH_INSTALL_FAST_MS_PER_OUTPUT_SECOND,
            CutMode.PRECISE to FRESH_INSTALL_PRECISE_MS_PER_OUTPUT_SECOND,
        )
    }
}
