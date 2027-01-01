package com.doggy.clip_manager.core.data.operation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipNamingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun suggestionFor(name: String, isDirectory: Boolean, dir: File): String = suggestZipName(zipBaseOf(name, isDirectory), dir)

    @Test
    fun suggestion_usesTheStemAndSkipsNamesAlreadyTaken() {
        val dir = tempFolder.newFolder("names")
        listOf("bundle.zip", "backup.tar.gz", "clip.mp4", "taken.mp4", "taken.zip", "taken (2).zip", ".nomedia").forEach { File(dir, it).writeText("x") }
        File(dir, "my.trip").mkdir()

        val suggestions = mapOf(
            "bundle.zip" to suggestionFor("bundle.zip", isDirectory = false, dir),
            "backup.tar.gz" to suggestionFor("backup.tar.gz", isDirectory = false, dir),
            "clip.mp4" to suggestionFor("clip.mp4", isDirectory = false, dir),
            "taken.mp4" to suggestionFor("taken.mp4", isDirectory = false, dir),
            ".nomedia" to suggestionFor(".nomedia", isDirectory = false, dir),
            "my.trip/" to suggestionFor("my.trip", isDirectory = true, dir),
            "내장 저장소" to suggestZipName("내장 저장소", dir),
            "blank label" to suggestZipName(" ", dir),
            "label with a slash" to suggestZipName("USB/SD", dir),
        )

        assertEquals(
            mapOf(
                "bundle.zip" to "bundle (2).zip",
                "backup.tar.gz" to "backup.zip",
                "clip.mp4" to "clip.zip",
                "taken.mp4" to "taken (3).zip",
                ".nomedia" to ".nomedia.zip",
                "my.trip/" to "my.trip.zip",
                "내장 저장소" to "내장 저장소.zip",
                "blank label" to "archive.zip",
                "label with a slash" to "archive.zip",
            ),
            suggestions,
        )
    }

    @Test
    fun zipFileName_addsTheSuffixOnlyWhenMissingAndLeavesNoStemEmpty() {
        val names = listOf(" trip ", "trip.ZIP", "trip.zip.zip", "", "  ", ".zip", " .ZIP ").associateWith(::zipFileName)

        assertEquals(
            mapOf(" trip " to "trip.zip", "trip.ZIP" to "trip.ZIP", "trip.zip.zip" to "trip.zip.zip", "" to "", "  " to "", ".zip" to "", " .ZIP " to ""),
            names,
        )
    }

    @Test
    fun nextFreeName_numbersFilesBeforeTheExtensionAndFoldersAtTheEnd() {
        val taken = setOf("a.mp4", "a (2).mp4", "my.trip")

        assertEquals("a (3).mp4", nextFreeName("a.mp4", taken))
        assertEquals("my.trip (2)", nextFreeName("my.trip", taken, folder = true))
        assertEquals("b.mp4", nextFreeName("b.mp4", taken))
    }

    @Test
    fun nextFreeName_ofANameNearTheLimit_dropsTheEndOfTheBaseToMakeRoomForTheNumber() {
        val korean = "가".repeat(83) + ".mp4"
        val emoji = "\uD83D\uDE00".repeat(62) + ".mp4"
        val noExtension = "가".repeat(85)
        val longEnding = "a." + "b".repeat(253)
        val names = listOf(korean, emoji, noExtension, longEnding)

        val free = names.map { nextFreeName(it, setOf(it)) }

        assertEquals(
            listOf("가".repeat(82) + " (2).mp4", "\uD83D\uDE00".repeat(61) + " (2).mp4", "가".repeat(83) + " (2)", "a." + "b".repeat(249) + " (2)"),
            free,
        )
        assertTrue("sizes=${free.map { it.toByteArray().size }}", free.all { it.toByteArray().size <= 255 })
    }
}
