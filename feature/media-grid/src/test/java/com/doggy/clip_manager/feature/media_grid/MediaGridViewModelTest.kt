package com.doggy.clip_manager.feature.media_grid

import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MediaGridViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun entry(uri: String, displayName: String, kind: MediaKind) = MediaEntry(
        uri = uri,
        filePath = "/storage/emulated/0/$displayName",
        displayName = displayName,
        kind = kind,
        bucketName = null,
        dateModifiedSeconds = 0L,
        durationMs = null,
    )

    private val videoEntries = listOf(
        entry(uri = "v1", displayName = "clip1.mp4", kind = MediaKind.VIDEO),
        entry(uri = "v2", displayName = "clip2.mp4", kind = MediaKind.VIDEO),
    )
    private val audioEntries = listOf(
        entry(uri = "a1", displayName = "song1.mp3", kind = MediaKind.AUDIO),
    )

    private class FakeMediaRepository(
        private val responsesByKind: Map<MediaKind, List<MediaEntry>>,
    ) : MediaRepository {
        val queries = mutableListOf<MediaQuery>()

        override suspend fun query(query: MediaQuery): List<MediaEntry> {
            queries += query
            return query.kinds.flatMap { responsesByKind[it].orEmpty() }
        }
    }

    @Test
    fun uiState_holdsTheRepositoryListForThatKind() = runTest {
        val repository = FakeMediaRepository(mapOf(MediaKind.VIDEO to videoEntries, MediaKind.AUDIO to audioEntries))
        val viewModel = MediaGridViewModel(repository, SavedStateHandle())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState(MediaKind.VIDEO).collect() }

        val state = viewModel.uiState(MediaKind.VIDEO).value as MediaGridUiState.Success
        assertEquals(videoEntries, state.entries)
        assertEquals(setOf(MediaKind.VIDEO), repository.queries.last().kinds)
    }

    @Test
    fun eachKind_keepsItsOwnList() = runTest {
        val repository = FakeMediaRepository(mapOf(MediaKind.VIDEO to videoEntries, MediaKind.AUDIO to audioEntries))
        val viewModel = MediaGridViewModel(repository, SavedStateHandle())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState(MediaKind.VIDEO).collect() }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState(MediaKind.AUDIO).collect() }

        assertEquals(videoEntries, (viewModel.uiState(MediaKind.VIDEO).value as MediaGridUiState.Success).entries)
        assertEquals(audioEntries, (viewModel.uiState(MediaKind.AUDIO).value as MediaGridUiState.Success).entries)
        assertEquals(MediaGridUiState.Loading, viewModel.uiState(MediaKind.IMAGE).value)
    }

    @Test
    fun reload_reQueriesAndPicksUpChangedRepositoryResult() = runTest {
        val repository = MutableMediaRepository(videoEntries)
        val viewModel = MediaGridViewModel(repository, SavedStateHandle())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState(MediaKind.VIDEO).collect() }
        assertEquals(videoEntries, (viewModel.uiState(MediaKind.VIDEO).value as MediaGridUiState.Success).entries)

        val updated = videoEntries + entry(uri = "v3", displayName = "clip3.mp4", kind = MediaKind.VIDEO)
        repository.entries = updated
        viewModel.reload()

        assertEquals(updated, (viewModel.uiState(MediaKind.VIDEO).value as MediaGridUiState.Success).entries)
    }

    private class MutableMediaRepository(var entries: List<MediaEntry>) : MediaRepository {
        override suspend fun query(query: MediaQuery): List<MediaEntry> = entries
    }
}
