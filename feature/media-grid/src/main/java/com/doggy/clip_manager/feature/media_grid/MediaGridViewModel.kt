package com.doggy.clip_manager.feature.media_grid

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.data.repository.ActorRepository
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MergeGroupRepository
import com.doggy.clip_manager.core.data.repository.RecentPlaybackRepository
import com.doggy.clip_manager.core.data.repository.TagRepository
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import javax.inject.Inject

internal sealed interface MediaGridUiState {
    data object Loading : MediaGridUiState

    data class Success(
        val cards: List<MediaCard>,
        val query: GridQuery = GridQuery(),
        val choices: LabelChoices = LabelChoices(),
        val parts: CardParts = CardParts(),
        val layout: CardLayout = CardLayout.GRID,
        val played: Map<String, Played> = emptyMap(),
        val resumable: ResumableCard? = null,
        val sections: List<CardSection> = emptyList(),
    ) : MediaGridUiState
}

@HiltViewModel
internal class MediaGridViewModel @Inject constructor(
    private val mediaRepository: MediaRepository,
    private val fileInfo: FileInfoRepository,
    private val identities: MediaIdentityRepository,
    private val mergeGroups: MergeGroupRepository,
    private val tags: TagRepository,
    private val actors: ActorRepository,
    private val recents: RecentPlaybackRepository,
    private val store: MediaGridSettingsStore,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val reloadCount = MutableStateFlow(0)

    val selectedUri: StateFlow<String?> = savedStateHandle.getStateFlow(KEY_SELECTED_URI, null)

    val treatAsPathless: StateFlow<Boolean> = savedStateHandle.getStateFlow(KEY_TREAT_AS_PATHLESS, false)

    private val filters: Map<MediaKind, MutableStateFlow<GridFilter>> = MediaKind.entries.associateWith { kind ->
        val saved: String? = savedStateHandle[filterKey(kind)]
        MutableStateFlow(if (saved == null) GridFilter() else gridJson.decodeFromString(saved))
    }

    private val uiStates: Map<MediaKind, StateFlow<MediaGridUiState>> = MediaKind.entries.associateWith { kind ->
        contentOf(kind).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MediaGridUiState.Loading)
    }

    private fun contentOf(kind: MediaKind): Flow<MediaGridUiState> {
        val arrangements = store.settings.map { it.foldersOf(kind) to it.sortOf(kind) }.distinctUntilChanged()
        val library = combine(listing(kind), fileInfo.observeByPath(), mergeGroups.observeGroups(), ::MediaLibrary)
        val arranged = combine(library, arrangements) { files, (folders, sort) ->
            MediaGridUiState.Success(files.arranged(folders, sort), GridQuery(sort = sort, folders = folders))
        }
        val labelled = combine(arranged, tags.observeTags(kind), actors.observeActors()) { all, tagUses, actorUses ->
            all.copy(choices = labelChoices(all.cards, tagUses, actorUses))
        }
        val looks = store.settings.map { it.card to it.layoutOf(kind) }.distinctUntilChanged()
        val history = if (kind == MediaKind.IMAGE) flowOf(PlaybackHistory(emptyList())) else recents.observeRecent(REMEMBERED_PLAYBACKS).map(::PlaybackHistory)
        val hiddenAt = store.settings.map { it.resumeHiddenAtMs[kind] ?: 0L }.distinctUntilChanged()
        val played = combine(labelled, history, hiddenAt) { all, playbacks, hiddenAtMs ->
            val played = all.cards.mapNotNull { card -> playbacks.of(card)?.let { card.entry.uri to it } }.toMap()
            val sort = all.query.sort
            val cards = if (sort.key == GridSort.PLAYED) all.cards.inPlayedOrder(sort.descending, played) else all.cards
            all.copy(cards = cards, played = played, resumable = resumable(all.cards, played, hiddenAtMs))
        }
        return combine(played, filters.getValue(kind), looks) { all, filter, (parts, layout) ->
            val known = filter.knownIn(all.choices)
            val cards = all.cards.matching(known, all.played)
            val sections = if (kind == MediaKind.IMAGE && all.query.sort.key == GridSort.MODIFIED) cards.monthSections() else emptyList()
            all.copy(cards = cards, sections = sections, query = all.query.copy(filter = known), parts = parts, layout = layout)
        }.flowOn(Dispatchers.Default)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun listing(kind: MediaKind): Flow<List<MediaEntry>> {
        val entries = reloadCount.transformLatest {
            val listed = mediaRepository.query(MediaQuery(setOf(kind)))
            emit(listed)
            fileInfo.reconcile(listed.mapNotNull { it.stamp() })
        }
        return combine(entries, treatAsPathless) { listed, pathless -> if (pathless) listed.map { it.copy(filePath = null) } else listed }
    }

    fun uiState(kind: MediaKind): StateFlow<MediaGridUiState> = uiStates.getValue(kind)

    fun filter(kind: MediaKind): StateFlow<GridFilter> = filters.getValue(kind)

    fun changeFilter(kind: MediaKind, change: (GridFilter) -> GridFilter) {
        savedStateHandle[filterKey(kind)] = gridJson.encodeToString(filters.getValue(kind).updateAndGet(change))
    }

    fun chooseSort(kind: MediaKind, key: GridSort) {
        viewModelScope.launch { store.update { it.choosingSort(kind, key) } }
    }

    fun chooseLayout(kind: MediaKind, layout: CardLayout) {
        viewModelScope.launch { store.update { it.copy(layouts = it.layouts + (kind to layout)) } }
    }

    fun hideResumable(kind: MediaKind, shown: ResumableCard) {
        viewModelScope.launch { store.update { it.copy(resumeHiddenAtMs = it.resumeHiddenAtMs + (kind to shown.played.atMs)) } }
    }

    fun toggleFavorite(card: MediaCard, onUnreadable: () -> Unit) {
        viewModelScope.launch {
            val fingerprints = card.files.map { file -> file.entry.filePath?.let { identities.resolve(it) } }
            if (null in fingerprints) onUnreadable()
            fileInfo.setFavorite(fingerprints.filterNotNull(), card.kind, favorite = !card.favorite)
        }
    }

    fun reload() {
        reloadCount.value++
    }

    fun rememberOpened(kind: MediaKind, file: CardFile) {
        savedStateHandle[KEY_SELECTED_URI] = file.entry.uri
        viewModelScope.launch { store.update { it.copy(lastOpened = it.lastOpened + (kind to file.key)) } }
    }

    suspend fun lastOpened(kind: MediaKind): String? = store.settings.first().lastOpened[kind]

    fun setTreatAsPathless(enabled: Boolean) {
        savedStateHandle[KEY_TREAT_AS_PATHLESS] = enabled
    }
}

private fun MediaEntry.stamp(): FileStamp? = filePath?.let { FileStamp(it, sizeBytes, dateModifiedSeconds * MILLIS_PER_SECOND) }

private fun filterKey(kind: MediaKind) = "mediaGrid.filter.${kind.name}"

private const val MILLIS_PER_SECOND = 1_000L
private const val REMEMBERED_PLAYBACKS = 20_000
private const val KEY_SELECTED_URI = "mediaGrid.selectedUri"
private const val KEY_TREAT_AS_PATHLESS = "mediaGrid.treatAsPathless"
