package com.doggy.clip_manager.feature.network.smb

import com.doggy.clip_manager.feature.network.RemoteException
import com.doggy.clip_manager.feature.network.RemoteFailure
import com.hierynomus.mserref.NtStatus
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.protocol.transport.TransportException
import com.hierynomus.smbj.session.SMB2GuestSigningRequiredException
import java.io.EOFException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeoutException

private const val MAX_CAUSES = 10

private val statusFailures: Map<NtStatus, RemoteFailure> = mapOf(
    NtStatus.STATUS_LOGON_FAILURE to RemoteFailure.LOGIN_REFUSED,
    NtStatus.STATUS_PASSWORD_EXPIRED to RemoteFailure.LOGIN_REFUSED,
    NtStatus.STATUS_ACCOUNT_DISABLED to RemoteFailure.LOGIN_REFUSED,
    NtStatus.STATUS_LOGON_TYPE_NOT_GRANTED to RemoteFailure.LOGIN_REFUSED,
    NtStatus.STATUS_ACCESS_DENIED to RemoteFailure.ACCESS_DENIED,
    NtStatus.STATUS_PRIVILEGE_NOT_HELD to RemoteFailure.ACCESS_DENIED,
    NtStatus.STATUS_BAD_NETWORK_NAME to RemoteFailure.NO_SUCH_SHARE,
    NtStatus.STATUS_BAD_NETWORK_PATH to RemoteFailure.NO_SUCH_SHARE,
    NtStatus.STATUS_OBJECT_NAME_NOT_FOUND to RemoteFailure.NOT_FOUND,
    NtStatus.STATUS_OBJECT_PATH_NOT_FOUND to RemoteFailure.NOT_FOUND,
    NtStatus.STATUS_OBJECT_NAME_INVALID to RemoteFailure.NOT_FOUND,
    NtStatus.STATUS_NO_SUCH_FILE to RemoteFailure.NOT_FOUND,
    NtStatus.STATUS_NOT_FOUND to RemoteFailure.NOT_FOUND,
    NtStatus.STATUS_NOT_A_DIRECTORY to RemoteFailure.NOT_FOUND,
    NtStatus.STATUS_FILE_IS_A_DIRECTORY to RemoteFailure.NOT_FOUND,
    NtStatus.STATUS_DELETE_PENDING to RemoteFailure.NOT_FOUND,
    NtStatus.STATUS_SHARING_VIOLATION to RemoteFailure.IN_USE,
    NtStatus.STATUS_FILE_LOCK_CONFLICT to RemoteFailure.IN_USE,
    NtStatus.STATUS_USER_SESSION_DELETED to RemoteFailure.CONNECTION_LOST,
    NtStatus.STATUS_NETWORK_SESSION_EXPIRED to RemoteFailure.CONNECTION_LOST,
    NtStatus.STATUS_NETWORK_NAME_DELETED to RemoteFailure.CONNECTION_LOST,
    NtStatus.STATUS_CONNECTION_DISCONNECTED to RemoteFailure.CONNECTION_LOST,
    NtStatus.STATUS_CONNECTION_RESET to RemoteFailure.CONNECTION_LOST,
    NtStatus.STATUS_FILE_CLOSED to RemoteFailure.CONNECTION_LOST,
)

private fun knownFailureOf(cause: Throwable): RemoteFailure? = when (cause) {
    is RemoteException -> cause.failure
    is SMB2GuestSigningRequiredException -> RemoteFailure.GUEST_INSTEAD
    is SMBApiException -> statusFailures[cause.status] ?: RemoteFailure.REFUSED
    is UnknownHostException -> RemoteFailure.UNKNOWN_HOST
    is ConnectException, is SocketTimeoutException, is NoRouteToHostException, is SecurityException -> RemoteFailure.UNREACHABLE
    is TimeoutException -> RemoteFailure.NO_ANSWER
    is SocketException, is EOFException -> RemoteFailure.CONNECTION_LOST
    else -> null
}

private fun causesOf(error: Throwable): List<Throwable> = generateSequence(error) { it.cause }.take(MAX_CAUSES).toList()

private fun failureOf(error: Throwable, otherwise: RemoteFailure): RemoteFailure {
    val causes = causesOf(error)
    return causes.firstNotNullOfOrNull(::knownFailureOf)
        ?: if (causes.any { it is TransportException }) RemoteFailure.CONNECTION_LOST else otherwise
}

internal inline fun <T> naming(otherwise: RemoteFailure, lost: RemoteFailure = RemoteFailure.CONNECTION_LOST, block: () -> T): T = try {
    block()
} catch (e: Exception) {
    keepInterrupt(e)
    throw RemoteException(nameOf(e, otherwise, lost))
}

internal fun keepInterrupt(error: Exception) {
    if (causesOf(error).any { it is InterruptedException }) Thread.currentThread().interrupt()
}

internal fun nameOf(error: Exception, otherwise: RemoteFailure, lost: RemoteFailure): RemoteFailure =
    failureOf(error, otherwise).let { if (it == RemoteFailure.CONNECTION_LOST) lost else it }
