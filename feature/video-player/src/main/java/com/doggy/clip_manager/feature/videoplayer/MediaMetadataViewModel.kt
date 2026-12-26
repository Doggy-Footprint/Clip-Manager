package com.doggy.clip_manager.feature.videoplayer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.MediaKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val SUBSCRIPTION_TIMEOUT_MS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MediaMetadataViewModel @Inject constructor(
    private val metadata: MediaMetadataRepository,
    private val fileInfo: FileInfoRepository,
) : ViewModel() {
    private val timeline = MutableStateFlow(Timeline())
    private val _fingerprint = MutableStateFlow<String?>(null)

    val fingerprint: StateFlow<String?> = _fingerprint

    val isFavorite: StateFlow<Boolean> = _fingerprint
        .flatMapLatest { fp -> if (fp == null) flowOf(false) else metadata.observeFavorite(fp) }
        .whileSubscribed(false)

    val bookmarks: StateFlow<List<Bookmark>> = timeline.flatMapLatest(::bookmarksOn).distinctUntilChanged().whileSubscribed(emptyList())

    internal fun show(shown: Timeline, file: Int) {
        timeline.value = shown
        _fingerprint.value = shown.files.getOrNull(file)?.fingerprint
    }

    fun toggleFavorite() {
        val fp = _fingerprint.value ?: return
        viewModelScope.launch { metadata.toggleFavorite(fp, MediaKind.VIDEO) }
    }

    fun addBookmark(position: Long, name: String = "") {
        val at = timeline.value.locate(position)
        val fp = timeline.value.files.getOrNull(at.file)?.fingerprint ?: return
        viewModelScope.launch {
            val id = metadata.addBookmark(fp, MediaKind.VIDEO, at.positionMs)
            if (name.isNotBlank()) fileInfo.renameBookmark(id, name.trim())
        }
    }

    fun renameBookmark(id: Long, name: String) {
        viewModelScope.launch { fileInfo.renameBookmark(id, name.trim()) }
    }

    fun removeBookmark(id: Long) {
        viewModelScope.launch { metadata.removeBookmark(id) }
    }

    private fun bookmarksOn(shown: Timeline): Flow<List<Bookmark>> {
        val perFile = shown.files.mapIndexedNotNull { index, file ->
            file.fingerprint?.let { fp ->
                metadata.observeBookmarks(fp).map { list ->
                    list.map { it.copy(position = shown.groupPosition(FilePosition(index, it.position))) }
                }
            }
        }
        return if (perFile.isEmpty()) flowOf(emptyList()) else combine(perFile) { it.toList().flatten() }
    }

    private fun <T> Flow<T>.whileSubscribed(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), initial)
}
