package com.doggy.clip_manager.core.editor

/**
 * Position of [sourceUs] on the edited output timeline (kept ranges concatenated in order, speed
 * applied), or null if the position falls in a cut-out part. Flips, overlays and frame layout do not
 * change timing, so they are ignored.
 */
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
