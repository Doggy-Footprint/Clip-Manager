package com.doggy.clip_manager.feature.videoplayer

import java.util.Locale

internal data class ParsedTrack(
    val cues: List<SubtitleCue>,
    val id: String? = null,
    val name: String? = id,
    val language: String? = null,
)

internal enum class SubtitleFormat(val extensions: Set<String>, val parse: (String) -> List<ParsedTrack>) {
    SUBRIP(setOf("srt"), { listOf(ParsedTrack(parseSrt(it))) }),
    WEBVTT(setOf("vtt"), { listOf(ParsedTrack(parseVtt(it))) }),
    SUBSTATION_ALPHA(setOf("ass", "ssa"), { listOf(ParsedTrack(parseSubStation(it))) }),
    SAMI(setOf("smi", "sami"), ::parseSami),
    ;

    companion object {
        fun of(fileName: String): SubtitleFormat? {
            val extension = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.ROOT)
            return entries.firstOrNull { extension in it.extensions }
        }
    }
}
