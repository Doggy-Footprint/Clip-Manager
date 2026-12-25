package com.doggy.clip_manager.feature.favorites

import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File

internal class FavoritesFixture(private val root: File) {
    private val store = TestMetadataStore()
    private val identities = TestMediaIdentityRepository(store = store)
    private val metadata = TestMediaMetadataRepository(store)
    val infos = TestFileInfoRepository(store)
    val volumes = MutableStateFlow(emptyList<StorageVolume>())
    var onDevice = emptyList<MediaEntry>()

    private val media = object : MediaRepository {
        override suspend fun query(query: MediaQuery): List<MediaEntry> = onDevice.filter { it.kind in query.kinds }
    }

    fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        FavoritesViewModel(infos, metadata, media, TestFileRepository(root, removableVolumes = volumes), savedState)

    fun file(path: String, content: String = path): File = File(root, path).also {
        it.parentFile?.mkdirs()
        it.writeText(content)
        identities.setFingerprint(it.path, content)
    }

    fun favorite(path: String, kind: MediaKind, content: String = path): File = file(path, content).also { setFavorite(content, kind, true) }

    fun setFavorite(content: String, kind: MediaKind, favorite: Boolean) = runBlocking { infos.setFavorite(listOf(content), kind, favorite) }

    fun favoriteFolder(path: String): File = File(root, path).also {
        it.mkdirs()
        runBlocking { infos.setFavoriteFolder(it.path, true) }
    }

    fun favoritePaths(): Set<String> = runBlocking {
        infos.observeByPath().first().filterValues { it.favorite }.keys + infos.observeFavoriteFolders().first()
    }
}
