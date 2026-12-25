package com.doggy.clip_manager.feature.editor

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doggy.clip_manager.feature.editor.engine.FixtureAssets
import com.doggy.clip_manager.feature.editor.engine.assertColorClose
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

private const val CLIP_DURATION_US = 10_000_000L
private const val BOUNDS_PX = 112

@RunWith(AndroidJUnit4::class)
class TrimFramesDecodingTest {

    @Test
    fun oneFramePerSecondOfAColorClip_showsTheColorOfEachSecondInOrder() {
        val clip = FixtureAssets.copyToCache(ApplicationProvider.getApplicationContext(), FixtureAssets.FIXTURE_A)
        val request = TrimFrameRequest(clip.path, CLIP_DURATION_US, FixtureAssets.SEGMENT_COLORS.size, BOUNDS_PX)

        val frames = runBlocking { DecodedTrimFrames(RetrieverFrameReader::open).load(request).toList() }.filterNotNull()

        assertEquals(FixtureAssets.SEGMENT_COLORS.size, frames.size)
        assertEquals(setOf(BOUNDS_PX to 63), frames.map { it.width to it.height }.toSet())
        FixtureAssets.SEGMENT_COLORS.zip(frames).forEach { (color, frame) ->
            assertColorClose(color, frame.getPixel(frame.width / 2, frame.height / 2))
        }
    }
}
