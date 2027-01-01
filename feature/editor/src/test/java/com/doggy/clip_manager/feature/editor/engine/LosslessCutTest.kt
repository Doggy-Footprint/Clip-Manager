package com.doggy.clip_manager.feature.editor.engine

import android.content.Context
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SEC = 1_000_000L
private const val JOB_TIMEOUT_MS = 30_000L

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [ShadowSampleExtractor::class, ShadowRecordingMuxer::class])
class LosslessCutTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Before
    fun clearRecordings() {
        ShadowRecordingMuxer.clear()
    }

    @Test
    fun aWebmCut_isWrittenAsWebmFromTheKeyframeBeforeTheStart() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_VP9), framesWithKeyframeEverySecond(seconds = 4)),
            FakeTrack(audioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS), audioSamples("a", seconds = 4)),
        )

        val completed = cut("clip.webm", TimeRange(1_500_000L, 2_500_000L)) as EditState.Completed

        assertEquals("webm", File(completed.outputPath).extension)
        assertEquals(listOf(MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM), ShadowRecordingMuxer.openedFormats)
        assertEquals(listOf(MediaFormat.MIMETYPE_VIDEO_VP9, MediaFormat.MIMETYPE_AUDIO_OPUS), ShadowRecordingMuxer.mimes)
        assertEquals(
            listOf(
                WrittenSample(0, 0L, "v1000", keyframe = true),
                WrittenSample(0, 500_000L, "v1500", keyframe = false),
                WrittenSample(0, SEC, "v2000", keyframe = true),
            ),
            ShadowRecordingMuxer.samples.filter { it.track == 0 },
        )
        assertEquals(
            listOf("a1000" to 0L, "a1500" to 500_000L, "a2000" to SEC),
            ShadowRecordingMuxer.samples.filter { it.track == 1 }.map { it.payload to it.timeUs },
        )
    }

    @Test
    fun vorbisPackets_areWrittenWithoutTheBytesTheExtractorAppends() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_VP8), framesWithKeyframeEverySecond(seconds = 1)),
            FakeTrack(audioFormat(MediaFormat.MIMETYPE_AUDIO_VORBIS), audioSamples("vorbis", seconds = 1)),
        )

        cut("clip.webm", TimeRange(0L, SEC))

        assertEquals(listOf("vorbis0", "vorbis500"), ShadowRecordingMuxer.samples.filter { it.track == 1 }.map { it.payload })
    }

    @Test
    fun aPortraitClipWithTwoAudioTracks_keepsItsRotationAndBothTracks() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(audioFormat(MediaFormat.MIMETYPE_AUDIO_AAC), audioSamples("ko", seconds = 1)),
            FakeTrack(
                videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC).apply { setInteger(MediaFormat.KEY_ROTATION, 90) },
                framesWithKeyframeEverySecond(seconds = 1),
            ),
            FakeTrack(audioFormat(MediaFormat.MIMETYPE_AUDIO_AAC), audioSamples("en", seconds = 1)),
        )

        cut("clip.mp4", TimeRange(0L, SEC))

        assertEquals(90, ShadowRecordingMuxer.orientation)
        assertEquals(
            setOf("v0", "v500", "ko0", "ko500", "en0", "en500"),
            ShadowRecordingMuxer.samples.map { it.payload }.toSet(),
        )
    }

    @Test
    fun aTurn_isAddedToTheRotationTheClipAlreadyHas() {
        val turned = QuarterTurn.entries.map { turn ->
            ShadowSampleExtractor.tracks = listOf(
                FakeTrack(
                    videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC).apply { setInteger(MediaFormat.KEY_ROTATION, 270) },
                    framesWithKeyframeEverySecond(seconds = 1),
                ),
            )
            cut("$turn.mp4", TimeRange(0L, SEC), turn = turn)
            ShadowRecordingMuxer.orientation
        }

        assertEquals(listOf(270, 0, 90, 180), turned)
    }

    @Test
    fun aClipStoredSideways_isMeasuredTheWayItIsShown() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(
                videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC).apply { setInteger(MediaFormat.KEY_ROTATION, 90) },
                framesWithKeyframeEverySecond(seconds = 1),
            ),
        )

        val probe = MediaProbe.probe(folder.newFile("clip.mp4").path)

        assertEquals(180 to 320, probe.width to probe.height)
    }

    @Test
    fun severalKeptRanges_areJoinedOnOneTimeline() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC), framesWithKeyframeEverySecond(seconds = 5)),
        )

        cut("clip.mp4", TimeRange(0L, SEC), TimeRange(3 * SEC, 4 * SEC))

        assertEquals(
            listOf("v0" to 0L, "v500" to 500_000L, "v3000" to SEC, "v3500" to 1_500_000L),
            ShadowRecordingMuxer.samples.map { it.payload to it.timeUs },
        )
    }

    @Test
    fun aFileThatCannotBeCopied_failsWithTheReasonBeforeWritingAnything() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC), framesWithKeyframeEverySecond(seconds = 1)),
            FakeTrack(audioFormat(MediaFormat.MIMETYPE_AUDIO_MPEG), audioSamples("mp3", seconds = 1)),
        )

        val failed = cut("clip.mp4", TimeRange(0L, SEC)) as EditState.Failed

        assertEquals(CopyBlock.Audio(MediaFormat.MIMETYPE_AUDIO_MPEG), (failed.error as UnsupportedStreamCopyException).block)
        assertEquals(emptyList<Int>(), ShadowRecordingMuxer.openedFormats)
        assertEquals(listOf("clip.mp4"), folder.root.list().orEmpty().toList())
    }

    @Test
    fun aCutWithoutItsSound_copiesOnlyThePictureEvenIfTheSoundCouldNotBeCopied() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(audioFormat(MediaFormat.MIMETYPE_AUDIO_MPEG), audioSamples("mp3", seconds = 1)),
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC), framesWithKeyframeEverySecond(seconds = 1)),
            FakeTrack(audioFormat(MediaFormat.MIMETYPE_AUDIO_AAC), audioSamples("en", seconds = 1)),
        )

        val state = cut("clip.mp4", TimeRange(0L, SEC), removeAudio = true)

        assertTrue("ended as $state", state is EditState.Completed)
        assertEquals(listOf(MediaFormat.MIMETYPE_VIDEO_AVC), ShadowRecordingMuxer.mimes)
        assertEquals(listOf("v0" to 0L, "v500" to 500_000L), ShadowRecordingMuxer.samples.map { it.payload to it.timeUs })
    }

    @Test
    fun aWriterThatCannotFinishTheFile_failsTheCutAndLeavesNoOutput() {
        ShadowRecordingMuxer.stopFails = true
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC), framesWithKeyframeEverySecond(seconds = 1)),
        )

        val state = cut("clip.mp4", TimeRange(0L, SEC))

        assertTrue("ended as $state", state is EditState.Failed)
        assertEquals(listOf("clip.mp4"), folder.root.list().orEmpty().toList())
    }

    @Test
    fun aCutThatIsStillBeingWritten_hasNoFileThatLooksFinished() {
        var whileWriting = emptyList<String>()
        ShadowRecordingMuxer.beforeStop = { whileWriting = folder.root.list().orEmpty().filterNot { it.startsWith(".") } }
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC), framesWithKeyframeEverySecond(seconds = 1)),
        )

        val completed = cut("clip.mp4", TimeRange(0L, SEC)) as EditState.Completed

        assertEquals(listOf("clip.mp4"), whileWriting)
        assertEquals(setOf("clip.mp4", File(completed.outputPath).name), folder.root.list().orEmpty().toSet())
    }

    @Test
    fun theWorkFolderOfARunningCut_survivesTheCleanupAndIsGoneAfterwards() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        fun workFolders() = context.cacheDir.list().orEmpty().count { it.startsWith("editor_job_") }
        var whileWriting = 0
        ShadowRecordingMuxer.beforeStop = {
            PendingOutputs.discardLeftovers(context)
            whileWriting = workFolders()
        }
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC), framesWithKeyframeEverySecond(seconds = 1)),
        )

        assertTrue(cut("clip.mp4", TimeRange(0L, SEC)) is EditState.Completed)

        assertEquals(1 to 0, whileWriting to workFolders())
    }

    @Test
    @Config(sdk = [24])
    fun reorderedFramesOnTheReleaseWhoseWriterRejectsThem_failWithTheReason() {
        ShadowSampleExtractor.tracks = listOf(FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC), reorderedFrames()))

        val failed = cut("clip.mp4", TimeRange(0L, SEC)) as EditState.Failed

        assertEquals(CopyBlock.ReorderedFrames, (failed.error as UnsupportedStreamCopyException).block)
    }

    @Test
    fun reorderedFramesOnNewerReleases_areCopiedInDecodingOrder() {
        ShadowSampleExtractor.tracks = listOf(FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC), reorderedFrames()))

        cut("clip.mp4", TimeRange(0L, SEC))

        assertEquals(listOf(0L, 300_000L, 100_000L, 200_000L), ShadowRecordingMuxer.samples.map { it.timeUs })
    }

    @Test
    fun aCutFromTheStartWhoseSoundBeginsBeforeZero_keepsEveryFrameAndTheSoundFromZero() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC), framesWithKeyframeEverySecond(seconds = 2)),
            FakeTrack(
                audioFormat(MediaFormat.MIMETYPE_AUDIO_AAC),
                listOf(FakeSample(-10_000L, "priming"), FakeSample(11_000L, "a1"), FakeSample(32_000L, "a2")),
            ),
        )

        cut("clip.mp4", TimeRange(0L, SEC))

        assertEquals(
            listOf("v0" to 0L, "a1" to 11_000L, "a2" to 32_000L, "v500" to 500_000L),
            ShadowRecordingMuxer.samples.map { it.payload to it.timeUs },
        )
    }

    @Test
    fun aCutFromTheStartOfAClipWithHiddenFirstFrames_beginsAtTheHiddenKeyframe() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(
                videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC),
                listOf(
                    FakeSample(-400_000L, "hidden"),
                    FakeSample(100_000L, "shown", sync = false),
                    FakeSample(300_000L, "nextKeyframe"),
                    FakeSample(600_000L, "afterTheCut", sync = false),
                ),
            ),
            FakeTrack(
                audioFormat(MediaFormat.MIMETYPE_AUDIO_AAC),
                listOf(FakeSample(-410_000L, "priming"), FakeSample(-390_000L, "hiddenSound"), FakeSample(-10_000L, "sound")),
            ),
        )

        cut("clip.mp4", TimeRange(0L, 500_000L))

        assertEquals(
            listOf("hidden" to 0L, "hiddenSound" to 10_000L, "sound" to 390_000L, "shown" to 500_000L, "nextKeyframe" to 700_000L),
            ShadowRecordingMuxer.samples.map { it.payload to it.timeUs },
        )
    }

    @Test
    fun aCutThatEndsBetweenReorderedFrames_keepsEveryFrameBeforeTheEndAndTheSoundWithThem() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC), reorderedFrames() + FakeSample(400_000L, "p2", sync = false)),
            FakeTrack(
                audioFormat(MediaFormat.MIMETYPE_AUDIO_AAC),
                (0L..500_000L step 50_000L).map { FakeSample(it, "a${it / 1_000}") },
            ),
        )

        cut("clip.mp4", TimeRange(0L, 250_000L))

        val (video, audio) = ShadowRecordingMuxer.samples.partition { it.track == 0 }
        assertEquals(listOf("i", "p", "b1", "b2"), video.map { it.payload })
        assertEquals("a350", audio.last().payload)
    }

    @Test
    @Config(sdk = [28])
    fun aWebmCutOnAReleaseThatReportsOneMoreAdvance_isNotTakenForReorderedFrames() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(videoFormat(MediaFormat.MIMETYPE_VIDEO_VP8), framesWithKeyframeEverySecond(seconds = 2)),
        )

        val state = cut("clip.webm", TimeRange(0L, SEC))

        assertTrue("ended as $state", state is EditState.Completed)
        assertEquals(listOf("v0", "v500"), ShadowRecordingMuxer.samples.map { it.payload })
    }

    @Test
    @Config(sdk = [28])
    fun aCutFromTheStartOnAReleaseThatShowsTheFirstFrameLate_keepsTheStart() {
        ShadowSampleExtractor.tracks = listOf(
            FakeTrack(
                videoFormat(MediaFormat.MIMETYPE_VIDEO_AVC),
                listOf(FakeSample(66_000L, "first"), FakeSample(566_000L, "second", sync = false), FakeSample(1_066_000L, "third")),
            ),
        )

        val state = cut("clip.mp4", TimeRange(0L, SEC))

        assertTrue("ended as $state", state is EditState.Completed)
        assertEquals(listOf("first" to 66_000L, "second" to 566_000L), ShadowRecordingMuxer.samples.map { it.payload to it.timeUs })
    }

    @Test
    fun aVideoWhoseFormatLacksItsSize_isUnreadableInsteadOfACrash() {
        ShadowSampleExtractor.tracks = listOf(FakeTrack(MediaFormat().apply { setString(MediaFormat.KEY_MIME, MediaFormat.MIMETYPE_VIDEO_AVC) }, emptyList()))

        assertEquals(UnreadableSource, runBlocking { ProbedSourceCheck.check(folder.newFile("clip.mp4").path) })
        assertTrue((cut("other.mp4", TimeRange(0L, SEC)) as EditState.Failed).error is InputNotReadableException)
    }

    private fun cut(name: String, vararg ranges: TimeRange, removeAudio: Boolean = false, turn: QuarterTurn = QuarterTurn.NONE): EditState {
        val input = folder.newFile(name)
        val editor = VideoEditor(ApplicationProvider.getApplicationContext<Context>(), ExpectedTimeModel(NoCoefficients))
        val job = editor.start(EditSpec(input.path, ranges.toList(), CutMode.FAST, removeAudio = removeAudio, turn = turn))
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

    private fun videoFormat(mime: String): MediaFormat = MediaFormat.createVideoFormat(mime, 320, 180).withDuration()

    private fun audioFormat(mime: String): MediaFormat = MediaFormat.createAudioFormat(mime, 48_000, 2).withDuration()

    private fun MediaFormat.withDuration(): MediaFormat = apply { setLong(MediaFormat.KEY_DURATION, 10 * SEC) }

    private fun framesWithKeyframeEverySecond(seconds: Int): List<FakeSample> =
        (0 until seconds * 1000 step 500).map { ms -> FakeSample(ms * 1000L, "v$ms", sync = ms % 1000 == 0) }

    private fun audioSamples(name: String, seconds: Int): List<FakeSample> =
        (0 until seconds * 1000 step 500).map { ms -> FakeSample(ms * 1000L, "$name$ms") }

    private fun reorderedFrames(): List<FakeSample> = listOf(
        FakeSample(0L, "i"),
        FakeSample(300_000L, "p", sync = false),
        FakeSample(100_000L, "b1", sync = false),
        FakeSample(200_000L, "b2", sync = false),
    )
}
