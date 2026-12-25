package com.doggy.clip_manager.core.model

const val SMALLEST_MERGE_GROUP = 2

data class MergeGroup(val id: Long, val kind: MediaKind, val fingerprints: List<String>)

fun List<MergeGroup>.presentIn(fingerprints: Set<String>): List<MergeGroup> =
    map { group -> group.copy(fingerprints = group.fingerprints.filter { it in fingerprints }) }
        .filter { it.fingerprints.size >= SMALLEST_MERGE_GROUP }
