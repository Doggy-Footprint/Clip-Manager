package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileOperationRepositoryPartialTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val forgotten = mutableListOf<String>()
    private val identities = object : MediaIdentityRepository {
        override suspend fun resolve(path: String): String? = null
        override suspend fun onMoved(from: String, to: String) = Unit
        override suspend fun onGone(paths: Collection<String>) { forgotten += paths.map { File(it).name } }
    }
    private val repository = FileOperationRepository(context, archives, identities)

    private fun album(name: String, vararg sizes: Int): Map<String, ByteArray> {
        val folder = tempFolder.newFolder(name)
        return sizes.withIndex().associate { (index, size) -> "clip$index.bin" to payload(size, seed = index) }
            .onEach { (file, bytes) -> File(folder, file).writeBytes(bytes) }
    }

    private fun stalePartials(folder: File): List<File> = listOf(
        File(folder, ".${UUID.randomUUID()}$PARTIAL_SUFFIX").apply { mkdir(); File(this, "half.bin").writeBytes(payload(64)) },
        File(folder, ".${UUID.randomUUID()}$PARTIAL_SUFFIX").apply { writeBytes(payload(32)) },
    )

    private fun userFilesThatLookAlike(folder: File): List<String> = listOf("notes$PARTIAL_SUFFIX", ".keep$PARTIAL_SUFFIX", ".hidden")
        .onEach { File(folder, it).writeText("mine") }

    @Test
    fun copyFolder_cancelledMidway_leavesNothingUnderItsName() = runTest {
        val originals = album("album", COPY_BUFFER_BYTES * 2, COPY_BUFFER_BYTES * 2, COPY_BUFFER_BYTES * 2)
        val destination = tempFolder.newFolder("dest")

        val cancelled = cancelWhen({ it.filesDone == 1 && it.bytesDone > COPY_BUFFER_BYTES * 2 }) { meter ->
            repository.copyOrMove(listOf(FileOperationSource.Local(File(tempFolder.root, "album"))), OperationDestination.Directory(destination), meter = meter)
        }

        assertTrue("the copy must stop when cancelled", cancelled)
        assertEquals(emptyList<String>(), destination.list().orEmpty().toList())
        originals.forEach { (name, bytes) -> assertArrayEquals(bytes, File(tempFolder.root, "album/$name").readBytes()) }
    }

    @Test
    fun copyFolder_failingPartway_leavesNothingUnderItsName() = runTest {
        album("album", 100, 100, 100)
        val unreadable = File(tempFolder.root, "album/clip1.bin").apply { setReadable(false) }
        val destination = tempFolder.newFolder("dest")

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Local(File(tempFolder.root, "album"))),
            OperationDestination.Directory(destination),
        ).single()
        unreadable.setReadable(true)

        assertTrue("the copy must fail on the unreadable file", outcome.error != null)
        assertEquals(emptyList<String>(), destination.list().orEmpty().toList())
    }

    @Test
    fun copyArchivedFolder_cancelledMidway_leavesNothingUnderItsName() = runTest {
        val archive = ArchiveFixtures.buildZip(
            tempFolder.newFile("pack.zip"),
            (1..3).associate { "docs/part$it.bin" to payload(COPY_BUFFER_BYTES * 2, seed = it) },
        )
        val before = archive.readBytes()
        val destination = tempFolder.newFolder("dest")

        val cancelled = cancelWhen({ it.filesDone == 1 && it.bytesDone > COPY_BUFFER_BYTES * 2 }) { meter ->
            repository.copyOrMove(listOf(FileOperationSource.Archived(archive, "docs")), OperationDestination.Directory(destination), meter = meter)
        }

        assertTrue("the copy must stop when cancelled", cancelled)
        assertEquals(emptyList<String>(), destination.list().orEmpty().toList())
        assertArrayEquals(before, archive.readBytes())
    }

    @Test
    fun replaceFolder_mergesIntoTheFolderAlreadyThere() = runTest {
        album("album", 10, 20)
        val destination = tempFolder.newFolder("dest")
        File(destination, "album").mkdir()
        File(destination, "album/clip0.bin").writeText("old")
        File(destination, "album/theirs.txt").writeText("kept")

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Local(File(tempFolder.root, "album"))),
            OperationDestination.Directory(destination),
            ConflictPolicy.REPLACE,
        ).single()

        assertTrue("replace failed: ${outcome.error}", outcome.succeeded)
        assertArrayEquals(payload(10, seed = 0), File(destination, "album/clip0.bin").readBytes())
        assertArrayEquals(payload(20, seed = 1), File(destination, "album/clip1.bin").readBytes())
        assertEquals("kept", File(destination, "album/theirs.txt").readText())
        assertEquals(listOf("album"), destination.list().orEmpty().toList())
    }

    @Test
    fun replaceFile_overwritesTheFileAlreadyThere() = runTest {
        val source = tempFolder.newFile("clip.mp4").apply { writeBytes(payload(300)) }
        val destination = tempFolder.newFolder("dest")
        File(destination, "clip.mp4").writeText("old")

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Local(source)),
            OperationDestination.Directory(destination),
            ConflictPolicy.REPLACE,
        ).single()

        assertTrue("replace failed: ${outcome.error}", outcome.succeeded)
        assertArrayEquals(payload(300), File(destination, "clip.mp4").readBytes())
        assertEquals(listOf("clip.mp4"), destination.list().orEmpty().toList())
    }

    @Test
    fun copy_sweepsPartialsADeadProcessLeftInTheDestination() = runTest {
        val source = tempFolder.newFile("clip.mp4").apply { writeBytes(payload(100)) }
        val destination = tempFolder.newFolder("dest")
        val stale = stalePartials(destination)
        val mine = userFilesThatLookAlike(destination)

        val outcome = repository.copyOrMove(listOf(FileOperationSource.Local(source)), OperationDestination.Directory(destination)).single()

        assertTrue("copy failed: ${outcome.error}", outcome.succeeded)
        assertTrue("stale partials must be gone: ${destination.list().orEmpty().toList()}", stale.none { it.exists() })
        assertEquals((mine + "clip.mp4").toSet(), destination.list().orEmpty().toSet())
    }

    @Test
    fun extract_sweepsPartialsADeadProcessLeftBesideTheArchive() = runTest {
        val dir = tempFolder.newFolder("shelf")
        val archive = ArchiveFixtures.buildZip(File(dir, "bundle.zip"), mapOf("a.txt" to payload(5)))
        val stale = stalePartials(dir)

        repository.extract(archive, password = null).getOrThrow()

        assertTrue("stale partials must be gone: ${dir.list().orEmpty().toList()}", stale.none { it.exists() })
        assertEquals(setOf("bundle.zip", "bundle"), dir.list().orEmpty().toSet())
    }

    @Test
    fun zip_sweepsPartialsADeadProcessLeftBesideTheTarget() = runTest {
        val source = tempFolder.newFile("clip.mp4").apply { writeBytes(payload(100)) }
        val dir = tempFolder.newFolder("out")
        val stale = stalePartials(dir)

        repository.zip(listOf(FileOperationSource.Local(source)), File(dir, "clip.zip")).getOrThrow()

        assertTrue("stale partials must be gone: ${dir.list().orEmpty().toList()}", stale.none { it.exists() })
        assertEquals(setOf("clip.zip"), dir.list().orEmpty().toSet())
    }

    @Test
    fun aTransferIntoTheSameFolder_leavesAnotherTransfersPartialAlone() = runTest {
        val big = tempFolder.newFile("big.bin").apply { writeBytes(payload(COPY_BUFFER_BYTES * 3)) }
        val small = tempFolder.newFile("small.bin").apply { writeBytes(payload(10)) }
        val destination = tempFolder.newFolder("shared")
        val midway = CompletableDeferred<Unit>()
        val resume = CountDownLatch(1)
        val pausing = TransferMeter { progress ->
            if (progress.bytesDone > 0 && midway.complete(Unit)) resume.await()
        }

        val first = async(Dispatchers.IO) {
            repository.copyOrMove(listOf(FileOperationSource.Local(big)), OperationDestination.Directory(destination), meter = pausing).single()
        }
        midway.await()
        val second = repository.copyOrMove(listOf(FileOperationSource.Local(small)), OperationDestination.Directory(destination)).single()
        resume.countDown()

        assertTrue("second copy failed: ${second.error}", second.succeeded)
        assertTrue("first copy failed: ${first.await().error}", first.await().succeeded)
        assertArrayEquals(big.readBytes(), File(destination, "big.bin").readBytes())
        assertEquals(setOf("big.bin", "small.bin"), destination.list().orEmpty().toSet())
    }

    private val byAnotherApp = "saved by another app"

    private suspend fun copyWhileAnotherAppTakesTheName(policy: ConflictPolicy): Pair<OperationOutcome, Map<String, String>> {
        val source = tempFolder.newFile("clip-$policy.mp4").apply { writeText("incoming") }
        val destination = tempFolder.newFolder("card-$policy")
        val taken = File(destination, source.name)
        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Local(source)),
            OperationDestination.Directory(destination),
            policy,
            meter = TransferMeter { if (it.bytesDone > 0) taken.writeText(byAnotherApp) },
        ).single()
        return outcome to destination.listFiles().orEmpty().associate { it.name to it.readText() }
    }

    @Test
    fun copy_toANameThatAnotherAppTakesMeanwhile_asksInsteadOfOverwriting() = runTest {
        val (outcome, files) = copyWhileAnotherAppTakesTheName(ConflictPolicy.ASK)

        assertEquals(mapOf("clip-ASK.mp4" to byAnotherApp), files)
        assertTrue("the copy must ask: $outcome", outcome.conflict)
    }

    @Test
    fun copySkippingConflicts_toANameThatAnotherAppTakesMeanwhile_isSkipped() = runTest {
        val (outcome, files) = copyWhileAnotherAppTakesTheName(ConflictPolicy.SKIP)

        assertEquals(mapOf("clip-SKIP.mp4" to byAnotherApp), files)
        assertTrue("the copy must be skipped: $outcome", outcome.skipped)
    }

    @Test
    fun copyRenamingConflicts_toANameThatAnotherAppTakesMeanwhile_landsUnderTheNextName() = runTest {
        val (outcome, files) = copyWhileAnotherAppTakesTheName(ConflictPolicy.AUTO_RENAME)

        assertEquals(mapOf("clip-AUTO_RENAME.mp4" to byAnotherApp, "clip-AUTO_RENAME (2).mp4" to "incoming"), files)
        assertEquals("clip-AUTO_RENAME (2).mp4", outcome.destinationName)
    }

    @Test
    fun copy_toANameThatAnotherAppTakesMeanwhile_forgetsTheLabelsOfThePlaceItLandsAtOnly() = runTest {
        ConflictPolicy.entries.forEach { copyWhileAnotherAppTakesTheName(it) }

        assertEquals(listOf("clip-AUTO_RENAME (2).mp4", "clip-REPLACE.mp4"), forgotten)
    }

    @Test
    fun moveFolder_toANameThatAnotherAppTakesMeanwhile_asksAndKeepsTheSource() = runTest {
        album("album", 10)
        val destination = tempFolder.newFolder("card")
        val acrossVolumes = object : FileOperationRepository(context, archives) {
            override fun moveWithinVolume(from: File, to: File): Boolean = false
        }
        val theirs = File(destination, "album/theirs.txt")
        val meter = TransferMeter { if (it.bytesDone > 0) theirs.apply { parentFile?.mkdir() }.writeText(byAnotherApp) }

        val outcome = acrossVolumes.copyOrMove(
            listOf(FileOperationSource.Local(File(tempFolder.root, "album"))),
            OperationDestination.Directory(destination),
            move = true,
            meter = meter,
        ).single()

        assertTrue("the move must ask: $outcome", outcome.conflict)
        assertEquals(listOf("theirs.txt"), File(destination, "album").list().orEmpty().toList())
        assertArrayEquals(payload(10, seed = 0), File(tempFolder.root, "album/clip0.bin").readBytes())
    }

    @Test
    fun zip_toANameThatAnotherAppTakesMeanwhile_landsUnderTheNextName() = runTest {
        val source = tempFolder.newFile("clip.mp4").apply { writeText("incoming") }
        val target = File(tempFolder.newFolder("out"), "clip.zip")

        val zip = repository.zip(listOf(FileOperationSource.Local(source)), target) { target.writeText(byAnotherApp) }.getOrThrow()

        assertEquals(byAnotherApp, target.readText())
        assertEquals("clip (2).zip", zip.name)
        assertEquals(listOf("clip.mp4"), archives.list(zip).entries.map { it.path })
    }
}
