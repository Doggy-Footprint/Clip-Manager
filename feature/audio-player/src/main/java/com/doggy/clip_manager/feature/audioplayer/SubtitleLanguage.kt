package com.doggy.clip_manager.feature.audioplayer

import java.text.Normalizer
import java.util.Locale

internal const val KOREAN = "ko"
private const val LONGEST_LANGUAGE_TAIL = 24

private val LANGUAGE_NAMES = mapOf(
    KOREAN to listOf("kor", "kr", "korean", "한국어", "한글"),
    "ja" to listOf("jpn", "jp", "jap", "japanese", "日本語", "일본어"),
    "en" to listOf("eng", "english", "영어"),
    "zh" to listOf("chi", "zho", "chs", "cht", "cn", "chinese", "中文", "중국어"),
)
private val LANGUAGE_CODES: Map<String, String> by lazy {
    Locale.getISOLanguages().filter { it.length == 2 }.associateWith { it } + LANGUAGE_NAMES.flatMap { (code, names) -> names.map { it to code } }
}
private val LANGUAGE_TAIL = Regex("""[\s._\-\[(]+(\p{L}{2,8})[\])]?$""")
private val LANGUAGE_AND_REGION_TAIL = Regex("""[\s._\-\[(]+(\p{L}{2,3})[-_]\p{L}{2,4}[\])]?$""")

internal data class NameWithoutLanguage(val name: String, val language: String?)

internal fun comparableName(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFC).lowercase(Locale.ROOT).trim()

internal fun languageNamed(tag: String): String? = LANGUAGE_CODES[comparableName(tag)]

internal fun languageLabel(code: String): String = Locale.forLanguageTag(code).getDisplayLanguage(Locale.KOREAN)

internal fun readingsOf(comparableName: String): List<NameWithoutLanguage> {
    val tail = comparableName.takeLast(LONGEST_LANGUAGE_TAIL)
    val tagged = listOf(LANGUAGE_TAIL, LANGUAGE_AND_REGION_TAIL).mapNotNull { pattern ->
        val found = pattern.find(tail) ?: return@mapNotNull null
        languageNamed(found.groupValues[1])?.let { NameWithoutLanguage(comparableName.dropLast(found.value.length), it) }
    }
    return listOf(NameWithoutLanguage(comparableName, language = null)) + tagged
}
