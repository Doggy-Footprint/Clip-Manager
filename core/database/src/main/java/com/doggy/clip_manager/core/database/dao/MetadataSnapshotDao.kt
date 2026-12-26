package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.database.model.ActorEntity
import com.doggy.clip_manager.core.database.model.ActorFiles
import com.doggy.clip_manager.core.database.model.AliasEntity
import com.doggy.clip_manager.core.database.model.ArchiveEntryEntity
import com.doggy.clip_manager.core.database.model.BookmarkEntity
import com.doggy.clip_manager.core.database.model.CoverEntity
import com.doggy.clip_manager.core.database.model.FavoriteEntity
import com.doggy.clip_manager.core.database.model.FavoriteFolderEntity
import com.doggy.clip_manager.core.database.model.FileActorEntity
import com.doggy.clip_manager.core.database.model.FileContentEntity
import com.doggy.clip_manager.core.database.model.FileTagEntity
import com.doggy.clip_manager.core.database.model.GroupedFiles
import com.doggy.clip_manager.core.database.model.MergeGroupRow
import com.doggy.clip_manager.core.database.model.MetadataSnapshot
import com.doggy.clip_manager.core.database.model.RecentPlaybackEntity
import com.doggy.clip_manager.core.database.model.TagEntity
import com.doggy.clip_manager.core.database.model.TaggedFiles
import com.doggy.clip_manager.core.database.model.VoteEntity
import com.doggy.clip_manager.core.database.model.asExternalModel

@Dao
abstract class MetadataSnapshotDao(private val database: ClipDatabase) {
    @Query("SELECT * FROM file_content ORDER BY fingerprint")
    protected abstract suspend fun contents(): List<FileContentEntity>

    @Query("SELECT * FROM favorite ORDER BY fingerprint")
    protected abstract suspend fun favorites(): List<FavoriteEntity>

    @Query("SELECT * FROM favorite_folder ORDER BY path")
    protected abstract suspend fun favoriteFolders(): List<FavoriteFolderEntity>

    @Query("SELECT * FROM bookmark ORDER BY fingerprint, position, id")
    protected abstract suspend fun bookmarks(): List<BookmarkEntity>

    @Query("SELECT * FROM tag ORDER BY kind, gender, match_key")
    protected abstract suspend fun tags(): List<TagEntity>

    @Query("SELECT * FROM file_tag ORDER BY fingerprint")
    protected abstract suspend fun fileTags(): List<FileTagEntity>

    @Query("SELECT * FROM actor ORDER BY match_key")
    protected abstract suspend fun actors(): List<ActorEntity>

    @Query("SELECT * FROM file_actor ORDER BY fingerprint")
    protected abstract suspend fun fileActors(): List<FileActorEntity>

    @Query("SELECT * FROM vote ORDER BY fingerprint")
    protected abstract suspend fun votes(): List<VoteEntity>

    @Query("SELECT * FROM alias ORDER BY fingerprint")
    protected abstract suspend fun aliases(): List<AliasEntity>

    @Query("SELECT * FROM cover ORDER BY fingerprint")
    protected abstract suspend fun covers(): List<CoverEntity>

    @Transaction
    @Query("SELECT * FROM merge_group ORDER BY id")
    protected abstract suspend fun groups(): List<MergeGroupRow>

    @Query("SELECT fingerprint FROM merge_member")
    protected abstract suspend fun groupedFingerprints(): List<String>

    @Query("SELECT * FROM recent_playback ORDER BY path")
    protected abstract suspend fun recents(): List<RecentPlaybackEntity>

    @Query("SELECT * FROM archive_entry WHERE entry_key IN (SELECT fingerprint FROM favorite) ORDER BY fingerprint, entry_path")
    protected abstract suspend fun favoritesInArchives(): List<ArchiveEntryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun addContents(contents: List<FileContentEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun addFavorites(favorites: List<FavoriteEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun addFavoriteFolders(folders: List<FavoriteFolderEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun addCovers(covers: List<CoverEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun addArchiveEntries(entries: List<ArchiveEntryEntity>)

    @Upsert
    protected abstract suspend fun replaceVotes(votes: List<VoteEntity>)

    @Upsert
    protected abstract suspend fun replaceAliases(aliases: List<AliasEntity>)

    @Query(
        "INSERT INTO bookmark (fingerprint, kind, position, name) SELECT :fingerprint, :kind, :position, :name " +
            "WHERE NOT EXISTS (SELECT 1 FROM bookmark WHERE fingerprint = :fingerprint AND position = :position)",
    )
    protected abstract suspend fun addBookmark(fingerprint: String, kind: String, position: Long, name: String?)

    @Query("UPDATE bookmark SET name = :name WHERE fingerprint = :fingerprint AND position = :position AND name IS NULL")
    protected abstract suspend fun nameUnnamedBookmark(fingerprint: String, position: Long, name: String?)

    @Query(
        "INSERT OR REPLACE INTO recent_playback (path, last_position_ms, played_at_ms, fingerprint) " +
            "SELECT :path, :positionMs, :playedAtMs, :fingerprint " +
            "WHERE NOT EXISTS (SELECT 1 FROM recent_playback WHERE path = :path AND played_at_ms >= :playedAtMs)",
    )
    protected abstract suspend fun addRecent(path: String, positionMs: Long, playedAtMs: Long, fingerprint: String?)

    @Transaction
    open suspend fun read(): MetadataSnapshot {
        val filesByTag = fileTags().groupBy({ it.tagId }, { it.fingerprint })
        val filesByActor = fileActors().groupBy({ it.actorId }, { it.fingerprint })
        return MetadataSnapshot(
            contents = contents(),
            favorites = favorites(),
            favoriteFolders = favoriteFolders(),
            bookmarks = bookmarks(),
            tags = tags().map { TaggedFiles(it, filesByTag[it.id].orEmpty()) },
            actors = actors().map { ActorFiles(it, filesByActor[it.id].orEmpty()) },
            votes = votes(),
            aliases = aliases(),
            covers = covers(),
            groups = groups().map { it.asExternalModel() }.map { GroupedFiles(it.kind, it.fingerprints) },
            recents = recents(),
            archiveEntries = favoritesInArchives(),
        )
    }

    @Transaction
    open suspend fun merge(snapshot: MetadataSnapshot) {
        addContents(snapshot.contents)
        addFavorites(snapshot.favorites)
        addFavoriteFolders(snapshot.favoriteFolders)
        addCovers(snapshot.covers)
        addArchiveEntries(snapshot.archiveEntries)
        replaceVotes(snapshot.votes)
        replaceAliases(snapshot.aliases)
        for (bookmark in snapshot.bookmarks) {
            addBookmark(bookmark.fingerprint, bookmark.kind, bookmark.position, bookmark.name)
            nameUnnamedBookmark(bookmark.fingerprint, bookmark.position, bookmark.name)
        }
        mergeLabels(snapshot)
        mergeGroups(snapshot.groups)
        for (recent in snapshot.recents) addRecent(recent.path, recent.lastPositionMs, recent.playedAtMs, recent.fingerprint)
    }

    private suspend fun mergeLabels(snapshot: MetadataSnapshot) {
        val tagDao = database.tagDao()
        for ((tag, fingerprints) in snapshot.tags) {
            val id = tagDao.findOrCreate(tag.copy(id = 0)).id
            if (tag.starred) tagDao.setStarred(id, true)
            tagDao.attach(fingerprints, listOf(id))
        }
        val actorDao = database.actorDao()
        for ((actor, fingerprints) in snapshot.actors) actorDao.attach(fingerprints, listOf(actorDao.findOrCreate(actor.copy(id = 0)).id))
    }

    private suspend fun mergeGroups(groups: List<GroupedFiles>) {
        val grouped = groupedFingerprints().toMutableSet()
        for (group in groups.filter { it.fingerprints.none(grouped::contains) }) {
            database.mergeGroupDao().setGroup(group.kind, group.fingerprints, replacing = null)
            grouped += group.fingerprints
        }
    }
}
