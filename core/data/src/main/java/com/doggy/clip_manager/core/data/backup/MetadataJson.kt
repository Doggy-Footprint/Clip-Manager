package com.doggy.clip_manager.core.data.backup

import com.doggy.clip_manager.core.data.nestsDeeperThan
import com.doggy.clip_manager.core.database.model.ActorEntity
import com.doggy.clip_manager.core.database.model.ActorFiles
import com.doggy.clip_manager.core.database.model.AliasEntity
import com.doggy.clip_manager.core.database.model.ArchiveEntryEntity
import com.doggy.clip_manager.core.database.model.BookmarkEntity
import com.doggy.clip_manager.core.database.model.CoverEntity
import com.doggy.clip_manager.core.database.model.FavoriteEntity
import com.doggy.clip_manager.core.database.model.FavoriteFolderEntity
import com.doggy.clip_manager.core.database.model.FileContentEntity
import com.doggy.clip_manager.core.database.model.GroupedFiles
import com.doggy.clip_manager.core.database.model.MetadataSnapshot
import com.doggy.clip_manager.core.database.model.RecentPlaybackEntity
import com.doggy.clip_manager.core.database.model.TagEntity
import com.doggy.clip_manager.core.database.model.TaggedFiles
import com.doggy.clip_manager.core.database.model.VoteEntity
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagGender
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

private const val FORMAT = "clip-manager-metadata"
private const val VERSION = 1
private const val DEEPEST_NESTING = 16

internal sealed interface ParsedBackup {
    class Readable(val snapshot: MetadataSnapshot) : ParsedBackup

    class LaterVersion(val version: Int) : ParsedBackup

    data object Unreadable : ParsedBackup
}

internal object MetadataJson {
    fun write(snapshot: MetadataSnapshot): String = JSONObject()
        .put("format", FORMAT)
        .put("version", VERSION)
        .put("contents", snapshot.contents.toArray { of("fingerprint" to it.fingerprint, "size" to it.size) })
        .put("favorites", snapshot.favorites.toArray { of("fingerprint" to it.fingerprint, "kind" to it.kind) })
        .put("favoriteFolders", snapshot.favoriteFolders.toArray { it.path })
        .put(
            "bookmarks",
            snapshot.bookmarks.toArray {
                of("fingerprint" to it.fingerprint, "kind" to it.kind, "position" to it.position, "name" to it.name)
            },
        )
        .put(
            "tags",
            snapshot.tags.toArray { (tag, files) ->
                of(
                    "kind" to tag.kind.name,
                    "gender" to tag.gender.name,
                    "name" to tag.name,
                    "starred" to tag.starred,
                    "files" to JSONArray(files),
                )
            },
        )
        .put("actors", snapshot.actors.toArray { (actor, files) -> of("name" to actor.name, "files" to JSONArray(files)) })
        .put("votes", snapshot.votes.toArray { of("fingerprint" to it.fingerprint, "likes" to it.likes, "dislikes" to it.dislikes) })
        .put("aliases", snapshot.aliases.toArray { of("fingerprint" to it.fingerprint, "name" to it.name) })
        .put("covers", snapshot.covers.toArray { of("fingerprint" to it.fingerprint, "path" to it.path) })
        .put("groups", snapshot.groups.toArray { (kind, files) -> of("kind" to kind.name, "files" to JSONArray(files)) })
        .put(
            "recents",
            snapshot.recents.toArray {
                of(
                    "path" to it.path,
                    "position" to it.lastPositionMs,
                    "playedAt" to it.playedAtMs,
                    "fingerprint" to it.fingerprint,
                )
            },
        )
        .put(
            "archiveEntries",
            snapshot.archiveEntries.toArray { of("archive" to it.archiveFingerprint, "path" to it.entryPath, "fingerprint" to it.entryKey) },
        )
        .toString()

    fun read(json: String): ParsedBackup = try {
        require(!nestsDeeperThan(DEEPEST_NESTING, json))
        val root = JSONObject(json)
        val version = root.getInt("version")
        when {
            root.getString("format") != FORMAT || version < 1 -> ParsedBackup.Unreadable
            version > VERSION -> ParsedBackup.LaterVersion(version)
            else -> ParsedBackup.Readable(snapshotOf(root))
        }
    } catch (_: IOException) {
        ParsedBackup.Unreadable
    } catch (_: JSONException) {
        ParsedBackup.Unreadable
    } catch (_: IllegalArgumentException) {
        ParsedBackup.Unreadable
    }

    private fun snapshotOf(root: JSONObject) = MetadataSnapshot(
        contents = root.objects("contents") { FileContentEntity(getString("fingerprint"), getLong("size")) },
        favorites = root.objects("favorites") { FavoriteEntity(getString("fingerprint"), kind().name) },
        favoriteFolders = root.strings("favoriteFolders").map(::FavoriteFolderEntity),
        bookmarks = root.objects("bookmarks") {
            BookmarkEntity(
                fingerprint = getString("fingerprint"),
                kind = kind().name,
                position = getLong("position"),
                name = stringOrNull("name"),
            )
        },
        tags = root.objects("tags") {
            val gender = TagGender.valueOf(getString("gender"))
            TaggedFiles(TagEntity.of(kind(), gender, label(), getBoolean("starred")), strings("files"))
        },
        actors = root.objects("actors") { ActorFiles(ActorEntity.of(label()), strings("files")) },
        votes = root.objects("votes") { VoteEntity(getString("fingerprint"), voteCount("likes"), voteCount("dislikes")) },
        aliases = root.objects("aliases") { AliasEntity(getString("fingerprint"), getString("name")) },
        covers = root.objects("covers") { CoverEntity(getString("fingerprint"), getString("path")) },
        groups = root.objects("groups") { GroupedFiles(kind(), strings("files")) },
        recents = root.objects("recents") {
            RecentPlaybackEntity(getString("path"), getLong("position"), getLong("playedAt"), stringOrNull("fingerprint"))
        },
        archiveEntries = if (!root.has("archiveEntries")) emptyList() else root.objects("archiveEntries") {
            ArchiveEntryEntity(getString("archive"), getString("path"), getString("fingerprint"))
        },
    )

    private fun of(vararg values: Pair<String, Any?>) = JSONObject().apply { values.forEach { (name, value) -> put(name, value) } }

    private fun <T> List<T>.toArray(element: (T) -> Any) = JSONArray().also { array -> forEach { array.put(element(it)) } }

    private fun <T> JSONObject.objects(name: String, parse: JSONObject.() -> T): List<T> =
        getJSONArray(name).let { array -> List(array.length()) { array.getJSONObject(it).parse() } }

    private fun JSONObject.strings(name: String): List<String> =
        getJSONArray(name).let { array -> List(array.length(), array::getString) }

    private fun JSONObject.stringOrNull(name: String): String? = if (isNull(name)) null else getString(name)

    private fun JSONObject.kind(): MediaKind = MediaKind.valueOf(getString("kind"))

    private fun JSONObject.label(): LabelName = requireNotNull(LabelName.parse(getString("name")))

    private fun JSONObject.voteCount(name: String): Int = getInt(name).also { require(it >= 0) }
}
