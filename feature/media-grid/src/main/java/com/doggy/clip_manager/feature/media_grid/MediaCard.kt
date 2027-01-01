package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MergeGroup
import com.doggy.clip_manager.core.model.Tag
import com.doggy.clip_manager.core.model.matchKeyOf
import com.doggy.clip_manager.core.model.presentIn

internal data class CardFile(val entry: MediaEntry, val info: FileInfo? = null) {
    val key: String get() = entry.filePath ?: entry.uri
    val name: String get() = info?.alias ?: entry.displayName
    val tags: List<Tag> get() = info?.tags.orEmpty().filter { it.kind == entry.kind }

    fun isAt(key: String): Boolean = entry.filePath == key || entry.uri == key
}

internal data class MediaCard(val files: List<CardFile>) {
    constructor(entry: MediaEntry, info: FileInfo? = null) : this(listOf(CardFile(entry, info)))

    init {
        require(files.isNotEmpty()) { "a card shows at least one file" }
    }

    val entry: MediaEntry = files.first().entry
    val kind: MediaKind get() = entry.kind
    val name: String = files.first().name
    val otherFiles: Int = files.size - 1
    val sizeBytes: Long = files.sumOf { it.entry.sizeBytes }
    val lengthMs: Long? = files.mapNotNull { it.entry.durationMs }.takeIf { it.isNotEmpty() }?.sum()
    val modifiedSeconds: Long = files.maxOf { it.entry.dateModifiedSeconds }
    val score: Int = files.sumOf { it.info?.votes?.score ?: 0 }
    val favorite: Boolean = files.all { it.info?.favorite == true }
    val coverPath: String? = files.first().info?.coverPath
    val tags: List<Tag> = files.flatMap { it.tags }.distinctBy { it.id }
    val actors: List<Actor> = files.flatMap { it.info?.actors.orEmpty() }.distinctBy { it.id }
    val sources: List<FileOperationSource> get() = files.map { it.entry.toSource() }

    val searchKey: String by lazy {
        val names = files.flatMap { listOfNotNull(it.entry.displayName, it.info?.alias) }
        (names + files.flatMap { it.entry.folderNames + listOfNotNull(it.entry.artist) } + tags.map { it.name } + actors.map { it.name }).joinToString("\n") { matchKeyOf(it) }
    }
}

internal data class MediaLibrary(
    val entries: List<MediaEntry>,
    val infoByPath: Map<String, FileInfo> = emptyMap(),
    val groups: List<MergeGroup> = emptyList(),
) {
    fun cards(query: GridQuery): List<MediaCard> = arranged(query.folders, query.sort).matching(query.filter)

    fun arranged(folders: Set<String>, sort: SortOrder): List<MediaCard> =
        grouped(entries.filter { it.isInside(folders) }.map { CardFile(it, infoByPath[it.filePath]) }).sortedWith(sort.comparator)

    private fun grouped(files: List<CardFile>): List<MediaCard> {
        val byFingerprint = HashMap<String, CardFile>()
        files.asReversed().forEach { file -> file.info?.let { byFingerprint[it.fingerprint] = file } }
        val members = groups.presentIn(byFingerprint.keys).map { group -> group.fingerprints.map(byFingerprint::getValue) }
        val groupByFirst = members.associateBy { it.first().entry.uri }
        val hidden = members.flatMapTo(HashSet()) { group -> group.drop(1).map { it.entry.uri } }
        return files.filterNot { it.entry.uri in hidden }.map { MediaCard(groupByFirst[it.entry.uri] ?: listOf(it)) }
    }
}

private val VOLUME_ROOT = Regex("^/storage/(emulated/)?[^/]+/")

internal val MediaEntry.folderNames: List<String>
    get() = filePath?.replaceFirst(VOLUME_ROOT, "")?.split('/')?.dropLast(1)?.filter { it.isNotEmpty() }.orEmpty()

private fun MediaEntry.isInside(folders: Set<String>): Boolean {
    if (folders.isEmpty()) return true
    val path = filePath ?: return false
    return folders.any { path.isBelow(it) }
}

internal fun String.isBelow(folder: String): Boolean = startsWith(folder.trimEnd('/') + "/")

private val SortOrder.comparator: Comparator<MediaCard>
    get() {
        val byKey: Comparator<MediaCard> = when (key) {
            GridSort.VOTES -> compareBy { it.score }
            GridSort.NAME -> compareBy(NaturalOrder) { it.name }
            GridSort.MODIFIED -> compareBy { it.modifiedSeconds }
            GridSort.SIZE -> compareBy { it.sizeBytes }
            GridSort.LENGTH -> compareBy { it.lengthMs ?: 0L }
            GridSort.PLAYED -> Comparator { _, _ -> 0 }
        }
        val directed = if (descending) byKey.reversed() else byKey
        val undatedLast = compareBy<MediaCard> { key == GridSort.MODIFIED && it.modifiedSeconds <= 0 }
        return undatedLast.then(directed).thenBy(NaturalOrder) { it.name }.thenBy { it.files.first().key }
    }
