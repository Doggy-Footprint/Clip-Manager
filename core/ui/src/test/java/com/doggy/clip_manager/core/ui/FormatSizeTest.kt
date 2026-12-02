package com.doggy.clip_manager.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatSizeTest {
    @Test fun formatSize_zeroBytesIsZeroMegabytes() = assertEquals(SizeText("0.0", SizeUnit.MB), formatSize(0))

    @Test fun formatSize_roundsAHalfwayTenthUp() = assertEquals(SizeText("0.3", SizeUnit.MB), formatSize(262_144))

    @Test fun formatSize_oneByteBelowOneMiBRoundsToOneMegabyte() =
        assertEquals(SizeText("1.0", SizeUnit.MB), formatSize(1_048_575))

    @Test fun formatSize_exactlyOneMiBIsOneMegabyte() =
        assertEquals(SizeText("1.0", SizeUnit.MB), formatSize(1_048_576))

    @Test fun formatSize_oneByteAboveOneMiBIsOneMegabyte() =
        assertEquals(SizeText("1.0", SizeUnit.MB), formatSize(1_048_577))

    @Test fun formatSize_oneByteBelowOneGiBStaysMegabytes() =
        assertEquals(SizeText("1024.0", SizeUnit.MB), formatSize(1_073_741_823))

    @Test fun formatSize_exactlyOneGiBSwitchesToGigabytes() =
        assertEquals(SizeText("1.0", SizeUnit.GB), formatSize(1_073_741_824))

    @Test fun formatSize_oneAndAHalfGiBIsOnePointFiveGigabytes() =
        assertEquals(SizeText("1.5", SizeUnit.GB), formatSize(1_610_612_736))
}
