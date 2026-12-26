package com.doggy.clip_manager.feature.imageviewer

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.ViewerBackground
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class Photo(val request: OpenRequest.Overlay, val fileName: String, val stored: StoredPhoto?) {
    val title: String get() = stored?.info?.alias ?: fileName
}

internal data class StoredPhoto(val path: String, val info: FileInfo)

@HiltViewModel
internal class PhotoViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val identities: MediaIdentityRepository,
    private val fileInfo: FileInfoRepository,
    private val metadata: MediaMetadataRepository,
    settings: AppSettingsRepository,
) : ViewModel() {
    private val resolver = context.contentResolver

    val background: StateFlow<ViewerBackground> =
        settings.viewerBackground.stateIn(viewModelScope, SharingStarted.Eagerly, ViewerBackground.DARK_CHARCOAL)

    fun photo(request: OpenRequest.Overlay): Flow<Photo> = flow {
        val unstored = Photo(request, resolver.fileNameOf(request), stored = null)
        val path = resolver.storedPathOf(request)
        val fingerprint = path?.let { identities.resolve(it) }
        if (path == null || fingerprint == null) {
            emit(unstored)
        } else {
            emitAll(fileInfo.observe(fingerprint).map { unstored.copy(stored = StoredPhoto(path, it)) })
        }
    }.flowOn(Dispatchers.IO)

    fun toggleFavorite(photo: StoredPhoto) {
        viewModelScope.launch { metadata.toggleFavorite(photo.info.fingerprint, MediaKind.IMAGE) }
    }
}
