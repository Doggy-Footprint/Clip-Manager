package com.doggy.clip_manager.feature.videoplayer.export

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExportViewModel @Inject internal constructor(
    private val jobs: ExportJobs,
    private val pending: PendingFiles,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {
    internal val progress: StateFlow<ExportProgress?> = jobs.progress
    internal val summary: StateFlow<ExportSummary?> = jobs.summary
    internal var inBackground: Boolean by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch(Dispatchers.IO) { pending.discardLeftovers() }
    }

    internal fun start(request: ExportRequest): Boolean {
        inBackground = false
        return jobs.start(request).also { started ->
            if (!started) return@also
            inBackground = request.format == ExportFormat.JPG
            ExportService.start(context)
        }
    }

    internal fun cancel() = jobs.cancel()

    internal fun continueInBackground() {
        inBackground = true
    }

    internal fun consumeSummary() = jobs.consumeSummary()
}
