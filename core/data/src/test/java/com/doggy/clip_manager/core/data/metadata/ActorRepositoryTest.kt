package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.repository.ActorRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActorRepositoryTest {
    private lateinit var db: ClipDatabase
    private lateinit var actors: ActorRepository

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        actors = db.actorRepository()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun namesAndCounts() = actors.observeActors().first().map { it.actor.name to it.useCount }

    private suspend fun actorsOf(fingerprint: String) = db.fileInfoRepository().observe(fingerprint).first().actors.map { it.name }

    @Test
    fun create_anotherSpellingOfTheSameName_returnsTheSameActor() = runTest {
        val first = actors.create(named("Kim_Min"))

        assertEquals(first, actors.create(named("kim min")))
        assertEquals(listOf("Kim_Min" to 0), namesAndCounts())
    }

    @Test
    fun observeActors_listsTheMostUsedFirstThenByName() = runTest {
        val (b, a, c) = listOf("b", "A", "c").map { actors.create(named(it)).id }
        actors.attach(listOf("fp1", "fp2"), listOf(c))
        actors.attach(listOf("fp1"), listOf(a, b))

        assertEquals(listOf("c" to 2, "A" to 1, "b" to 1), namesAndCounts())
    }

    @Test
    fun rename_toANameInUse_mergesBothActorsAndTheirFiles() = runTest {
        val typo = actors.create(named("Kmi"))
        val right = actors.create(named("Kim"))
        actors.attach(listOf("fp1", "fp2"), listOf(typo.id))
        actors.attach(listOf("fp2", "fp3"), listOf(right.id))

        actors.rename(typo.id, named("Kim"))

        assertEquals(listOf("Kim" to 3), namesAndCounts())
        for (fingerprint in listOf("fp1", "fp2", "fp3")) assertEquals(fingerprint, listOf("Kim"), actorsOf(fingerprint))
    }

    @Test
    fun detachAndDelete_removeTheActorFromFiles() = runTest {
        val kim = actors.create(named("Kim"))
        val lee = actors.create(named("Lee"))
        actors.attach(listOf("fp1", "fp2"), listOf(kim.id, lee.id))

        actors.detach(listOf("fp1"), listOf(kim.id))
        actors.delete(lee.id)

        assertEquals(emptyList<String>(), actorsOf("fp1"))
        assertEquals(listOf("Kim"), actorsOf("fp2"))
    }
}
