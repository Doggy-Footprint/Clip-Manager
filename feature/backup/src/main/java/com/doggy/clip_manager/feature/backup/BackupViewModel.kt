package com.doggy.clip_manager.feature.backup

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.Lazy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class BackupViewModel @Inject constructor(
    private val exporter: Lazy<BackupExporter>,
    private val importer: Lazy<BackupImporter>,
) : ViewModel() {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    fun export(document: Uri) = work(R.string.feature_backup_exporting) { exporter.get().export(document) }

    fun check(document: Uri) = work(R.string.feature_backup_checking) { importer.get().check(document) }

    fun merge(backup: Backup) = work(R.string.feature_backup_importing) { importer.get().merge(backup) }

    fun dismiss() {
        _state.value = BackupState.Idle
    }

    private fun work(@StringRes label: Int, run: suspend () -> BackupState) {
        _state.value = BackupState.Working(label)
        viewModelScope.launch { _state.value = run() }
    }
}
