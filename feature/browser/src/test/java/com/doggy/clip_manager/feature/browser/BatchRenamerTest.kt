package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BatchRenamerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var root: File
    private lateinit var harness: RenameHarness

    private val before = mapOf("1.mp4" to "one", "2.mp4" to "two", "3.mp4" to "three", "4.mp4" to "four", "other.txt" to "other")
    private val changes = mapOf("1.mp4" to "2.mp4", "2.mp4" to "1.mp4", "3.mp4" to "4.mp4", "4.mp4" to "5.mp4")
    private val after = mapOf("2.mp4" to "one", "1.mp4" to "two", "4.mp4" to "three", "5.mp4" to "four", "other.txt" to "other")
    private val movesOfTheChanges = 7

    @Before
    fun fillTheFolder() {
        root = tempFolder.newFolder("0")
        before.forEach { (name, text) -> File(root, name).writeText(text) }
        harness = RenameHarness(root)
        before.forEach { (name, text) -> harness.metadata.identify(File(root, name).path, text) }
    }

    private fun namesIn(folder: File, changes: Map<String, String>) = changes.map { (from, to) -> NewName(File(folder, from), to) }

    private suspend fun fingerprints(): Map<String, String> =
        TestFileInfoRepository(harness.metadata).observeByPath().first().entries.associate { (path, info) -> File(path).toRelativeString(root) to info.fingerprint }

    private suspend fun assertUntouched(message: String) {
        assertEquals(message, before, root.contents())
        assertEquals(message, before, fingerprints())
    }

    private suspend fun killedAfterMove(move: Int, reported: Boolean = false, work: suspend BatchRenamer.() -> Unit = { rename(namesIn(root, changes)) }) {
        val reached = CompletableDeferred<Unit>()
        val doomed = harness.renamer(reportFirst = reported) {
            if (it == move) {
                reached.complete(Unit)
                awaitCancellation()
            }
        }
        CoroutineScope(Dispatchers.IO).launch { doomed.work() }
        reached.await()
    }

    @Test
    fun rename_swappedAndShiftedNames_keepsEveryFileAndItsInformation() = runBlocking {
        val result = harness.renamer().rename(namesIn(root, changes))

        assertEquals(RenameResult.Renamed(4), result)
        assertEquals(after, root.contents())
        assertEquals(after, fingerprints())
        assertEquals(emptyList<String>(), harness.journals())
    }

    @Test
    fun rename_reportsHowManyFilesHaveTheirNewName() = runBlocking {
        val reports = mutableListOf<RenameProgress>()

        harness.renamer().rename(namesIn(root, changes)) { reports += it }

        assertEquals(listOf(0, 1, 2, 3), reports.map { it.done }.distinct())
        assertEquals(setOf(4), reports.map { it.total }.toSet())
    }

    @Test
    fun rename_onlyTheLetterCase_changesTheNameOnDisk() = runBlocking {
        File(root, "img_1.jpg").writeText("picture")

        harness.renamer().rename(namesIn(root, mapOf("img_1.jpg" to "IMG_1.jpg")))

        assertEquals(before + ("IMG_1.jpg" to "picture"), root.contents())
    }

    private suspend fun undoneRenameOf(name: String): RenameResult =
        harness.renamer().rename(namesIn(root, mapOf(name to "file_001.txt", "gone.txt" to "file_002.txt")))

    @Test
    fun undo_aNameWithSpacesAroundIt_comesBackExactly() = runBlocking {
        File(root, " a.txt ").writeText("spaced")

        val result = undoneRenameOf(" a.txt ")

        assertEquals(RenameResult.Undone("gone.txt", complete = true), result)
        assertEquals(before + (" a.txt " to "spaced"), root.contents())
        assertEquals(emptyList<String>(), harness.journals())
    }

    @Test
    fun undo_aNameThatDiffersFromANeighbourOnlyByASpace_comesBackExactly() = runBlocking {
        File(root, " a.txt").writeText("spaced")
        File(root, "a.txt").writeText("plain")

        val result = undoneRenameOf(" a.txt")

        assertEquals(RenameResult.Undone("gone.txt", complete = true), result)
        assertEquals(before + mapOf(" a.txt" to "spaced", "a.txt" to "plain"), root.contents())
        assertEquals(emptyList<String>(), harness.journals())
    }

    @Test
    fun recover_aNameWithALeadingSpace_comesBackExactly() = runBlocking {
        File(root, " a.txt").writeText("spaced")
        killedAfterMove(1) { rename(namesIn(root, mapOf(" a.txt" to "file_001.txt", "1.mp4" to "file_002.mp4"))) }

        harness.renamer().recover()

        assertEquals(before + (" a.txt" to "spaced"), root.contents())
        assertEquals(emptyList<String>(), harness.journals())
    }

    @Test
    fun rename_aFolderAndAFileInsideIt_renamesBoth() = runBlocking {
        val trip = File(root, "trip").apply { mkdir() }
        File(trip, "a.jpg").writeText("a")

        val result = harness.renamer().rename(listOf(NewName(trip, "summer"), NewName(File(trip, "a.jpg"), "b.jpg")))

        assertEquals(RenameResult.Renamed(2), result)
        assertEquals(before + ("summer/b.jpg" to "a"), root.contents())
    }

    @Test
    fun rename_whenANameGetsTakenOnTheWay_putsEveryNameBack() = runBlocking {
        val result = harness.renamer { if (it == 1) File(root, "5.mp4").writeText("foreign") }.rename(namesIn(root, changes))

        assertEquals(RenameResult.Undone(failed = "4.mp4", complete = true), result)
        assertEquals(before + ("5.mp4" to "foreign"), root.contents())
        assertEquals(before, fingerprints())
        assertEquals(emptyList<String>(), harness.journals())
    }

    @Test
    fun rename_whenAFileVanishesOnTheWay_putsTheOthersBack() = runBlocking {
        val result = harness.renamer { if (it == 1) File(root, "4.mp4").delete() }.rename(namesIn(root, changes))

        assertEquals(RenameResult.Undone(failed = "4.mp4", complete = true), result)
        assertEquals(before - "4.mp4", root.contents())
    }

    @Test
    fun rename_cancelledAfterAnyMove_putsEveryNameBack() = runBlocking {
        for (move in 1 until movesOfTheChanges) {
            val turn = CompletableDeferred<() -> Unit>()
            val renamer = harness.renamer { if (it == move) turn.await().invoke() }
            var result: RenameResult? = null
            val job = CoroutineScope(Dispatchers.IO).launch { result = renamer.rename(namesIn(root, changes)) }
            turn.complete { job.cancel() }
            job.join()

            assertEquals("cancelled after move $move", RenameResult.Undone(failed = null, complete = true), result)
            assertUntouched("cancelled after move $move")
        }
    }

    @Test
    fun recover_afterTheAppIsKilledAtAnyMove_putsEveryNameBack() = runBlocking {
        for (reported in listOf(false, true)) for (move in 1 until movesOfTheChanges) {
            killedAfterMove(move, reported)

            assertTrue("killed after move $move, reported: $reported", harness.renamer().recover())

            assertUntouched("killed after move $move, reported: $reported")
            assertEquals(emptyList<String>(), harness.journals())
            assertFalse(harness.renamer().recover())
        }
    }

    @Test
    fun recover_afterTheAppIsKilledOnceEverythingIsRenamed_keepsTheNewNames() = runBlocking {
        killedAfterMove(movesOfTheChanges)

        assertFalse(harness.renamer().recover())

        assertEquals(after, root.contents())
        assertEquals(after, fingerprints())
        assertEquals(emptyList<String>(), harness.journals())
    }

    @Test
    fun recover_killedAgainWhileItPutsNamesBack_stillEndsWithTheOriginalNames() = runBlocking {
        for (reported in listOf(false, true)) for (move in 1..8) {
            killedAfterMove(6)
            killedAfterMove(move, reported) { recover() }

            assertTrue(harness.renamer().recover())

            assertUntouched("killed again after move $move of the recovery, reported: $reported")
        }
    }

    @Test
    fun recover_whenAnotherFileTookTheOriginalName_givesTheHiddenFileAFreeName() = runBlocking {
        killedAfterMove(2)
        File(root, "1.mp4").writeText("foreign")

        harness.renamer().recover()

        assertEquals(before + mapOf("1.mp4" to "foreign", "1 (2).mp4" to "one"), root.contents())
        assertEquals(emptyList<String>(), harness.journals())
    }

    @Test
    fun rename_whenTheFolderTurnsReadOnlyAfterAnyMove_isPutBackOnceItIsWritableAgain() = runBlocking {
        for (move in 1 until movesOfTheChanges) {
            val result = harness.renamer { if (it == move) root.setWritable(false) }.rename(namesIn(root, changes))

            assertFalse("read-only after move $move", (result as RenameResult.Undone).complete)
            assertFalse(harness.renamer().recover())
            root.setWritable(true)

            assertTrue(harness.renamer().recover())

            assertUntouched("read-only after move $move")
        }
    }

    @Test
    fun recover_whileTheCardIsOut_waitsForTheCard() = runBlocking {
        val card = tempFolder.newFolder("1A2B-3C4D")
        before.forEach { (name, text) -> File(card, name).writeText(text) }
        killedAfterMove(6) { rename(namesIn(card, changes)) }
        val pocket = File(tempFolder.root, "pocket")
        card.renameTo(pocket)

        assertFalse(harness.renamer().recover())
        card.mkdir()
        assertFalse(harness.renamer().recover())
        card.delete()
        pocket.renameTo(card)
        harness.volumes.value = listOf(StorageVolume("SD 카드", card))

        assertTrue(harness.renamer().recover())
        assertEquals(before, card.contents())
    }

    @Test
    fun recover_whenTheFolderWasDeleted_forgetsTheRename() = runBlocking {
        killedAfterMove(3)
        root.listFiles().orEmpty().forEach { it.delete() }

        harness.renamer().recover()

        assertEquals(emptyList<String>(), harness.journals())
    }

    @Test
    fun recover_withoutStorageAccess_waitsForTheAccess() = runBlocking {
        killedAfterMove(3)
        harness.accessGranted = false

        assertFalse(harness.renamer().recover())
        harness.accessGranted = true

        assertTrue(harness.renamer().recover())
        assertUntouched("access came back")
    }

    @Test
    fun recover_duringARename_waitsForItToEnd() = runBlocking {
        val reached = CompletableDeferred<Unit>()
        val released = CompletableDeferred<Unit>()
        val renamer = harness.renamer {
            if (it == 3) {
                reached.complete(Unit)
                released.await()
            }
        }
        val renaming = async(Dispatchers.IO) { renamer.rename(namesIn(root, changes)) }
        reached.await()
        val recovering = async(Dispatchers.IO) { renamer.recover() }
        released.complete(Unit)

        assertEquals(RenameResult.Renamed(4), renaming.await())
        assertFalse(recovering.await())
        assertEquals(after, root.contents())
    }
}
