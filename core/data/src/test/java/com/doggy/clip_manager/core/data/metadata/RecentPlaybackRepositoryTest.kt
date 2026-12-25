package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.repository.OfflineRecentPlaybackRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.model.RecentPlayback
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RecentPlaybackRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: ClipDatabase
    private lateinit var recents: OfflineRecentPlaybackRepository

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        recents = db.recentRepository()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun latest_takesTheNewestRowThatMatchesThePathOrTheFingerprint() = runTest {
        recents.record(RecentPlayback("/here.mp4", 1_000, playedAtMs = 10, fingerprint = "fp"))
        recents.record(RecentPlayback("/copy.mp4", 2_000, playedAtMs = 20, fingerprint = "fp"))
        recents.record(RecentPlayback("/unrelated.mp4", 3_000, playedAtMs = 30, fingerprint = "other"))

        assertEquals(2_000L, recents.latest("/here.mp4", "fp")?.lastPositionMs)
        assertEquals(1_000L, recents.latest("/here.mp4", null)?.lastPositionMs)
        assertEquals(2_000L, recents.latest("/never-played.mp4", "fp")?.lastPositionMs)
    }

    @Test
    fun latest_withoutAFingerprint_doesNotMatchRowsThatHaveNoneEither() = runTest {
        recents.record(RecentPlayback("/a.mp4", 1_000, playedAtMs = 10))

        assertNull(recents.latest("/b.mp4", null))
    }

    @Test
    fun record_withoutAFingerprint_usesTheOneKnownForThePath() = runTest {
        val file = File(tmp.root, "a.mp4").writeAndStamp(patternBytes(70_000), 1_700_000_000_000L)
        val fingerprint = checkNotNull(db.identityRepository().resolve(file.path))

        recents.record(RecentPlayback(file.path, 4_000, playedAtMs = 10))

        assertEquals(4_000L, recents.latest("/moved/by/another/app.mp4", fingerprint)?.lastPositionMs)
    }
}
