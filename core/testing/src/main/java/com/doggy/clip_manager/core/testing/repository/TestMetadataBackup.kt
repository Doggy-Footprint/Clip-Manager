package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.backup.MetadataBackup
import com.doggy.clip_manager.core.data.backup.MetadataImport

class TestMetadataBackup(var exported: String = "{}", var importResult: MetadataImport = MetadataImport.Merged) : MetadataBackup {
    val imported = mutableListOf<String>()

    override suspend fun export(): String = exported

    override suspend fun import(json: String): MetadataImport {
        imported += json
        return importResult
    }
}
