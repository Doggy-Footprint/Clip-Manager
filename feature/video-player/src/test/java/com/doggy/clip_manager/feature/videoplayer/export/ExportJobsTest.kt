package com.doggy.clip_manager.feature.videoplayer.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.feature.videoplayer.FakeExporter
import com.doggy.clip_manager.feature.videoplayer.contentsOf
import com.doggy.clip_manager.feature.videoplayer.engine.ExportStatus
import com.doggy.clip_manager.feature.videoplayer.engine.GifClip
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

private const val TIMEOUT_MS = 5_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExportJobsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val exporter = FakeExporter()
    private val indexed = mutableListOf<File>()
    private val jobs = ExportJobs(exporter, PendingFiles(ApplicationProvider.getApplicationContext<Context>())) { indexed += it }
    private val movies by lazy { temp.newFolder("movies") }

    private fun file(name: String, content: String = "source $name"): File = File(movies, name).apply {
        parentFile?.mkdirs()
        writeText(content)
    }

    private fun waitForSummary(): ExportSummary = runBlocking {
        withTimeout(TIMEOUT_MS) {
            jobs.progress.first { it == null }
            jobs.summary.filterNotNull().first()
        }
    }

    private fun export(format: ExportFormat, vararg sources: File, audioStream: Int? = null): ExportSummary {
        assertTrue(jobs.start(ExportRequest(format, sources.toList(), audioStream)))
        return waitForSummary()
    }

    private fun waitForProgress(condition: (ExportProgress) -> Boolean) = runBlocking {
        withTimeout(TIMEOUT_MS) { jobs.progress.filterNotNull().first(condition) }
    }

    @Test
    fun soundOfAVideo_isSavedBesideItUnderItsName() {
        val video = file("trip.day1.mp4")

        val summary = export(ExportFormat.MP3, video, audioStream = 2)

        val saved = File(movies, "trip.day1.mp3")
        assertEquals(ExportSummary(ExportFormat.MP3, saved = listOf(saved)), summary)
        assertEquals(mapOf("trip.day1.mp4" to "source trip.day1.mp4", "trip.day1.mp3" to "made from trip.day1.mp4"), contentsOf(movies))
        assertEquals(listOf<Any>(FakeExporter.Mp3(video, 2)), exporter.calls)
        assertEquals(listOf(saved), indexed)
    }

    @Test
    fun aGif_showsTheWholeVideo() {
        val video = file("clip.mkv")

        export(ExportFormat.GIF, video)

        assertEquals(listOf<Any>(FakeExporter.Gif(video, GifClip(startMs = 0, endMs = null, maxSide = 480))), exporter.calls)
        assertEquals("made from clip.mkv", File(movies, "clip.gif").readText())
    }

    private fun saveScene(video: File, positionMs: Long): ExportSummary {
        assertTrue(jobs.start(ExportRequest(ExportFormat.JPG, listOf(video), positionMs = positionMs)))
        return waitForSummary().also { jobs.consumeSummary() }
    }

    @Test
    fun aScene_isSavedBesideTheVideoUnderItsNameAndTime() {
        val video = file("trip.day1.mp4")

        val summary = saveScene(video, positionMs = 3_725_900)

        val saved = File(movies, "trip.day1_01-02-05.jpg")
        assertEquals(ExportSummary(ExportFormat.JPG, saved = listOf(saved)), summary)
        assertEquals(mapOf("trip.day1.mp4" to "source trip.day1.mp4", saved.name to "made from trip.day1.mp4"), contentsOf(movies))
        assertEquals(listOf<Any>(FakeExporter.Frame(video, 3_725_900, maxSide = 3_840)), exporter.calls)
        assertEquals(listOf(saved), indexed)
    }

    @Test
    fun twoScenesOfTheSameSecond_areBothKept() {
        val video = file("clip.mp4")

        val names = listOf(5_000L, 5_400L).flatMap { saveScene(video, it).saved }.map { it.name }

        assertEquals(listOf("clip_00-00-05.jpg", "clip_00-00-05 (2).jpg"), names)
    }

    @Test
    fun aSceneOfAVideoWithTheLongestName_keepsItsTime() {
        val stem = "\uAC00".repeat(83)

        val saved = saveScene(file("$stem.mp4"), positionMs = 0).saved.single()

        assertEquals("${"\uAC00".repeat(80)}_00-00-00.jpg", saved.name)
    }

    @Test
    fun aSceneOnFullStorage_leavesOnlyTheVideo() {
        val video = file("clip.mp4")
        exporter.write = FakeExporter.saveHalfAndEndWith(ExportStatus.NO_SPACE)

        assertEquals(listOf(ExportStatus.NO_SPACE), saveScene(video, 0).failures)

        assertEquals(mapOf("clip.mp4" to "source clip.mp4"), contentsOf(movies))
    }

    @Test
    fun anExistingFile_isNeverOverwritten() {
        file("clip.mp4")
        file("clip.gif", "mine")
        file("clip (2).gif", "mine too")

        val summary = export(ExportFormat.GIF, File(movies, "clip.mp4"))

        assertEquals(listOf("clip (3).gif"), summary.saved.map { it.name })
        assertEquals("mine", File(movies, "clip.gif").readText())
        assertEquals("mine too", File(movies, "clip (2).gif").readText())
    }

    @Test
    fun aFileThatTakesTheNameWhileTheWorkRuns_isNeverOverwritten() {
        val video = file("clip.mp4")
        exporter.write = { source, target, monitor ->
            file("clip.mp3", "from another app")
            FakeExporter.saveEverything(source, target, monitor)
        }

        val summary = export(ExportFormat.MP3, video)

        assertEquals(listOf("clip (2).mp3"), summary.saved.map { it.name })
        assertEquals("from another app", File(movies, "clip.mp3").readText())
    }

    @Test
    fun aFolder_convertsItsOwnWavAndMp4Files_andSkipsTheOnesThatHaveAnMp3() {
        listOf("song10.wav", "song2.WAV", "talk.mp4", "done.mp4", "photo.jpg", "movie.mkv", "._talk.mp4", "inner/deep.mp4").forEach { file(it) }
        file("Done.mp3", "mine")
        val before = contentsOf(movies)

        val summary = export(ExportFormat.MP3, movies)

        assertEquals(listOf("song2.mp3", "song10.mp3", "talk.mp3"), summary.saved.map { it.name })
        assertEquals(1, summary.skipped)
        assertEquals(
            before + mapOf("song2.mp3" to "made from song2.WAV", "song10.mp3" to "made from song10.wav", "talk.mp3" to "made from talk.mp4"),
            contentsOf(movies),
        )
    }

    @Test
    fun aWavAndAnMp4OfTheSameName_areEachSavedUnderTheirWholeName() {
        listOf("a.wav", "A.mp4", "b.wav").forEach { file(it) }
        val before = contentsOf(movies)

        val summary = export(ExportFormat.MP3, movies)

        assertEquals(0, summary.skipped)
        assertEquals(
            before + mapOf("a.wav.mp3" to "made from a.wav", "A.mp4.mp3" to "made from A.mp4", "b.mp3" to "made from b.wav"),
            contentsOf(movies),
        )
    }

    @Test
    fun aSecondFileOfTheSameName_isSavedEvenIfTheFirstHasAnMp3() {
        file("a.wav")
        export(ExportFormat.MP3, movies)
        jobs.consumeSummary()
        file("a.mp4")

        val summary = export(ExportFormat.MP3, movies)

        assertEquals(setOf("a.wav.mp3", "a.mp4.mp3"), summary.saved.map { it.name }.toSet())
        assertEquals("made from a.wav", File(movies, "a.mp3").readText())
    }

    @Test
    fun aFileLeftAlone_isNotConvertedAgainUnderItsShortName() {
        file("a.wav")
        val video = file("a.mp4")
        export(ExportFormat.MP3, movies)
        jobs.consumeSummary()
        video.delete()
        val after = contentsOf(movies)

        assertEquals(ExportSummary(ExportFormat.MP3, skipped = 1), export(ExportFormat.MP3, movies))
        assertEquals(after, contentsOf(movies))
    }

    @Test
    fun oneVideoBesideAWavOfItsName_isSavedUnderItsWholeName() {
        val video = file("a.mp4")
        file("a.wav")
        val other = file("a.mkv")

        assertEquals(listOf("a.mp4.mp3"), export(ExportFormat.MP3, video).saved.map { it.name })
        jobs.consumeSummary()
        assertEquals(listOf("a.mp3"), export(ExportFormat.MP3, other).saved.map { it.name })
        jobs.consumeSummary()
        assertEquals(listOf("a.gif"), export(ExportFormat.GIF, video).saved.map { it.name })
    }

    @Test
    fun aNameThatLooksLikeAnotherFilesMp3_isNotTakenForIt() {
        file("a.wav.mp4")
        export(ExportFormat.MP3, movies)
        jobs.consumeSummary()
        file("a.wav")

        val summary = export(ExportFormat.MP3, movies)

        assertEquals(listOf(File(movies, "a.mp3")) to 1, summary.saved to summary.skipped)
        assertEquals("made from a.wav.mp4", File(movies, "a.wav.mp3").readText())
        assertEquals("made from a.wav", File(movies, "a.mp3").readText())
    }

    @Test
    fun namesThatRunIntoEachOther_areAllSavedApart() {
        val sources = listOf("a.mp4", "a.wav", "a.wav.mp4", "a.wav.mp4.wav").onEach { file(it) }

        repeat(2) {
            jobs.consumeSummary()
            export(ExportFormat.MP3, movies)
        }

        assertEquals(sources.flatMap { listOf(it, "$it.mp3") }.toSet(), movies.list().orEmpty().toSet())
        sources.forEach { assertEquals("made from $it", File(movies, "$it.mp3").readText()) }
    }

    @Test
    fun longestNamesThatDifferOnlyInTheirExtension_areStillSaved() {
        val stem = "\uAC00".repeat(82) + "\uD83C\uDFAC" + "b"
        listOf("wav", "mp4").forEach { file("$stem.$it") }

        repeat(2) {
            jobs.consumeSummary()
            assertEquals(emptyList<ExportStatus>(), export(ExportFormat.MP3, movies).failures)
        }

        val shortened = "\uAC00".repeat(82)
        assertEquals("made from $stem.wav", File(movies, "$shortened.wav.mp3").readText())
        assertEquals("made from $stem.mp4", File(movies, "$shortened.mp4.mp3").readText())
        assertEquals(4, movies.list().orEmpty().size)
    }

    @Test
    fun convertingAFolderAgain_changesNothing() {
        file("a.wav")
        file("a.mp4")
        file("b.mp4")
        export(ExportFormat.MP3, movies)
        val after = contentsOf(movies)
        jobs.consumeSummary()

        val again = export(ExportFormat.MP3, movies)

        assertEquals(ExportSummary(ExportFormat.MP3, skipped = 3), again)
        assertEquals(after, contentsOf(movies))
    }

    @Test
    fun aFileThatFails_leavesNothingAndDoesNotStopTheOthers() {
        listOf("1.mp4", "2.mp4", "3.mp4", "4.mp4").forEach { file(it) }
        exporter.write = { source, target, monitor ->
            when (source.name) {
                "1.mp4" -> FakeExporter.saveHalfAndEndWith(ExportStatus.NOTHING_TO_EXPORT)(source, target, monitor)
                "3.mp4" -> {
                    target.writeText("half")
                    throw IOException("disk went away")
                }
                else -> FakeExporter.saveEverything(source, target, monitor)
            }
        }
        val before = contentsOf(movies)

        val summary = export(ExportFormat.MP3, movies)

        assertEquals(listOf("2.mp3", "4.mp3"), summary.saved.map { it.name })
        assertEquals(listOf(ExportStatus.NOTHING_TO_EXPORT, ExportStatus.WRITE_FAILED), summary.failures)
        assertEquals(before + mapOf("2.mp3" to "made from 2.mp4", "4.mp3" to "made from 4.mp4"), contentsOf(movies))
    }

    @Test
    fun fullStorage_leavesOnlyTheSource() {
        val video = file("clip.mp4")
        exporter.write = FakeExporter.saveHalfAndEndWith(ExportStatus.NO_SPACE)

        val summary = export(ExportFormat.GIF, video)

        assertEquals(listOf(ExportStatus.NO_SPACE), summary.failures)
        assertEquals(mapOf("clip.mp4" to "source clip.mp4"), contentsOf(movies))
    }

    @Test
    fun aFolderThatDisappears_isAFailureAndNotACrash() {
        val video = file("clip.mp4")
        exporter.write = { source, target, monitor ->
            FakeExporter.saveEverything(source, target, monitor).also { movies.deleteRecursively() }
        }

        assertEquals(listOf(ExportStatus.WRITE_FAILED), export(ExportFormat.MP3, video).failures)
    }

    @Test
    fun cancelling_removesTheUnfinishedFile_andKeepsTheFinishedOnes() {
        listOf("1.mp4", "2.mp4", "3.mp4").forEach { file(it) }
        exporter.write = { source, target, monitor ->
            if (source.name == "1.mp4") FakeExporter.saveEverything(source, target, monitor) else FakeExporter.saveHalfUntilStopped(source, target, monitor)
        }
        val before = contentsOf(movies)
        jobs.start(ExportRequest(ExportFormat.MP3, listOf(movies)))
        val halfway = waitForProgress { it.fraction == 0.5f }
        assertEquals(ExportProgress(ExportFormat.MP3, "2.mp4", done = 1, total = 3, fraction = 0.5f), halfway)

        jobs.cancel()

        val summary = waitForSummary()
        assertTrue(summary.cancelled)
        assertEquals(listOf("1.mp3"), summary.saved.map { it.name })
        assertEquals(before + mapOf("1.mp3" to "made from 1.mp4"), contentsOf(movies))
    }

    @Test
    fun aSecondRequest_isRefusedWhileTheFirstRuns_andWorksAfterACancel() {
        val video = file("clip.mp4")
        exporter.write = FakeExporter::saveHalfUntilStopped
        assertTrue(jobs.start(ExportRequest(ExportFormat.GIF, listOf(video))))

        assertFalse(jobs.start(ExportRequest(ExportFormat.MP3, listOf(video))))

        jobs.cancel()
        waitForSummary()
        jobs.consumeSummary()
        exporter.write = FakeExporter::saveEverything
        assertEquals(listOf("clip.mp3"), export(ExportFormat.MP3, video).saved.map { it.name })
    }
}
