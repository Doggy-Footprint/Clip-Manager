package com.doggy.clip_manager.core.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import kotlin.random.Random
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchiveDeletionOfferTest {

    @get:Rule
    val viewModels = EndViewModelsRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private data class Outcome(val files: Map<String, Int>, val offered: ExtractedArchive?, val message: String?)

    private fun extract(archive: File, password: CharArray? = null): Outcome {
        val archives = ArchiveRepository()
        val viewModel = viewModels.track(OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L }))
        viewModel.extract(archive, password)
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }
        val folder = viewModel.created.value
        val files = folder?.walk()?.filter { it.isFile }?.associate { it.name to it.readBytes().contentHashCode() }.orEmpty()
        return Outcome(files, viewModel.extracted.value, viewModel.message.value)
    }

    private fun archive(name: String, bytes: ByteArray) = File(tempFolder.newFolder(), name).apply { writeBytes(bytes) }

    private fun tar(vararg names: String): ByteArray = ByteArrayOutputStream().also { out ->
        TarArchiveOutputStream(out).use { tar ->
            names.forEach { name ->
                tar.putArchiveEntry(TarArchiveEntry(name).apply { size = name.length.toLong() })
                tar.write(name.toByteArray())
                tar.closeArchiveEntry()
            }
        }
    }.toByteArray()

    private fun gzip(bytes: ByteArray): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()

    private fun filesNamed(vararg names: String) = names.associateWith { it.toByteArray().contentHashCode() }

    @Test
    fun extract_ofATarThatHoldsMoreThanItsReadablePart_keepsTheArchiveAndSaysSo() {
        val (first, second) = tar("a.txt", "b.txt").let { gzip(it.copyOf(BYTES_OF_THE_FIRST_ENTRY)) to gzip(it.copyOfRange(BYTES_OF_THE_FIRST_ENTRY, it.size)) }
        val brokenSecond = second.copyOf().also { it[0] = 0x55 }
        val archives = listOf(
            archive("joined.tar.gz", gzip(tar("a.txt")) + gzip(tar("b.txt"))),
            archive("joined.tar", tar("a.txt") + tar("b.txt")),
            archive("broken second part.tar.gz", first + brokenSecond),
        )

        val outcomes = archives.associate { it.name to extract(it) }

        val expected = Outcome(filesNamed("a.txt"), offered = null, message = "압축 파일에 풀지 못한 내용이 더 있습니다")
        assertEquals(archives.associate { it.name to expected }, outcomes)
    }

    @Test
    fun extract_ofAWholeTar_offersToDeleteIt() {
        val parts = tar("a.txt", "b.txt").let { gzip(it.copyOf(BYTES_OF_THE_FIRST_ENTRY)) + gzip(it.copyOfRange(BYTES_OF_THE_FIRST_ENTRY, it.size)) }
        val archives = listOf(
            archive("padded.tar.gz", gzip(tar("a.txt", "b.txt")) + ByteArray(PADDING_BYTES)),
            archive("padded.tar", tar("a.txt", "b.txt") + ByteArray(PADDING_BYTES)),
            archive("two parts.tar.gz", parts),
        )

        val outcomes = archives.associate { it.name to extract(it) }

        assertEquals(archives.associate { it.name to offerFor(it, filesNamed("a.txt", "b.txt")) }, outcomes)
    }

    @Test
    fun extract_ofAnEncryptedOrSplitZip_offersToDeleteIt() {
        val content = Random(1).nextBytes(3 * SPLIT_BYTES)
        val source = File(tempFolder.newFolder(), "a.bin").apply { writeBytes(content) }
        val secret = "s3cret".toCharArray()
        val locked = File(tempFolder.newFolder(), "locked.zip").also { zip ->
            ZipFile(zip, secret).use { it.addFile(source, ZipParameters().apply { isEncryptFiles = true; encryptionMethod = EncryptionMethod.AES }) }
        }
        val split = File(tempFolder.newFolder(), "split.zip").also { zip ->
            ZipFile(zip).use { it.createSplitZipFile(listOf(source), ZipParameters(), true, SPLIT_BYTES.toLong()) }
        }

        val outcomes = mapOf(locked.name to extract(locked, secret), split.name to extract(split))

        val files = mapOf("a.bin" to content.contentHashCode())
        assertEquals(mapOf(locked.name to offerFor(locked, files), split.name to offerFor(split, files)), outcomes)
    }

    private fun offerFor(archive: File, files: Map<String, Int>) =
        Outcome(files, ExtractedArchive(archive, File(archive.parentFile, archive.name.substringBefore('.'))), message = null)

    private companion object {
        const val TIMEOUT_MS = 30_000L
        const val BYTES_OF_THE_FIRST_ENTRY = 1024
        const val PADDING_BYTES = 512
        const val SPLIT_BYTES = 65_536
    }
}
