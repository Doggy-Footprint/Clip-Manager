package com.doggy.clip_manager.ui

import android.Manifest
import android.app.Application
import android.os.Build
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.rules.ExternalResource
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowEnvironment

class GrantedStorage(private vararg val files: String) : ExternalResource() {
    val root: File get() = Environment.getExternalStorageDirectory()

    override fun before() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.MANAGE_EXTERNAL_STORAGE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ShadowEnvironment.addExternalDir("emulated")
        root.mkdirs()
        files.forEach { File(root, it).writeBytes(ByteArray(1)) }
    }
}
