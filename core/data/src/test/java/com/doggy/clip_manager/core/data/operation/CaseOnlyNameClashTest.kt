package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.test.runTest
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
class CaseOnlyNameClashTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository = FileOperationRepository(context, ArchiveRepository())

    private suspend fun pasteUpperIntoLower(policy: ConflictPolicy): Pair<OperationOutcome, File> {
        val source = File(tempFolder.newFolder("a"), "IMG_1.JPG").apply { writeText("incoming") }
        val destination = tempFolder.newFolder("b")
        File(destination, "img_1.jpg").writeText("already here")
        val outcome = repository.copyOrMove(listOf(FileOperationSource.Local(source)), OperationDestination.Directory(destination), policy)
        return outcome.single() to destination
    }

    @Test
    fun paste_ofANameThatDiffersOnlyInCase_asksInsteadOfOverwriting() = runTest {
        val (outcome, destination) = pasteUpperIntoLower(ConflictPolicy.ASK)

        assertTrue("a case-only clash must ask: $outcome", outcome.conflict)
        assertEquals(listOf("already here"), destination.listFiles().orEmpty().map { it.readText() })
    }

    @Test
    fun paste_autoRenamingACaseOnlyClash_keepsBothFiles() = runTest {
        val (outcome, destination) = pasteUpperIntoLower(ConflictPolicy.AUTO_RENAME)

        assertEquals("IMG_1 (2).JPG", outcome.destinationName)
        assertEquals(setOf("already here", "incoming"), destination.listFiles().orEmpty().map { it.readText() }.toSet())
    }

    @Test
    fun extract_besideAFolderThatDiffersOnlyInCase_picksTheNextFreeName() = runTest {
        val dir = tempFolder.newFolder("photos-parent")
        File(dir, "photos").mkdir()
        val archive = ArchiveFixtures.buildZip(File(dir, "Photos.zip"), mapOf("a.txt" to payload(4)))

        val folder = repository.extract(archive, password = null).getOrThrow()

        assertEquals("Photos (2)", folder.name)
        assertTrue(File(folder, "a.txt").isFile)
        assertEquals(emptyList<String>(), File(dir, "photos").list().orEmpty().toList())
    }

    private val composed = "\uD55C.txt"
    private val decomposed = "\u1112\u1161\u11AB.txt"

    @Test
    fun paste_ofTheSameNameInAnotherUnicodeForm_asksInsteadOfOverwriting() = runTest {
        val source = File(tempFolder.newFolder("phone"), composed).apply { writeText("incoming") }
        val destination = tempFolder.newFolder("from-a-mac")
        File(destination, decomposed).writeText("already here")
        suspend fun paste(policy: ConflictPolicy) =
            repository.copyOrMove(listOf(FileOperationSource.Local(source)), OperationDestination.Directory(destination), policy, move = true).single()

        val asked = paste(ConflictPolicy.ASK)
        assertTrue("the same name in another form must ask: $asked", asked.conflict)
        assertEquals(listOf("already here"), destination.listFiles().orEmpty().map { it.readText() })

        assertTrue(paste(ConflictPolicy.AUTO_RENAME).succeeded)
        assertEquals(setOf("already here", "incoming"), destination.listFiles().orEmpty().map { it.readText() }.toSet())
    }

    @Test
    fun extract_ofAnArchiveThatHoldsOneNameInTwoUnicodeForms_keepsBothFiles() = runTest {
        val archive = ArchiveFixtures.buildZip(
            File(tempFolder.newFolder("two-forms"), "pack.zip"),
            mapOf(composed to "one".toByteArray(), decomposed to "two".toByteArray()),
        )

        val folder = repository.extract(archive, password = null).getOrThrow()

        assertEquals(setOf("one", "two"), folder.listFiles().orEmpty().map { it.readText() }.toSet())
    }

    @Test
    fun paste_autoRenamingANameNearTheLimit_keepsBothFiles() = runTest {
        val name = "가".repeat(83) + ".mp4"
        val source = File(tempFolder.newFolder("long-from"), name).apply { writeText("incoming") }
        val destination = tempFolder.newFolder("long-to")
        File(destination, name).writeText("already here")

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Local(source)),
            OperationDestination.Directory(destination),
            ConflictPolicy.AUTO_RENAME,
        ).single()

        assertTrue("copy failed: ${outcome.error}", outcome.succeeded)
        assertEquals(setOf("already here", "incoming"), destination.listFiles().orEmpty().map { it.readText() }.toSet())
    }
}
