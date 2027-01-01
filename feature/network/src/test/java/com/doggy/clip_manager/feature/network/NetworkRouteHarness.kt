package com.doggy.clip_manager.feature.network

import android.Manifest
import android.content.pm.ProviderInfo
import android.net.Uri
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.feature.network.provider.RemoteAddress
import com.doggy.clip_manager.feature.network.provider.RemoteFileProvider
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

internal const val TIMEOUT_MS = 20_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h800dp")
internal abstract class NetworkRouteHarness {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temporary = TemporaryFolder()

    protected val client = FakeRemoteClient()
    protected val navigator = RecordingNavigator()
    protected val savedState = SavedStateHandle()
    protected val holiday = checkNotNull(RemotePath.ROOT.child("여름 휴가"))
    protected val clip = ByteArray(200_000) { it.toByte() }
    protected var freeBytes = Long.MAX_VALUE
    protected lateinit var store: ServerStore
    protected lateinit var clients: RemoteClients
    protected lateinit var operations: OperationViewModel
    protected lateinit var phone: File
    protected lateinit var authority: String

    protected val downloads: File get() = File(phone, Environment.DIRECTORY_DOWNLOADS)

    @Before
    fun prepare() {
        phone = temporary.newFolder()
        store = storeIn(temporary.newFolder())
        clients = RemoteClients(store) { client }
        authority = "${compose.activity.packageName}.network"
        Robolectric.buildContentProvider(RemoteFileProvider::class.java).create(ProviderInfo().apply { authority = this@NetworkRouteHarness.authority }).get()
            .clientsIn = { clients }
        val archives = ArchiveRepository()
        operations = OperationViewModel(FileOperationRepository(compose.activity, archives), TrashRepository(compose.activity, archives) { 0L })
        client.folders[RemotePath.ROOT] = RemoteListing(
            listOf(file("IMG_10.jpg"), file("IMG_2.jpg"), file("notes.unknown"), file("book.zip"), RemoteEntry("여름 휴가", isFolder = true), file(".hidden.jpg").copy(hidden = true)),
        )
        client.folders[holiday] = RemoteListing(listOf(file("clip.mp4", clip.size.toLong()), file("IMG_3.jpg")))
        client.put(checkNotNull(holiday.child("clip.mp4")), clip)
        listOf("clip.mp4", "IMG_3.jpg").forEach(::streamFromServer)
    }

    private fun streamFromServer(name: String) {
        val uri = Uri.parse(sourceOf(name, holiday).uri)
        Shadows.shadowOf(compose.activity.contentResolver).registerInputStreamSupplier(uri) {
            RemoteStream(clients.tapped("nas-id").open(checkNotNull(holiday.child(name))))
        }
    }

    protected fun file(name: String, size: Long = 2_000L) = RemoteEntry(name, isFolder = false, sizeBytes = size, modifiedMillis = 1_000L)

    protected fun sourceOf(name: String, folder: RemotePath = RemotePath.ROOT) =
        RemoteAddress("nas-id", checkNotNull(folder.child(name))).toSource(authority)

    protected fun viewModel() = NetworkViewModel(compose.activity, store, clients, TestFileRepository(phone), ArchiveRepository(), { freeBytes }, savedState)

    protected fun show(server: RemoteServer? = nasServer()) {
        Shadows.shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        server?.let { store.save(it, "made-up".toCharArray()) }
        val viewModel = viewModel()
        compose.setContent { NetworkRoute(navigator = navigator, viewModel = viewModel, operations = operations) }
    }

    protected fun count(text: String): Int = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    protected fun waitFor(vararg texts: String) = compose.waitRunningMain(TIMEOUT_MS) { texts.all { count(it) >= 1 } }

    protected fun tap(text: String) {
        waitFor(text)
        compose.onNodeWithText(text).performClick()
    }

    protected fun hold(text: String) {
        waitFor(text)
        compose.onNodeWithText(text).performTouchInput { longClick() }
    }

    protected fun openHoliday() {
        tap("거실 NAS")
        tap("여름 휴가")
        waitFor("clip.mp4")
    }

    protected fun top(text: String): Float = compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y
}
