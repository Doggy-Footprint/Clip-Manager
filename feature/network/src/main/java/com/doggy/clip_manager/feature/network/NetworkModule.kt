package com.doggy.clip_manager.feature.network

import android.content.Context
import com.doggy.clip_manager.feature.network.smb.SmbRemoteClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

private const val SERVER_FILE = "network_servers"
private const val SERVER_KEY = "feature_network_servers"

@Module
@InstallIn(SingletonComponent::class)
internal object NetworkModule {
    @Provides
    @Singleton
    fun servers(@ApplicationContext context: Context): ServerStore =
        ServerStore(File(context.noBackupFilesDir, SERVER_FILE), SecretBox(DeviceKeys(SERVER_KEY)))

    @Provides
    fun freeSpace(): FreeSpace = FreeSpace { it.usableSpace }

    @Provides
    fun clientFactory(servers: ServerStore): RemoteClientFactory =
        RemoteClientFactory { server -> SmbRemoteClient(server, { servers.credentialsOf(server.id) }) }
}
