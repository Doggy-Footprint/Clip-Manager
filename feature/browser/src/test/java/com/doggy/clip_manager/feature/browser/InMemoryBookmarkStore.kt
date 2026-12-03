package com.doggy.clip_manager.feature.browser

import java.io.File

class InMemoryBookmarkStore(var stored: List<File> = emptyList()) : BookmarkStore {
    override fun load(): List<File> = stored

    override fun save(folders: List<File>) {
        stored = folders
    }
}
