package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository

class TestMediaIdentityRepository(
    initial: Map<String, String> = emptyMap(),
    private val store: TestMetadataStore = TestMetadataStore(),
) : MediaIdentityRepository {
    val moves = mutableListOf<Pair<String, String>>()

    init {
        initial.forEach { (path, fingerprint) -> store.identify(path, fingerprint) }
    }

    fun setFingerprint(path: String, fingerprint: String?) = store.identify(path, fingerprint)

    override suspend fun resolve(path: String): String? = store.state.value.fingerprints[path]

    override suspend fun onGone(paths: Collection<String>) = store.change {
        copy(fingerprints = fingerprints.filterKeys { known -> paths.none { known == it || known.startsWith("$it/") } })
    }

    override suspend fun onMoved(from: String, to: String) {
        moves += from to to
        store.change {
            val (moving, staying) = fingerprints.entries.partition { movedPath(it.key, from, to) != it.key }
            copy(
                fingerprints = staying.associate { it.toPair() } + moving.associate { movedPath(it.key, from, to) to it.value },
                favoriteFolders = favoriteFolders.mapTo(mutableSetOf()) { movedPath(it, from, to) },
                covers = covers.mapValues { movedPath(it.value, from, to) },
            )
        }
    }
}
