package com.doggy.clip_manager.core.model

/** What a file holds, judged by the extension of its name. It decides which viewer opens the file. */
enum class ViewerKind {
    VIDEO, AUDIO, IMAGE, PDF, TEXT, CBZ, UNSUPPORTED;

    companion object {
        private val VIDEO_EXTENSIONS = setOf("ts", "m2ts", "mts", "mp4", "mkv", "avi", "mov", "webm", "flv", "wmv", "3gp")
        private val AUDIO_EXTENSIONS = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "opus")
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")

        fun of(name: String): ViewerKind = when (name.substringAfterLast('.', "").lowercase()) {
            in VIDEO_EXTENSIONS -> VIDEO
            in AUDIO_EXTENSIONS -> AUDIO
            in IMAGE_EXTENSIONS -> IMAGE
            "pdf" -> PDF
            "txt" -> TEXT
            "cbz" -> CBZ
            else -> UNSUPPORTED
        }
    }
}
