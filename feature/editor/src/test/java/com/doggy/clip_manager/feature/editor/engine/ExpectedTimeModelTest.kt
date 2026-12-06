package com.doggy.clip_manager.feature.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SEC = 1_000_000L
private const val S21PLUS_4K_300S_PRECISE_EXPORT_MS = 32_630L

private class FakeCoefficientStore : CoefficientStore {
    private val values = mutableMapOf<CutMode, Double>()

    override fun get(mode: CutMode): Double? = values[mode]

    override fun put(mode: CutMode, msPerOutputSecond: Double) {
        values[mode] = msPerOutputSecond
    }
}

class ExpectedTimeModelTest {

    @Test
    fun expectedMs_emptyStoreFallsBackToDefaultCoefficient() {
        val model = ExpectedTimeModel(
            store = FakeCoefficientStore(),
            defaults = mapOf(CutMode.PRECISE to 1000.0),
            fixedOverheadMs = 0,
        )

        val result = model.expectedMs(CutMode.PRECISE, outputDurationUs = 10 * SEC, width = 1920, height = 1080)

        assertEquals(10_000L, result)
    }

    @Test
    fun record_blendsWithAlphaAndAffectsFutureResolutionScaledEstimate() {
        val store = FakeCoefficientStore()
        val model = ExpectedTimeModel(store = store, defaults = mapOf(CutMode.PRECISE to 1000.0), fixedOverheadMs = 0)

        model.record(CutMode.PRECISE, outputDurationUs = 10 * SEC, width = 1920, height = 1080, actualMs = 20_000)

        assertEquals(1300.0, store.get(CutMode.PRECISE)!!, 1e-9)

        val estimate = model.expectedMs(CutMode.PRECISE, outputDurationUs = 10 * SEC, width = 960, height = 540)
        assertEquals(3_250L, estimate)
    }

    @Test
    fun record_zeroOutputDurationLeavesStoreUnchanged() {
        val store = FakeCoefficientStore()
        val model = ExpectedTimeModel(store = store, defaults = mapOf(CutMode.PRECISE to 1000.0))

        model.record(CutMode.PRECISE, outputDurationUs = 0, width = 1920, height = 1080, actualMs = 5_000)

        assertNull(store.get(CutMode.PRECISE))
    }

    @Test
    fun record_zeroAreaLeavesStoreUnchanged() {
        val store = FakeCoefficientStore()
        val model = ExpectedTimeModel(store = store, defaults = mapOf(CutMode.FAST to 500.0))

        model.record(CutMode.FAST, outputDurationUs = 10 * SEC, width = 0, height = 1080, actualMs = 5_000)

        assertNull(store.get(CutMode.FAST))
    }

    @Test
    fun record_zeroOutputDurationDoesNotOverwriteExistingValue() {
        val store = FakeCoefficientStore()
        val model = ExpectedTimeModel(store = store, defaults = mapOf(CutMode.PRECISE to 1000.0))
        model.record(CutMode.PRECISE, outputDurationUs = 10 * SEC, width = 1920, height = 1080, actualMs = 20_000)
        val afterFirstRecord = store.get(CutMode.PRECISE)

        model.record(CutMode.PRECISE, outputDurationUs = 0, width = 1920, height = 1080, actualMs = 999_999)

        assertEquals(afterFirstRecord, store.get(CutMode.PRECISE))
    }

    @Test
    fun tinyExportThatOnlyPaysTheFixedCostIsNotSlowerThanExpected() {
        val model = ExpectedTimeModel(store = FakeCoefficientStore(), defaults = mapOf(CutMode.PRECISE to 1500.0))
        val detector = SlowDetector(model.expectedMs(CutMode.PRECISE, 30 * SEC, width = 160, height = 90), startMs = 0)

        val state = detector.onProgress(2_000, 0.9f)

        assertEquals(SlowState.NORMAL, state)
    }

    @Test
    fun record_tinyExportThatOnlyPaidTheFixedCostDoesNotRaiseTheCoefficient() {
        val store = FakeCoefficientStore()
        val model = ExpectedTimeModel(store = store, defaults = mapOf(CutMode.PRECISE to 1500.0))

        model.record(CutMode.PRECISE, outputDurationUs = 30 * SEC, width = 160, height = 90, actualMs = 2_000)

        assertTrue(store.get(CutMode.PRECISE)!! <= 1500.0)
    }

    @Test
    fun freshInstall_first4kPreciseExportAtS21PlusSpeedDoesNotWarn() {
        assertFalse(freshInstallFirst4kPreciseExportWarns(slowdownVsS21Plus = 1))
    }

    @Test
    fun freshInstall_first4kPreciseExportTenTimesSlowerThanS21PlusDoesNotWarn() {
        assertFalse(freshInstallFirst4kPreciseExportWarns(slowdownVsS21Plus = 10))
    }

    @Test
    fun freshInstall_first4kPreciseExportFortyTimesSlowerThanS21PlusWarns() {
        assertTrue(freshInstallFirst4kPreciseExportWarns(slowdownVsS21Plus = 40))
    }

    private fun freshInstallFirst4kPreciseExportWarns(slowdownVsS21Plus: Int): Boolean {
        val model = ExpectedTimeModel(store = FakeCoefficientStore())
        val detector = SlowDetector(model.expectedMs(CutMode.PRECISE, 300 * SEC, width = 3840, height = 2160), startMs = 0)
        val totalMs = S21PLUS_4K_300S_PRECISE_EXPORT_MS * slowdownVsS21Plus
        return (1..100).any { percent ->
            detector.onProgress(totalMs * percent / 100, percent / 100f) == SlowState.SLOWER_THAN_EXPECTED
        }
    }
}
