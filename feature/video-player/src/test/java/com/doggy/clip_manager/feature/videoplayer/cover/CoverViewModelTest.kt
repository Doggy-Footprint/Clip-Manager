package com.doggy.clip_manager.feature.videoplayer.cover

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import com.doggy.clip_manager.feature.videoplayer.FakeExporter
import com.doggy.clip_manager.feature.videoplayer.contentsOf
import com.doggy.clip_manager.feature.videoplayer.engine.ExportStatus
import com.doggy.clip_manager.feature.videoplayer.engine.GifClip
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

private const val TIMEOUT_MS = 5_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoverViewModelTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = TestMetadataStore()
    private val fileInfo = TestFileInfoRepository(store)
    private val exporter = FakeExporter()
    private val covers = CoverViewModel(exporter, CoverStore(context), fileInfo)
    private lateinit var video: File
    private lateinit var moment: CoverMoment

    @Before
    fun openTheDialog() {
        video = temp.newFile("clip.mp4").apply { writeText("video") }
        moment = momentAt(4_000)
        store.identify(video.path, moment.fingerprint)
        covers.begin(moment)
    }

    private fun momentAt(positionMs: Long, durationMs: Long = 60_000, range: ClipRange? = null) =
        CoverMoment(video, "clip", positionMs, durationMs, range)

    private fun coverOf(fingerprint: String): File? = runBlocking { fileInfo.observe(fingerprint).first().coverPath }?.let(::File)

    private inline fun <reified T : CoverStep> await(): T {
        awaitRunningMain(TIMEOUT_MS) { covers.step is T }
        return covers.step as T
    }

    private fun makeAndApply(choice: CoverChoice): File {
        covers.begin(moment)
        covers.make(choice)
        await<CoverStep.Preview>()
        covers.apply()
        await<CoverStep.Finished>()
        return checkNotNull(coverOf(moment.fingerprint))
    }

    @Test
    fun thisFrame_isPreviewedBeforeAnythingIsRecorded_andSavedOnApply() {
        covers.make(CoverChoice.ShownFrame)
        val preview = await<CoverStep.Preview>()

        assertEquals("made from clip.mp4", preview.draft.readText())
        assertNull(coverOf(moment.fingerprint))

        covers.apply()
        await<CoverStep.Finished>()

        val cover = checkNotNull(coverOf(moment.fingerprint))
        assertEquals("jpg", cover.extension)
        assertEquals("made from clip.mp4", cover.readText())
        assertEquals(listOf<Any>(FakeExporter.Frame(video, 4_000, maxSide = 1_280)), exporter.calls)
        assertEquals(mapOf("clip.mp4" to "video"), contentsOf(temp.root))
    }

    @Test
    fun aNewCover_replacesTheOldFile() {
        val old = makeAndApply(CoverChoice.ShownFrame)

        val new = makeAndApply(CoverChoice.SecondsFromHere(3))

        assertEquals("gif", new.extension)
        assertTrue(new.exists())
        assertFalse(old.exists())
    }

    @Test
    fun removingACover_deletesItsFile() {
        val old = makeAndApply(CoverChoice.ShownFrame)
        covers.begin(moment)
        awaitRunningMain(TIMEOUT_MS) { covers.hasCover }

        covers.removeCover()

        assertNull(await<CoverStep.Finished>().cover)
        assertNull(coverOf(moment.fingerprint))
        assertFalse(old.exists())
    }

    @Test
    fun aCoverThatAnotherFileAlsoShows_isKept() {
        val shared = makeAndApply(CoverChoice.ShownFrame)
        val copy = temp.newFile("copy.mp4")
        store.identify(copy.path, "changed copy")
        runBlocking { fileInfo.setCover("changed copy", shared.path) }

        makeAndApply(CoverChoice.ShownFrame)

        assertTrue(shared.exists())
        assertEquals(shared, coverOf("changed copy"))
    }

    @Test
    fun aCoverRecordThatNamesAUserFile_neverDeletesThatFile() {
        val photo = temp.newFile("photo.jpg").apply { writeText("mine") }
        runBlocking { fileInfo.setCover(moment.fingerprint, photo.path) }

        makeAndApply(CoverChoice.ShownFrame)

        assertEquals("mine", photo.readText())
    }

    @Test
    fun closingWithoutApplying_changesNothing() {
        covers.make(CoverChoice.ShownFrame)
        val draft = await<CoverStep.Preview>().draft

        covers.close()

        awaitRunningMain(TIMEOUT_MS) { !draft.exists() }
        assertNull(coverOf(moment.fingerprint))
    }

    @Test
    fun cancelWhileMaking_goesBackToTheChoices_andTheNextChoiceWorks() {
        exporter.write = FakeExporter::saveHalfUntilStopped
        covers.make(CoverChoice.SecondsFromHere(5))
        awaitRunningMain(TIMEOUT_MS) { covers.step == CoverStep.Making(0.5f) }

        covers.chooseAgain()
        assertEquals(CoverStep.Choosing, covers.step)

        exporter.write = FakeExporter::saveEverything
        covers.make(CoverChoice.ShownFrame)
        assertEquals("made from clip.mp4", await<CoverStep.Preview>().draft.readText())
        assertEquals(1, contentsOf(File(context.cacheDir, "cover-drafts")).size)
    }

    @Test
    fun choosingRightAfterOpening_stillOffersToRemoveTheCoverLater() {
        makeAndApply(CoverChoice.ShownFrame)

        covers.begin(moment)
        covers.make(CoverChoice.ShownFrame)
        await<CoverStep.Preview>()
        covers.chooseAgain()

        assertTrue(covers.hasCover)
    }

    @Test
    fun tappingSeveralTimesInARow_neverRunsTwoJobsAtOnce() {
        val running = AtomicInteger()
        val most = AtomicInteger()
        exporter.write = { source, target, monitor ->
            most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
            FakeExporter.saveHalfUntilStopped(source, target, monitor).also { running.decrementAndGet() }
        }

        repeat(5) {
            covers.make(CoverChoice.SecondsFromHere(3))
            awaitRunningMain(TIMEOUT_MS) { running.get() > 0 }
            covers.chooseAgain()
            covers.make(CoverChoice.ShownFrame)
        }
        covers.close()

        awaitRunningMain(TIMEOUT_MS) { running.get() == 0 && !File(context.cacheDir, "cover-drafts").exists() }
        assertEquals(1, most.get())
    }

    @Test
    fun aVideoThatCannotBeRead_saysWhyAndKeepsTheOldCover() {
        val old = makeAndApply(CoverChoice.ShownFrame)
        exporter.write = FakeExporter.saveHalfAndEndWith(ExportStatus.UNREADABLE)
        covers.begin(moment)

        covers.make(CoverChoice.ShownFrame)

        assertEquals(ExportStatus.UNREADABLE, await<CoverStep.Failed>().reason)
        assertEquals(old, coverOf(moment.fingerprint))
        assertTrue(old.exists())
    }

    @Test
    fun aGifFromHere_isMovedForwardWhenTheVideoEndsTooSoon() {
        fun range(positionMs: Long, durationMs: Long) =
            momentAt(positionMs, durationMs).clipFor(CoverChoice.SecondsFromHere(3))?.let { it.startMs to it.endMs }

        assertEquals(4_000L to 7_000L, range(positionMs = 4_000, durationMs = 60_000))
        assertEquals(57_000L to 60_000L, range(positionMs = 59_000, durationMs = 60_000))
        assertEquals(0L to 2_000L, range(positionMs = 1_000, durationMs = 2_000))
    }

    @Test
    fun aGifOfTheRepeatedRange_stopsAfterTenSeconds() {
        fun clip(startMs: Long, endMs: Long) =
            momentAt(0, range = ClipRange(startMs * 1_000, endMs * 1_000)).clipFor(CoverChoice.RepeatedRange)

        assertEquals(GifClip(8_000, 12_000, 320), clip(8_000, 12_000))
        assertEquals(GifClip(8_000, 18_000, 320), clip(8_000, 50_000))
    }
}
