package com.doggy.clip_manager.feature.videoplayer

private const val EVENTS_SECTION = "[events]"
private val DEFAULT_EVENT_FORMAT = listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
private val SSA_TIME = Regex("""^(\d+):(\d{1,2}):(\d{1,2})[.:](\d{1,3})$""")
private val OVERRIDE_BLOCK = Regex("""\{[^}]*\}""")
private val DRAWING_SCALE = Regex("""\\p(\d+)""")

internal fun parseSubStation(text: String): List<SubtitleCue> {
    var section = ""
    var format = DEFAULT_EVENT_FORMAT
    val cues = mutableListOf<SubtitleCue>()
    for (raw in text.lines()) {
        val line = raw.trim()
        val field = line.substringBefore(':', missingDelimiterValue = "").trim().lowercase()
        val value = line.substringAfter(':', missingDelimiterValue = "")
        when {
            line.startsWith('[') && line.endsWith(']') -> section = line.lowercase()
            section != EVENTS_SECTION -> Unit
            field == "format" -> format = value.split(',').map { it.trim().lowercase() }
            field == "dialogue" -> dialogue(value, format)?.let(cues::add)
        }
    }
    return cues
}

private fun dialogue(value: String, format: List<String>): SubtitleCue? {
    val fields = value.split(',', limit = format.size)
    fun column(name: String) = fields.getOrNull(format.indexOf(name))
    val start = column("start")?.let { SSA_TIME.find(it.trim()) }?.millis(1) ?: return null
    val end = column("end")?.let { SSA_TIME.find(it.trim()) }?.millis(1) ?: return null
    val text = column("text")?.let(::visibleText).orEmpty()
    return SubtitleCue(start, end, text).takeIf { end > start && text.isNotEmpty() }
}

private fun visibleText(raw: String): String {
    val visible = StringBuilder()
    var drawing = false
    var from = 0
    OVERRIDE_BLOCK.findAll(raw).forEach { block ->
        if (!drawing) visible.append(raw, from, block.range.first)
        DRAWING_SCALE.findAll(block.value).lastOrNull()?.let { drawing = it.groupValues[1].trimStart('0').isNotEmpty() }
        from = block.range.last + 1
    }
    if (!drawing) visible.append(raw, from, raw.length)
    return visible.toString().replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ").trim()
}
