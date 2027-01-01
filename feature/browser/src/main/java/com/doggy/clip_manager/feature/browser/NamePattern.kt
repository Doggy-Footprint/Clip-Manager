package com.doggy.clip_manager.feature.browser

internal fun nameMatcher(query: String): (String) -> Boolean {
    val pattern = query.trim()
    return when {
        pattern.isEmpty() -> { _ -> true }
        pattern.any { it == '*' || it == '?' } -> { name -> matchesWildcards(name, pattern) }
        else -> { name -> name.contains(query, ignoreCase = true) }
    }
}

private fun matchesWildcards(name: String, pattern: String): Boolean {
    var at = 0
    var next = 0
    var lastStar = -1
    var starEnd = 0
    while (at < name.length) {
        when {
            next < pattern.length && pattern[next] == '*' -> {
                lastStar = next++
                starEnd = at
            }
            next < pattern.length && (pattern[next] == '?' || pattern[next].equals(name[at], ignoreCase = true)) -> {
                next++
                at++
            }
            lastStar >= 0 -> {
                next = lastStar + 1
                at = ++starEnd
            }
            else -> return false
        }
    }
    return (next until pattern.length).all { pattern[it] == '*' }
}
