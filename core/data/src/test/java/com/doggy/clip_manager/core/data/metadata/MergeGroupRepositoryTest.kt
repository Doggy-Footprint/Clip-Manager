package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.repository.MergeGroupRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MergeGroup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
class MergeGroupRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: ClipDatabase
    private lateinit var groups: MergeGroupRepository

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        groups = db.mergeGroupRepository()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun members() = groups.observeGroups().first().map { it.fingerprints }

    @Test
    fun setGroup_keepsTheGivenOrderAndKind() = runTest {
        val id = checkNotNull(groups.setGroup(MediaKind.AUDIO, listOf("c", "a", "b")))

        assertEquals(listOf(MergeGroup(id, MediaKind.AUDIO, listOf("c", "a", "b"))), groups.observeGroups().first())
    }

    @Test
    fun setGroup_takesFilesOutOfTheirOldGroupAndDissolvesWhatHasFewerThanTwoLeft() = runTest {
        groups.setGroup(MediaKind.VIDEO, listOf("a", "b", "c"))
        groups.setGroup(MediaKind.VIDEO, listOf("d", "e"))

        groups.setGroup(MediaKind.VIDEO, listOf("d", "a"))

        assertEquals(listOf(listOf("b", "c"), listOf("d", "a")), members())
    }

    @Test
    fun setGroup_replacingAGroup_freesTheMembersThatAreNotListedAgain() = runTest {
        val old = groups.setGroup(MediaKind.VIDEO, listOf("a", "b", "c"))

        groups.setGroup(MediaKind.VIDEO, listOf("a", "d"), replacing = old)

        assertEquals(listOf(listOf("a", "d")), members())
    }

    @Test
    fun setGroup_withFewerThanTwoDifferentFiles_makesNoGroup() = runTest {
        groups.setGroup(MediaKind.VIDEO, listOf("a", "b"))

        assertNull(groups.setGroup(MediaKind.VIDEO, listOf("a", "a")))

        assertEquals(emptyList<List<String>>(), members())
    }

    @Test
    fun dissolve_removesOnlyTheGrouping() = runTest {
        val id = checkNotNull(groups.setGroup(MediaKind.VIDEO, listOf("a", "b")))
        val info = db.fileInfoRepository()
        info.setAlias("a", "kept")
        assertEquals(id, info.observe("a").first().groupId)

        groups.dissolve(id)

        assertEquals(emptyList<List<String>>(), members())
        assertNull(info.observe("a").first().groupId)
        assertEquals("kept", info.observe("a").first().alias)
    }

    @Test
    fun memberWhoseContentBecomesThatOfTheOtherMember_dissolvesThePair() = runTest {
        val identity = db.identityRepository()
        val other = patternBytes(90_000, 5)
        val a = File(tmp.root, "a.mp4").writeAndStamp(patternBytes(80_000, 1), 1_700_000_000_000L)
        val b = File(tmp.root, "b.mp4").writeAndStamp(other, 1_700_000_000_000L)
        groups.setGroup(MediaKind.VIDEO, listOf(a, b).map { checkNotNull(identity.resolve(it.path)) })
        assertTrue(members().isNotEmpty())

        a.writeAndStamp(other, 1_700_000_009_000L)
        identity.resolve(a.path)

        assertEquals(emptyList<List<String>>(), members())
    }
}
