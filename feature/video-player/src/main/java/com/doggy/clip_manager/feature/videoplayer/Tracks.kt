package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.feature.videoplayer.engine.MediaTrack
import java.util.Locale
import java.util.MissingResourceException

internal sealed interface SubtitleChoice {
    data object Off : SubtitleChoice
    data class External(val key: String) : SubtitleChoice
    data class Embedded(val streamIndex: Int) : SubtitleChoice
}

internal data class TrackChoices(
    val audio: List<MediaTrack> = emptyList(),
    val selectedAudio: Int? = null,
    val subtitles: List<MediaTrack> = emptyList(),
    val externalSubtitles: List<ExternalSubtitles> = emptyList(),
    val subtitle: SubtitleChoice = SubtitleChoice.Off,
    val subtitleOffsetMs: Long = 0L,
)

internal fun preferredSubtitle(subtitles: List<MediaTrack>, deviceLanguage: String): SubtitleChoice {
    val playable = subtitles.filter { it.playable }
    val device = languageCode(deviceLanguage)
    val pick = playable.firstOrNull { it.forced }
        ?: playable.firstOrNull { device != null && languageCode(it.language) == device }
        ?: playable.firstOrNull { it.isDefault }
    return pick?.let { SubtitleChoice.Embedded(it.streamIndex) } ?: SubtitleChoice.Off
}

private val BIBLIOGRAPHIC_CODES = mapOf(
    "alb" to "sqi", "arm" to "hye", "baq" to "eus", "bur" to "mya", "chi" to "zho", "cze" to "ces",
    "dut" to "nld", "fre" to "fra", "geo" to "kat", "ger" to "deu", "gre" to "ell", "ice" to "isl",
    "mac" to "mkd", "mao" to "mri", "may" to "msa", "per" to "fas", "rum" to "ron", "slo" to "slk",
    "tib" to "bod", "wel" to "cym",
)

private val LANGUAGES_BY_ISO3: Map<String, String> by lazy {
    Locale.getISOLanguages().mapNotNull { code -> iso3(code)?.let { it to code } }.toMap()
}

private fun iso3(code: String): String? = try {
    Locale.forLanguageTag(code).isO3Language.ifEmpty { null }
} catch (_: MissingResourceException) {
    null
}

private fun languageKey(code: String?): String? =
    code?.trim()?.lowercase(Locale.ROOT)?.substringBefore('-')?.substringBefore('_')?.takeUnless { it.isEmpty() || it == "und" }

internal fun languageCode(code: String?): String? {
    val key = languageKey(code) ?: return null
    return if (key.length == 2) key else LANGUAGES_BY_ISO3[BIBLIOGRAPHIC_CODES[key] ?: key]
}

internal fun languageName(code: String?, display: Locale = Locale.KOREAN): String? {
    languageKey(code) ?: return null
    val language = languageCode(code)
    val name = language?.let { Locale.forLanguageTag(it).getDisplayLanguage(display) }
    return name?.takeUnless { it.isEmpty() || it.equals(language, ignoreCase = true) } ?: code
}

@Composable
internal fun trackLabel(track: MediaTrack, number: Int): String {
    val fallback = stringResource(R.string.feature_video_player_track_number, number)
    return listOfNotNull(track.title, languageName(track.language)).distinct().joinToString(" · ").ifEmpty { fallback }
}
