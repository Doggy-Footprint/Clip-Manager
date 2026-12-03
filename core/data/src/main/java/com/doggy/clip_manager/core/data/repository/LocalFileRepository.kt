package com.doggy.clip_manager.core.data.repository

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import com.doggy.clip_manager.core.data.FileListing
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.StorageVolume
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class LocalFileRepository @Inject constructor(
    @ApplicationContext context: Context,
) : FileRepository {
    override val rootDir: File = Environment.getExternalStorageDirectory()

    private val mounted = MutableStateFlow(readRemovableVolumes(context))
    override val removableVolumes: StateFlow<List<StorageVolume>> = mounted.asStateFlow()

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context, intent: Intent) {
                    mounted.value = readRemovableVolumes(receiverContext)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, volumeChanges(), Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, volumeChanges())
            }
        }
    }

    override suspend fun list(dir: File): List<FileEntry> =
        withContext(Dispatchers.IO) { FileListing.list(dir) }
}
