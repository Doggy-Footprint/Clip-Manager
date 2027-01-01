package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileOperationRepositoryStreamingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val repository = FileOperationRepository(context, archives)
    private val acrossVolumes = object : FileOperationRepository(context, archives) {
        override fun moveWithinVolume(from: File, to: File): Boolean = false
    }
    private val leftBehind = "복사했지만 원래 위치에 남은 파일이 있습니다"

    @Test
    fun copy_holdsAtMostOneBufferBetweenReadingTheSourceAndWritingTheDestination() = runTest {
        val size = COPY_BUFFER_BYTES * 3 + 1234
        val source = tempFolder.newFile("big.bin").apply { writeBytes(payload(size, seed = 1)) }
        val rewrite = payload(size, seed = 2)
        val destination = tempFolder.newFolder("dest")
        val log = ProgressLog()
        val unwritten = mutableListOf<Long>()
        val meter = TransferMeter(size.toLong(), 1) { progress ->
            if (log.updates.none { it.bytesDone > 0 } && progress.bytesDone > 0) {
                RandomAccessFile(source, "rw").use { raf ->
                    raf.seek(progress.bytesDone)
                    raf.write(rewrite, progress.bytesDone.toInt(), size - progress.bytesDone.toInt())
                }
            }
            log.record(progress)
            unwritten += progress.bytesDone - bytesOnDisk(destination)
        }

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Local(source)),
            OperationDestination.Directory(destination),
            meter = meter,
        ).single()

        assertTrue("copy failed: ${outcome.error}", outcome.succeeded)
        assertEquals(size.toLong(), meter.progress.bytesDone)
        assertTrue("every step must fit one buffer, steps=${log.steps}", log.steps.all { it in 1..COPY_BUFFER_BYTES })
        assertTrue("reported bytes must already be on disk, unwritten=$unwritten", unwritten.all { it <= 0L })
        assertArrayEquals(
            "bytes past the first buffer must be read after it was written, not staged up front",
            source.readBytes(),
            File(destination, "big.bin").readBytes(),
        )
    }

    @Test
    fun copyFolder_progressRisesMonotonicallyToTheMeasuredTotal() = runTest {
        val folder = tempFolder.newFolder("album")
        File(folder, "a.bin").writeBytes(payload(COPY_BUFFER_BYTES * 2 + 7))
        File(folder, "nested").mkdirs()
        File(folder, "nested/b.bin").writeBytes(payload(100))
        File(folder, "c.bin").writeBytes(ByteArray(0))
        val facts = repository.inspect(FileOperationSource.Local(folder)) as SourceFacts.FolderFacts
        val log = ProgressLog()
        val meter = TransferMeter(facts.bytes, facts.files, log::record)

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Local(folder)),
            OperationDestination.Directory(tempFolder.newFolder("dest")),
            meter = meter,
        ).single()

        assertTrue("copy failed: ${outcome.error}", outcome.succeeded)
        assertEquals(TransferProgress(facts.bytes, facts.bytes, 3, 3, meter.progress.currentName), meter.progress)
        assertTrue(
            "progress must never go back, updates=${log.updates}",
            log.updates.zipWithNext().all { (a, b) -> b.bytesDone >= a.bytesDone && b.filesDone >= a.filesDone },
        )
        assertEquals(setOf("a.bin", "b.bin", "c.bin"), log.updates.mapNotNull { it.currentName }.toSet())
    }

    @Test
    fun copy_cancelledMidway_leavesNoPartialFileAndKeepsTheSource() = runTest {
        val bytes = payload(COPY_BUFFER_BYTES * 4)
        val source = tempFolder.newFile("big.bin").apply { writeBytes(bytes) }
        val destination = tempFolder.newFolder("dest")

        val cancelled = cancelWhen({ it.bytesDone > 0 }) { meter ->
            repository.copyOrMove(listOf(FileOperationSource.Local(source)), OperationDestination.Directory(destination), meter = meter)
        }

        assertEquals(emptyList<String>(), destination.list().orEmpty().toList())
        assertTrue("the copy must stop when cancelled", cancelled)
        assertArrayEquals(bytes, source.readBytes())
    }

    @Test
    fun moveFolderAcrossVolumes_cancelledMidway_keepsTheWholeFolderAtTheSourceAndWritesNothing() = runTest {
        val folder = tempFolder.newFolder("trip")
        val originals = (1..3).associate { "clip$it.bin" to payload(COPY_BUFFER_BYTES * 2, seed = it) }
        originals.forEach { (name, bytes) -> File(folder, name).writeBytes(bytes) }
        val destination = tempFolder.newFolder("sdcard")

        val cancelled = cancelWhen({ it.filesDone == 1 && it.bytesDone > COPY_BUFFER_BYTES * 2 }) { meter ->
            acrossVolumes.copyOrMove(
                listOf(FileOperationSource.Local(folder)),
                OperationDestination.Directory(destination),
                move = true,
                meter = meter,
            )
        }

        assertTrue("the move must stop when cancelled", cancelled)
        originals.forEach { (name, bytes) -> assertArrayEquals(bytes, File(folder, name).readBytes()) }
        assertEquals(emptyList<String>(), destination.list().orEmpty().toList())
    }

    @Test
    fun moveSingleFileAcrossVolumes_cancelledMidway_keepsTheSourceAndWritesNothing() = runTest {
        val bytes = payload(COPY_BUFFER_BYTES * 3)
        val source = tempFolder.newFile("clip.mp4").apply { writeBytes(bytes) }
        val destination = tempFolder.newFolder("sdcard")

        val cancelled = cancelWhen({ it.bytesDone > 0 }) { meter ->
            acrossVolumes.copyOrMove(
                listOf(FileOperationSource.Local(source)),
                OperationDestination.Directory(destination),
                move = true,
                meter = meter,
            )
        }

        assertEquals(emptyList<String>(), destination.list().orEmpty().toList())
        assertTrue("the move must stop when cancelled", cancelled)
        assertArrayEquals(bytes, source.readBytes())
    }

    @Test
    fun moveAcrossVolumes_cancelledWhileVerifying_keepsTheSource() = runTest {
        val bytes = payload(1024)
        val source = tempFolder.newFile("clip.mp4").apply { writeBytes(bytes) }
        val destination = tempFolder.newFolder("sdcard")
        lateinit var job: Job
        val cancelsWhileVerifying = object : FileOperationRepository(context, archives) {
            override fun moveWithinVolume(from: File, to: File): Boolean = false
            public override suspend fun verify(source: FileOperationSource, destination: File): Boolean = true.also { job.cancel() }
        }

        job = launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            cancelsWhileVerifying.copyOrMove(
                listOf(FileOperationSource.Local(source)),
                OperationDestination.Directory(destination),
                move = true,
            )
        }
        job.start()
        job.join()

        assertArrayEquals(bytes, source.readBytes())
    }

    @Test
    fun copyReplacing_cancelledWhileVerifying_keepsTheOlderFileAndLeavesNothingElse() = runTest {
        val source = tempFolder.newFile("big.bin").apply { writeBytes(payload(COPY_BUFFER_BYTES * 8)) }
        val destination = tempFolder.newFolder("dest")
        val older = File(destination, "big.bin").apply { writeText("older") }

        val cancelled = cancelWhen({ it.filesDone == 1 }) { meter ->
            repository.copyOrMove(
                listOf(FileOperationSource.Local(source)),
                OperationDestination.Directory(destination),
                ConflictPolicy.REPLACE,
                meter = meter,
            )
        }

        assertTrue("the copy must stop when cancelled", cancelled)
        assertEquals("older", older.readText())
        assertEquals(listOf("big.bin"), destination.list().orEmpty().toList())
    }

    @Test
    fun moveWithinAVolume_renamesFilesAndFoldersInsteadOfCopyingThem() = runTest {
        val file = tempFolder.newFile("clip.mp4").apply { writeBytes(payload(1024)) }
        val folder = tempFolder.newFolder("album").also { File(it, "a.jpg").writeBytes(payload(10)) }
        val fileKey = fileKey(file)
        val folderKey = fileKey(folder)
        val destination = tempFolder.newFolder("moved")

        val outcomes = repository.copyOrMove(
            listOf(FileOperationSource.Local(file), FileOperationSource.Local(folder)),
            OperationDestination.Directory(destination),
            move = true,
        )

        assertTrue("move failed: $outcomes", outcomes.all { it.succeeded })
        assertEquals(fileKey, fileKey(File(destination, "clip.mp4")))
        assertEquals(folderKey, fileKey(File(destination, "album")))
        assertFalse(file.exists())
        assertFalse(folder.exists())
    }

    private fun fileKey(file: File): Any = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java).fileKey()

    private fun filesUnder(root: File): Map<String, String> =
        root.walkTopDown().filter { it.isFile }.associate { it.relativeTo(root).invariantSeparatorsPath to it.readText() }

    private fun folderOf(name: String, vararg files: Pair<String, String>): File = tempFolder.newFolder(name).also { folder ->
        files.forEach { (path, text) -> File(folder, path).apply { parentFile?.mkdirs() }.writeText(text) }
    }

    private suspend fun FileOperationRepository.move(source: File, destination: File, meter: TransferMeter = TransferMeter()) =
        copyOrMove(listOf(FileOperationSource.Local(source)), OperationDestination.Directory(destination), move = true, meter = meter).single()

    @Test
    fun moveFolderAcrossVolumes_removesTheWholeFolderFromTheSource() = runTest {
        val source = folderOf("camera", "1.jpg" to "one", "deep/2.jpg" to "two").also { File(it, "empty").mkdir() }
        val card = tempFolder.newFolder("card")

        val outcome = acrossVolumes.move(source, card)

        assertTrue("move failed: ${outcome.error}", outcome.succeeded)
        assertFalse(source.exists())
        assertEquals(mapOf("camera/1.jpg" to "one", "camera/deep/2.jpg" to "two"), filesUnder(card))
        assertTrue(File(card, "camera/empty").isDirectory)
    }

    @Test
    fun moveFolderAcrossVolumes_aFileThatArrivesMeanwhile_staysAtTheSource() = runTest {
        val source = folderOf("camera", "1.jpg" to "one", "2.jpg" to "two")
        val card = tempFolder.newFolder("card")
        val meter = TransferMeter { if (it.filesDone == 2) File(source, "3.jpg").writeText("taken during the move") }

        val outcome = acrossVolumes.move(source, card, meter)

        assertEquals(mapOf("3.jpg" to "taken during the move"), filesUnder(source))
        assertEquals(mapOf("camera/1.jpg" to "one", "camera/2.jpg" to "two"), filesUnder(card))
        assertEquals(leftBehind, outcome.error)
    }

    @Test
    fun moveFolderAcrossVolumes_aFileThatGrowsMeanwhile_stopsTheMoveAndChangesNothing() = runTest {
        val source = folderOf("logs", "a.txt" to "start")
        val card = tempFolder.newFolder("card")
        val meter = TransferMeter { if (it.filesDone == 1) File(source, "a.txt").appendText(" and the rest") }

        val outcome = acrossVolumes.move(source, card, meter)

        assertEquals(mapOf("a.txt" to "start and the rest"), filesUnder(source))
        assertEquals(emptyMap<String, String>(), filesUnder(card))
        assertFalse(outcome.succeeded)
    }

    @Test
    fun moveAcrossVolumes_aFileThatGrowsAfterItWasVerified_staysAtTheSource() = runTest {
        val folder = folderOf("logs", "a.txt" to "start", "b.txt" to "other")
        val file = folderOf("single", "c.txt" to "start").resolve("c.txt")
        val card = tempFolder.newFolder("card")
        val growing = object : FileOperationRepository(context, archives) {
            override fun moveWithinVolume(from: File, to: File): Boolean = false
            public override suspend fun verify(source: FileOperationSource, destination: File): Boolean = super.verify(source, destination).also {
                val verified = (source as FileOperationSource.Local).file
                if (verified.readText() == "start") verified.appendText(" and the rest")
            }
        }

        val outcomes = listOf(folder, file).map { growing.move(it, card) }

        assertEquals(mapOf("a.txt" to "start and the rest"), filesUnder(folder))
        assertEquals("start and the rest", file.readText())
        assertEquals(listOf(leftBehind, leftBehind), outcomes.map { it.error })
    }

    @Test
    fun moveAcrossVolumes_fromAFolderThatRefusesDeletion_saysThatTheSourceIsStillThere() = runTest {
        val locked = folderOf("locked", "clip.mp4" to "bytes")
        val card = tempFolder.newFolder("card")
        locked.setWritable(false)

        val outcome = acrossVolumes.move(File(locked, "clip.mp4"), card)
        locked.setWritable(true)

        assertEquals(mapOf("clip.mp4" to "bytes"), filesUnder(locked))
        assertEquals(mapOf("clip.mp4" to "bytes"), filesUnder(card))
        assertEquals(leftBehind, outcome.error)
    }

    @Test
    fun moveFolderAcrossVolumes_withALinkToAnotherFolder_leavesTheLinkedFolderAlone() = runTest {
        val precious = folderOf("precious", "letter.txt" to "precious")
        val album = folderOf("album", "1.jpg" to "one")
        Files.createSymbolicLink(File(album, "link").toPath(), precious.toPath())
        val card = tempFolder.newFolder("card")

        val outcome = acrossVolumes.move(album, card)

        assertTrue("move failed: ${outcome.error}", outcome.succeeded)
        assertEquals(mapOf("letter.txt" to "precious"), filesUnder(precious))
        assertEquals(mapOf("album/1.jpg" to "one", "album/link/letter.txt" to "precious"), filesUnder(card))
        assertFalse(album.exists())
    }
}
