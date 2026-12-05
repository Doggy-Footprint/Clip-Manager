package com.doggy.clip_manager.core.operation

import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class Staging(private val savedState: SavedStateHandle) {
    private val _sources = MutableStateFlow(savedState.get<ArrayList<Bundle>>(SOURCES_KEY).orEmpty().mapNotNull { it.toSource() })
    val sources: StateFlow<List<FileOperationSource>> = _sources.asStateFlow()

    private val _move = MutableStateFlow(savedState.get<Boolean>(MOVE_KEY) ?: false)
    val move: StateFlow<Boolean> = _move.asStateFlow()

    fun set(sources: List<FileOperationSource>, move: Boolean) {
        _sources.value = sources
        _move.value = move
        savedState[SOURCES_KEY] = sources.takeIf { it.size <= MAX_SAVED_SOURCES }?.mapTo(ArrayList()) { it.toSaved() }
        savedState[MOVE_KEY] = move
    }

    fun clear() = set(emptyList(), move = false)
}

private fun FileOperationSource.toSaved(): Bundle = when (this) {
    is FileOperationSource.Local -> bundleOf(KIND to LOCAL, PATH to file.path)
    is FileOperationSource.Content -> bundleOf(KIND to CONTENT, URI to uri, NAME to name)
    is FileOperationSource.Archived -> bundleOf(KIND to ARCHIVED, ARCHIVE to archive.path, PATH to path)
}

private fun Bundle.toSource(): FileOperationSource? {
    val path = getString(PATH)
    val uri = getString(URI)
    val archive = getString(ARCHIVE)
    return when (getString(KIND)) {
        LOCAL -> path?.let { FileOperationSource.Local(File(it)) }
        CONTENT -> uri?.let { FileOperationSource.Content(it, getString(NAME).orEmpty()) }
        ARCHIVED -> if (archive != null && path != null) FileOperationSource.Archived(File(archive), path) else null
        else -> null
    }
}

private const val SOURCES_KEY = "operation.staged"
private const val MOVE_KEY = "operation.stagedMove"
private const val MAX_SAVED_SOURCES = 1000
private const val KIND = "kind"
private const val LOCAL = "local"
private const val CONTENT = "content"
private const val ARCHIVED = "archived"
private const val PATH = "path"
private const val URI = "uri"
private const val NAME = "name"
private const val ARCHIVE = "archive"
