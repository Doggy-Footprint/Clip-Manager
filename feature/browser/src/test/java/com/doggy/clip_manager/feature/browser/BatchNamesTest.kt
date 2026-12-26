package com.doggy.clip_manager.feature.browser

import java.io.File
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
class BatchNamesTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var root: File

    @Before
    fun createRoot() {
        root = tempFolder.newFolder("0")
    }

    private fun files(vararg names: String): List<File> = names.map { File(root, it).apply { writeText(it) } }

    private fun preview(form: RenameForm, files: List<File>): RenamePreview = runBlocking { RenameHarness(root).repository().preview(form, files) }

    private fun formOf(mode: RenameMode, text: String) = RenameForm(mode).withText(text)

    private fun RenamePreview.newNames(): List<String> = names.map { it.name }

    private fun RenamePreview.problems(): List<Int?> = rows.map { it.problem }

    @Test
    fun number_countsInTheGivenOrderAndKeepsEachExtension() {
        val preview = preview(RenameForm(), files("b.mp4", "a.JPG", "book.tar.gz", "README"))

        assertEquals(listOf("file_001.mp4", "file_002.JPG", "file_003.tar.gz", "file_004"), preview.newNames())
        assertTrue(preview.applicable)
    }

    @Test
    fun number_startsAtTheChosenNumberAndWidensWhenItNeedsMoreDigits() {
        assertEquals(listOf("trip_0999.jpg", "trip_1000.jpg"), preview(RenameForm(firstNumber = "999").withText("trip"), files("a.jpg", "b.jpg")).newNames())
    }

    @Test
    fun number_withoutAName_isTheNumberAlone() {
        assertEquals(listOf("001.jpg"), preview(RenameForm().withText(""), files("a.jpg")).newNames())
    }

    @Test
    fun prefixAndSuffix_goAroundTheNameBeforeTheExtension() {
        val files = files("a.mp4", ".hidden")
        File(root, "2025.12").mkdir()
        val withFolder = files + File(root, "2025.12")

        assertEquals(listOf("new-a.mp4", "new-.hidden", "new-2025.12"), preview(formOf(RenameMode.PREFIX, "new-"), withFolder).newNames())
        assertEquals(listOf("a-old.mp4", ".hidden-old", "2025.12-old"), preview(formOf(RenameMode.SUFFIX, "-old"), withFolder).newNames())
    }

    @Test
    fun cut_removesTheTextOnlyWhereTheNameStartsOrEndsWithIt() {
        val files = files("IMG_1_IMG_.jpg", "photo.jpg")

        assertEquals(listOf("1_IMG_.jpg", "photo.jpg"), preview(formOf(RenameMode.CUT_START, "IMG_"), files).newNames())
        assertEquals(listOf("IMG_1_.jpg", "photo.jpg"), preview(formOf(RenameMode.CUT_END, "IMG_"), files).newNames())
        assertEquals(1, preview(formOf(RenameMode.CUT_START, "IMG_"), files).changing)
    }

    @Test
    fun preview_whereNothingChanges_cannotBeApplied() {
        assertFalse(preview(formOf(RenameMode.PREFIX, ""), files("a.mp4", "b.mp4")).applicable)
    }

    @Test
    fun preview_ofANameThatWouldBeEmpty_isRefused() {
        val preview = preview(formOf(RenameMode.CUT_START, "IMG_"), files("IMG_.jpg", "IMG_2.jpg"))

        assertEquals(listOf(R.string.feature_browser_batch_empty, null), preview.problems())
        assertFalse(preview.applicable)
    }

    @Test
    fun preview_ofAnInvalidOrTooLongName_isRefused() {
        val files = files("a.mp4")

        assertFalse(preview(formOf(RenameMode.PREFIX, "x/"), files).applicable)
        assertFalse(preview(formOf(RenameMode.PREFIX, "가".repeat(100)), files).applicable)
        assertTrue(preview(formOf(RenameMode.PREFIX, "가".repeat(80)), files).applicable)
    }

    @Test
    fun preview_ofTwoFilesWithTheSameResult_refusesBoth() {
        val preview = preview(formOf(RenameMode.CUT_START, "x"), files("xa.mp4", "a.mp4", "b.mp4"))

        assertEquals(listOf(R.string.feature_browser_batch_repeated, R.string.feature_browser_batch_repeated, null), preview.problems())
        assertFalse(preview.applicable)
    }

    @Test
    fun preview_ofANameThatAFileOutsideTheSelectionHas_isRefused() {
        val selected = files("a.mp4", "b.mp4")
        files("file_002.mp4")

        val preview = preview(RenameForm(), selected)

        assertEquals(2, preview.rows.size)
        assertEquals(listOf(false, true), preview.problems().map { it != null })
        assertFalse(preview.applicable)
    }

    @Test
    fun preview_ofANameThatAnotherSelectedFileGivesUp_isAccepted() {
        val preview = preview(RenameForm(), files("file_002.mp4", "file_001.mp4"))

        assertEquals(listOf("file_001.mp4", "file_002.mp4"), preview.newNames())
        assertTrue(preview.applicable)
    }

    @Test
    fun preview_ofTheSameNameInTwoFolders_isAccepted() {
        val other = File(root, "other").apply { mkdir() }
        val files = files("a.mp4") + File(other, "a.mp4").apply { writeText("a") }

        assertTrue(preview(formOf(RenameMode.PREFIX, "x"), files).applicable)
    }
}
