package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.repository.ActorRepository
import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.ActorUse
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.matchKeyOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TestActorRepository(private val store: TestMetadataStore = TestMetadataStore()) : ActorRepository {
    override fun observeActors(): Flow<List<ActorUse>> = store.state.map { state ->
        state.actors.map { actor -> ActorUse(actor, state.actorLinks.count { it.labelId == actor.id }) }
            .sortedWith(compareByDescending<ActorUse> { it.useCount }.thenBy { matchKeyOf(it.actor.name) })
    }

    override suspend fun create(name: LabelName): Actor = find(name) ?: Actor(store.newId(), name.text).also { actor ->
        store.change { copy(actors = actors + actor) }
    }

    private fun find(name: LabelName): Actor? = store.state.value.actors.firstOrNull { matchKeyOf(it.name) == name.matchKey }

    override suspend fun rename(id: Long, name: LabelName) {
        if (store.state.value.actors.none { it.id == id }) return
        val absorbed = find(name)?.takeIf { it.id != id }
        store.change {
            copy(
                actors = actors.filterNot { it.id == absorbed?.id }.map { if (it.id == id) it.copy(name = name.text) else it },
                actorLinks = if (absorbed == null) actorLinks else actorLinks.merging(from = absorbed.id, into = id),
            )
        }
    }

    override suspend fun delete(id: Long) = store.change {
        copy(actors = actors.filterNot { it.id == id }, actorLinks = actorLinks.filterNotTo(mutableSetOf()) { it.labelId == id })
    }

    override suspend fun attach(fingerprints: Collection<String>, actorIds: Collection<Long>) = store.change {
        copy(actorLinks = actorLinks + linksOf(fingerprints, actorIds.filter { id -> actors.any { it.id == id } }))
    }

    override suspend fun detach(fingerprints: Collection<String>, actorIds: Collection<Long>) = store.change {
        copy(actorLinks = actorLinks - linksOf(fingerprints, actorIds))
    }
}
