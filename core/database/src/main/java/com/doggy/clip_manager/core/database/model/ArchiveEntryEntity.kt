package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

@Entity(tableName = "archive_entry", primaryKeys = ["fingerprint", "entry_path"], indices = [Index(value = ["entry_key"])])
data class ArchiveEntryEntity(
    @ColumnInfo(name = "fingerprint") val archiveFingerprint: String,
    @ColumnInfo(name = "entry_path") val entryPath: String,
    @ColumnInfo(name = "entry_key") val entryKey: String,
)
