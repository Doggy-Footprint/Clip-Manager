package com.doggy.clip_manager.feature.videoplayer.export

import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ExportActionsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val gif = SaveGifAction()
    private val mp3 = SaveMp3Action()

    private fun local(name: String) = FileOperationSource.Local(temp.newFile(name))

    private fun folderWith(name: String, vararg files: String) = FileOperationSource.Local(
        temp.newFolder(name).also { folder ->
            files.forEach { path ->
                val file = File(folder, path)
                file.parentFile?.mkdirs()
                file.writeText("")
            }
        },
    )

    private suspend fun offered(vararg sources: FileOperationSource): List<SelectionAction> =
        listOf(gif, mp3).filter { it.appliesTo(sources.toList()) }

    @Test
    fun videos_areOfferedAsGifAndMp3() = runTest {
        assertEquals(listOf(gif, mp3), offered(local("a.mp4"), local("b.mkv")))
    }

    @Test
    fun aFolderThatHoldsWavOrMp4Files_isOfferedAsMp3Only() = runTest {
        assertEquals(listOf(mp3), offered(folderWith("songs", "a.wav"), folderWith("talks", "b.MP4"), local("c.mp4")))
    }

    @Test
    fun aFolderWithNothingToConvert_isOfferedNothing() = runTest {
        assertEquals(emptyList<SelectionAction>(), offered(folderWith("nested", "inner/a.wav", "b.mp3")))
        assertEquals(emptyList<SelectionAction>(), offered(folderWith("empty"), local("a.mp4")))
    }

    @Test
    fun otherFilesAndFilesWithoutAPath_areOfferedNothing() = runTest {
        assertEquals(emptyList<SelectionAction>(), offered(local("a.mp4"), local("b.jpg")))
        assertEquals(emptyList<SelectionAction>(), offered(FileOperationSource.Content("content://media/1", "a.mp4")))
        assertEquals(emptyList<SelectionAction>(), offered(FileOperationSource.Archived(temp.newFile("a.zip"), "a.mp4")))
    }
}
