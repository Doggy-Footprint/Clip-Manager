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
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.ViewerBackground
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class Photo(val request: OpenRequest.Overlay, val fileName: String, val stored: StoredPhoto?) {
    val title: String get() = stored?.info?.alias ?: fileName
}

internal data class StoredPhoto(val path: String, val info: FileInfo, val canKeepATurn: Boolean)

internal sealed interface TurnResult {
    data class Saved(val request: OpenRequest.Overlay) : TurnResult

    data class Failed(val cause: IOException) : TurnResult
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class PhotoViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val identities: MediaIdentityRepository,
    private val fileInfo: FileInfoRepository,
    private val metadata: MediaMetadataRepository,
    private val rotations: RotationSaver,
    private val index: PhotoIndex,
    settings: AppSettingsRepository,
) : ViewModel() {
    private val resolver = context.contentResolver

    val background: StateFlow<ViewerBackground> =
        settings.viewerBackground.stateIn(viewModelScope, SharingStarted.Eagerly, ViewerBackground.DARK_CHARCOAL)

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    init {
        viewModelScope.launch { rotations.discardLeftovers() }
    }

    fun photo(request: OpenRequest.Overlay): Flow<Photo> =
        _saving.flatMapLatest { saving -> if (saving) emptyFlow() else stored(request) }.flowOn(Dispatchers.IO)

    private fun stored(request: OpenRequest.Overlay): Flow<Photo> = flow {
        val unstored = Photo(request, resolver.fileNameOf(request), stored = null)
        val path = resolver.storedPathOf(request)
        val fingerprint = path?.let { identities.resolve(it) }
        if (path == null || fingerprint == null) {
            emit(unstored)
        } else {
            val canKeepATurn = !request.isSharedByAnotherApp() && File(path).isJpeg()
            emitAll(fileInfo.observe(fingerprint).map { unstored.copy(stored = StoredPhoto(path, it, canKeepATurn)) })
        }
    }

    fun saveTurn(request: OpenRequest.Overlay, photo: StoredPhoto, quarterTurns: Int, onResult: (TurnResult) -> Unit) {
        if (!_saving.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            onResult(withContext(NonCancellable) { turned(request, File(photo.path), quarterTurns) })
            _saving.value = false
        }
    }

    private suspend fun turned(request: OpenRequest.Overlay, photo: File, quarterTurns: Int): TurnResult = try {
        rotations.save(photo, quarterTurns)
        index.refresh(photo)
        identities.resolve(photo.path)
        TurnResult.Saved(withContext(Dispatchers.IO) { resolver.requestShowing(photo.path, before = request) })
    } catch (e: IOException) {
        TurnResult.Failed(e)
    }

    fun toggleFavorite(photo: StoredPhoto) {
        viewModelScope.launch { metadata.toggleFavorite(photo.info.fingerprint, MediaKind.IMAGE) }
    }
}

private fun OpenRequest.Overlay.isSharedByAnotherApp(): Boolean = this is OpenRequest.File && source is FileOperationSource.Content
