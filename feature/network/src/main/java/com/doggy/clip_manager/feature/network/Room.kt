package com.doggy.clip_manager.feature.network

import java.io.File

internal const val SPARE_BYTES = 50L * 1024 * 1024

internal fun interface FreeSpace {
    fun bytesIn(folder: File): Long
}

internal sealed interface Room {
    data class Enough(val bytes: Long) : Room

    data class Short(val neededBytes: Long, val bytes: Long) : Room
}

internal fun FreeSpace.roomIn(folder: File, neededBytes: Long): Room {
    val room = (bytesIn(folder) - SPARE_BYTES).coerceAtLeast(0L)
    return if (neededBytes <= room) Room.Enough(room) else Room.Short(neededBytes, room)
}

internal fun Iterable<RemoteEntry>.totalBytes(): Long =
    fold(0L) { total, entry -> if (entry.sizeBytes > Long.MAX_VALUE - total) Long.MAX_VALUE else total + entry.sizeBytes }
