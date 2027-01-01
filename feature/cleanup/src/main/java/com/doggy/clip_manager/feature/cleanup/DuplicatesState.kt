package com.doggy.clip_manager.feature.cleanup

import androidx.annotation.StringRes

internal enum class ScanScope(val minBytes: Long, @param:StringRes val label: Int) {
    OVER_ONE_MEGABYTE(1_000_000L, R.string.feature_cleanup_scope_large),
    EVERY_SIZE(1L, R.string.feature_cleanup_scope_all),
}

internal sealed interface ScanPhase {
    data object Idle : ScanPhase

    data class Running(val percent: Int?) : ScanPhase

    data object Stopped : ScanPhase

    data object Failed : ScanPhase

    data object Finished : ScanPhase
}

internal data class DuplicatesState(
    val scope: ScanScope = ScanScope.OVER_ONE_MEGABYTE,
    val phase: ScanPhase = ScanPhase.Idle,
    val unreadable: Int = 0,
    val found: List<GroupChoice> = emptyList(),
) {
    val shown: List<GroupChoice> = found.filter { it.isDuplicated }
    val doomed: List<FileCopy> get() = shown.flatMap { it.doomed }
    val spareBytes: Long get() = shown.sumOf { it.sizeBytes * (it.present.size - 1) }

    fun changing(change: (GroupChoice) -> GroupChoice): DuplicatesState = copy(found = found.map(change))

    fun adding(group: DuplicateGroup): DuplicatesState = copy(found = found + GroupChoice(group))

    fun reaching(percent: Int): DuplicatesState = ScanPhase.Running(percent).let { if (phase == it) this else copy(phase = it) }
}
