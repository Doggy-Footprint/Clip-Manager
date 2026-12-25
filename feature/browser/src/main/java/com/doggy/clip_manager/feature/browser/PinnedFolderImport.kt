package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.extension.RootContent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject

internal class PinnedFolderImport @Inject constructor(
    @ApplicationContext private val context: Context,
    private val infos: FileInfoRepository,
) : RootContent {
    @Composable
    override fun Content() {
        LaunchedEffect(Unit) { run() }
    }

    suspend fun run() = withContext(Dispatchers.IO) {
        val pins = context.getSharedPreferences("feature_browser_bookmarks", Context.MODE_PRIVATE)
        val stored = pins.getString(KEY_FOLDERS, null) ?: return@withContext
        foldersIn(stored).forEach { infos.setFavoriteFolder(it, favorite = true) }
        pins.edit().remove(KEY_FOLDERS).apply()
    }

    private fun foldersIn(stored: String): List<String> = try {
        Json.decodeFromString(stored)
    } catch (_: SerializationException) {
        emptyList()
    }

    private companion object {
        const val KEY_FOLDERS = "folders"
    }
}
