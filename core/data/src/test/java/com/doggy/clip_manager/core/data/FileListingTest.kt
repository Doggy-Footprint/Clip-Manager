package com.doggy.clip_manager.core.data

import com.doggy.clip_manager.core.model.ChildCount
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileListingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun isVideo_recognizesVideoExtensionsCaseInsensitively() {
        val names = listOf(
            "a.ts", "a.m2ts", "a.mts", "a.mp4", "a.mkv", "a.avi",
            "a.mov", "a.webm", "a.flv", "a.wmv", "a.3gp", "A.TS"
        )

        val results = names.map { FileListing.isVideo(it) }

        assertEquals(List(names.size) { true }, results)
    }

    @Test
    fun isVideo_rejectsNonVideoNames() {
        val names = listOf("a.txt", "a.jpg", "ts", "a.ts.bak", "")

        val results = names.map { FileListing.isVideo(it) }

        assertEquals(List(names.size) { false }, results)
    }

    @Test
    fun list_ordersDirectoriesFirstThenCaseInsensitiveName() {
        val dir = tempFolder.newFolder("root")
        File(dir, "b.ts").createNewFile()
        File(dir, "a.txt").createNewFile()
        File(dir, "Z").mkdir()
        File(dir, "a").mkdir()

        val entries = FileListing.arrange(FileListing.list(dir), ListingOptions())

        assertEquals(listOf("a", "Z", "a.txt", "b.ts"), entries.map { it.file.name })
        assertEquals(listOf(true, true, false, false), entries.map { it.isDirectory })
        assertEquals(listOf(false, false, false, true), entries.map { it.isVideo })
    }

    @Test
    fun list_carriesSizeModifiedTimeAndChildCounts() {
        val dir = tempFolder.newFolder("details")
        val modified = 1_700_000_000_000L
        val clip = File(dir, "clip.mp4").apply { writeBytes(ByteArray(1234)) }
        clip.setLastModified(modified)
        val folder = File(dir, "folder").apply { mkdir() }
        File(folder, "one.txt").createNewFile()
        File(folder, "two").mkdir()
        File(folder, ".nomedia").createNewFile()
        File(dir, "empty").mkdir()

        val entries = FileListing.list(dir).associateBy { it.file.name }

        assertEquals(1234L, entries.getValue("clip.mp4").sizeBytes)
        assertEquals(modified, entries.getValue("clip.mp4").modifiedMillis)
        assertEquals(null, entries.getValue("clip.mp4").children)
        assertEquals(ChildCount(visible = 2, hidden = 1), entries.getValue("folder").children)
        assertEquals(ChildCount(visible = 0, hidden = 0), entries.getValue("empty").children)
    }

    @Test
    fun list_hidesDotEntriesUnlessShowHidden() {
        val dir = tempFolder.newFolder("withHidden")
        File(dir, ".nomedia").createNewFile()
        File(dir, ".hidden").mkdir()
        File(dir, "visible.mp4").createNewFile()
        val listed = FileListing.list(dir)

        val byDefault = FileListing.arrange(listed, ListingOptions())
        val withHidden = FileListing.arrange(listed, ListingOptions(showHidden = true))

        assertEquals(listOf("visible.mp4"), byDefault.map { it.file.name })
        assertEquals(listOf(".hidden", ".nomedia", "visible.mp4"), withHidden.map { it.file.name })
    }

    @Test
    fun list_neverShowsTheTrashFolderEvenWithHiddenEntriesShown() {
        val storage = tempFolder.newFolder("storage")
        File(storage, ".clip_trash").mkdir()
        File(storage, ".hidden").mkdir()
        File(storage, "visible.mp4").createNewFile()

        val withHidden = FileListing.arrange(FileListing.list(storage), ListingOptions(showHidden = true))
        val parentCount = FileListing.list(tempFolder.root).single { it.file == storage }.children

        assertEquals(listOf(".hidden", "visible.mp4"), withHidden.map { it.file.name })
        assertEquals(ChildCount(visible = 1, hidden = 1), parentCount)
    }

    @Test
    fun list_nonexistentPathReturnsEmptyListWithoutThrowing() {
        val nonexistent = File(tempFolder.root, "does-not-exist")

        val entries = FileListing.list(nonexistent)

        assertTrue(entries.isEmpty())
    }

    @Test
    fun list_regularFileReturnsEmptyListWithoutThrowing() {
        val file = tempFolder.newFile("regular.txt")

        val entries = FileListing.list(file)

        assertTrue(entries.isEmpty())
    }

    @Test
    fun list_unreadableDirectoryReturnsEmptyListWithoutThrowing() {
        val dir = tempFolder.newFolder("unreadable")
        File(dir, "child.txt").createNewFile()
        val madeUnreadable = dir.setReadable(false, false)
        try {
            Assume.assumeTrue(madeUnreadable)
            Assume.assumeTrue(dir.listFiles() == null)

            val entries = FileListing.list(dir)

            assertTrue(entries.isEmpty())
        } finally {
            dir.setReadable(true, false)
        }
    }
}
