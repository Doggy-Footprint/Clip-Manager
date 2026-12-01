package com.doggy.clip_manager.core.data.operation

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

class ConsentRequiredException(val intentSender: IntentSender) : Exception()

private fun consentSenderFor(resolver: ContentResolver, uri: Uri, cause: SecurityException): IntentSender {
    if (cause is RecoverableSecurityException) return cause.userAction.actionIntent.intentSender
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
