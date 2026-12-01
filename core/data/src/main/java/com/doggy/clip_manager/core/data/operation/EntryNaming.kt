package com.doggy.clip_manager.core.data.operation

import java.io.File

enum class InvalidNameReason { EMPTY, RESERVED, ILLEGAL_CHARACTER, TOO_LONG }

sealed interface NameChange {
    data class Done(val file: File) : NameChange
    data object AlreadyExists : NameChange
    data class InvalidName(val reason: InvalidNameReason) : NameChange
    data object Failed : NameChange
}

private const val MAX_NAME_BYTES = 255

internal sealed interface ParsedName {
    data class Valid(val name: String) : ParsedName
    data class Invalid(val reason: InvalidNameReason) : ParsedName
}

internal fun parseEntryName(raw: String): ParsedName {
    val name = raw.trim()
    val reason = when {
        name.isEmpty() -> InvalidNameReason.EMPTY
        name == "." || name == ".." -> InvalidNameReason.RESERVED
        '/' in name || '\u0000' in name -> InvalidNameReason.ILLEGAL_CHARACTER
        name.toByteArray(Charsets.UTF_8).size > MAX_NAME_BYTES -> InvalidNameReason.TOO_LONG
        else -> return ParsedName.Valid(name)
    }
    return ParsedName.Invalid(reason)
}
