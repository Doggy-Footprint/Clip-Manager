package com.doggy.clip_manager.core.operation

import android.os.SystemClock
import com.doggy.clip_manager.core.data.operation.TransferProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal const val SHOW_AFTER_MILLIS = 500L
private const val UPDATE_EVERY_MILLIS = 1_000L

internal class Work(private val scope: CoroutineScope, private val watch: TransferWatch, val cancel: () -> Unit) {
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _progress = MutableStateFlow<TransferProgress?>(null)
    val progress: StateFlow<TransferProgress?> = _progress.asStateFlow()

    private val _kind = MutableStateFlow(TransferKind.COPY)
    val kind: StateFlow<TransferKind> = _kind.asStateFlow()

    private val _pace = MutableStateFlow<TransferPace?>(null)
    val pace: StateFlow<TransferPace?> = _pace.asStateFlow()

    private val _hidden = MutableStateFlow(false)
    val hidden: StateFlow<Boolean> = _hidden.asStateFlow()

    val running: Boolean get() = _busy.value

    var leftItsScreen = false
        private set

    private var conclusion: String? = null
    private var following: Job? = null

    fun begin(kind: TransferKind, progress: TransferProgress = TransferProgress()) {
        _kind.value = kind
        _hidden.value = false
        leftItsScreen = false
        conclusion = null
        resume(progress)
    }

    fun resume(progress: TransferProgress) {
        _busy.value = true
        _progress.value = progress
        if (following?.isActive != true) following = scope.launch { follow() }
    }

    fun report(progress: TransferProgress) {
        _progress.value = progress
    }

    fun hide() {
        if (!running) return
        _hidden.value = true
        leftItsScreen = true
    }

    fun show() {
        _hidden.value = false
    }

    fun waitForAnAnswer() {
        stop()
        watch.update(this, TransferStatus.NeedsAnswer(_kind.value))
    }

    fun conclude(message: String) {
        conclusion = message
    }

    fun end() {
        stop()
        watch.finish(this, TransferStatus.Ended(_kind.value, conclusion))
    }

    fun abandon() = watch.finish(this, null)

    private fun stop() {
        following?.cancel()
        _pace.value = null
        _hidden.value = false
        _progress.value = null
        _busy.value = false
    }

    private suspend fun follow() {
        val meter = PaceMeter()
        delay(SHOW_AFTER_MILLIS)
        watch.begin(this, sampled(meter) ?: return)
        while (true) {
            delay(UPDATE_EVERY_MILLIS)
            watch.update(this, sampled(meter) ?: return)
        }
    }

    private fun sampled(meter: PaceMeter): TransferStatus.Running? {
        val progress = _progress.value ?: return null
        _pace.value = meter.paceAt(SystemClock.elapsedRealtime(), progress)
        return TransferStatus.Running(_kind.value, progress, _pace.value)
    }
}
