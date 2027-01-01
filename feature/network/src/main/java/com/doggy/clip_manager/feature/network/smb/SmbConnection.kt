package com.doggy.clip_manager.feature.network.smb

import com.doggy.clip_manager.feature.network.Credentials
import com.doggy.clip_manager.feature.network.RemoteException
import com.doggy.clip_manager.feature.network.RemoteFailure
import com.doggy.clip_manager.feature.network.RemoteServer
import com.hierynomus.protocol.commons.socket.ProxySocketFactory
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.auth.NtlmAuthenticator
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import java.io.Closeable
import java.util.concurrent.TimeUnit

internal data class SmbTimeLimits(
    val connectMillis: Int = 10_000,
    val requestMillis: Long = 15_000L,
    val readMillis: Long = 5_000L,
)

internal class SmbConnection private constructor(private val transport: GuardedTransport, val share: DiskShare) : Closeable {
    override fun close() = transport.hangUp()

    companion object {
        fun open(server: RemoteServer, credentials: Credentials?, limits: SmbTimeLimits): SmbConnection {
            val transport = GuardedTransport()
            var connected: SmbConnection? = null
            try {
                val connection = naming(otherwise = RemoteFailure.NOT_SMB, lost = RemoteFailure.NOT_SMB) {
                    SMBClient(configOf(credentials, limits, transport)).connect(server.host, server.port)
                }
                val session = if (credentials == null) connection.signInAsGuest() else connection.signInAs(credentials)
                val share = naming(otherwise = RemoteFailure.REFUSED) { session.connectShare(server.share) }
                if (share !is DiskShare) throw RemoteException(RemoteFailure.NO_SUCH_SHARE)
                return SmbConnection(transport, share).also { connected = it }
            } finally {
                if (connected == null) transport.hangUp()
            }
        }
    }
}

private fun configOf(credentials: Credentials?, limits: SmbTimeLimits, transport: GuardedTransport): SmbConfig = SmbConfig.builder()
    .withSocketFactory(ProxySocketFactory(limits.connectMillis))
    .withTransportLayerFactory(transport)
    .withAuthenticators(NtlmAuthenticator.Factory())
    .withTimeout(limits.requestMillis, TimeUnit.MILLISECONDS)
    .withReadTimeout(limits.readMillis, TimeUnit.MILLISECONDS)
    .withDfsEnabled(false)
    .withDirectoryLeasingEnabled(false)
    .withSigningEnabled(true)
    .withSigningRequired(credentials != null)
    .withEncryptData(true)
    .build()

private val guestRefusals = setOf(RemoteFailure.LOGIN_REFUSED, RemoteFailure.GUEST_INSTEAD, RemoteFailure.ACCESS_DENIED)

private fun Connection.signInAsGuest(): Session = try {
    naming(otherwise = RemoteFailure.REFUSED) { authenticate(AuthenticationContext.guest()) }
} catch (e: RemoteException) {
    throw if (e.failure in guestRefusals) RemoteException(RemoteFailure.GUEST_REFUSED) else e
}

private fun Connection.signInAs(credentials: Credentials): Session {
    val domain = credentials.user.substringBefore('\\', missingDelimiterValue = "")
    val context = AuthenticationContext(credentials.user.substringAfter('\\'), credentials.password, domain)
    val session = try {
        naming(otherwise = RemoteFailure.REFUSED) { authenticate(context) }
    } finally {
        context.password.fill('\u0000')
    }
    if (session.isGuest || session.isAnonymous) throw RemoteException(RemoteFailure.GUEST_INSTEAD)
    session.sessionContext.isSigningRequired = true
    return session
}
