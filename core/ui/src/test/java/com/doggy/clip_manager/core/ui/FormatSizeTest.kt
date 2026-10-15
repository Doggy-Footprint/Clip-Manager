package com.doggy.clip_manager.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** V14 (F12, C15): expected values hand-derived from 1024 base, MB below 1 GiB, one HALF_UP decimal. */
class FormatSizeTest {
    @Test fun formatSize_C15_zero() = assertEquals(SizeText("0.0", SizeUnit.MB), formatSize(0))

    @Test fun formatSize_C15b_halfUpTie() = assertEquals(SizeText("0.3", SizeUnit.MB), formatSize(262_144))

    @Test fun formatSize_C15_justBelowOneMiB() = assertEquals(SizeText("1.0", SizeUnit.MB), formatSize(1_048_575))

    @Test fun formatSize_C15_exactlyOneMiB() = assertEquals(SizeText("1.0", SizeUnit.MB), formatSize(1_048_576))

    @Test fun formatSize_V14_justAboveOneMiB() = assertEquals(SizeText("1.0", SizeUnit.MB), formatSize(1_048_577))

    @Test fun formatSize_C15_justBelowOneGiBStaysMegabytes() =
        assertEquals(SizeText("1024.0", SizeUnit.MB), formatSize(1_073_741_823))

    @Test fun formatSize_C15_exactlyOneGiBSwitchesToGigabytes() =
        assertEquals(SizeText("1.0", SizeUnit.GB), formatSize(1_073_741_824))

    @Test fun formatSize_C15_oneAndHalfGiB() = assertEquals(SizeText("1.5", SizeUnit.GB), formatSize(1_610_612_736))
}
