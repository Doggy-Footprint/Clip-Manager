package com.doggy.clip_manager.core.ui

import android.Manifest
import android.app.AppOpsManager
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

@RunWith(RobolectricTestRunner::class)
class StoragePermissionTest {

    @get:Rule
    val compose = createComposeRule()

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val registry = RecordingRegistry()

    private fun firstRun(): StoragePermissionState {
        lateinit var permission: StoragePermissionState
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry.owner) {
                permission = rememberStoragePermissionState()
            }
        }
        compose.waitForIdle()
        return permission
    }

    @Test
    @Config(sdk = [29])
    fun firstRunWithoutStorageAccess_asksForItAndTakesTheAnswer() {
        val permission = firstRun()

        val (requestCode, asked) = registry.launches.single()
        assertEquals(READ_AND_WRITE, (asked as Array<*>).toList())
        assertFalse(permission.granted)

        compose.runOnIdle { registry.dispatchResult(requestCode, READ_AND_WRITE.associateWith { true }) }

        compose.runOnIdle { assertTrue(permission.granted) }
    }

    @Test
    @Config(sdk = [29])
    fun firstRunWithStorageAccess_doesNotAsk() {
        shadowOf(app).grantPermissions(*READ_AND_WRITE.toTypedArray())

        val permission = firstRun()

        assertEquals(emptyList<Pair<Int, Any?>>(), registry.launches)
        assertTrue(permission.granted)
    }

    @Test
    @Config(sdk = [24])
    fun readOnlyAccessOnAndroid7_asksForWriteSoFileOperationsCanChangeStorage() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)

        val permission = firstRun()

        val (requestCode, asked) = registry.launches.single()
        assertEquals(READ_AND_WRITE, (asked as Array<*>).toList())
        assertFalse(permission.granted)

        compose.runOnIdle {
            registry.dispatchResult(
                requestCode,
                mapOf(Manifest.permission.READ_EXTERNAL_STORAGE to true, Manifest.permission.WRITE_EXTERNAL_STORAGE to false)
            )
        }

        compose.runOnIdle { assertFalse(permission.granted) }
    }

    @Test
    @Config(sdk = [35])
    fun firstRunOnAndroid11AndLater_opensAllFilesAccessForThisApp() {
        ShadowEnvironment.addExternalDir("emulated")
        val appOps = app.getSystemService(AppOpsManager::class.java)
        shadowOf(appOps).setMode(MANAGE_EXTERNAL_STORAGE_OP, app.applicationInfo.uid, app.packageName, AppOpsManager.MODE_IGNORED)

        val permission = firstRun()

        val settings = registry.launches.single().second as Intent
        assertEquals(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, settings.action)
        assertEquals(Uri.parse("package:${app.packageName}"), settings.data)
        assertFalse(permission.granted)
    }
}

private const val MANAGE_EXTERNAL_STORAGE_OP = "android:manage_external_storage"
private val READ_AND_WRITE = listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)

private class RecordingRegistry : ActivityResultRegistry() {
    val launches = mutableListOf<Pair<Int, Any?>>()

    val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = this@RecordingRegistry
    }

    override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
        launches += requestCode to input
    }
}
