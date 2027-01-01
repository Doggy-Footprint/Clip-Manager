package com.doggy.clip_manager.core.operation

import android.content.Context
import com.doggy.clip_manager.core.data.operation.TransferProgress
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal sealed interface TransferStatus {
    val kind: TransferKind

    data class Running(override val kind: TransferKind, val progress: TransferProgress, val pace: TransferPace?) : TransferStatus

    data class NeedsAnswer(override val kind: TransferKind) : TransferStatus

    data class Ended(override val kind: TransferKind, val message: String?) : TransferStatus
}

@Singleton
class TransferWatch internal constructor(private val startService: () -> Unit) {

    @Inject
    constructor(@ApplicationContext context: Context) : this({ TransferService.start(context) })

    private val _status = MutableStateFlow<TransferStatus?>(null)
    internal val status: StateFlow<TransferStatus?> = _status.asStateFlow()

    private var watched: Work? = null

    internal fun begin(work: Work, status: TransferStatus.Running) {
        watched = work
        _status.value = status
        startService()
    }

    internal fun update(work: Work, status: TransferStatus) {
        if (watched === work) _status.value = status
    }

    internal fun finish(work: Work, status: TransferStatus.Ended?) {
        if (watched !== work) return
        watched = null
        _status.value = status
    }

    internal fun cancel() {
        watched?.cancel()
    }
}
