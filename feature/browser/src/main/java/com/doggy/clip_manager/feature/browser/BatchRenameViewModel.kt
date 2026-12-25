package com.doggy.clip_manager.feature.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.repository.FileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

internal sealed interface RenameNews {
    data class Finished(val result: RenameResult) : RenameNews

    data object Recovered : RenameNews
}

@HiltViewModel
internal class BatchRenameViewModel @Inject constructor(
    private val renamer: BatchRenamer,
    private val repository: FileOperationRepository,
    files: FileRepository,
) : ViewModel() {
    var sources: List<File> by mutableStateOf(emptyList())
        private set
    var form: RenameForm by mutableStateOf(RenameForm())
        private set
    var preview: RenamePreview? by mutableStateOf(null)
        private set
    var undone: RenameResult.Undone? by mutableStateOf(null)
        private set
    var news: RenameNews? by mutableStateOf(null)
        private set

    private val _progress = MutableStateFlow<RenameProgress?>(null)
    val progress: StateFlow<RenameProgress?> = _progress.asStateFlow()

    private var checking: Job? = null
    private var renaming: Job? = null

    val applicable: Boolean get() = preview?.let { it.form == form && it.applicable } == true

    init {
        viewModelScope.launch { files.removableVolumes.drop(1).collect { recover() } }
    }

    fun ask(files: List<File>) {
        if (renaming?.isActive == true) return
        sources = files
        preview = null
        edit(RenameForm())
    }

    fun edit(next: RenameForm) {
        form = next
        undone = null
        check()
    }

    private fun check() {
        checking?.cancel()
        checking = viewModelScope.launch { preview = withContext(Dispatchers.IO) { repository.preview(form, sources) } }
    }

    fun apply() {
        val names = preview?.takeIf { applicable }?.names ?: return
        if (renaming?.isActive == true) return
        undone = null
        _progress.value = RenameProgress(0, names.size)
        renaming = viewModelScope.launch {
            try {
                finish(renamer.rename(names) { _progress.value = it })
            } finally {
                _progress.value = null
            }
        }
    }

    private fun finish(result: RenameResult) {
        news = RenameNews.Finished(result)
        when (result) {
            is RenameResult.Renamed -> dismiss()
            is RenameResult.Undone -> {
                undone = result
                check()
            }
        }
    }

    fun cancel() {
        renaming?.cancel()
    }

    fun dismiss() {
        checking?.cancel()
        sources = emptyList()
    }

    fun recover() {
        viewModelScope.launch { if (renamer.recover()) news = RenameNews.Recovered }
    }

    fun consumeNews() {
        news = null
    }
}
