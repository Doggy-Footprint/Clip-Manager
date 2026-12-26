package com.doggy.clip_manager.feature.media_grid

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.model.RecentPlayback
import com.doggy.clip_manager.core.model.Tag
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.testing.repository.TestActorRepository
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMergeGroupRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import com.doggy.clip_manager.core.testing.repository.TestTagRepository
import kotlinx.coroutines.flow.MutableStateFlow

internal fun mediaEntry(
    name: String,
    kind: MediaKind = MediaKind.VIDEO,
    path: String? = "/storage/emulated/0/Movies/$name",
    modifiedSeconds: Long = 0,
    sizeBytes: Long = 0,
    lengthMs: Long? = null,
) = MediaEntry(
    uri = "content://media/$kind/$name",
    filePath = path,
    displayName = name,
    kind = kind,
    bucketName = null,
    dateModifiedSeconds = modifiedSeconds,
    durationMs = lengthMs,
    sizeBytes = sizeBytes,
)

internal fun tag(id: Long, name: String, kind: MediaKind = MediaKind.VIDEO, gender: TagGender = TagGender.NONE, starred: Boolean = false) =
    Tag(id, kind, gender, name, starred)

internal fun List<MediaEntry>.toCards(): List<MediaCard> = map { MediaCard(it) }

internal fun loaded(entries: List<MediaEntry>) = MediaGridUiState.Success(entries.toCards())

internal class InMemoryPreferences : DataStore<Preferences> {
    private val current = MutableStateFlow(emptyPreferences())
    override val data = current

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        transform(current.value).also { current.value = it }
}

internal class GridBackend(private val list: suspend (MediaKind) -> List<MediaEntry>) {
    constructor(vararg entries: MediaEntry) : this({ kind -> entries.filter { it.kind == kind } })

    val metadata = TestMetadataStore()
    val fileInfo = TestFileInfoRepository(metadata)
    val identities = TestMediaIdentityRepository(store = metadata)
    val groups = TestMergeGroupRepository(metadata)
    val tags = TestTagRepository(metadata)
    val actors = TestActorRepository(metadata)
    val recents = TestRecentPlaybackRepository()
    val settings = MediaGridSettingsStore(InMemoryPreferences())
    val media = object : MediaRepository {
        override suspend fun query(query: MediaQuery): List<MediaEntry> = query.kinds.flatMap { list(it) }
    }

    fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        MediaGridViewModel(media, fileInfo, identities, groups, tags, actors, recents, settings, savedState)

    suspend fun tagged(entry: MediaEntry, vararg names: String, gender: TagGender = TagGender.NONE): List<Tag> = names.map { name ->
        tags.create(entry.kind, checkNotNull(LabelName.parse(name)), gender).also { tags.attach(listOf(identified(entry)), listOf(it.id)) }
    }

    suspend fun starring(entry: MediaEntry, name: String): Actor =
        actors.create(checkNotNull(LabelName.parse(name))).also { actors.attach(listOf(identified(entry)), listOf(it.id)) }

    suspend fun identified(entry: MediaEntry): String {
        val path = checkNotNull(entry.filePath)
        return identities.resolve(path) ?: "content of $path".also { identities.setFingerprint(path, it) }
    }

    suspend fun played(entry: MediaEntry, positionMs: Long, atMs: Long) =
        recents.record(RecentPlayback(checkNotNull(entry.filePath), positionMs, atMs, identified(entry)))

    suspend fun merged(vararg entries: MediaEntry): Long = checkNotNull(groups.setGroup(entries.first().kind, entries.map { identified(it) }))
}
