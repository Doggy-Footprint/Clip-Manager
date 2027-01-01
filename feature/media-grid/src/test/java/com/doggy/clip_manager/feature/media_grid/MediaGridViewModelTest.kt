package com.doggy.clip_manager.feature.media_grid

import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class MediaGridViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val beach = mediaEntry("beach.mp4", modifiedSeconds = 7, sizeBytes = 30)
    private val city = mediaEntry("city.mp4", modifiedSeconds = 8, sizeBytes = 20)
    private val dawn = mediaEntry("dawn.mp4", modifiedSeconds = 9, sizeBytes = 10)
    private val song = mediaEntry("song.mp3", MediaKind.AUDIO)

    private fun watchable(name: String) = mediaEntry(name, lengthMs = 100_000)

    private suspend fun MediaGridViewModel.shown(
        kind: MediaKind = MediaKind.VIDEO,
        until: (MediaGridUiState.Success) -> Boolean = { true },
    ): MediaGridUiState.Success = uiState(kind).filterIsInstance<MediaGridUiState.Success>().first(until)

    private suspend fun GridBackend.awaitReconciled(times: Int): List<Collection<FileStamp>> = withContext(Dispatchers.Default) {
        withTimeout(5_000) { while (fileInfo.reconciled.size < times) delay(5) }
        fileInfo.reconciled.toList()
    }

    private fun MediaGridUiState.Success.names() = cards.map { it.name }

    @Test
    fun eachTab_listsTheFilesOfItsOwnKind() = runTest {
        val viewModel = GridBackend(beach, city, song).viewModel()

        assertEquals(listOf("beach.mp4", "city.mp4"), viewModel.shown(MediaKind.VIDEO).names())
        assertEquals(listOf("song.mp3"), viewModel.shown(MediaKind.AUDIO).names())
        assertEquals(MediaGridUiState.Loading, viewModel.uiState(MediaKind.IMAGE).value)
    }

    @Test
    fun reload_picksUpWhatChanged() = runTest {
        var files = listOf(beach)
        val viewModel = GridBackend { kind -> files.filter { it.kind == kind } }.viewModel()
        assertEquals(listOf("beach.mp4"), viewModel.shown().names())

        files = listOf(beach, city)
        viewModel.reload()

        assertEquals(listOf("beach.mp4", "city.mp4"), viewModel.shown { it.cards.size == 2 }.names())
    }

    @Test
    fun search_staysWithItsTabAndComesBackAfterTheProcessWasKilled() = runTest {
        val backend = GridBackend(beach, city, song)
        val savedState = SavedStateHandle()
        val viewModel = backend.viewModel(savedState)

        viewModel.changeFilter(MediaKind.VIDEO) { it.copy(search = "city") }

        assertEquals(listOf("city.mp4"), viewModel.shown { it.query.filter.search == "city" }.names())
        assertEquals(listOf("song.mp3"), viewModel.shown(MediaKind.AUDIO).names())
        assertEquals(GridFilter(), viewModel.filter(MediaKind.AUDIO).value)
        val restored = backend.viewModel(SavedStateHandle(savedState.keys().associateWith { savedState.get<Any?>(it) }))
        assertEquals("city", restored.filter(MediaKind.VIDEO).value.search)
        assertEquals(listOf("city.mp4"), restored.shown().names())
    }

    @Test
    fun videosStartByVotes_andAChosenSortIsKeptForItsTabOnly() = runTest {
        val backend = GridBackend(beach, city, dawn, song)
        backend.fileInfo.vote(listOf(backend.identified(dawn)), VoteSide.LIKE, VoteStep.PLUS_TEN)
        val viewModel = backend.viewModel()
        assertEquals(listOf("dawn.mp4", "beach.mp4", "city.mp4"), viewModel.shown().names())

        viewModel.chooseSort(MediaKind.VIDEO, GridSort.SIZE)
        val bySize = viewModel.shown { it.query.sort.key == GridSort.SIZE }
        viewModel.chooseSort(MediaKind.VIDEO, GridSort.SIZE)

        assertEquals(listOf("beach.mp4", "city.mp4", "dawn.mp4"), bySize.names())
        val later = backend.viewModel()
        assertEquals(listOf("dawn.mp4", "city.mp4", "beach.mp4"), later.shown().names())
        assertEquals(SortOrder(GridSort.NAME), later.shown(MediaKind.AUDIO).query.sort)
    }

    @Test
    fun lastPlayedOrder_followsEachPlayback_andKeepsUnplayedVideosAtTheEnd() = runTest {
        val backend = GridBackend(watchable("a.mp4"), watchable("b.mp4"), watchable("c.mp4"), mediaEntry("unknown length.mp4"))
        backend.played(watchable("b.mp4"), positionMs = 30_000, atMs = 1)
        backend.played(watchable("c.mp4"), positionMs = 2_000, atMs = 2)
        backend.played(mediaEntry("unknown length.mp4"), positionMs = 30_000, atMs = 3)
        val viewModel = backend.viewModel()

        viewModel.chooseSort(MediaKind.VIDEO, GridSort.PLAYED)
        assertEquals(listOf("c.mp4", "b.mp4", "a.mp4", "unknown length.mp4"), viewModel.shown { it.query.sort.key == GridSort.PLAYED }.names())
        backend.played(watchable("b.mp4"), positionMs = 40_000, atMs = 4)
        assertEquals(listOf("b.mp4", "c.mp4", "a.mp4", "unknown length.mp4"), viewModel.shown { it.cards.first().name == "b.mp4" }.names())
        viewModel.chooseSort(MediaKind.VIDEO, GridSort.PLAYED)

        assertEquals(listOf("c.mp4", "b.mp4", "a.mp4", "unknown length.mp4"), viewModel.shown { !it.query.sort.descending }.names())
    }

    @Test
    fun months_headTheImagesOnlyWhileTheyAreSortedByDate() = runTest {
        val photos = listOf(1_790_000_000L, 1_780_000_000L).map { mediaEntry("$it.jpg", MediaKind.IMAGE, modifiedSeconds = it) }
        val viewModel = GridBackend(*photos.toTypedArray(), beach, city).viewModel()
        assertEquals(emptyList<CardSection>(), viewModel.shown(MediaKind.IMAGE).sections)

        viewModel.chooseSort(MediaKind.IMAGE, GridSort.MODIFIED)
        viewModel.chooseSort(MediaKind.VIDEO, GridSort.MODIFIED)
        assertEquals(listOf(0, 1), viewModel.shown(MediaKind.IMAGE) { it.sections.isNotEmpty() }.sections.map { it.firstCard })
        assertEquals(emptyList<CardSection>(), viewModel.shown { it.query.sort.key == GridSort.MODIFIED }.sections)

        viewModel.changeFilter(MediaKind.IMAGE) { it.copy(search = "nothing") }
        assertEquals(emptyList<CardSection>(), viewModel.shown(MediaKind.IMAGE) { it.cards.isEmpty() }.sections)
    }

    @Test
    fun watchStates_narrowTheListAndComeBackAfterTheProcessWasKilled() = runTest {
        val backend = GridBackend(watchable("new.mp4"), watchable("half.mp4"), watchable("done.mp4"), mediaEntry("unknown length.mp4"))
        backend.played(watchable("half.mp4"), positionMs = 50_000, atMs = 1)
        backend.played(watchable("done.mp4"), positionMs = 99_000, atMs = 2)
        val savedState = SavedStateHandle()
        val viewModel = backend.viewModel(savedState)
        suspend fun namesIn(vararg states: WatchState): List<String> {
            viewModel.changeFilter(MediaKind.VIDEO) { it.copy(watchStates = states.toSet()) }
            return viewModel.shown { it.query.filter.watchStates == states.toSet() }.names()
        }

        assertEquals(listOf("new.mp4", "unknown length.mp4"), namesIn(WatchState.UNWATCHED))
        assertEquals(listOf("done.mp4"), namesIn(WatchState.FINISHED))
        assertEquals(listOf("half.mp4", "new.mp4", "unknown length.mp4"), namesIn(WatchState.STARTED, WatchState.UNWATCHED))

        val restored = backend.viewModel(SavedStateHandle(savedState.keys().associateWith { savedState.get<Any?>(it) }))
        assertEquals(listOf("half.mp4", "new.mp4", "unknown length.mp4"), restored.shown().names())
    }

    @Test
    fun freshListing_showsBeforeItsFilesAreMatchedWithTheirInformation() = runTest {
        val pathless = mediaEntry("pathless.mp4", path = null)
        val backend = GridBackend(beach, pathless)
        val viewModel = backend.viewModel()

        assertEquals(2, viewModel.shown().cards.size)
        val stamps = listOf(FileStamp(checkNotNull(beach.filePath), size = 30, mtimeMs = 7_000))
        assertEquals(listOf<Collection<FileStamp>>(stamps), backend.awaitReconciled(1))
        viewModel.reload()
        assertEquals(listOf<Collection<FileStamp>>(stamps, stamps), backend.awaitReconciled(2))
    }

    @Test
    fun favorite_isSetOnAFileThatHadNoInformationAndClearedAgain() = runTest {
        val backend = GridBackend(beach, city)
        val viewModel = backend.viewModel()
        backend.identities.setFingerprint(checkNotNull(beach.filePath), "content")

        viewModel.toggleFavorite(viewModel.shown().cards.first(), onUnreadable = { error("the file is readable") })
        val marked = viewModel.shown { state -> state.cards.any { it.favorite } }
        viewModel.toggleFavorite(marked.cards.first { it.favorite }, onUnreadable = { error("the file is readable") })

        assertEquals(listOf("beach.mp4"), marked.cards.filter { it.favorite }.map { it.name })
        assertFalse(viewModel.shown { state -> state.cards.none { it.favorite } }.cards.any { it.favorite })
    }

    @Test
    fun favoriteOnAMergedCard_marksEveryFileOfIt() = runTest {
        val backend = GridBackend(beach, city, dawn)
        backend.merged(city, beach)
        val viewModel = backend.viewModel()

        viewModel.toggleFavorite(viewModel.shown().cards.first { it.otherFiles == 1 }, onUnreadable = {})

        val merged = viewModel.shown { state -> state.cards.any { it.favorite } }.cards.single { it.favorite }
        assertEquals(listOf(city, beach), merged.files.map { it.entry })
    }

    @Test
    fun favoriteOnAFileThatCannotBeRead_isReported() = runTest {
        val viewModel = GridBackend(beach).viewModel()
        val reported = CompletableDeferred<Unit>()

        viewModel.toggleFavorite(viewModel.shown().cards.single()) { reported.complete(Unit) }

        reported.await()
        assertFalse(viewModel.shown().cards.single().favorite)
    }

    @Test
    fun deletingATag_dropsItsRuleInsteadOfHidingEverything() = runTest {
        val backend = GridBackend(beach, city)
        val (trip) = backend.tagged(beach, "여행")
        val viewModel = backend.viewModel()
        viewModel.changeFilter(MediaKind.VIDEO) { it.togglingTag(trip.id, LabelRule.INCLUDE) }
        assertEquals(listOf("beach.mp4"), viewModel.shown { it.query.filter.ruleCount == 1 }.names())

        backend.tags.delete(trip.id)

        assertEquals(listOf("beach.mp4", "city.mp4"), viewModel.shown { it.query.filter.ruleCount == 0 }.names())
    }

    @Test
    fun lastOpenedFile_isRememberedPerTab() = runTest {
        val backend = GridBackend(beach, song)
        backend.viewModel().rememberOpened(MediaKind.VIDEO, CardFile(beach))

        assertEquals(beach.filePath, backend.viewModel().lastOpened(MediaKind.VIDEO))
        assertEquals(null, backend.viewModel().lastOpened(MediaKind.AUDIO))
    }
}
