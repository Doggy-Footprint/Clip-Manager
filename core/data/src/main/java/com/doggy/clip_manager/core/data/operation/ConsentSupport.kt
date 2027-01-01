package com.doggy.clip_manager.core.data.operation

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore

private const val SHARED_FILE_NOT_DELETABLE = "이 파일을 보낸 앱이 삭제를 허용하지 않습니다"

class ConsentRequiredException(val intentSender: IntentSender) : Exception()

private fun consentSenderFor(resolver: ContentResolver, uri: Uri, cause: SecurityException): IntentSender {
    if (cause is RecoverableSecurityException) return cause.userAction.actionIntent.intentSender
    if (uri.authority != MediaStore.AUTHORITY) throw UserFacingException(SHARED_FILE_NOT_DELETABLE, cause)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        return MediaStore.createDeleteRequest(resolver, listOf(uri)).intentSender
    }
    throw cause
}

internal fun ContentResolver.deleteWithConsent(uri: Uri) {
    try {
        delete(uri, null, null)
    } catch (e: SecurityException) {
        throw ConsentRequiredException(consentSenderFor(this, uri, e))
    }
}

internal fun ContentResolver.requireDeletable(uri: Uri) {
    if (ownerForbidsDeletion(uri)) throw UserFacingException(SHARED_FILE_NOT_DELETABLE)
}

private fun ContentResolver.ownerForbidsDeletion(uri: Uri): Boolean = try {
    query(uri, null, null, null, null)?.use { cursor ->
        val flags = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
        cursor.moveToFirst() && flags >= 0 && !cursor.isNull(flags) &&
            cursor.getInt(flags) and DocumentsContract.Document.FLAG_SUPPORTS_DELETE == 0
    } ?: false
} catch (e: RuntimeException) {
    false
}
