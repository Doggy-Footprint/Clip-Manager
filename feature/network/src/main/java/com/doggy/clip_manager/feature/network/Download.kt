package com.doggy.clip_manager.feature.network

import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge

internal enum class DownloadEnd { REFUSED_WHILE_BUSY, STOPPED_WITHOUT_ROOM, FINISHED }

internal suspend fun OperationViewModel.download(sources: List<FileOperationSource>, folder: File, roomBytes: Long): DownloadEnd {
    if (busy.value) return DownloadEnd.REFUSED_WHILE_BUSY
    val before = refreshTick.value
    pasteKeepingStaged(sources, folder)
    merge(refreshTick, busy, transfer).first { outgrows(roomBytes) || endedSince(before) }
    if (!outgrows(roomBytes)) return DownloadEnd.FINISHED
    cancelTransfer()
    return DownloadEnd.STOPPED_WITHOUT_ROOM
}

private fun OperationViewModel.endedSince(tick: Int): Boolean = refreshTick.value != tick && !busy.value && conflict.value == null

private fun OperationViewModel.outgrows(roomBytes: Long): Boolean =
    transfer.value?.let { it.bytesDone !in 0L..roomBytes || it.bytesTotal !in 0L..roomBytes } == true

private fun OperationViewModel.pasteKeepingStaged(sources: List<FileOperationSource>, folder: File) {
    val kept = staged.value
    val keptMove = stagedMove.value
    stage(move = false, sources = sources)
    paste(OperationDestination.Directory(folder))
    stage(move = keptMove, sources = kept)
}
