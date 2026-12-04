package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.data.operation.TrashEntry
import com.doggy.clip_manager.core.model.FileOperationSource

internal sealed interface PendingConsent {
    data object PasteRetry : PendingConsent
    data class DeleteRetry(
        val source: FileOperationSource,
        val remaining: List<FileOperationSource>,
        val restorable: List<TrashEntry>?,
        val undoInShell: Boolean,
    ) : PendingConsent
}
