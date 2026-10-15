package com.doggy.clip_manager.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `file_identity` (`fingerprint` TEXT NOT NULL, `last_known_path` TEXT NOT NULL, " +
                "`size` INTEGER NOT NULL, `mtime_ms` INTEGER NOT NULL, PRIMARY KEY(`fingerprint`))",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_file_identity_last_known_path` ON `file_identity` (`last_known_path`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `favorite` (`fingerprint` TEXT NOT NULL, `kind` TEXT NOT NULL, PRIMARY KEY(`fingerprint`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bookmark` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`fingerprint` TEXT NOT NULL, `kind` TEXT NOT NULL, `position` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmark_fingerprint` ON `bookmark` (`fingerprint`)")
    }
}
