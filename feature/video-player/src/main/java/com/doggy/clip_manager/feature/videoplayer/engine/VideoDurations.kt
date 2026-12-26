package com.doggy.clip_manager.feature.videoplayer.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

private const val OPEN_AT_ONCE = 3

@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun videoDurations(paths: List<String>): Map<String, Long> = coroutineScope {
    val opening = Dispatchers.IO.limitedParallelism(OPEN_AT_ONCE)
    paths.map { path -> async(opening) { NativePlayer().lengthMs(path)?.let { path to it } } }.awaitAll().filterNotNull().toMap()
}
