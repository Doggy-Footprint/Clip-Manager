package com.doggy.clip_manager.feature.network

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import java.util.UUID

private const val KEY_DRAFT = "network.draft"
private const val MAX_PORT = 65_535
private const val SCHEME = "smb://"

internal enum class DraftProblem(@StringRes val message: Int) {
    HOST(R.string.feature_network_problem_host),
    SHARE(R.string.feature_network_problem_share),
    USER(R.string.feature_network_problem_user),
    PASSWORD(R.string.feature_network_problem_password),
}

internal data class ServerDraft(
    val original: RemoteServer? = null,
    val name: String = original?.name.orEmpty(),
    val host: String = original?.let { if (it.port == SMB_PORT) it.host else "${it.host}:${it.port}" }.orEmpty(),
    val share: String = original?.share.orEmpty(),
    val guest: Boolean = original != null && original.user == null,
    val user: String = original?.user.orEmpty(),
    val password: String = "",
    val problem: DraftProblem? = null,
) {
    private val address: ServerAddress? get() = ServerAddress.of(host, share)

    val keepsPassword: Boolean
        get() = original?.user != null && !guest && user.trim() == original.user && address?.let { it.host == original.host && it.port == original.port } == true

    fun check(): DraftProblem? {
        val typed = address
        return when {
            typed == null -> DraftProblem.HOST
            !isSafeName(typed.share) -> DraftProblem.SHARE
            !guest && user.isBlank() -> DraftProblem.USER
            !guest && password.isEmpty() && !keepsPassword -> DraftProblem.PASSWORD
            else -> null
        }
    }

    fun toServer(): RemoteServer? = address?.let {
        RemoteServer(
            id = original?.id ?: UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { it.share },
            host = it.host,
            share = it.share,
            user = if (guest) null else user.trim(),
            port = it.port,
        )
    }

    override fun toString(): String = "ServerDraft"
}

private class ServerAddress(val host: String, val port: Int, val share: String) {
    companion object {
        fun of(typedHost: String, typedShare: String): ServerAddress? {
            val slashed = typedHost.trim().replace('\\', '/')
            val parts = (if (slashed.startsWith(SCHEME, ignoreCase = true)) slashed.drop(SCHEME.length) else slashed).trim('/').split('/')
            val hostAndPort = parts.first()
            val hasPort = hostAndPort.count { it == ':' } == 1
            val host = if (hasPort) hostAndPort.substringBefore(':') else hostAndPort
            val port = if (hasPort) hostAndPort.substringAfter(':').toIntOrNull() ?: return null else SMB_PORT
            if (host.isEmpty() || port !in 1..MAX_PORT || host.any { it.isWhitespace() || it == '@' }) return null
            return ServerAddress(host, port, typedShare.trim().trim('/', '\\').ifEmpty { parts.getOrNull(1).orEmpty() })
        }
    }
}

internal fun SavedStateHandle.rememberDraft(draft: ServerDraft?) {
    this[KEY_DRAFT] = draft?.let { arrayListOf(it.original?.id.orEmpty(), it.name, it.host, it.share, it.user, it.guest.toString()) }
}

internal fun SavedStateHandle.rememberedDraft(servers: List<RemoteServer>): ServerDraft? {
    val (id, name, host, share, user) = get<ArrayList<String>>(KEY_DRAFT) ?: return null
    val original = servers.firstOrNull { it.id == id }
    return if (id.isNotEmpty() && original == null) null else ServerDraft(original, name, host, share, guest = get<ArrayList<String>>(KEY_DRAFT)?.last().toBoolean(), user)
}
