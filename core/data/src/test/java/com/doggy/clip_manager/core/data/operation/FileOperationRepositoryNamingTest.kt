package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import kotlinx.coroutines.test.runTest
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
class FileOperationRepositoryNamingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository = FileOperationRepository(context, ArchiveRepository())

    private class RecordingIdentity : MediaIdentityRepository {
        val moves = mutableListOf<Pair<String, String>>()
        override suspend fun resolve(path: String): String? = null
        override suspend fun onMoved(from: String, to: String) {
            moves += from to to
        }
    }

    private fun fileKey(file: File): Any? = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java).fileKey()

    @Test
    fun rename_file_movesItInPlaceKeepingTheSameInode() = runTest {
        val dir = tempFolder.newFolder("rename-file")
        val source = File(dir, "old.mp4").apply { writeText("payload") }
        val keyBefore = fileKey(source)

        val result = repository.rename(source, "new.mp4")

        val renamed = File(dir, "new.mp4")
        assertEquals(NameChange.Done(renamed), result)
        assertFalse(source.exists())
        assertEquals("payload", renamed.readText())
        assertEquals(keyBefore, fileKey(renamed))
    }

    @Test
    fun rename_folder_keepsItsContents() = runTest {
        val dir = tempFolder.newFolder("rename-folder")
        val folder = File(dir, "before").apply { mkdir() }
        File(folder, "inside.txt").writeText("kept")

        val result = repository.rename(folder, "after")

        assertEquals(NameChange.Done(File(dir, "after")), result)
        assertEquals("kept", File(dir, "after/inside.txt").readText())
    }

    @Test
    fun rename_trimsSurroundingWhitespace() = runTest {
        val dir = tempFolder.newFolder("rename-trim")
        val source = File(dir, "a.txt").apply { createNewFile() }

        assertEquals(NameChange.Done(File(dir, "b.txt")), repository.rename(source, "  b.txt  "))
    }

    @Test
    fun rename_toAnExistingName_isRefusedAndTouchesNeither() = runTest {
        val dir = tempFolder.newFolder("rename-conflict")
        val source = File(dir, "a.txt").apply { writeText("a") }
        val other = File(dir, "b.txt").apply { writeText("b") }

        val result = repository.rename(source, "b.txt")

        assertEquals(NameChange.AlreadyExists, result)
        assertEquals("a", source.readText())
        assertEquals("b", other.readText())
    }

    @Test
    fun rename_toTheSameName_isANoOp() = runTest {
        val dir = tempFolder.newFolder("rename-same")
        val source = File(dir, "a.txt").apply { writeText("a") }

        assertEquals(NameChange.Done(source), repository.rename(source, "a.txt"))
        assertEquals("a", source.readText())
    }

    @Test
    fun rename_changingOnlyCase_isAllowed() = runTest {
        val dir = tempFolder.newFolder("rename-case")
        val source = File(dir, "clip.mp4").apply { writeText("a") }

        val result = repository.rename(source, "Clip.mp4")

        assertEquals(NameChange.Done(File(dir, "Clip.mp4")), result)
        assertEquals(listOf("Clip.mp4"), dir.list()?.toList())
    }

    @Test
    fun createFolder_refusesExactlyThePublishedSymbols() = runTest {
        val dir = tempFolder.newFolder("published-symbols")
        val symbols = (' '..'~').filterNot { it.isLetterOrDigit() }

        val refused = symbols.filter { repository.createFolder(dir, "a${it}b") == NameChange.InvalidName(InvalidNameReason.ILLEGAL_CHARACTER) }

        assertEquals(REFUSED_NAME_SYMBOLS.toSet(), refused.toSet())
    }

    @Test
    fun rename_withAnInvalidName_reportsTheReasonAndKeepsTheFile() = runTest {
        val dir = tempFolder.newFolder("rename-invalid")
        val source = File(dir, "a.txt").apply { writeText("a") }
        val cases = mapOf(
            "" to InvalidNameReason.EMPTY,
            "   " to InvalidNameReason.EMPTY,
            "." to InvalidNameReason.RESERVED,
            ".." to InvalidNameReason.RESERVED,
            "a/b" to InvalidNameReason.ILLEGAL_CHARACTER,
            "a\u0000b" to InvalidNameReason.ILLEGAL_CHARACTER,
            "what?.txt" to InvalidNameReason.ILLEGAL_CHARACTER,
            "a:b" to InvalidNameReason.ILLEGAL_CHARACTER,
            "a*b" to InvalidNameReason.ILLEGAL_CHARACTER,
            "a\"b" to InvalidNameReason.ILLEGAL_CHARACTER,
            "a<b" to InvalidNameReason.ILLEGAL_CHARACTER,
            "a>b" to InvalidNameReason.ILLEGAL_CHARACTER,
            "a|b" to InvalidNameReason.ILLEGAL_CHARACTER,
            "a\\b" to InvalidNameReason.ILLEGAL_CHARACTER,
            "x".repeat(256) to InvalidNameReason.TOO_LONG,
            "가".repeat(86) to InvalidNameReason.TOO_LONG,
        )

        val results = cases.keys.associateWith { repository.rename(source, it) }

        assertEquals(cases.mapValues { NameChange.InvalidName(it.value) }, results)
        assertTrue(source.exists())
    }

    @Test
    fun rename_atTheLengthLimit_isAccepted() = runTest {
        val dir = tempFolder.newFolder("rename-limit")
        val source = File(dir, "a.txt").apply { createNewFile() }
        val longest = "가".repeat(85)

        assertEquals(NameChange.Done(File(dir, longest)), repository.rename(source, longest))
    }

    @Test
    fun rename_file_movesItsMediaIdentity() = runTest {
        val identities = RecordingIdentity()
        val tracked = FileOperationRepository(context, ArchiveRepository(), identities)
        val dir = tempFolder.newFolder("rename-identity")
        val source = File(dir, "old.mp4").apply { writeText("v") }

        tracked.rename(source, "new.mp4")

        assertEquals(listOf(source.path to File(dir, "new.mp4").path), identities.moves)
    }

    @Test
    fun renameExactly_keepsTheSpacesAroundTheName() = runTest {
        val dir = tempFolder.newFolder("exact-spaces")
        val source = File(dir, "file_001.txt").apply { writeText("a") }

        val result = repository.renameExactly(source, " a.txt ")

        assertEquals(NameChange.Done(File(dir, " a.txt ")), result)
        assertEquals(listOf(" a.txt "), dir.list()?.toList())
        assertEquals("a", File(dir, " a.txt ").readText())
    }

    @Test
    fun renameExactly_isRefusedOnlyWhenThatVeryNameIsTaken() = runTest {
        val dir = tempFolder.newFolder("exact-taken")
        File(dir, "a.txt").writeText("trimmed neighbour")
        val first = File(dir, "file_001.txt").apply { writeText("first") }
        val second = File(dir, "file_002.txt").apply { writeText("second") }

        assertEquals(NameChange.Done(File(dir, " a.txt")), repository.renameExactly(first, " a.txt"))
        assertEquals(NameChange.AlreadyExists, repository.renameExactly(second, " a.txt"))

        assertEquals(
            mapOf("a.txt" to "trimmed neighbour", " a.txt" to "first", "file_002.txt" to "second"),
            dir.listFiles().orEmpty().associate { it.name to it.readText() },
        )
    }

    @Test
    fun renameExactly_changingOnlyCase_isAllowed() = runTest {
        val dir = tempFolder.newFolder("exact-case")
        val source = File(dir, " clip.mp4").apply { writeText("a") }

        assertEquals(NameChange.Done(File(dir, " Clip.mp4")), repository.renameExactly(source, " Clip.mp4"))
        assertEquals(listOf(" Clip.mp4"), dir.list()?.toList())
    }

    @Test
    fun renameExactly_toANameThatCouldLeaveTheFolder_isRefusedAndKeepsTheFile() = runTest {
        val dir = tempFolder.newFolder("exact-invalid")
        val source = File(dir, "a.txt").apply { writeText("a") }
        val cases = mapOf(
            "" to InvalidNameReason.EMPTY,
            "." to InvalidNameReason.RESERVED,
            ".." to InvalidNameReason.RESERVED,
            "../a.txt" to InvalidNameReason.ILLEGAL_CHARACTER,
            "/a.txt" to InvalidNameReason.ILLEGAL_CHARACTER,
            "a\u0000b" to InvalidNameReason.ILLEGAL_CHARACTER,
        )

        val results = cases.keys.associateWith { repository.renameExactly(source, it) }

        assertEquals(cases.mapValues { NameChange.InvalidName(it.value) }, results)
        assertEquals(listOf("a.txt"), dir.list()?.toList())
    }

    @Test
    fun renameExactly_movesItsMediaIdentity() = runTest {
        val identities = RecordingIdentity()
        val tracked = FileOperationRepository(context, ArchiveRepository(), identities)
        val dir = tempFolder.newFolder("exact-identity")
        val source = File(dir, "file_001.txt").apply { writeText("v") }

        tracked.renameExactly(source, " a.txt")

        assertEquals(listOf(source.path to File(dir, " a.txt").path), identities.moves)
    }

    @Test
    fun createFolder_makesAnEmptyFolderInTheParent() = runTest {
        val dir = tempFolder.newFolder("create")

        val result = repository.createFolder(dir, " Trips ")

        assertEquals(NameChange.Done(File(dir, "Trips")), result)
        assertTrue(File(dir, "Trips").isDirectory)
        assertEquals(0, File(dir, "Trips").list()?.size)
    }

    @Test
    fun createFolder_overAnExistingFileOrFolder_isRefused() = runTest {
        val dir = tempFolder.newFolder("create-taken")
        File(dir, "taken.txt").writeText("keep")
        File(dir, "folder").mkdir()

        assertEquals(NameChange.AlreadyExists, repository.createFolder(dir, "taken.txt"))
        assertEquals(NameChange.AlreadyExists, repository.createFolder(dir, "folder"))
        assertEquals("keep", File(dir, "taken.txt").readText())
    }

    @Test
    fun createFolder_withAnInvalidName_reportsTheReasonAndCreatesNothing() = runTest {
        val dir = tempFolder.newFolder("create-invalid")

        assertEquals(NameChange.InvalidName(InvalidNameReason.EMPTY), repository.createFolder(dir, " "))
        assertEquals(NameChange.InvalidName(InvalidNameReason.RESERVED), repository.createFolder(dir, ".."))
        assertEquals(NameChange.InvalidName(InvalidNameReason.ILLEGAL_CHARACTER), repository.createFolder(dir, "a/b"))
        assertEquals(NameChange.InvalidName(InvalidNameReason.ILLEGAL_CHARACTER), repository.createFolder(dir, "a:b"))
        assertEquals(NameChange.InvalidName(InvalidNameReason.ILLEGAL_CHARACTER), repository.claimZipName(dir, "what?"))
        assertEquals(NameChange.InvalidName(InvalidNameReason.TOO_LONG), repository.createFolder(dir, "y".repeat(300)))
        assertEquals(0, dir.list()?.size)
    }
}
