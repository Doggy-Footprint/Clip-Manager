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
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val SEC = 1_000_000L
private const val JOB_TIMEOUT_MS = 60_000L
private const val BUFFER_BYTES = 1024 * 1024
private const val VORBIS_SUFFIX_BYTES = 4
private const val TIME_TOLERANCE_US = 2_000L
private const val LONGEST_EXTRA_AFTER_THE_END_US = 200_000L
private const val LONGEST_START_DELAY_OF_THE_ANDROID_9_WRITER_US = 200_000L
private const val WEBM_WRITER_KEEPS_ITS_LAST_SAMPLES_SINCE = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
private const val LONGEST_LOSS_OF_THE_OLD_WEBM_WRITER_US = 150_000L
private val FIRST_COLOR = Color.rgb(255, 0, 0)
private val SECOND_COLOR = Color.rgb(0, 128, 0)
private val MIDDLE = TimeRange(1_400_000L, 3 * SEC)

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

    @Test
    fun aCutFromTheStart_keepsTheStart() =
        assertCopied("lossless_portrait_two_audio.mp4", TimeRange(0L, 2 * SEC), "mp4", FIRST_COLOR)

    @Test
    fun aCutFromTheStartWhoseSoundBeginsEarlierThanThePicture_keepsTheStart() =
        assertCopied("lossless_early_audio.mp4", TimeRange(0L, 2 * SEC), "mp4", FIRST_COLOR)

    @Test
    fun aCutFromTheStartOfAClipWithHiddenFirstFrames_keepsTheStart() =
        assertCopied("lossless_hidden_start.mp4", TimeRange(0L, 2 * SEC), "mp4", FIRST_COLOR)

    @Test
    fun aCutThatEndsBetweenReorderedFrames_keepsEveryFrameBeforeTheEnd() =
        assertCopied("lossless_portrait_two_audio.mp4", TimeRange(1_400_000L, 2_500_000L), "mp4", SECOND_COLOR)

    private fun assertCopiedSince(asset: String, sinceSdk: Int, extension: String) {
        if (Build.VERSION.SDK_INT >= sinceSdk) assertCopied(asset, MIDDLE, extension, SECOND_COLOR) else assertRefused(asset)
    }

    private fun assertRefused(asset: String) {
        val input = copyAsset(asset)

        val shownBeforeTheExport = when (val source = runBlocking { ProbedSourceCheck.check(input.path) }) {
            is ReadableSource -> source.streamCopy(removeAudio = false)
            UnreadableSource -> UnreadableSource
        }
        val state = cut(input, MIDDLE)

        val refusal = when (val error = (state as EditState.Failed).error) {
            is UnsupportedStreamCopyException -> StreamCopy.Blocked(error.block)
            is InputNotReadableException -> UnreadableSource
            else -> null
        }
        assertEquals(refusal, shownBeforeTheExport)
        assertEquals(listOf(asset), workDir.list().orEmpty().toList())
    }

    private fun assertCopied(asset: String, range: TimeRange, extension: String, colorNearTheStart: Int) {
        val input = copyAsset(asset)

        val state = cut(input, range)

        assertTrue("ended as $state", state is EditState.Completed)
        val output = (state as EditState.Completed).outputPath
        assertEquals(extension, File(output).extension)
        val source = tracksOf(input.path)
        val copy = tracksOf(output)
        assertEquals(source.map { it.mime to it.rotation }, copy.map { it.mime to it.rotation })
        val startUs = source.first().samples.filter { it.sync }.map { it.timeUs }.lastOrNull { it <= range.startUs } ?: 0L
        val startDelayUs = copy.first().samples.first().timeUs - (source.first().samples.first { it.timeUs >= startUs }.timeUs - startUs)
        assertTrue("the picture starts $startDelayUs us late", abs(startDelayUs) <= longestStartDelayUs())
        val writerMayDropTheLastSamples = extension == "webm" && Build.VERSION.SDK_INT < WEBM_WRITER_KEEPS_ITS_LAST_SAMPLES_SINCE
        val completeUntilUs = if (writerMayDropTheLastSamples) range.endUs - LONGEST_LOSS_OF_THE_OLD_WEBM_WRITER_US else range.endUs
        source.zip(copy).forEach { (original, copied) ->
            val wanted = original.samples.filter { it.timeUs >= startUs }
            assertUnbrokenRun(original.mime, wanted, copied.samples, completeUntilUs, range.endUs)
            assertSameTimes(original.mime, wanted, copied.samples, startDelayUs - startUs)
        }
        assertColorClose(colorNearTheStart, frameColorAt(output, 200_000L))
    }

    private fun assertUnbrokenRun(mime: String, wanted: List<Sample>, written: List<Sample>, completeUntilUs: Long, endUs: Long) {
        assertEquals("$mime samples", wanted.take(written.size).map { it.payload }, written.map { it.payload })
        assertEquals("$mime samples missing before the end", emptyList<Sample>(), wanted.drop(written.size).filter { it.timeUs < completeUntilUs })
        assertEquals(
            "$mime samples far after the end",
            emptyList<Sample>(),
            wanted.take(written.size).filter { it.timeUs > endUs + LONGEST_EXTRA_AFTER_THE_END_US },
        )
    }

    private fun assertSameTimes(mime: String, wanted: List<Sample>, written: List<Sample>, offsetUs: Long) {
        wanted.zip(written).drop(1).forEach { (original, copied) ->
            val expectedUs = original.timeUs + offsetUs
            assertTrue("$mime sample for $expectedUs was written at ${copied.timeUs}", abs(expectedUs - copied.timeUs) <= TIME_TOLERANCE_US)
        }
    }

    private fun longestStartDelayUs(): Long =
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) LONGEST_START_DELAY_OF_THE_ANDROID_9_WRITER_US else TIME_TOLERANCE_US

    private fun copyAsset(asset: String): File = File(workDir, asset).also { input ->
        context.assets.open(asset).use { source -> input.outputStream().use { source.copyTo(it) } }
    }

    private fun cut(input: File, range: TimeRange): EditState {
        val editor = VideoEditor(context, ExpectedTimeModel(NoCoefficients))
        val job = editor.start(EditSpec(input.path, listOf(range), CutMode.FAST))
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

    private data class Sample(val timeUs: Long, val sync: Boolean, val payload: Int)

    private data class Track(val mime: String, val rotation: Int, val samples: List<Sample>)

    private fun tracksOf(path: String): List<Track> {
        val extractor = MediaExtractor()
        val formats = try {
            extractor.setDataSource(path)
            (0 until extractor.trackCount).map(extractor::getTrackFormat)
        } finally {
            extractor.release()
        }
        return formats
            .mapIndexed { index, format ->
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                val rotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0
                Track(mime, rotation, samplesOf(path, index, mime))
            }
            .sortedByDescending { it.mime.startsWith("video/") }
    }

    private fun samplesOf(path: String, track: Int, mime: String): List<Sample> {
        val suffix = if (mime == MediaFormat.MIMETYPE_AUDIO_VORBIS) VORBIS_SUFFIX_BYTES else 0
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            extractor.selectTrack(track)
            val buffer = ByteBuffer.allocate(BUFFER_BYTES)
            return buildList {
                while (extractor.sampleTrackIndex >= 0) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0) - suffix
                    val sync = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                    add(Sample(extractor.sampleTime, sync, buffer.array().copyOf(size).contentHashCode()))
                    extractor.advance()
                }
            }
        } finally {
            extractor.release()
        }
    }
}
