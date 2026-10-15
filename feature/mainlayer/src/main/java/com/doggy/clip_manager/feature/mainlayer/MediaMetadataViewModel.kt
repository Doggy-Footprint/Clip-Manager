package com.doggy.clip_manager.feature.mainlayer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.MediaKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val SUBSCRIPTION_TIMEOUT_MS = 5_000L

/** Favorite and bookmark state for one opened file; media-agnostic so other viewers can reuse it. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MediaMetadataViewModel @Inject constructor(
    private val identities: MediaIdentityRepository,
    private val metadata: MediaMetadataRepository,
) : ViewModel() {
    private var kind: MediaKind = MediaKind.VIDEO
    private var resolveJob: Job? = null
    private val _fingerprint = MutableStateFlow<String?>(null)

    /** Null until [bind] resolves the file (or when it cannot be read); metadata actions are unavailable then. */
    val fingerprint: StateFlow<String?> = _fingerprint

    val isFavorite: StateFlow<Boolean> = _fingerprint
        .flatMapLatest { fp -> if (fp == null) flowOf(false) else metadata.observeFavorite(fp) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), false)

    val bookmarks: StateFlow<List<Bookmark>> = _fingerprint
        .flatMapLatest { fp -> if (fp == null) flowOf(emptyList()) else metadata.observeBookmarks(fp) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), emptyList())

    fun bind(path: String, kind: MediaKind) {
        this.kind = kind
        resolveJob?.cancel()
        _fingerprint.value = null
        resolveJob = viewModelScope.launch { _fingerprint.value = identities.resolve(path) }
    }

    fun toggleFavorite() {
        val fp = _fingerprint.value ?: return
        viewModelScope.launch { metadata.toggleFavorite(fp, kind) }
    }

    fun addBookmark(position: Long) {
        val fp = _fingerprint.value ?: return
        viewModelScope.launch { metadata.addBookmark(fp, kind, position) }
    }

    fun removeBookmark(id: Long) {
        viewModelScope.launch { metadata.removeBookmark(id) }
    }
}
