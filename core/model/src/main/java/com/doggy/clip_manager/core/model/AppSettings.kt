package com.doggy.clip_manager.core.model

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ViewerBackground { DARK_CHARCOAL, MEDIUM_GRAY, WARM_SEPIA, COOL_SLATE, SOFT_LIGHT, PURE_BLACK }

fun folderPath(path: String): String {
    require(path.startsWith('/')) { "a folder path must be absolute, was '$path'" }
    return path.trimEnd('/').ifEmpty { "/" }
}
