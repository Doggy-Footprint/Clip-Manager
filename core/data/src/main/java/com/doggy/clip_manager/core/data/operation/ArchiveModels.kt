package com.doggy.clip_manager.core.data.operation

import java.io.File

data class ArchiveEntry(val path: String, val isDirectory: Boolean, val size: Long, val crc: Long? = null)

data class ArchiveListing(
    val entries: List<ArchiveEntry>,
    val readOnly: Boolean,
    val failureReason: ArchiveFailure?,
)

data class ExtractedFolder(val folder: File, val isWhole: Boolean)

enum class ArchiveFailure(val message: String) {
    PASSWORD_REQUIRED("암호가 필요합니다"),
    WRONG_PASSWORD("암호가 올바르지 않습니다"),
    CORRUPT("압축 파일이 손상되었거나 형식이 올바르지 않습니다"),
    UNSUPPORTED_METHOD("지원하지 않는 압축 방식입니다"),
    UNSAFE_ENTRY("저장소 밖을 가리키는 위험한 항목이 들어 있습니다"),
    TOO_DEEP("폴더가 너무 깊게 겹친 항목이 들어 있습니다"),
    BROKEN_LINK("원본 파일이 빠진 링크가 들어 있습니다"),
    SPARSE_FILE("빈 구간을 생략해 저장한 파일이 들어 있어 수정할 수 없습니다"),
    TOO_LARGE("항목이 너무 커서 열 수 없습니다"),
    NOT_ENOUGH_MEMORY("메모리가 부족해 열 수 없습니다"),
}

class ArchiveException(val failure: ArchiveFailure) : Exception(failure.message)

sealed interface ArchiveEdit {
    data class Rename(val path: String, val newName: String) : ArchiveEdit
    data class Copy(val path: String, val target: String) : ArchiveEdit
    data class Move(val path: String, val target: String) : ArchiveEdit
    data class Delete(val path: String) : ArchiveEdit
    data class Paste(val targetDir: String, val name: String, val file: File) : ArchiveEdit
    data class PasteFolder(val path: String) : ArchiveEdit
    data class CreateZip(val paths: List<String>, val target: String) : ArchiveEdit
}
