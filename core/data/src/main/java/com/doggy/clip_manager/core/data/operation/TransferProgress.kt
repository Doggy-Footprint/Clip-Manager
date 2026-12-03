package com.doggy.clip_manager.core.data.operation

data class TransferProgress(
    val bytesDone: Long = 0L,
    val bytesTotal: Long = 0L,
    val filesDone: Int = 0,
    val filesTotal: Int = 0,
    val currentName: String? = null,
)

class TransferMeter(
    bytesTotal: Long = 0L,
    filesTotal: Int = 0,
    private val onChange: (TransferProgress) -> Unit = {},
) {
    var progress = TransferProgress(bytesTotal = bytesTotal, filesTotal = filesTotal)
        private set

    internal fun startFile(name: String) = publish(progress.copy(currentName = name))

    internal fun advance(bytes: Long) = publish(progress.copy(bytesDone = progress.bytesDone + bytes))

    internal fun finishFile() = publish(progress.copy(filesDone = progress.filesDone + 1))

    fun settle(base: TransferProgress, bytes: Long, files: Int) =
        publish(progress.copy(bytesDone = base.bytesDone + bytes, filesDone = base.filesDone + files))

    private fun publish(next: TransferProgress) {
        progress = next
        onChange(next)
    }
}

internal const val COPY_BUFFER_BYTES = 256 * 1024

internal const val PARTIAL_SUFFIX = ".clip-partial"
