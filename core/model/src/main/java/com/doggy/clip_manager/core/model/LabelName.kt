package com.doggy.clip_manager.core.model

import java.util.Locale

private val SPACING = Regex("[_\\s\\p{Z}]+")

fun matchKeyOf(name: String): String = name.lowercase(Locale.ROOT).replace(SPACING, " ").trim()

@JvmInline
value class LabelName private constructor(val text: String) {
    val matchKey: String get() = matchKeyOf(text)

    companion object {
        fun parse(input: String): LabelName? = if (matchKeyOf(input).isEmpty()) null else LabelName(input)
    }
}
