package com.doggy.clip_manager.core.data.operation

import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

fun payload(size: Int, seed: Int = size): ByteArray = Random(seed).nextBytes(size)

fun bytesOnDisk(dir: File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

fun leftovers(dir: File): List<String> = dir.walkTopDown().filter { it.name.endsWith(PARTIAL_SUFFIX) }.map { it.name }.toList()

class ProgressLog {
    val updates = mutableListOf<TransferProgress>()

    val steps: List<Long> get() = updates.map { it.bytesDone }.zipWithNext { a, b -> b - a }.filter { it != 0L }

    fun record(progress: TransferProgress) {
        updates += progress
    }
}

suspend fun cancelWhen(condition: (TransferProgress) -> Boolean, work: suspend (TransferMeter) -> Unit): Boolean = coroutineScope {
    lateinit var job: Job
    val meter = TransferMeter { if (condition(it)) job.cancel() }
    job = launch(Dispatchers.IO, start = CoroutineStart.LAZY) { work(meter) }
    job.start()
    job.join()
    job.isCancelled
}
