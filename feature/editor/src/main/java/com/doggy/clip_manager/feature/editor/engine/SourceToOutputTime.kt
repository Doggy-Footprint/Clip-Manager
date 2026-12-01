package com.doggy.clip_manager.feature.editor.engine

fun mapSourceToOutputUs(spec: EditSpec, sourceUs: Long): Long? {
    var outputUs = 0.0
    for (keep in spec.keepRanges) {
        if (sourceUs >= keep.startUs && sourceUs < keep.endUs) {
            for ((range, speed) in EditPlanner.speedSegments(keep, spec.effects.speeds)) {
                if (sourceUs >= range.endUs) {
                    outputUs += (range.endUs - range.startUs) / speed.toDouble()
                } else {
                    outputUs += (sourceUs - range.startUs) / speed.toDouble()
                    break
                }
            }
            return outputUs.toLong()
        }
        for ((range, speed) in EditPlanner.speedSegments(keep, spec.effects.speeds)) {
            outputUs += (range.endUs - range.startUs) / speed.toDouble()
        }
    }
    return null
}
