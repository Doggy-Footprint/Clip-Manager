package com.doggy.clip_manager.feature.videoplayer.cover

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.feature.videoplayer.engine.ExportMonitor
import com.doggy.clip_manager.feature.videoplayer.engine.ExportStatus
import com.doggy.clip_manager.feature.videoplayer.engine.MediaExporter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

private const val FULL_PERCENT = 100

internal sealed interface CoverStep {
    data object Choosing : CoverStep

    data class Making(val progress: Float) : CoverStep

    data class Preview(val draft: File, val saving: Boolean = false) : CoverStep

    data class Failed(val reason: ExportStatus) : CoverStep

    data class Finished(val cover: File?) : CoverStep
}

@HiltViewModel
class CoverViewModel @Inject internal constructor(
    private val exporter: MediaExporter,
    private val store: CoverStore,
    private val fileInfo: FileInfoRepository,
) : ViewModel() {
    internal var moment: CoverMoment? by mutableStateOf(null)
        private set
    internal var step: CoverStep by mutableStateOf(CoverStep.Choosing)
        private set
    internal var hasCover: Boolean by mutableStateOf(false)
        private set
    private var work: Job? = null

    internal fun begin(moment: CoverMoment) {
        this.moment = moment
        step = CoverStep.Choosing
        hasCover = false
        viewModelScope.launch {
            val found = fileInfo.observe(moment.fingerprint).first().coverPath != null
            if (this@CoverViewModel.moment === moment) hasCover = found
        }
    }

    internal fun make(choice: CoverChoice) {
        val source = moment ?: return
        step = CoverStep.Making(0f)
        inTurn {
            step = try {
                draw(source, choice)
            } catch (_: IOException) {
                CoverStep.Failed(ExportStatus.WRITE_FAILED)
            }
        }
    }

    internal fun chooseAgain() {
        step = CoverStep.Choosing
        inTurn { withContext(Dispatchers.IO) { store.discardDrafts() } }
    }

    internal fun apply() {
        val preview = (step as? CoverStep.Preview)?.takeUnless { it.saving } ?: return
        val fingerprint = moment?.fingerprint ?: return
        step = preview.copy(saving = true)
        finish {
            val cover = withContext(Dispatchers.IO) { store.keep(preview.draft) }
            replaceCover(fingerprint, cover)
            cover
        }
    }

    internal fun removeCover() {
        val fingerprint = moment?.fingerprint ?: return
        finish {
            replaceCover(fingerprint, null)
            null
        }
    }

    internal fun close() {
        moment = null
        chooseAgain()
    }

    private fun inTurn(block: suspend () -> Unit) {
        val previous = work
        work = viewModelScope.launch {
            withContext(NonCancellable) { previous?.cancelAndJoin() }
            block()
        }
    }

    private fun finish(change: suspend () -> File?) = inTurn {
        val result = withContext(NonCancellable) {
            try {
                CoverStep.Finished(change())
            } catch (_: IOException) {
                CoverStep.Failed(ExportStatus.WRITE_FAILED)
            }
        }
        currentCoroutineContext().ensureActive()
        step = result
    }

    private suspend fun draw(source: CoverMoment, choice: CoverChoice): CoverStep {
        val clip = source.clipFor(choice)
        return withContext(Dispatchers.IO) {
            val draft = store.newDraft(if (clip == null) "jpg" else "gif")
            var shownPercent = 0
            val monitor = ExportMonitor { fraction ->
                val percent = (fraction * FULL_PERCENT).toInt()
                if (percent != shownPercent) {
                    shownPercent = percent
                    report(percent.toFloat() / FULL_PERCENT)
                }
                isActive
            }
            val status = if (clip == null) {
                exporter.saveFrame(source.file, source.positionMs, COVER_FRAME_MAX_SIDE, draft, monitor)
            } else {
                exporter.saveGif(source.file, clip, draft, monitor)
            }
            if (status == ExportStatus.DONE) CoverStep.Preview(draft) else CoverStep.Failed(status)
        }
    }

    private fun report(fraction: Float) {
        viewModelScope.launch { if (step is CoverStep.Making) step = CoverStep.Making(fraction) }
    }

    private suspend fun replaceCover(fingerprint: String, cover: File?) {
        val old = fileInfo.observe(fingerprint).first().coverPath
        fileInfo.setCover(fingerprint, cover?.path)
        if (old == null) return
        val stillShown = fileInfo.observeByPath().first().values.any { it.coverPath == old }
        if (!stillShown) withContext(Dispatchers.IO) { store.delete(File(old)) }
    }
}
