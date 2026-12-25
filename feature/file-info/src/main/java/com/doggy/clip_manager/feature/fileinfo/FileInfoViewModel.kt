package com.doggy.clip_manager.feature.fileinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val SUBSCRIPTION_TIMEOUT_MS = 5_000L

internal data class InfoTarget(val path: String, val kind: MediaKind) {
    val tags: LabelCategory get() = LabelCategory.tagsOf(kind)
}

internal sealed interface FileInfoState {
    val target: InfoTarget

    data class Unreadable(override val target: InfoTarget) : FileInfoState

    data class Ready(
        override val target: InfoTarget,
        val info: FileInfo,
        val knownTags: List<StoredLabel>,
        val knownActors: List<StoredLabel>,
    ) : FileInfoState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class FileInfoViewModel @Inject constructor(
    private val identities: MediaIdentityRepository,
    private val fileInfo: FileInfoRepository,
    private val labels: LabelStore,
) : ViewModel() {
    private val target = MutableStateFlow<InfoTarget?>(null)

    val state: StateFlow<FileInfoState?> = target
        .filterNotNull()
        .flatMapLatest { observe(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), null)

    private fun observe(target: InfoTarget): Flow<FileInfoState> = flow {
        val fingerprint = identities.resolve(target.path)
        if (fingerprint == null) {
            emit(FileInfoState.Unreadable(target))
            return@flow
        }
        val contents = combine(
            fileInfo.observe(fingerprint),
            labels.observe(target.tags),
            labels.observe(LabelCategory.ACTORS),
        ) { info, tags, actors -> FileInfoState.Ready(target, info, tags, actors) }
        emitAll(contents)
    }

    fun open(target: InfoTarget) {
        this.target.value = target
    }

    fun toggleFavorite() = edit { fileInfo.setFavorite(listOf(info.fingerprint), target.kind, !info.favorite) }

    fun setAlias(name: String) = edit { fileInfo.setAlias(info.fingerprint, name.trim()) }

    fun vote(side: VoteSide, step: VoteStep) = edit { fileInfo.vote(listOf(info.fingerprint), side, step) }

    fun add(category: LabelCategory, label: Label) = edit { labels.attach(category, listOf(info.fingerprint), listOf(label)) }

    fun remove(category: LabelCategory, label: Label) = edit {
        info.attached(category)[label]?.let { labels.detach(category, info.fingerprint, it) }
    }

    private fun edit(change: suspend FileInfoState.Ready.() -> Unit) {
        val shown = state.value as? FileInfoState.Ready ?: return
        viewModelScope.launch { shown.change() }
    }
}
