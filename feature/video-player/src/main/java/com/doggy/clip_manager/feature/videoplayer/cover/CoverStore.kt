package com.doggy.clip_manager.feature.videoplayer.cover

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.file.Files
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class CoverStore @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val drafts by lazy { File(context.cacheDir, "cover-drafts") }
    private val covers by lazy { File(context.noBackupFilesDir, "covers") }

    fun newDraft(extension: String): File {
        discardDrafts()
        drafts.mkdirs()
        return File(drafts, "${UUID.randomUUID()}.$extension")
    }

    fun discardDrafts() {
        drafts.deleteRecursively()
    }

    fun keep(draft: File): File {
        covers.mkdirs()
        val cover = File(covers, draft.name)
        Files.move(draft.toPath(), cover.toPath())
        return cover
    }

    fun delete(cover: File) {
        if (cover.parentFile == covers) cover.delete()
    }
}
