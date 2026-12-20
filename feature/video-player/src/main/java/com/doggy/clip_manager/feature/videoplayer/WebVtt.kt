package com.doggy.clip_manager.feature.videoplayer

private const val VTT_TIME = """(?:(\d+):)?(\d{1,2}):(\d{1,2})\.(\d{1,3})"""
private val VTT_TIMING = Regex("""^$VTT_TIME\s+-->\s+$VTT_TIME""")
private val VTT_TAG = Regex("<[^>]*>")
private val NON_CUE_BLOCKS = setOf("NOTE", "STYLE", "REGION")

internal fun parseVtt(text: String): List<SubtitleCue> = blocks(text).mapNotNull(::vttCue)

private fun blocks(text: String): List<List<String>> {
    val blocks = mutableListOf(mutableListOf<String>())
    text.lines().forEach { line -> if (line.isBlank()) blocks += mutableListOf<String>() else blocks.last() += line }
    return blocks.filter { it.isNotEmpty() }
}

private fun vttCue(block: List<String>): SubtitleCue? {
    if (block.first().trim().split(' ', '\t').first() in NON_CUE_BLOCKS) return null
    val timingLine = block.indexOfFirst { "-->" in it }.takeIf { it in 0..1 } ?: return null
    val match = VTT_TIMING.find(block[timingLine].trim()) ?: return null
    val start = match.millis(1)
    val end = match.millis(5)
    val text = block.drop(timingLine + 1).joinToString("\n") { decodeEntities(it.replace(VTT_TAG, "")).trim() }.trim()
    return SubtitleCue(start, end, text).takeIf { end > start && text.isNotEmpty() }
}
