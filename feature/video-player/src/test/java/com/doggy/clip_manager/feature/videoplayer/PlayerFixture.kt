package com.doggy.clip_manager.feature.videoplayer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.data.repository.RecentPlaybackRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.testing.repository.TestAppSettingsRepository
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestMergeGroupRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import com.doggy.clip_manager.feature.videoplayer.cover.CoverStore
import com.doggy.clip_manager.feature.videoplayer.cover.CoverViewModel
import java.io.File

private class LibraryOf(private val videos: List<File>) : MediaRepository {
    override suspend fun query(query: MediaQuery): List<MediaEntry> = videos.map { video ->
        MediaEntry(
            uri = "content://videos/${video.name}",
            filePath = video.path,
            displayName = video.name,
            kind = MediaKind.VIDEO,
            bucketName = null,
            dateModifiedSeconds = 0,
            durationMs = null,
        )
    }
}

internal class PlayerFixture(val recents: RecentPlaybackRepository = TestRecentPlaybackRepository()) {
    private val store = TestMetadataStore()
    val identities = TestMediaIdentityRepository(store = store)
    val metadata = TestMediaMetadataRepository(store)
    val fileInfo = TestFileInfoRepository(store)
    val groups = TestMergeGroupRepository(store)
    val settings = PlayerSettingsRepository(InMemoryPreferences())
    val appSettings = TestAppSettingsRepository()

    fun viewModel() = PlayerViewModel(
        identities,
        recents,
        PlaybackSpeedSession(),
        settings,
        MergedVideos(groups, fileInfo),
        appSettings,
        SoundFocus(ApplicationProvider.getApplicationContext()),
    )

    val library = mutableListOf<File>()

    fun mergeViewModel() = MergeViewModel(LibraryOf(library), identities, groups)

    val exporter = FakeExporter()

    fun coverViewModel() = CoverViewModel(exporter, CoverStore(ApplicationProvider.getApplicationContext<Context>()), fileInfo)

    fun metadataViewModel() = MediaMetadataViewModel(metadata, fileInfo)

    fun identify(video: File) = identities.setFingerprint(video.path, fingerprintOf(video))

    suspend fun merge(vararg videos: File): Long {
        videos.forEach(::identify)
        return checkNotNull(groups.setGroup(MediaKind.VIDEO, videos.map(::fingerprintOf)))
    }

    fun fingerprintOf(video: File): String = "content of ${video.nameWithoutExtension}"
}
