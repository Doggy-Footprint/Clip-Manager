package com.doggy.clip_manager.feature.editor.engine

class StagedProgress(private val stageWeights: List<Long>) {
    private val totalWeight = stageWeights.sum().toDouble()
    private val stageStarts = stageWeights.runningFold(0L) { done, weight -> done + weight }

    init {
        require(stageWeights.all { it >= 0 } && totalWeight > 0) { "stages need a positive total weight: $stageWeights" }
    }

    fun overall(stage: Int, fraction: Float): Float =
        ((stageStarts[stage] + stageWeights[stage] * fraction.toDouble()) / totalWeight).toFloat().coerceIn(0f, 1f)
}
