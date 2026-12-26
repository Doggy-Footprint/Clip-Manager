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

val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        LABEL_AND_DETAIL_TABLES.forEach(db::execSQL)
        db.execSQL("INSERT INTO `file_content` (`fingerprint`, `size`) SELECT `fingerprint`, `size` FROM `file_identity`")
        db.execSQL("ALTER TABLE `file_identity` RENAME TO `file_identity_v2`")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `file_identity` (`path` TEXT NOT NULL, `fingerprint` TEXT NOT NULL, " +
                "`size` INTEGER NOT NULL, `mtime_ms` INTEGER NOT NULL, PRIMARY KEY(`path`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_file_identity_fingerprint` ON `file_identity` (`fingerprint`)")
        db.execSQL(
            "INSERT INTO `file_identity` (`path`, `fingerprint`, `size`, `mtime_ms`) " +
                "SELECT `last_known_path`, `fingerprint`, `size`, `mtime_ms` FROM `file_identity_v2`",
        )
        db.execSQL("DROP TABLE `file_identity_v2`")
        db.execSQL("ALTER TABLE `bookmark` ADD COLUMN `name` TEXT")
        db.execSQL("ALTER TABLE `recent_playback` ADD COLUMN `fingerprint` TEXT")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recent_playback_fingerprint` ON `recent_playback` (`fingerprint`)")
        db.execSQL(
            "UPDATE `recent_playback` SET `fingerprint` = " +
                "(SELECT `fingerprint` FROM `file_identity` WHERE `file_identity`.`path` = `recent_playback`.`path`)",
        )
    }
}

val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `archive_entry` (`fingerprint` TEXT NOT NULL, `entry_path` TEXT NOT NULL, " +
                "`entry_key` TEXT NOT NULL, PRIMARY KEY(`fingerprint`, `entry_path`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_archive_entry_entry_key` ON `archive_entry` (`entry_key`)")
    }
}

private val LABEL_AND_DETAIL_TABLES = listOf(
    "CREATE TABLE IF NOT EXISTS `file_content` (`fingerprint` TEXT NOT NULL, `size` INTEGER NOT NULL, PRIMARY KEY(`fingerprint`))",
    "CREATE TABLE IF NOT EXISTS `favorite_folder` (`path` TEXT NOT NULL, PRIMARY KEY(`path`))",
    "CREATE TABLE IF NOT EXISTS `tag` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, " +
        "`gender` TEXT NOT NULL, `name` TEXT NOT NULL, `match_key` TEXT NOT NULL, `starred` INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_tag_kind_gender_match_key` ON `tag` (`kind`, `gender`, `match_key`)",
    "CREATE TABLE IF NOT EXISTS `file_tag` (`fingerprint` TEXT NOT NULL, `tag_id` INTEGER NOT NULL, " +
        "PRIMARY KEY(`fingerprint`, `tag_id`), FOREIGN KEY(`tag_id`) REFERENCES `tag`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_file_tag_tag_id` ON `file_tag` (`tag_id`)",
    "CREATE TABLE IF NOT EXISTS `actor` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `match_key` TEXT NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_actor_match_key` ON `actor` (`match_key`)",
    "CREATE TABLE IF NOT EXISTS `file_actor` (`fingerprint` TEXT NOT NULL, `actor_id` INTEGER NOT NULL, " +
        "PRIMARY KEY(`fingerprint`, `actor_id`), FOREIGN KEY(`actor_id`) REFERENCES `actor`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_file_actor_actor_id` ON `file_actor` (`actor_id`)",
    "CREATE TABLE IF NOT EXISTS `vote` (`fingerprint` TEXT NOT NULL, `likes` INTEGER NOT NULL, `dislikes` INTEGER NOT NULL, " +
        "PRIMARY KEY(`fingerprint`))",
    "CREATE TABLE IF NOT EXISTS `alias` (`fingerprint` TEXT NOT NULL, `name` TEXT NOT NULL, PRIMARY KEY(`fingerprint`))",
    "CREATE TABLE IF NOT EXISTS `cover` (`fingerprint` TEXT NOT NULL, `path` TEXT NOT NULL, PRIMARY KEY(`fingerprint`))",
    "CREATE TABLE IF NOT EXISTS `merge_group` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL)",
    "CREATE TABLE IF NOT EXISTS `merge_member` (`fingerprint` TEXT NOT NULL, `group_id` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
        "PRIMARY KEY(`fingerprint`), FOREIGN KEY(`group_id`) REFERENCES `merge_group`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_merge_member_group_id` ON `merge_member` (`group_id`)",
)
