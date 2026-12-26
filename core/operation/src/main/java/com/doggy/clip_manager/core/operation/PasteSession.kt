package com.doggy.clip_manager.core.operation

import android.os.Environment
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.data.operation.ConsentRequiredException
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.OperationOutcome
import com.doggy.clip_manager.core.data.operation.SourceFacts
import com.doggy.clip_manager.core.data.operation.TransferMeter
import com.doggy.clip_manager.core.data.operation.TransferProgress
import com.doggy.clip_manager.core.data.operation.fileCount
import com.doggy.clip_manager.core.data.operation.knownBytes
import com.doggy.clip_manager.core.model.FileOperationSource

internal class PasteSession(
    private val repository: FileOperationRepository,
    sources: List<FileOperationSource>,
    private val destination: OperationDestination,
    private val move: Boolean,
    private val onProgress: (TransferProgress) -> Unit,
) {
    private val queue = ArrayDeque(sources)
    private val facts = HashMap<FileOperationSource, SourceFacts>()
    private var meter = TransferMeter(onChange = onProgress)
    private var completed = 0
    private var skipped = 0
    private var failed = 0
    private var lastError: String? = null
    private var copiedAwaitingConsent: FileOperationSource? = null

    var stickyPolicy: ConflictPolicy? = null

    val next: FileOperationSource? get() = queue.firstOrNull()

    val progress: TransferProgress get() = meter.progress

    suspend fun measure() {
        queue.forEach { facts[it] = repository.inspect(it) }
        meter = TransferMeter(facts.values.sumOf { it.knownBytes }, facts.values.sumOf { it.fileCount }, onProgress)
        onProgress(meter.progress)
    }

    suspend fun transferNext(policy: ConflictPolicy): OperationOutcome {
        val source = queue.first()
        val base = meter.progress
        val outcome = try {
            if (source == copiedAwaitingConsent) {
                repository.finishMove(source)
            } else {
                repository.copyOrMove(listOf(source), destination, policy, move, meter).first()
            }
        } catch (e: ConsentRequiredException) {
            copiedAwaitingConsent = source
            meter.settle(base, 0L, 0)
            throw e
        }
        if (outcome.conflict) {
            meter.settle(base, 0L, 0)
            return outcome
        }
        meter.settle(base, facts[source]?.knownBytes ?: 0L, facts[source]?.fileCount ?: 0)
        queue.removeFirst()
        when {
            outcome.error != null -> {
                failed++
                lastError = outcome.error
            }
            outcome.skipped -> skipped++
            else -> completed++
        }
        return outcome
    }

    fun dropNext() {
        queue.removeFirstOrNull()
        copiedAwaitingConsent = null
    }

    fun summary(cancelled: Boolean): String {
        val parts = mutableListOf<String>()
        if (cancelled) parts += "취소됨"
        if (completed > 0) parts += transferred()
        if (skipped > 0) parts += "건너뜀 ${skipped}건"
        if (failed > 0) parts += "실패 ${failed}건" + (lastError?.let { ": $it" } ?: "")
        return parts.ifEmpty { listOf(if (move) "옮긴 항목이 없습니다" else "복사한 항목이 없습니다") }.joinToString(", ")
    }

    private fun transferred(): String {
        val folder = (destination as? OperationDestination.Directory)?.directory?.takeIf { it != Environment.getExternalStorageDirectory() }?.name
        return if (move) {
            listOfNotNull(folder?.let { "‘$it’ 폴더로" }, "${completed}개를 옮겼습니다").joinToString(" ")
        } else {
            listOfNotNull(folder?.let { "‘$it’ 폴더에" }, "${completed}개를 복사했습니다").joinToString(" ")
        }
    }
}
