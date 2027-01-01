package com.doggy.clip_manager.core.data.operation

import java.io.File
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.text.Normalizer
import java.util.TreeSet

enum class InvalidNameReason { EMPTY, RESERVED, ILLEGAL_CHARACTER, TOO_LONG }

sealed interface NameChange {
    data class Done(val file: File) : NameChange
    data object AlreadyExists : NameChange
    data class InvalidName(val reason: InvalidNameReason) : NameChange
    data object Failed : NameChange
}

private const val MAX_NAME_BYTES = 255
private const val MAX_EXTENSION_BYTES = 100

const val REFUSED_NAME_SYMBOLS = "\"*/:<>?\\|"

private fun Char.refusedOnSharedStorage(): Boolean = this < ' ' || this == '\u007F' || this in REFUSED_NAME_SYMBOLS

internal fun onDiskName(name: String): String = String(CharArray(name.length) { if (name[it].refusedOnSharedStorage()) '_' else name[it] })

private val sameNameOnSharedStorage: Comparator<String> = compareBy(String.CASE_INSENSITIVE_ORDER) { Normalizer.normalize(it, Normalizer.Form.NFC) }

internal fun caseInsensitiveNames(names: Iterable<String>): MutableSet<String> = names.toCollection(TreeSet(sameNameOnSharedStorage))

internal class DiskPaths {
    private val mapped = HashMap<String, String>()
    private val taken = HashMap<String, MutableSet<String>>()

    fun of(path: String): String = mapped[path] ?: run {
        val parent = path.substringBeforeLast('/', "")
        val diskParent = if (parent.isEmpty()) "" else of(parent)
        val used = taken.getOrPut(diskParent) { caseInsensitiveNames(emptyList()) }
        val name = nextFreeName(onDiskName(path.substringAfterLast('/')), used).also { used += it }
        (if (diskParent.isEmpty()) name else "$diskParent/$name").also { mapped[path] = it }
    }
}

internal sealed interface ParsedName {
    data class Valid(val name: String) : ParsedName
    data class Invalid(val reason: InvalidNameReason) : ParsedName
}

internal fun parseEntryName(raw: String): ParsedName = parseExactName(raw.trim())

internal fun parseExactName(name: String): ParsedName {
    val reason = when {
        name.isEmpty() -> InvalidNameReason.EMPTY
        name == "." || name == ".." -> InvalidNameReason.RESERVED
        name.any { it.refusedOnSharedStorage() } -> InvalidNameReason.ILLEGAL_CHARACTER
        name.bytesOnDisk > MAX_NAME_BYTES -> InvalidNameReason.TOO_LONG
        else -> return ParsedName.Valid(name)
    }
    return ParsedName.Invalid(reason)
}

fun nextFreeName(name: String, taken: Set<String>, folder: Boolean = false): String = numberedNames(name, folder).first { it !in taken }

internal fun numberedNames(name: String, folder: Boolean): Sequence<String> =
    sequenceOf(name) + generateSequence(2) { it + 1 }.map { shortened(name, folder, mark = " ($it)") }

internal fun shortened(name: String, folder: Boolean = false, mark: String = ""): String {
    val dot = if (folder) -1 else name.lastIndexOf('.')
    val extension = if (dot > 0) name.substring(dot).takeIf { it.bytesOnDisk <= MAX_EXTENSION_BYTES }.orEmpty() else ""
    val ending = mark + extension
    return name.removeSuffix(extension).fittingIn(MAX_NAME_BYTES - ending.bytesOnDisk) + ending
}

private val String.bytesOnDisk: Int get() = toByteArray(Charsets.UTF_8).size

private fun String.fittingIn(bytes: Int): String {
    val unread = CharBuffer.wrap(this)
    Charsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPLACE).encode(unread, ByteBuffer.allocate(bytes), true)
    return substring(0, unread.position())
}
