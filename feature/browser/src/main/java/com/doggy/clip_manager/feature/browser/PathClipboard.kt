package com.doggy.clip_manager.feature.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import java.io.File

internal fun Context.copyPath(file: File) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(file.name, file.path))
    val systemConfirmsTheCopy = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    if (!systemConfirmsTheCopy) Toast.makeText(this, R.string.feature_browser_path_copied, Toast.LENGTH_SHORT).show()
}
