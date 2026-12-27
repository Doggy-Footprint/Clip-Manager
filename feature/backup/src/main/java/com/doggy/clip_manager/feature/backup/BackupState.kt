package com.doggy.clip_manager.feature.backup

import androidx.annotation.StringRes

internal sealed interface BackupState {
    data object Idle : BackupState

    data class Working(@param:StringRes val label: Int) : BackupState
}

internal sealed interface ExportResult : BackupState {
    class Saved(val failures: List<PartFailure>) : ExportResult

    class NotSaved(val reason: String, val leavesBrokenFile: Boolean) : ExportResult
}

internal sealed interface CheckResult : BackupState {
    class Ready(val backup: Backup, val counts: Map<Holding, Int>, val knownParts: Int, val unknownParts: List<String>) : CheckResult
}

internal sealed interface MergeResult : BackupState {
    class Merged(val failures: List<PartFailure>, val unknownParts: List<String>) : MergeResult
}

internal class ImportRefused(val reason: String) : CheckResult, MergeResult
