package com.doggy.clip_manager.core.data.repository

interface MediaIdentityRepository {
    suspend fun resolve(path: String): String?

    suspend fun onMoved(from: String, to: String)

    suspend fun onGone(paths: Collection<String>) = Unit
}
