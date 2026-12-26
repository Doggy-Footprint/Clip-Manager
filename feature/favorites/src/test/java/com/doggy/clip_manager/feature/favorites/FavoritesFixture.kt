package com.doggy.clip_manager.feature.favorites

import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.archiveEntryKey
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.util.zip.CRC32

internal class FavoritesFixture(private val root: File, private val archives: ArchiveRepository = ArchiveRepository()) {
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
        FavoritesViewModel(infos, metadata, media, TestFileRepository(root, removableVolumes = volumes), archives, savedState)

    fun file(path: String, content: String = path): File = File(root, path).also {
        it.parentFile?.mkdirs()
        it.writeText(content)
        identities.setFingerprint(it.path, content)
    }

    fun identify(file: File, content: String) = identities.setFingerprint(file.path, content)

    fun favorite(path: String, kind: MediaKind, content: String = path): File = file(path, content).also { setFavorite(content, kind, true) }

    fun zip(path: String, vararg entries: Pair<String, String>, password: String? = null): File = File(root, path).also { zip ->
        zip.parentFile?.mkdirs()
        ZipOutputStream(zip.outputStream(), password?.toCharArray()).use { out ->
            for ((name, content) in entries) {
                val parameters = ZipParameters().apply {
                    fileNameInZip = name
                    if (password != null) {
                        isEncryptFiles = true
                        encryptionMethod = EncryptionMethod.ZIP_STANDARD
                    }
                }
                out.putNextEntry(parameters)
                out.write(content.toByteArray())
                out.closeEntry()
            }
        }
    }

    fun favoriteInZip(zip: File, path: String, content: String): String {
        val bytes = content.toByteArray()
        val key = archiveEntryKey(CRC32().apply { update(bytes) }.value, bytes.size.toLong())
        runBlocking { infos.rememberInArchive(FileOperationSource.Archived(zip, path), key) }
        setFavorite(key, MediaKind.AUDIO, true)
        return key
    }

    fun setFavorite(content: String, kind: MediaKind, favorite: Boolean) = runBlocking { infos.setFavorite(listOf(content), kind, favorite) }

    fun favoriteFolder(path: String): File = File(root, path).also {
        it.mkdirs()
        runBlocking { infos.setFavoriteFolder(it.path, true) }
    }

    fun favoritePaths(): Set<String> = runBlocking {
        infos.observeByPath().first().filterValues { it.favorite }.keys + infos.observeFavoriteFolders().first()
    }
}
