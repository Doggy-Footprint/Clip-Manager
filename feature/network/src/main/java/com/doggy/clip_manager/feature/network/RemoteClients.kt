package com.doggy.clip_manager.feature.network

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

internal fun interface RemoteClientFactory {
    fun clientFor(server: RemoteServer): RemoteClient
}

@Singleton
internal class RemoteClients @Inject constructor(
    private val servers: ServerStore,
    private val factory: RemoteClientFactory,
) {
    private val clients = HashMap<String, RemoteClient>()

    fun tapped(serverId: String): RemoteClient = synchronized(clients) {
        clients[serverId] ?: factory.clientFor(saved(serverId)).also { clients[serverId] = it }
    }

    fun alreadyTapped(serverId: String): RemoteClient? = synchronized(clients) { clients[serverId] }

    fun forget(serverId: String): RemoteClient? = synchronized(clients) { clients.remove(serverId) }

    private fun saved(serverId: String): RemoteServer = try {
        servers.server(serverId)
    } catch (e: IOException) {
        null
    } ?: throw RemoteException(RemoteFailure.NO_CREDENTIALS)
}
