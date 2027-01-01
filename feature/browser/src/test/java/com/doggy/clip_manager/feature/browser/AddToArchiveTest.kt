package com.doggy.clip_manager.feature.browser

import android.content.Context
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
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
class AddToArchiveTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var root: File
    private lateinit var operations: OperationViewModel
    private val adding = AddToArchiveViewModel()

    @Before
    fun createFolder() {
        root = tempFolder.newFolder("0")
        val context: Context = ApplicationProvider.getApplicationContext()
        val archives = ArchiveRepository()
        operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
    }

    private fun file(name: String, text: String = name): FileOperationSource.Local =
        FileOperationSource.Local(File(root, name).apply { checkNotNull(parentFile).mkdirs(); writeText(text) })

    private fun archive(name: String, vararg entries: Pair<String, String>): File = File(root, name).also { target ->
        ZipOutputStream(target.outputStream()).use { out ->
            entries.forEach { (path, text) ->
                out.putNextEntry(ZipEntry(path))
                out.write(text.toByteArray())
                out.closeEntry()
            }
        }
    }

    private fun contentsOf(archive: File): Map<String, String> = ZipFile(archive).use { zip ->
        zip.entries().toList().filterNot { it.isDirectory }.associate { it.name to zip.getInputStream(it).use { input -> input.readBytes().decodeToString() } }
    }

    private fun offered(vararg sources: FileOperationSource): Boolean = runBlocking { AddToArchiveAction().appliesTo(sources.toList()) }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun askFor(vararg sources: FileOperationSource) {
        composeTestRule.setContent { AddToArchiveHost(adding, operations) }
        composeTestRule.runOnUiThread { adding.ask(sources.toList()) }
        composeTestRule.waitRunningMain(5_000) { shows("${sources.size}개 항목을 추가할 압축 파일") }
    }

    private fun choose(archive: String) {
        composeTestRule.onNodeWithText(archive).performClick()
        composeTestRule.waitForIdle()
    }

    private fun awaitEnd() = composeTestRule.waitRunningMain(10_000) { !operations.busy.value && operations.message.value != null }

    @Test
    fun choosingAnArchive_addsTheFilesAndFoldersToItsTop() {
        val book = archive("book.cbz", "001.png" to "one")
        file("trip/a.txt", "a")

        askFor(file("002.png", "two"), FileOperationSource.Local(File(root, "trip")))
        choose("book.cbz")

        awaitEnd()
        assertEquals(mapOf("001.png" to "one", "002.png" to "two", "trip/a.txt" to "a"), contentsOf(book))
        assertEquals("two", File(root, "002.png").readText())
        assertFalse(shows("book.cbz"))
        assertEquals(emptyList<FileOperationSource>(), operations.staged.value)
    }

    @Test
    fun aNameThatIsAlreadyInTheArchive_asksBeforeItReplacesAnything() {
        val book = archive("book.zip", "001.png" to "one")

        askFor(file("001.png", "new one"))
        choose("book.zip")

        composeTestRule.waitRunningMain(10_000) { operations.conflict.value != null }
        assertEquals(mapOf("001.png" to "one"), contentsOf(book))

        composeTestRule.runOnUiThread { operations.resolveConflict(ConflictPolicy.REPLACE, applyRemaining = false) }
        awaitEnd()
        assertEquals(mapOf("001.png" to "new one"), contentsOf(book))
    }

    @Test
    fun choices_areTheZipAndComicFilesBesideTheSelectionInNaturalOrder() {
        listOf("book 10.zip", "book 2.CBZ", "taken.zip", ".hidden.zip").forEach { archive(it) }
        file("other.7z")
        file("inside/far.zip")
        File(root, "folder.zip").mkdir()

        assertEquals(listOf("book 2.CBZ", "book 10.zip"), archivesBeside(listOf(file("a.txt"), FileOperationSource.Local(File(root, "taken.zip")))).map { it.name })
    }

    @Test
    fun files_waitingToBePastedStayThere() {
        archive("book.zip", "001.png" to "one")
        val waiting = file("waiting.txt")
        operations.stage(move = true, sources = listOf(waiting))

        askFor(file("a.txt"))
        choose("book.zip")

        awaitEnd()
        assertEquals(listOf<FileOperationSource>(waiting), operations.staged.value)
        assertTrue(operations.stagedMove.value)
        assertTrue(waiting.file.exists())
    }

    @Test
    fun action_isOfferedForLocalFilesBesideAnArchiveOnly() {
        val lonely = file("lonely/a.txt")
        val book = archive("book.zip", "001.png" to "one")

        assertTrue(offered(file("a.txt")))
        assertTrue(offered(file("a.txt"), file("b.txt")))
        assertFalse(offered(lonely))
        assertFalse(offered(file("a.txt"), lonely))
        assertFalse(offered(FileOperationSource.Local(book)))
        assertFalse(offered(FileOperationSource.Archived(book, "001.png")))
        assertFalse(offered(FileOperationSource.Content("content://media/1", "a.txt")))
        assertFalse(offered())
    }
}
