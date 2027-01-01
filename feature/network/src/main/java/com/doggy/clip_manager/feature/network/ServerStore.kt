package com.doggy.clip_manager.feature.network

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal sealed interface SavedServers {
    data object Loading : SavedServers

    data class Readable(val servers: List<RemoteServer>) : SavedServers

    data object Unreadable : SavedServers
}

internal class UnreadableServersException : IOException("the saved servers cannot be read")

@Serializable
private class StoredServer(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val share: String,
    val user: String?,
    val password: CharArray,
) {
    fun shown() = RemoteServer(id, name, host, share, user, port)

    fun forget() = password.fill('\u0000')
}

internal class ServerStore(file: File, private val box: SecretBox) {
    private val file = AtomicFile(file)
    private val lock = Any()
    private val _saved = MutableStateFlow<SavedServers>(SavedServers.Loading)
    val saved: StateFlow<SavedServers> = _saved.asStateFlow()

    fun load() = synchronized(lock) {
        _saved.value = try {
            reading { stored -> SavedServers.Readable(stored.map { it.shown() }) }
        } catch (e: IOException) {
            SavedServers.Unreadable
        }
    }

    fun server(id: String): RemoteServer? = synchronized(lock) { reading { stored -> stored.firstOrNull { it.id == id }?.shown() } }

    fun credentialsOf(id: String): Credentials? = synchronized(lock) {
        reading { stored ->
            val server = stored.firstOrNull { it.id == id } ?: return@reading null
            server.user?.let { Credentials(it, server.password.copyOf()) }
        }
    }

    fun save(server: RemoteServer, newPassword: CharArray?) = changing { stored ->
        val old = stored.firstOrNull { it.id == server.id }
        val password = if (server.user == null) CharArray(0) else newPassword?.copyOf() ?: old?.password?.copyOf() ?: CharArray(0)
        val entry = StoredServer(server.id, server.name, server.host, server.port, server.share, server.user, password)
        if (old == null) stored + entry else stored.map { if (it === old) entry else it }
    }

    fun remove(id: String) = changing { stored -> stored.filterNot { it.id == id } }

    fun startOver() = synchronized(lock) {
        file.delete()
        unreadableUnlessOpened { box.renewKey() }
        _saved.value = SavedServers.Readable(emptyList())
    }

    private fun changing(change: (List<StoredServer>) -> List<StoredServer>) = synchronized(lock) {
        reading { stored ->
            val changed = change(stored)
            write(changed)
            _saved.value = SavedServers.Readable(changed.map { it.shown() })
            (changed - stored.toSet()).forEach { it.forget() }
        }
    }

    private fun <T> reading(use: (List<StoredServer>) -> T): T {
        val stored = read()
        return try {
            use(stored)
        } finally {
            stored.forEach { it.forget() }
        }
    }

    private fun read(): List<StoredServer> {
        val sealed = try {
            file.readFully()
        } catch (e: FileNotFoundException) {
            return emptyList()
        }
        return unreadableUnlessOpened {
            val plain = box.open(sealed)
            try {
                Json.decodeFromString<List<StoredServer>>(plain.decodeToString())
            } finally {
                plain.fill(0)
            }
        }
    }

    private fun write(servers: List<StoredServer>) {
        val plain = Json.encodeToString(servers).encodeToByteArray()
        val sealed = try {
            unreadableUnlessOpened { box.seal(plain) }
        } finally {
            plain.fill(0)
        }
        val stream = file.startWrite()
        try {
            stream.write(sealed)
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
            throw e
        }
    }
}

private inline fun <T> unreadableUnlessOpened(block: () -> T): T = try {
    block()
} catch (e: GeneralSecurityException) {
    throw UnreadableServersException()
} catch (e: ProviderException) {
    throw UnreadableServersException()
} catch (e: SerializationException) {
    throw UnreadableServersException()
}
