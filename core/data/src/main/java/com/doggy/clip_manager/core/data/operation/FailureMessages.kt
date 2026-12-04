package com.doggy.clip_manager.core.data.operation

import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import java.io.IOException
import java.nio.file.AccessDeniedException

const val UNKNOWN_FAILURE = "알 수 없는 오류가 발생했습니다"

private const val LOG_TAG = "FileOperation"

class UserFacingException(override val message: String, cause: Throwable? = null) : IOException(message, cause)

internal enum class StorageFailure(val message: String) {
    NO_SPACE("저장 공간이 부족합니다"),
    READ_ONLY("읽기 전용 저장소에는 쓸 수 없습니다"),
    ACCESS_DENIED("권한이 없어 파일에 접근할 수 없습니다"),
    NAME_TOO_LONG("이름이 너무 깁니다"),
    NOT_FOUND("파일을 찾을 수 없습니다"),
}

private val errnoFailures: Map<Int, StorageFailure> by lazy {
    mapOf(
        OsConstants.ENOSPC to StorageFailure.NO_SPACE,
        OsConstants.EDQUOT to StorageFailure.NO_SPACE,
        OsConstants.EROFS to StorageFailure.READ_ONLY,
        OsConstants.EACCES to StorageFailure.ACCESS_DENIED,
        OsConstants.EPERM to StorageFailure.ACCESS_DENIED,
        OsConstants.ENAMETOOLONG to StorageFailure.NAME_TOO_LONG,
        OsConstants.ENOENT to StorageFailure.NOT_FOUND,
    )
}

internal fun storageFailureOf(error: Throwable): StorageFailure? =
    generateSequence(error) { it.cause }.firstNotNullOfOrNull { cause ->
        when (cause) {
            is ErrnoException -> errnoFailures[cause.errno]
            is AccessDeniedException, is SecurityException -> StorageFailure.ACCESS_DENIED
            is java.nio.file.NoSuchFileException, is kotlin.io.NoSuchFileException -> StorageFailure.NOT_FOUND
            else -> null
        }
    }

fun userMessageOf(error: Throwable, fallback: String = UNKNOWN_FAILURE): String {
    if (error is UserFacingException) return error.message
    if (error is ArchiveException) return error.failure.message
    Log.w(LOG_TAG, "file operation failed", error)
    return storageFailureOf(error)?.message ?: fallback
}

internal fun <T> Result<T>.withUserMessage(fallback: String = UNKNOWN_FAILURE): Result<T> {
    val error = exceptionOrNull() ?: return this
    if (error is UserFacingException || error is ArchiveException) return this
    return Result.failure(UserFacingException(userMessageOf(error, fallback), error))
}
