package com.doggy.clip_manager.feature.fileinfo

import com.doggy.clip_manager.core.data.FileListing
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.Tag
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.testing.repository.TestActorRepository
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import com.doggy.clip_manager.core.testing.repository.TestTagRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File

internal class DiskFiles(private val beforeListing: suspend (File) -> Unit = {}) : FileRepository {
    override val rootDir = File("/")
    override val removableVolumes: StateFlow<List<StorageVolume>> = MutableStateFlow(emptyList())

    override suspend fun list(dir: File): List<FileEntry> {
        beforeListing(dir)
        return FileListing.list(dir)
    }
}

internal class FileInfoFixture {
    private val store = TestMetadataStore()
    val identities = TestMediaIdentityRepository(store = store)
    val fileInfo = TestFileInfoRepository(store)
    val tags = TestTagRepository(store)
    val actors = TestActorRepository(store)
    private val labels = LabelStore(tags, actors)

    fun sheet() = FileInfoViewModel(identities, fileInfo, labels)

    fun labeling(files: FileRepository = DiskFiles(), identities: MediaIdentityRepository = this.identities) =
        LabelingViewModel(files, identities, labels)

    fun favoriting() = FavoritingViewModel(identities, fileInfo)

    fun manager() = LabelManagerViewModel(labels)

    fun readable(vararg paths: String) = paths.forEach { identities.setFingerprint(it, "content of $it") }

    fun infoOf(path: String): FileInfo = runBlocking { checkNotNull(fileInfo.observeByPath().first()[path]) { "$path has no information" } }

    fun tagsOn(path: String): List<String> = infoOf(path).tags.map { it.name }

    fun actorsOn(path: String): List<String> = infoOf(path).actors.map { it.name }

    fun tag(kind: MediaKind, name: String, vararg paths: String, gender: TagGender = TagGender.NONE, starred: Boolean = false): Tag = runBlocking {
        val tag = tags.create(kind, nameOf(name), gender)
        if (starred) tags.setStarred(tag.id, true)
        tags.attach(paths.map { infoOf(it).fingerprint }, listOf(tag.id))
        tag
    }

    fun actor(name: String, vararg paths: String) = runBlocking {
        actors.attach(paths.map { infoOf(it).fingerprint }, listOf(actors.create(nameOf(name)).id))
    }

    fun tagNames(kind: MediaKind): List<String> = runBlocking { tags.observeTags(kind).first().map { it.tag.name } }

    fun actorNames(): List<String> = runBlocking { actors.observeActors().first().map { it.actor.name } }

    fun favoriteFolders(): Set<String> = runBlocking { fileInfo.observeFavoriteFolders().first() }

    private fun nameOf(text: String) = checkNotNull(LabelName.parse(text)) { "\"$text\" is no name" }
}
