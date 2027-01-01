package com.doggy.clip_manager.feature.network

@JvmInline
internal value class RemotePath private constructor(val segments: List<String>) {
    val isRoot: Boolean get() = segments.isEmpty()

    val name: String get() = segments.lastOrNull().orEmpty()

    val parent: RemotePath? get() = if (isRoot) null else RemotePath(segments.dropLast(1))

    fun child(name: String): RemotePath? = if (isSafeName(name)) RemotePath(segments + name) else null

    companion object {
        val ROOT = RemotePath(emptyList())

        fun of(segments: List<String>): RemotePath? = if (segments.all(::isSafeName)) RemotePath(segments.toList()) else null
    }
}

private const val SEPARATORS = "/\\\u0000"

internal fun isSafeName(name: String): Boolean = name.isNotBlank() && name != "." && name != ".." && name.none { it in SEPARATORS }
