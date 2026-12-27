package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.repository.TagRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.Tag
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.TagUse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TagRepositoryTest {
    private lateinit var db: ClipDatabase
    private lateinit var tags: TagRepository

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        tags = db.tagRepository()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun uses(kind: MediaKind): List<TagUse> = tags.observeTags(kind).first()

    private suspend fun namesAndCounts(kind: MediaKind) = uses(kind).map { it.tag.name to it.useCount }

    private suspend fun tagsOf(fingerprint: String) = db.fileInfoRepository().observe(fingerprint).first().tags.map { it.name }

    @Test
    fun create_nameThatDiffersOnlyInCaseOrUnderscores_returnsTheExistingTagWithItsFirstSpelling() = runTest {
        val first = tags.create(MediaKind.VIDEO, named("Blue_Sky"))

        assertEquals(first, tags.create(MediaKind.VIDEO, named("blue sky")))
        assertEquals(listOf("Blue_Sky" to 0), namesAndCounts(MediaKind.VIDEO))
    }

    @Test
    fun observeTags_keepsEachKindSeparate() = runTest {
        val video = tags.create(MediaKind.VIDEO, named("travel"))
        val audio = tags.create(MediaKind.AUDIO, named("travel"))

        assertNotEquals(video.id, audio.id)
        assertEquals(listOf(video), uses(MediaKind.VIDEO).map { it.tag })
        assertEquals(listOf(audio), uses(MediaKind.AUDIO).map { it.tag })
        assertEquals(emptyList<TagUse>(), uses(MediaKind.IMAGE))
    }

    @Test
    fun create_keepsTheGenderForImagesOnly() = runTest {
        val female = tags.create(MediaKind.IMAGE, named("hat"), TagGender.FEMALE)
        val male = tags.create(MediaKind.IMAGE, named("hat"), TagGender.MALE)
        val video = tags.create(MediaKind.VIDEO, named("hat"), TagGender.FEMALE)

        assertEquals(listOf(TagGender.FEMALE, TagGender.MALE), listOf(female.gender, male.gender))
        assertNotEquals(female.id, male.id)
        assertEquals(TagGender.NONE, video.gender)
        assertEquals(video, tags.create(MediaKind.VIDEO, named("hat"), TagGender.MALE))
    }

    @Test
    fun observeTags_listsStarredFirstThenByUseThenByName() = runTest {
        val ids = listOf("cherry", "Apple", "banana", "rare star").associateWith { tags.create(MediaKind.VIDEO, named(it)).id }
        tags.attach(listOf("fp1", "fp2"), listOf(ids.getValue("cherry")))
        tags.attach(listOf("fp1"), listOf(ids.getValue("banana"), ids.getValue("Apple")))
        tags.setStarred(ids.getValue("rare star"), true)

        assertEquals(
            listOf("rare star" to 0, "cherry" to 2, "Apple" to 1, "banana" to 1),
            namesAndCounts(MediaKind.VIDEO),
        )
    }

    @Test
    fun attachAndDetach_coverEveryGivenFileAndTag() = runTest {
        val a = tags.create(MediaKind.VIDEO, named("a"))
        val b = tags.create(MediaKind.VIDEO, named("b"))

        tags.attach(listOf("fp1", "fp2", "fp3"), listOf(a.id, b.id))
        tags.attach(listOf("fp1"), listOf(a.id))
        tags.detach(listOf("fp1", "fp2"), listOf(b.id))

        assertEquals(listOf("a"), tagsOf("fp1"))
        assertEquals(listOf("a"), tagsOf("fp2"))
        assertEquals(listOf("a", "b"), tagsOf("fp3"))
    }

    @Test
    fun attach_whenOneFileFails_attachesNone() = runTest {
        val tag = tags.create(MediaKind.VIDEO, named("a"))
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER reject BEFORE INSERT ON file_tag WHEN NEW.fingerprint = 'fp2' BEGIN SELECT RAISE(ABORT, 'injected'); END",
        )

        val failure = try {
            tags.attach(listOf("fp1", "fp2"), listOf(tag.id))
            null
        } catch (e: android.database.SQLException) {
            e
        }

        assertNotEquals(null, failure)
        assertEquals(listOf("a" to 0), namesAndCounts(MediaKind.VIDEO))
    }

    @Test
    fun attach_tagThatWasDeletedMeanwhile_isIgnored() = runTest {
        val kept = tags.create(MediaKind.VIDEO, named("kept"))
        val gone = tags.create(MediaKind.VIDEO, named("gone"))
        tags.delete(gone.id)

        tags.attach(listOf("fp1"), listOf(gone.id, kept.id))

        assertEquals(listOf("kept"), tagsOf("fp1"))
    }

    @Test
    fun rename_toAFreeName_changesOnlyTheName() = runTest {
        val tag = tags.create(MediaKind.VIDEO, named("trvel"))
        tags.attach(listOf("fp1"), listOf(tag.id))
        tags.setStarred(tag.id, true)

        tags.rename(tag.id, named("Travel"))

        assertEquals(listOf(TagUse(Tag(tag.id, MediaKind.VIDEO, TagGender.NONE, "Travel", starred = true), 1)), uses(MediaKind.VIDEO))
    }

    @Test
    fun rename_toAnotherSpellingOfItself_keepsTheTag() = runTest {
        val tag = tags.create(MediaKind.VIDEO, named("blue sky"))
        tags.attach(listOf("fp1"), listOf(tag.id))

        tags.rename(tag.id, named("Blue_Sky"))

        assertEquals(listOf("Blue_Sky" to 1), namesAndCounts(MediaKind.VIDEO))
    }

    @Test
    fun rename_toANameInUse_mergesBothTagsAndTheirFiles() = runTest {
        val typo = tags.create(MediaKind.VIDEO, named("trvel"))
        val right = tags.create(MediaKind.VIDEO, named("travel"))
        tags.attach(listOf("fp1", "fp2"), listOf(typo.id))
        tags.attach(listOf("fp2", "fp3"), listOf(right.id))

        tags.rename(typo.id, named("Travel"))

        assertEquals(listOf("Travel" to 3), namesAndCounts(MediaKind.VIDEO))
        for (fingerprint in listOf("fp1", "fp2", "fp3")) assertEquals(fingerprint, listOf("Travel"), tagsOf(fingerprint))
    }

    @Test
    fun rename_thatMerges_keepsTheStarOfEitherTag() = runTest {
        for ((starredFrom, starredTo) in listOf(true to false, false to true)) {
            val from = tags.create(MediaKind.AUDIO, named("from $starredFrom"))
            val to = tags.create(MediaKind.AUDIO, named("to $starredFrom"))
            tags.setStarred(from.id, starredFrom)
            tags.setStarred(to.id, starredTo)

            tags.rename(from.id, named("to $starredFrom"))

            assertEquals(listOf(true), uses(MediaKind.AUDIO).filter { it.tag.name == "to $starredFrom" }.map { it.tag.starred })
        }
    }

    @Test
    fun rename_toANameUsedByAnotherKindOrGender_doesNotMerge() = runTest {
        val video = tags.create(MediaKind.VIDEO, named("one"))
        tags.create(MediaKind.AUDIO, named("two"))
        val female = tags.create(MediaKind.IMAGE, named("one"), TagGender.FEMALE)
        tags.create(MediaKind.IMAGE, named("two"), TagGender.MALE)

        tags.rename(video.id, named("two"))
        tags.rename(female.id, named("two"))

        assertEquals(1, uses(MediaKind.VIDEO).size)
        assertEquals(1, uses(MediaKind.AUDIO).size)
        assertEquals(2, uses(MediaKind.IMAGE).size)
    }

    @Test
    fun delete_removesTheTagFromItsFiles() = runTest {
        val tag = tags.create(MediaKind.VIDEO, named("a"))
        tags.attach(listOf("fp1"), listOf(tag.id))

        tags.delete(tag.id)

        assertEquals(emptyList<TagUse>(), uses(MediaKind.VIDEO))
        assertEquals(emptyList<String>(), tagsOf("fp1"))
    }
}
