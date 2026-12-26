package com.doggy.clip_manager.core.database

internal enum class FingerprintTable(
    private val table: String,
    private val columns: String,
    val carriedToEdits: Boolean = false,
    private val onlyWhere: String = "1",
) {
    FAVORITE("favorite", "kind", carriedToEdits = true),
    BOOKMARK(
        "bookmark",
        "kind, position, name",
        onlyWhere = "position NOT IN (SELECT position FROM bookmark WHERE fingerprint = ?2)",
    ),
    TAG("file_tag", "tag_id", carriedToEdits = true),
    ACTOR("file_actor", "actor_id", carriedToEdits = true),
    VOTE("vote", "likes, dislikes"),
    ALIAS("alias", "name"),
    COVER("cover", "path"),
    MERGE_MEMBER("merge_member", "group_id, position"),
    ARCHIVE_ENTRY("archive_entry", "entry_path, entry_key"),
    ;

    val copy: String
        get() = "INSERT OR IGNORE INTO $table (fingerprint, $columns) SELECT ?2, $columns FROM $table WHERE fingerprint = ?1 AND $onlyWhere"

    val clear: String get() = "DELETE FROM $table WHERE fingerprint = ?1"
}

internal enum class PathTable(private val table: String) {
    IDENTITY("file_identity"),
    RECENT_PLAYBACK("recent_playback"),
    FAVORITE_FOLDER("favorite_folder"),
    COVER("cover"),
    ;

    val move: String
        get() = "UPDATE OR REPLACE $table SET path = ?2 || substr(path, length(?1) + 1) " +
            "WHERE path = ?1 OR substr(path, 1, length(?1) + 1) = ?1 || '/'"
}
