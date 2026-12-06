package com.doggy.clip_manager.feature.editor.engine

class StagedProgress(private val stageWeights: List<Long>) {
    init {
        require(stageWeights.all { it >= 0 } && stageWeights.sum() > 0) { "stages need a positive total weight: $stageWeights" }
    }

    fun overall(stage: Int, fraction: Float): Float = fraction
}
