package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.CancellationException

internal inline fun <T> untrustedResult(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
} catch (e: StackOverflowError) {
    Result.failure(ArchiveException(ArchiveFailure.CORRUPT))
}
