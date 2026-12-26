package com.doggy.clip_manager.feature.favorites

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.model.holding
import com.doggy.clip_manager.core.model.isArchiveEntryKeyOf
import java.io.File

internal enum class FavoriteSection(@StringRes val label: Int, val icon: ImageVector) {
    VIDEOS(R.string.feature_favorites_videos, ClipIcons.Video),
    IMAGES(R.string.feature_favorites_images, ClipIcons.Image),
    AUDIO(R.string.feature_favorites_audio, ClipIcons.Audio),
    FOLDERS(R.string.feature_favorites_folders, ClipIcons.Folder),
}

internal sealed interface FavoriteItem {
    val file: File
    val name: String
    val location: String
    val section: FavoriteSection
    val source: FileOperationSource get() = FileOperationSource.Local(file)

    data class Media(
        override val file: File,
        override val name: String,
        override val location: String,
        val fingerprint: String,
        val kind: MediaKind,
        val thumbnail: File?,
        val archive: File? = null,
        val locked: Boolean = false,
    ) : FavoriteItem {
        override val source: FileOperationSource =
            if (archive == null) FileOperationSource.Local(file) else FileOperationSource.Archived(archive, file.path.removePrefix(archive.path).trim('/'))
        override val section = when (kind) {
            MediaKind.VIDEO -> FavoriteSection.VIDEOS
            MediaKind.IMAGE -> FavoriteSection.IMAGES
            MediaKind.AUDIO -> FavoriteSection.AUDIO
        }

        val request: OpenRequest
            get() = when (val viewer = ViewerKind.of(file.name).takeUnless { it == ViewerKind.UNSUPPORTED } ?: viewerOf(kind)) {
                ViewerKind.VIDEO -> OpenRequest.Video(file.path)
                else -> OpenRequest.File(source, viewer)
            }
    }

    data class Folder(override val file: File, override val location: String) : FavoriteItem {
        override val name: String get() = file.name
        override val section get() = FavoriteSection.FOLDERS
    }
}

private fun viewerOf(kind: MediaKind): ViewerKind = when (kind) {
    MediaKind.VIDEO -> ViewerKind.VIDEO
    MediaKind.AUDIO -> ViewerKind.AUDIO
    MediaKind.IMAGE -> ViewerKind.IMAGE
}

internal data class FavoritesShelf(val items: List<FavoriteItem>, val only: FavoriteSection?) {
    val shown: List<FavoriteItem> = if (only == null) items else items.filter { it.section == only }
}

private val shelfOrder: Comparator<FavoriteItem> =
    compareBy<FavoriteItem> { it.section }.then(compareBy(NaturalOrder) { it.name }).thenBy { it.file.path }

internal class FavoritesOnDisk(private val root: File, private val volumes: List<StorageVolume>, private val archives: ArchiveRepository) {
    suspend fun find(
        infos: Map<String, FileInfo>,
        archived: Map<FileOperationSource.Archived, FileInfo>,
        kinds: Map<String, MediaKind>,
        folders: Set<String>,
    ): List<FavoriteItem> {
        val media = infos.mapNotNull { (path, info) -> kinds[info.fingerprint]?.let { kind -> mediaAt(File(path), info, kind) } }
        val inArchives = archived.entries.groupBy { it.key.archive to it.key.path.substringBeforeLast('/', "") }
            .flatMap { (place, entries) -> mediaInArchive(place.first, place.second, entries, kinds) }
        return (media + inArchives + folders.mapNotNull { folderAt(File(it)) }).sortedWith(shelfOrder)
    }

    private suspend fun mediaInArchive(
        archive: File,
        folder: String,
        entries: List<Map.Entry<FileOperationSource.Archived, FileInfo>>,
        kinds: Map<String, MediaKind>,
    ): List<FavoriteItem.Media> {
        if (!archive.isFile) return emptyList()
        val listing = archives.list(archive, folder)
        val locked = listing.failureReason == ArchiveFailure.PASSWORD_REQUIRED
        val sizes = listing.entries.filterNot { it.isDirectory }.associate { it.path to it.size }
        return entries.mapNotNull { (entry, info) ->
            val held = locked || sizes[entry.path]?.let { isArchiveEntryKeyOf(info.fingerprint, it) } == true
            val kind = kinds[info.fingerprint]
            if (!held || kind == null) return@mapNotNull null
            val place = File(archive, entry.path)
            FavoriteItem.Media(place, info.alias ?: place.name, locationOf(place), info.fingerprint, kind, coverOf(info), archive, locked)
        }
    }

    private fun mediaAt(file: File, info: FileInfo, kind: MediaKind): FavoriteItem.Media? {
        if (!file.isFile) return null
        return FavoriteItem.Media(
            file = file,
            name = info.alias ?: file.name,
            location = locationOf(file),
            fingerprint = info.fingerprint,
            kind = kind,
            thumbnail = coverOf(info) ?: file.takeUnless { kind == MediaKind.AUDIO },
        )
    }

    private fun coverOf(info: FileInfo): File? = info.coverPath?.let(::File)?.takeIf { it.isFile }

    private fun folderAt(dir: File): FavoriteItem.Folder? = if (dir.isDirectory) FavoriteItem.Folder(dir, locationOf(dir)) else null

    private fun locationOf(file: File): String {
        val volume = volumes.holding(file)
        val folders = file.parent.orEmpty().removePrefix((volume?.root ?: root).path).trim('/')
        return listOfNotNull(volume?.label, folders.ifEmpty { null }).joinToString("/")
    }
}
