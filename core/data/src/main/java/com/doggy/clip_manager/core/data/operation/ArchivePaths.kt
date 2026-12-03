package com.doggy.clip_manager.core.data.operation

internal object ArchivePaths {
    private val windowsDrive = Regex("^[A-Za-z]:(/|$)")

    fun normalize(path: String): String =
        path.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")

    fun isSafe(path: String): Boolean {
        val normalized = normalize(path)
        if (normalized.isEmpty()) return true
        if (path.startsWith("/") || path.startsWith("\\")) return false
        if (windowsDrive.containsMatchIn(normalized)) return false
        return normalized.split('/').none { it == ".." }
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
