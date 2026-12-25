package com.doggy.clip_manager.core.data.backup

import com.doggy.clip_manager.core.database.dao.MetadataSnapshotDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface MetadataImport {
    data object Merged : MetadataImport

    data class UnsupportedVersion(val version: Int) : MetadataImport

    data object Unreadable : MetadataImport
}

interface MetadataBackup {
    suspend fun export(): String

    suspend fun import(json: String): MetadataImport
}

internal class JsonMetadataBackup @Inject constructor(private val dao: MetadataSnapshotDao) : MetadataBackup {
    override suspend fun export(): String = withContext(Dispatchers.Default) { MetadataJson.write(dao.read()) }

    override suspend fun import(json: String): MetadataImport = withContext(Dispatchers.Default) {
        when (val parsed = MetadataJson.read(json)) {
            is ParsedBackup.Readable -> {
                dao.merge(parsed.snapshot)
                MetadataImport.Merged
            }
            is ParsedBackup.LaterVersion -> MetadataImport.UnsupportedVersion(parsed.version)
            ParsedBackup.Unreadable -> MetadataImport.Unreadable
        }
    }
}
