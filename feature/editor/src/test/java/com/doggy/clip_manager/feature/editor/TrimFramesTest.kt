package com.doggy.clip_manager.feature.editor

import android.graphics.Bitmap
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

private const val SEC = 1_000_000L
private const val HOUR = 3_600 * SEC
private const val BOUNDS = 112

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrimFramesTest {

    @Test
    fun aVideoOfAnyLengthOnAnyScreen_isReadAtABoundedNumberOfTimes() {
        assertEquals(7, trimFrameCount(barWidth = 344f, narrowestFrame = 48f))
        assertEquals(MAX_TRIM_FRAMES, trimFrameCount(barWidth = 1264f, narrowestFrame = 48f))
        assertEquals(1, trimFrameCount(barWidth = 0f, narrowestFrame = 48f))
        assertEquals(MAX_TRIM_FRAMES, request(durationUs = 10 * HOUR, count = MAX_TRIM_FRAMES).timesUs.size)
    }

    @Test
    fun eachFrameTime_isTheMiddleOfTheStretchItsTileCovers() {
        assertEquals(listOf(1 * SEC, 3 * SEC, 5 * SEC, 7 * SEC), request(durationUs = 8 * SEC, count = 4).timesUs)
    }

    @Test
    fun onlyClipsWhoseTilesLieCloserThanUsualKeyframes_areDecodedExactly() {
        assertTrue(request(durationUs = 40 * SEC, count = 12).exact)
        assertEquals(false, request(durationUs = HOUR, count = 12).exact)
    }

    @Test
    fun frames_arriveInTimeOrderWithAGapWhereOneCannotBeDecoded() = runTest {
        val reader = RecordingReader(undecodableUs = 3 * SEC)

        val frames = DecodedTrimFrames { reader }.load(request(durationUs = 8 * SEC, count = 4)).toList()

        assertEquals(listOf(1 * SEC, 3 * SEC, 5 * SEC, 7 * SEC), reader.readUs)
        assertEquals(listOf(true, false, true, true), frames.map { it != null })
        assertTrue(reader.closed)
    }

    @Test
    fun frames_areDecodedAwayFromTheCollectingThread() = runTest {
        val reader = RecordingReader()

        DecodedTrimFrames { reader }.load(request(durationUs = 8 * SEC, count = 1)).toList()

        assertNotEquals(Thread.currentThread(), reader.thread)
    }

    @Test
    fun aCollectorCancelledDuringAFrame_getsNoFurtherFrameDecodedAndClosesTheReader() = runTest {
        val secondFrameStarted = CountDownLatch(1)
        val collectorCancelled = CountDownLatch(1)
        val reader = RecordingReader { reads ->
            if (reads == 2) {
                secondFrameStarted.countDown()
                collectorCancelled.await()
            }
        }
        val collector = launch(Dispatchers.Default) {
            DecodedTrimFrames { reader }.load(request(durationUs = 120 * SEC, count = MAX_TRIM_FRAMES)).collect()
        }

        withContext(Dispatchers.IO) { secondFrameStarted.await() }
        collector.cancel()
        collectorCancelled.countDown()
        collector.join()

        assertEquals(2, reader.readUs.size)
        assertTrue(reader.closed)
    }

    @Test
    fun anUnreadableFile_hasNoFrames() = runTest {
        assertEquals(emptyList<Bitmap?>(), DecodedTrimFrames { null }.load(request(durationUs = 8 * SEC, count = 4)).toList())
    }

    @Test
    fun theRetrieverReader_returnsTheFrameShrunkToTheRequestedBounds() {
        val frame = Bitmap.createBitmap(BOUNDS, BOUNDS / 2, Bitmap.Config.ARGB_8888)
        ShadowMediaMetadataRetriever.addScaledFrame(DataSource.toDataSource("/clip.mp4"), SEC, BOUNDS, BOUNDS, frame)

        val read = RetrieverFrameReader.open("/clip.mp4")?.use { it.frameAt(SEC, exact = false, boundsPx = BOUNDS) }

        assertSame(frame, read)
    }

    @Test
    fun aFileTheRetrieverRejects_opensNoReader() {
        ShadowMediaMetadataRetriever.addException(DataSource.toDataSource("/broken.mp4"), RuntimeException("setDataSource failed"))

        assertEquals(null, RetrieverFrameReader.open("/broken.mp4"))
    }

    @Test
    @Config(sdk = [24])
    fun onReleasesWithoutScaledFrames_theFullFrameIsShrunkToTheRequestedBounds() {
        ShadowMediaMetadataRetriever.addFrame("/clip.mp4", SEC, Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))

        val read = RetrieverFrameReader.open("/clip.mp4")?.use { it.frameAt(SEC, exact = true, boundsPx = BOUNDS) }

        assertEquals(BOUNDS to 63, read?.let { it.width to it.height })
    }

    private fun request(durationUs: Long, count: Int) = TrimFrameRequest("/clip.mp4", durationUs, count, BOUNDS)

    private class RecordingReader(
        private val undecodableUs: Long? = null,
        private val onRead: (reads: Int) -> Unit = {},
    ) : FrameReader {
        val readUs = mutableListOf<Long>()
        var thread: Thread? = null
        var closed = false

        override fun frameAt(timeUs: Long, exact: Boolean, boundsPx: Int): Bitmap? {
            readUs += timeUs
            thread = Thread.currentThread()
            onRead(readUs.size)
            return if (timeUs == undecodableUs) null else Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        }

        override fun close() {
            closed = true
        }
    }
}
