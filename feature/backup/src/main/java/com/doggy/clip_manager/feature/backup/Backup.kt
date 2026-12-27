package com.doggy.clip_manager.feature.backup

import androidx.annotation.StringRes
import com.doggy.clip_manager.core.extension.BackupPart
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import com.doggy.clip_manager.core.model.folderPath
import kotlinx.serialization.Serializable

internal class Backup(
    val createdAtMillis: Long,
    val metadata: String,
    val settings: SavedSettings,
    val parts: Map<String, String>,
    val missingParts: List<String>,
)

@Serializable
internal data class SavedSettings(
    val themeMode: ThemeMode? = null,
    val viewerBackground: ViewerBackground? = null,
    val voiceFolders: List<String> = emptyList(),
) {
    init {
        voiceFolders.forEach(::folderPath)
    }
}

internal enum class Holding(val listName: String, @param:StringRes val label: Int) {
    TAGS("tags", R.string.feature_backup_holding_tags),
    ACTORS("actors", R.string.feature_backup_holding_actors),
    FAVORITES("favorites", R.string.feature_backup_holding_favorites),
    FAVORITE_FOLDERS("favoriteFolders", R.string.feature_backup_holding_favorite_folders),
    VOTES("votes", R.string.feature_backup_holding_votes),
    ALIASES("aliases", R.string.feature_backup_holding_aliases),
    BOOKMARKS("bookmarks", R.string.feature_backup_holding_bookmarks),
    GROUPS("groups", R.string.feature_backup_holding_groups),
    COVERS("covers", R.string.feature_backup_holding_covers),
    RECENTS("recents", R.string.feature_backup_holding_recents),
}

internal enum class Refusal(@param:StringRes val reason: Int) {
    FOREIGN(R.string.feature_backup_refused_foreign),
    DAMAGED(R.string.feature_backup_refused_damaged),
    NEWER(R.string.feature_backup_refused_newer),
}

internal class PartFailure(val partId: String?, val reason: String)

internal fun Set<BackupPart>.byId(): Map<String, BackupPart> = sortedBy { it.id }.associateBy { it.id }.also { parts ->
    check(parts.size == size) { "backup parts share an id: ${map { it.id }.sorted()}" }
}
