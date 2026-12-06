package com.doggy.clip_manager.core.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

@Stable
class StoragePermissionState internal constructor(granted: Boolean, private val launch: () -> Unit) {
    var granted by mutableStateOf(granted)
        internal set

    fun request() = launch()
}

@Composable
fun rememberStoragePermissionState(): StoragePermissionState {
    val context = LocalContext.current
    lateinit var state: StoragePermissionState

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        state.granted = isStoragePermissionGranted(context)
    }
    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { answers -> state.granted = LEGACY_STORAGE_PERMISSIONS.all { answers[it] == true } }

    state = remember {
        StoragePermissionState(isStoragePermissionGranted(context)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                settingsLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            } else {
                runtimePermissionLauncher.launch(LEGACY_STORAGE_PERMISSIONS.toTypedArray())
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!state.granted) state.request()
    }

    return state
}

private fun isStoragePermissionGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        LEGACY_STORAGE_PERMISSIONS.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}

private val LEGACY_STORAGE_PERMISSIONS =
    listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
