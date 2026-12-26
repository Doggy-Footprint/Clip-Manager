package com.doggy.clip_manager.feature.fileinfo

import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SelectionActionsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val tags = TagSelectionAction()
    private val actors = ActorSelectionAction()
    private val favorite = FavoriteSelectionAction()

    private fun local(name: String) = FileOperationSource.Local(folder.newFile(name))

    private suspend fun offered(vararg sources: FileOperationSource): List<SelectionAction> =
        listOf(tags, actors, favorite).filter { it.appliesTo(sources.toList()) }

    @Test
    fun video_isOfferedEveryAction() = runTest {
        assertEquals(listOf(tags, actors, favorite), offered(local("a.mp4"), local("a.txt")))
    }

    @Test
    fun imageOrAudio_isOfferedNoActors() = runTest {
        assertEquals(listOf(tags, favorite), offered(local("a.jpg"), local("a.mp3")))
    }

    @Test
    fun folder_isOfferedEveryAction() = runTest {
        assertEquals(listOf(tags, actors, favorite), offered(FileOperationSource.Local(folder.newFolder("album"))))
    }

    @Test
    fun documentsAndFilesWithoutAPath_areOfferedNothing() = runTest {
        val withoutPath = FileOperationSource.Content("content://media/1", "a.mp4")
        val archived = FileOperationSource.Archived(folder.newFile("a.zip"), "a.mp4")

        assertEquals(emptyList<SelectionAction>(), offered(local("a.pdf"), withoutPath, archived))
    }
}
