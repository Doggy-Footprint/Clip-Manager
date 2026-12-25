package com.doggy.clip_manager.feature.backup

import com.doggy.clip_manager.core.data.repository.ActorRepository
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.data.repository.MergeGroupRepository
import com.doggy.clip_manager.core.data.repository.RecentPlaybackRepository
import com.doggy.clip_manager.core.data.repository.TagRepository
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.RecentPlayback
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import com.doggy.clip_manager.core.model.Votes
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [35])
class RealInstallBackupTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject
    internal lateinit var exporter: BackupExporter

    @Inject
    internal lateinit var importer: BackupImporter

    @Inject
    lateinit var sections: Set<@JvmSuppressWildcards SettingsSection>

    @Inject
    lateinit var rootContents: Set<@JvmSuppressWildcards RootContent>

    @Inject
    lateinit var tags: TagRepository

    @Inject
    lateinit var actors: ActorRepository

    @Inject
    lateinit var infos: FileInfoRepository

    @Inject
    lateinit var groups: MergeGroupRepository

    @Inject
    lateinit var bookmarks: MediaMetadataRepository

    @Inject
    lateinit var recents: RecentPlaybackRepository

    @Inject
    lateinit var settings: AppSettingsRepository

    @Before
    fun setUp() = hilt.inject()

    private fun label(name: String) = checkNotNull(LabelName.parse(name))

    private suspend fun fill() {
        tags.attach(listOf(FIRST, SECOND), listOf(tags.create(MediaKind.VIDEO, label("바다")).id))
        actors.attach(listOf(FIRST), listOf(actors.create(label("김하나")).id))
        infos.setFavorite(listOf(FIRST), MediaKind.VIDEO, true)
        infos.setFavoriteFolder("/movies", true)
        infos.vote(listOf(FIRST), VoteSide.LIKE, VoteStep.PLUS_TEN)
        infos.setAlias(FIRST, "제주 바다")
        infos.setCover(FIRST, "/covers/1.png")
        groups.setGroup(MediaKind.VIDEO, listOf(SECOND, FIRST))
        bookmarks.addBookmark(FIRST, MediaKind.VIDEO, 5_000)
        recents.record(RecentPlayback("/movies/a.mp4", 4_000, playedAtMs = 50, fingerprint = FIRST))
        settings.setThemeMode(ThemeMode.DARK)
        settings.addVoiceFolder("/voices")
    }

    private suspend fun empty() {
        tags.observeTags(MediaKind.VIDEO).first().forEach { tags.delete(it.tag.id) }
        actors.observeActors().first().forEach { actors.delete(it.actor.id) }
        infos.setFavorite(listOf(FIRST), MediaKind.VIDEO, false)
        infos.setFavoriteFolder("/movies", false)
        infos.vote(listOf(FIRST), VoteSide.LIKE, VoteStep.MINUS_TEN)
        infos.setAlias(FIRST, "")
        infos.setCover(FIRST, null)
        groups.observeGroups().first().forEach { groups.dissolve(it.id) }
        bookmarks.observeBookmarks(FIRST).first().forEach { bookmarks.removeBookmark(it.id) }
        settings.setThemeMode(ThemeMode.SYSTEM)
        settings.removeVoiceFolder("/voices")
    }

    private suspend fun shown() = with(infos.observe(FIRST).first()) {
        mapOf(
            "tags" to tags.map { it.name },
            "tagged files" to this@RealInstallBackupTest.tags.observeTags(MediaKind.VIDEO).first().map { it.useCount },
            "actors" to actors.map { it.name },
            "favorite" to favorite,
            "favorite folders" to infos.observeFavoriteFolders().first(),
            "votes" to votes,
            "alias" to alias,
            "cover" to coverPath,
            "groups" to groups.observeGroups().first().map { it.fingerprints },
            "bookmarks" to bookmarks.observeBookmarks(FIRST).first().map { it.position },
            "theme" to settings.themeMode.first(),
            "voice folders" to settings.voiceFolders.first(),
        )
    }

    @Test
    fun informationAndSettings_comeBackAfterTheyWereEmptiedAndStayTheSameTheSecondTime() = runBlocking {
        val document = TestDocuments.install().create("backup.json")
        fill()
        val filled = shown()
        assertEquals(listOf("바다") to Votes(likes = 10), filled["tags"] to filled["votes"])
        assertTrue(exporter.export(document) is ExportResult.Saved)
        empty()
        assertEquals(listOf(emptyList<String>(), null), shown().let { listOf(it["tags"], it["alias"]) })

        val ready = importer.check(document) as CheckResult.Ready
        assertEquals(Holding.entries.associateWith { 1 }, ready.counts)

        repeat(2) {
            val merged = importer.merge(ready.backup) as MergeResult.Merged
            assertEquals(emptyList<PartFailure>(), merged.failures)
            assertEquals(filled, shown())
        }
    }

    @Test
    fun theApp_receivesTheSectionAndItsDialogs() {
        assertEquals(listOf("backup"), sections.map { it.id })
        assertEquals(1, rootContents.filterIsInstance<BackupDialogHost>().size)
    }

    private companion object {
        const val FIRST = "fingerprint-1"
        const val SECOND = "fingerprint-2"
    }
}
