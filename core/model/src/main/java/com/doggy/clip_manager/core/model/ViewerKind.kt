package com.doggy.clip_manager.core.model

enum class ViewerKind(val extensions: Set<String>) {
    VIDEO(setOf("ts", "m2ts", "mts", "mp4", "mkv", "avi", "mov", "webm", "flv", "wmv", "3gp")),
    AUDIO(setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "opus")),
    IMAGE(setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif")),
    PDF(setOf("pdf")),
    TEXT(
        setOf(
            "txt", "md", "markdown", "json", "xml", "csv", "tsv", "log", "ini", "conf", "cfg", "yaml", "yml",
            "properties", "toml", "srt", "vtt", "ass", "html", "htm", "css", "js", "kt", "java", "py", "sh",
            "c", "cpp", "h", "gradle", "sql",
        ),
    ),
    CBZ(setOf("cbz")),
    UNSUPPORTED(emptySet()),
    ;

    val mediaKind: MediaKind?
        get() = when (this) {
            VIDEO -> MediaKind.VIDEO
            AUDIO -> MediaKind.AUDIO
            IMAGE -> MediaKind.IMAGE
            PDF, TEXT, CBZ, UNSUPPORTED -> null
        }

    companion object {
        private val BY_EXTENSION: Map<String, ViewerKind> = entries.flatMap { kind -> kind.extensions.map { it to kind } }.toMap()

        fun of(name: String): ViewerKind = BY_EXTENSION[name.substringAfterLast('.', "").lowercase()] ?: UNSUPPORTED
    }
}
