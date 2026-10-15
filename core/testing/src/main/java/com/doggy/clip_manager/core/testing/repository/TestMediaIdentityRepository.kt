package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository

class TestMediaIdentityRepository(initial: Map<String, String> = emptyMap()) : MediaIdentityRepository {
    private val fingerprints = initial.toMutableMap()

    val moves = mutableListOf<Pair<String, String>>()

    fun setFingerprint(path: String, fingerprint: String?) {
        if (fingerprint == null) fingerprints.remove(path) else fingerprints[path] = fingerprint
    }

    override suspend fun resolve(path: String): String? = fingerprints[path]

    override suspend fun onMoved(from: String, to: String) {
        moves += from to to
        fingerprints.remove(from)?.let { fingerprints[to] = it }
    }
}
