package com.doggy.clip_manager.core.data.repository

interface MediaIdentityRepository {
    /** Fingerprint of the file at [path], or null if it cannot be read. Never throws for I/O failures. */
    suspend fun resolve(path: String): String?

    suspend fun onMoved(from: String, to: String)
}
