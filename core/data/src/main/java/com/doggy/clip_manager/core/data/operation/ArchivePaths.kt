package com.doggy.clip_manager.core.data.operation

internal object ArchivePaths {
    private const val MAX_DEPTH = 256
    private val windowsDrive = Regex("^[A-Za-z]:(/|$)")

    fun normalize(path: String): String =
        path.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")

    fun refusalOf(path: String): ArchiveFailure? {
        val normalized = normalize(path)
        val segments = normalized.split('/')
        return when {
            normalized.isEmpty() -> null
            path.startsWith("/") || path.startsWith("\\") -> ArchiveFailure.UNSAFE_ENTRY
            windowsDrive.containsMatchIn(normalized) -> ArchiveFailure.UNSAFE_ENTRY
            segments.any { it == ".." } -> ArchiveFailure.UNSAFE_ENTRY
            segments.size > MAX_DEPTH -> ArchiveFailure.TOO_DEEP
            else -> null
        }
    }

    fun resolveSymlink(entryPath: String, linkTarget: String): String? {
        if (linkTarget.startsWith("/") || linkTarget.startsWith("\\")) return null
        val baseDir = normalize(entryPath).substringBeforeLast('/', "")
        val combined = if (baseDir.isEmpty()) linkTarget else "$baseDir/$linkTarget"
        val stack = ArrayDeque<String>()
        for (segment in combined.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (stack.isEmpty()) return null else stack.removeLast()
                else -> stack.addLast(segment)
            }
        }
        return stack.joinToString("/")
    }

    fun isUnder(path: String, dir: String): Boolean {
        val normalizedDir = normalize(dir)
        val normalizedPath = normalize(path)
        if (normalizedDir.isEmpty()) return true
        return normalizedPath == normalizedDir || normalizedPath.startsWith("$normalizedDir/")
    }

    fun childName(path: String, dir: String): String {
        val normalizedDir = normalize(dir)
        val normalizedPath = normalize(path)
        val remainder = if (normalizedDir.isEmpty()) normalizedPath else normalizedPath.removePrefix("$normalizedDir/")
        return remainder.substringBefore('/')
    }
}
