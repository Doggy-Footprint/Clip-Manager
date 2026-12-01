package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.operation.suggestZipName
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.StorageVolume
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipBaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun entry(file: File) = FileEntry(file, isDirectory = file.isDirectory, isVideo = false)

    private fun BrowserUiState.Success.suggestion(vararg names: String): String {
        val sources = names.map { FileOperationSource.Local(File(currentDir, it)) }
        return suggestZipName(zipBase(sources, entries, "내장 저장소"), currentDir)
    }

    private fun listing(dir: File, root: File, volumes: List<StorageVolume> = emptyList()) =
        BrowserUiState.Success(dir, root, dir.listFiles().orEmpty().sortedBy { it.name }.map(::entry), volumes = volumes)

    @Test
    fun prefill_namesOneItemByItsStemAndSeveralByTheVisibleLocation() {
        val root = tempFolder.newFolder("0")
        listOf("bundle.zip", "clip.mp4", "taken.mp4", "taken.zip", "taken (2).zip").forEach { File(root, it).writeText("x") }
        File(root, "my.trip").mkdir()
        val trip = File(root, "trip").apply { mkdir() }
        listOf("a.mp4", "b.mp4").forEach { File(trip, it).writeText("x") }
        val card = StorageVolume("SD 카드", tempFolder.newFolder("1A2B-3C4D"))
        listOf("a.mp4", "b.mp4").forEach { File(card.root, it).writeText("x") }
        val blank = StorageVolume(" ", tempFolder.newFolder("blank"))
        listOf("a.mp4", "b.mp4").forEach { File(blank.root, it).writeText("x") }

        val atRoot = listing(root, root)
        val prefills = mapOf(
            "archive file" to atRoot.suggestion("bundle.zip"),
            "plain file" to atRoot.suggestion("clip.mp4"),
            "folder with a dot" to atRoot.suggestion("my.trip"),
            "taken names" to atRoot.suggestion("taken.mp4"),
            "several at the root" to atRoot.suggestion("clip.mp4", "my.trip"),
            "several in a folder" to listing(trip, root).suggestion("a.mp4", "b.mp4"),
            "several on an SD card" to listing(card.root, root, listOf(card)).suggestion("a.mp4", "b.mp4"),
            "several on an unnamed card" to listing(blank.root, root, listOf(blank)).suggestion("a.mp4", "b.mp4"),
        )

        assertEquals(
            mapOf(
                "archive file" to "bundle (2).zip",
                "plain file" to "clip.zip",
                "folder with a dot" to "my.trip.zip",
                "taken names" to "taken (3).zip",
                "several at the root" to "내장 저장소.zip",
                "several in a folder" to "trip.zip",
                "several on an SD card" to "SD 카드.zip",
                "several on an unnamed card" to "archive.zip",
            ),
            prefills,
        )
    }
}
