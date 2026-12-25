package com.doggy.clip_manager.feature.editor.engine

import android.content.Context
import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val CUT_START_US = 1_400_000L
private const val CUT_END_US = 3_000_000L
private const val JOB_TIMEOUT_MS = 60_000L
private const val BUFFER_BYTES = 1024 * 1024
private const val VORBIS_SUFFIX_BYTES = 4
private const val TIME_TOLERANCE_US = 2_000L
private val SECOND_COLOR = Color.rgb(0, 128, 0)

@RunWith(AndroidJUnit4::class)
class LosslessContainersTest {

    private lateinit var context: Context
    private lateinit var workDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        workDir = File(context.cacheDir, "lossless-test-${System.nanoTime()}").apply { mkdirs() }
    }

    @Test
    fun webmWithVp8AndVorbis_keepsItsFormatAndEverySample() =
        assertCopiedSince("lossless_vp8_vorbis.webm", Build.VERSION_CODES.N, "webm")

    @Test
    fun webmWithVp9AndOpus_keepsItsFormatAndEverySample() =
        assertCopiedSince("lossless_vp9_opus.webm", Build.VERSION_CODES.Q, "webm")

    @Test
    fun threeGpWithH263AndAmr_keepsItsFormatAndEverySample() =
        assertCopiedSince("lossless_h263_amr.3gp", Build.VERSION_CODES.O, "3gp")

    @Test
    fun mp4WithAv1_keepsItsFormatAndEverySample() =
        assertCopiedSince("lossless_av1_aac.mp4", Build.VERSION_CODES.UPSIDE_DOWN_CAKE, "mp4")

    @Test
    fun aPortraitMp4WithTwoAudioTracks_keepsItsRotationAndEverySample() =
        assertCopiedSince("lossless_portrait_two_audio.mp4", Build.VERSION_CODES.O, "mp4")

    private fun assertCopiedSince(asset: String, sinceSdk: Int, extension: String) {
        val input = File(workDir, asset)
        context.assets.open(asset).use { source -> input.outputStream().use { source.copyTo(it) } }

        val state = cut(input)

        if (Build.VERSION.SDK_INT < sinceSdk) {
            assertTrue("ended as $state", (state as EditState.Failed).error is UnsupportedStreamCopyException)
            assertEquals(listOf(asset), workDir.list().orEmpty().toList())
            return
        }
        val output = (state as EditState.Completed).outputPath
        assertEquals(extension, File(output).extension)
        val probe = MediaProbe.probe(input.path)
        val startUs = MediaProbe.scanVideo(input.path, probe.video.index).keyframesUs.last { it <= CUT_START_US }
        val expected = tracksOf(input.path) { timeUs -> timeUs >= startUs }.map { track -> track.until(CUT_END_US, startUs) }
        val actual = tracksOf(output) { true }
        assertEquals(expected.map { it.mime to it.rotation }.toSet(), actual.map { it.mime to it.rotation }.toSet())
        assertEquals(expected.map { it.payloads }.toSet(), actual.map { it.payloads }.toSet())
        expected.forEach { track ->
            val copied = actual.first { it.payloads == track.payloads }
            track.timesUs.zip(copied.timesUs).forEach { (wanted, written) ->
                assertTrue("${track.mime} sample at $wanted was written at $written", kotlin.math.abs(wanted - written) <= TIME_TOLERANCE_US)
            }
        }
        assertColorClose(SECOND_COLOR, frameColorAt(output, 200_000L))
    }

    private fun cut(input: File): EditState {
        val editor = VideoEditor(context, ExpectedTimeModel(NoCoefficients))
        val job = editor.start(EditSpec(input.path, listOf(TimeRange(CUT_START_US, CUT_END_US)), CutMode.FAST))
        return runBlocking {
            withTimeout(JOB_TIMEOUT_MS) {
                job.state.first { it is EditState.Completed || it is EditState.Failed || it is EditState.Cancelled }
            }
        }
    }

    private object NoCoefficients : CoefficientStore {
        override fun get(mode: CutMode): Double? = null
        override fun put(mode: CutMode, msPerOutputSecond: Double) = Unit
    }

    private data class TrackSamples(val mime: String, val rotation: Int, val timesUs: List<Long>, val payloads: List<Int>) {
        fun until(endUs: Long, originUs: Long): TrackSamples {
            val kept = timesUs.takeWhile { it < endUs }
            return copy(timesUs = kept.map { it - originUs }, payloads = payloads.take(kept.size))
        }
    }

    private fun tracksOf(path: String, wanted: (Long) -> Boolean): List<TrackSamples> {
        val probe = MediaProbe.probe(path)
        return (listOf(probe.video) + probe.audio).map { track ->
            val mime = track.source().mime
            val samples = samplesOf(path, track.index, mime).filter { (timeUs, _) -> wanted(timeUs) }
            TrackSamples(mime, track.format.intOrZero(MediaFormat.KEY_ROTATION), samples.map { it.first }, samples.map { it.second })
        }
    }

    private fun samplesOf(path: String, track: Int, mime: String): List<Pair<Long, Int>> {
        val suffix = if (mime == MediaFormat.MIMETYPE_AUDIO_VORBIS) VORBIS_SUFFIX_BYTES else 0
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            extractor.selectTrack(track)
            val buffer = ByteBuffer.allocate(BUFFER_BYTES)
            return buildList {
                while (extractor.sampleTime >= 0) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0) - suffix
                    add(extractor.sampleTime to buffer.array().copyOf(size).contentHashCode())
                    if (!extractor.advance()) break
                }
            }
        } finally {
            extractor.release()
        }
    }
}
