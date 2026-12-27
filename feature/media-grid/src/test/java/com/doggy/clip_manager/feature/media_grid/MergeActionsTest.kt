package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMergeGroupRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import kotlinx.coroutines.flow.first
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
@Config(sdk = [29])
class MergeActionsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store = TestMetadataStore()
    private val identities = TestMediaIdentityRepository(store = store)
    private val groups = TestMergeGroupRepository(store)
    private val files = MergeFiles(TestFileInfoRepository(store), identities, groups)
    private val merge = MergeAction(files)
    private val dissolve = DissolveAction(files)

    private fun file(name: String, content: String? = name): FileOperationSource.Local {
        val file = folder.newFile(name)
        identities.setFingerprint(file.path, content)
        return FileOperationSource.Local(file)
    }

    private suspend fun merged() = groups.observeGroups().first().map { it.kind to it.fingerprints }

    @Test
    fun merge_isOfferedForTwoOrMoreFilesOfOneKind() = runTest {
        val clip = file("a.mp4")
        val other = file("b.mkv")
        val song = file("c.mp3")
        val note = file("d.txt")

        assertTrue(merge.appliesTo(listOf(clip, other)))
        assertTrue(merge.appliesTo(listOf(song, file("e.flac"))))
        assertFalse(merge.appliesTo(listOf(clip)))
        assertFalse(merge.appliesTo(listOf(clip, song)))
        assertFalse(merge.appliesTo(listOf(note, file("f.txt"))))
        assertFalse(merge.appliesTo(listOf(clip, FileOperationSource.Content("content://media/1", "g.mp4"))))
    }

    @Test
    fun merge_keepsTheOrderTheFilesWereSelectedIn() = runTest {
        val sources = listOf(file("b.mp4"), file("c.mp4"), file("a.mp4"))

        assertEquals(MergeResult.Merged(3), files.merge(sources))

        assertEquals(listOf(MediaKind.VIDEO to listOf("b.mp4", "c.mp4", "a.mp4")), merged())
    }

    @Test
    fun mergedFiles_areOfferedAgainOnlyInAnotherOrderOrWithMoreFiles() = runTest {
        val first = file("a.mp4")
        val second = file("b.mp4")
        val third = file("c.mp4")
        files.merge(listOf(first, second))

        assertFalse(merge.appliesTo(listOf(first, second)))
        assertTrue(merge.appliesTo(listOf(second, first)))
        assertTrue(merge.appliesTo(listOf(first, second, third)))
        files.merge(listOf(first, second, third))
        assertEquals(listOf(MediaKind.VIDEO to listOf("a.mp4", "b.mp4", "c.mp4")), merged())
    }

    @Test
    fun filesThatCannotBeReadOrHoldTheSameContent_areNotMerged() = runTest {
        val clip = file("a.mp4")

        assertEquals(MergeResult.Unreadable, files.merge(listOf(clip, file("b.mp4", content = null))))
        assertEquals(MergeResult.SameContent, files.merge(listOf(clip, file("copy of a.mp4", content = "a.mp4"))))

        assertEquals(emptyList<Any>(), merged())
    }

    @Test
    fun dissolve_isOfferedForAnyFileOfAGroupAndEndsIt() = runTest {
        val first = file("a.mp4")
        val second = file("b.mp4")
        val third = file("c.mp4")
        assertFalse(dissolve.appliesTo(listOf(first)))
        files.merge(listOf(first, second))

        assertTrue(dissolve.appliesTo(listOf(second)))
        assertTrue(dissolve.appliesTo(listOf(third, first)))
        assertFalse(dissolve.appliesTo(listOf(third)))
        files.dissolve(listOf(second))

        assertEquals(emptyList<Any>(), merged())
    }

    @Test
    fun groupWithOneFileLeft_isNotOfferedForDissolving() = runTest {
        val first = file("a.mp4")
        val second = file("b.mp4")
        files.merge(listOf(first, second))
        second.file.delete()

        assertFalse(dissolve.appliesTo(listOf(first)))
    }
}
