package com.doggy.clip_manager.feature.audioplayer

import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

private const val MAX_SUBTITLES_OF_A_TRACK = 20
private val SUBTITLE_FORMATS = listOf("vtt", "srt", "lrc")
private val BY_FOLDER_THEN_NAME = compareBy<String, String>(NaturalOrder) { it.folder }.thenBy(NaturalOrder) { it.fileName }

internal data class Subtitle(val path: String, val language: String?)

internal val OpenRequest.File.isWork: Boolean get() = source.name.endsWith(".zip", ignoreCase = true)

internal val String.folder: String get() = substringBeforeLast('/', "")
internal val String.fileName: String get() = substringAfterLast('/')
private val String.stem: String get() = fileName.substringBeforeLast('.')

internal fun isAudio(path: String): Boolean = ViewerKind.of(path) == ViewerKind.AUDIO

internal fun isSubtitle(path: String): Boolean = path.substringAfterLast('.', "").lowercase() in SUBTITLE_FORMATS

internal class VoiceWork(val archive: File, paths: List<String>, private val password: CharArray? = null) {
    private val trackPaths = paths.filter(::isAudio).sortedWith(BY_FOLDER_THEN_NAME)
    private val trackPathSet = trackPaths.toSet()
    private val subtitlesByTrackName: Map<String, List<Subtitle>> = subtitlesByTrackName(paths.filter(::isSubtitle))

    val tracks: List<OpenRequest.File> = trackPaths.map { OpenRequest.File(archived(it)) }
    val pictures: List<FileOperationSource.Archived> =
        paths.filter { ViewerKind.of(it) == ViewerKind.IMAGE }.sortedWith(BY_FOLDER_THEN_NAME).map(::archived)

    fun subtitlesOf(track: String): List<Subtitle> = listOf(track.stem, track.fileName)
        .flatMap { subtitlesByTrackName[comparableName(it)].orEmpty() }
        .distinctBy { it.path }
        .filterNot { it.path.folder != track.folder && "${it.path.folder}/${track.fileName}".trimStart('/') in trackPathSet }
        .map { if (it.language == null) it.copy(language = languageOfFolders(it.path, track)) else it }
        .sortedWith(bestFor(track))
        .take(MAX_SUBTITLES_OF_A_TRACK)

    fun archived(path: String) = FileOperationSource.Archived(archive, path, password)

    private fun subtitlesByTrackName(subtitles: List<String>): Map<String, List<Subtitle>> {
        val trackNames = trackPaths.flatMap { listOf(comparableName(it.stem), comparableName(it.fileName)) }.toSet()
        return subtitles.mapNotNull { path ->
            readingsOf(comparableName(path.stem)).firstOrNull { it.name in trackNames }?.let { it.name to Subtitle(path, it.language) }
        }.groupBy({ it.first }, { it.second })
    }
}

private fun bestFor(track: String): Comparator<Subtitle> = compareBy<Subtitle> { subtitle ->
    when (subtitle.language) {
        KOREAN -> 0
        null -> 1
        else -> 2
    }
}
    .thenBy { it.path.folder != track.folder }
    .thenByDescending { subtitle -> subtitle.path.folder.split('/').toSet().intersect(track.folder.split('/').toSet()).size }
    .thenBy { SUBTITLE_FORMATS.indexOf(it.path.substringAfterLast('.').lowercase()) }
    .thenBy(NaturalOrder) { it.path }

private fun languageOfFolders(subtitle: String, track: String): String? =
    (subtitle.folder.split('/') - track.folder.split('/').toSet()).asReversed().firstNotNullOfOrNull(::languageNamed)
