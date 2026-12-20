package com.doggy.clip_manager.feature.videoplayer

private val IGNORE_CASE = setOf(RegexOption.IGNORE_CASE)
private val STYLE_BLOCK = Regex("""<style\b[^>]*>(.*?)</style>""", IGNORE_CASE + RegexOption.DOT_MATCHES_ALL)
private val CLASS_RULE = Regex("""\.([\w-]+)\s*\{([^}]*)\}""")
private val HTML_COMMENT = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
private val SYNC_TAG = Regex("""<sync\b([^>]*)>""", IGNORE_CASE)
private val P_TAG = Regex("""<p\b([^>]*)>""", IGNORE_CASE)
private val START_ATTRIBUTE = Regex("""\bstart\s*=\s*["']?(\d+)""", IGNORE_CASE)
private val CLASS_ATTRIBUTE = Regex("""\bclass\s*=\s*["']?([^"'\s>]+)""", IGNORE_CASE)
private val BR_TAG = Regex("""<br\b[^>]*>""", IGNORE_CASE)
private val ANY_TAG = Regex("<[^>]*>")
private val WHITESPACE = Regex("""\s+""")

private data class SamiStyle(val name: String?, val language: String?)

private data class SamiEvent(val startMs: Long, val className: String?, val text: String)

internal fun parseSami(text: String): List<ParsedTrack> {
    val styles = samiStyles(text)
    val events = samiEvents(text.replace(HTML_COMMENT, ""))
    val classes = events.mapNotNull { it.className }.distinctBy { it.lowercase() }
    if (classes.isEmpty()) return listOf(ParsedTrack(samiCues(events)))
    return classes.map { className ->
        val style = styles[className.lowercase()]
        ParsedTrack(
            cues = samiCues(events.filter { it.className == null || it.className.equals(className, ignoreCase = true) }),
            id = className,
            name = style?.name ?: className,
            language = style?.language,
        )
    }
}

private fun samiStyles(text: String): Map<String, SamiStyle> = STYLE_BLOCK.findAll(text)
    .flatMap { CLASS_RULE.findAll(it.groupValues[1]) }
    .associate { rule ->
        val properties = rule.groupValues[2].split(';').associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':', "").trim() }
        rule.groupValues[1].lowercase() to SamiStyle(properties["name"]?.ifEmpty { null }, properties["lang"]?.ifEmpty { null })
    }

private fun samiEvents(body: String): List<SamiEvent> {
    val syncs = SYNC_TAG.findAll(body).toList()
    return syncs.flatMapIndexed { i, sync ->
        val startMs = START_ATTRIBUTE.find(sync.groupValues[1])?.groupValues?.get(1)?.toLongOrNull() ?: return@flatMapIndexed emptyList()
        val content = body.substring(sync.range.last + 1, syncs.getOrNull(i + 1)?.range?.first ?: body.length)
        paragraphs(content).map { (className, text) -> SamiEvent(startMs, className, text) }
    }
}

private fun paragraphs(content: String): List<Pair<String?, String>> {
    val tags = P_TAG.findAll(content).toList()
    if (tags.isEmpty()) return listOf(null to samiText(content))
    return tags.mapIndexed { i, tag ->
        val end = tags.getOrNull(i + 1)?.range?.first ?: content.length
        CLASS_ATTRIBUTE.find(tag.groupValues[1])?.groupValues?.get(1) to samiText(content.substring(tag.range.last + 1, end))
    }
}

private fun samiText(html: String): String =
    decodeEntities(html.replace(WHITESPACE, " ").replace(BR_TAG, "\n").replace(ANY_TAG, ""))
        .lines()
        .joinToString("\n") { it.trim() }
        .trim()

private fun samiCues(events: List<SamiEvent>): List<SubtitleCue> {
    val ordered = events.sortedBy { it.startMs }
    return ordered.mapIndexedNotNull { i, event ->
        val endMs = ordered.getOrNull(i + 1)?.startMs ?: Long.MAX_VALUE
        SubtitleCue(event.startMs, endMs, event.text).takeIf { endMs > event.startMs && event.text.isNotEmpty() }
    }
}
