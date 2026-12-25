package com.doggy.clip_manager.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.MainActivity
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = HiltTestApplication::class,
    sdk = [35],
    qualifiers = "w1280dp-h800dp-mdpi",
    shadows = [ShadowNativePlayer::class],
)
class SelectionActionTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val storage = GrantedStorage(ORIGINAL)

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun dialogOfAnAction_staysAfterTheSelectionIsClearedAndTheActivityIsRecreated() {
        openTheActionOn(ORIGINAL)

        compose.runOnUiThread { operations().clearSelection() }
        compose.waitForIdle()
        compose.onNodeWithText(dialogTitle(ORIGINAL)).assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        assertFalse(operations().selectionMode.value)
        compose.onNodeWithText(dialogTitle(ORIGINAL)).assertIsDisplayed()
    }

    @Test
    fun actionThatCreatesAFile_reloadsTheOpenListAndShowsItsMessageOnce() {
        openTheActionOn(ORIGINAL)
        val tick = operations().refreshTick.value

        compose.onNodeWithText(CONFIRM).performClick()
        compose.waitRunningMain(TIMEOUT_MS) { inTheList(COPY) && shows(DONE) }

        assertEquals(tick + 1, operations().refreshTick.value)
        compose.mainClock.advanceTimeBy(SNACKBAR_MS)
        compose.waitRunningMain(TIMEOUT_MS) { !shows(DONE) }
        listOf("동영상", "파일").forEach { tab ->
            compose.onNode(hasText(tab) and isSelectable()).performClick()
            compose.waitForIdle()
            assertFalse("the message came back on $tab", shows(DONE))
        }
    }

    private fun openTheActionOn(name: String) {
        compose.waitRunningMain(TIMEOUT_MS) { inTheList(name) }
        compose.onNode(listItem(name)).performTouchInput { longClick() }
        compose.waitRunningMain(TIMEOUT_MS) {
            shows(ONE_SELECTED) && compose.onAllNodes(hasContentDescription(MORE)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(MORE).performClick()
        compose.onNodeWithText(LABEL).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(dialogTitle(name)).assertIsDisplayed()
    }

    private fun operations(): OperationViewModel = ViewModelProvider(compose.activity)[OperationViewModel::class.java]

    private fun listItem(name: String) = hasText(name) and hasClickAction() and hasAnyAncestor(hasScrollAction())

    private fun inTheList(name: String) = compose.onAllNodes(listItem(name)).fetchSemanticsNodes().isNotEmpty()

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @HiltViewModel
    class CopyViewModel @Inject constructor() : ViewModel() {
        val asking = MutableStateFlow<List<FileOperationSource>>(emptyList())
    }

    class CopyAction @Inject constructor() : SelectionAction, RootContent {
        override val id = "test-copy"
        override val icon = ClipIcons.Edit
        override val order = 0

        @Composable
        override fun label() = LABEL

        override suspend fun appliesTo(sources: List<FileOperationSource>) = sources.all { it is FileOperationSource.Local && it.file.isFile }

        @Composable
        override fun rememberOnClick(): (List<FileOperationSource>) -> Unit {
            val copies: CopyViewModel = hiltViewModel()
            return { copies.asking.value = it }
        }

        @Composable
        override fun Content() {
            val copies: CopyViewModel = hiltViewModel()
            val operations: OperationViewModel = hiltViewModel()
            val sources by copies.asking.collectAsStateWithLifecycle()
            val source = sources.firstOrNull() as? FileOperationSource.Local ?: return
            AlertDialog(
                onDismissRequest = { copies.asking.value = emptyList() },
                title = { Text(dialogTitle(source.name)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            source.file.copyTo(File(source.file.parentFile, COPY))
                            copies.asking.value = emptyList()
                            operations.filesChanged(DONE)
                        },
                    ) { Text(CONFIRM) }
                },
            )
        }
    }

    @Module
    @InstallIn(SingletonComponent::class)
    interface TestBindings {
        @Binds
        @IntoSet
        fun action(action: CopyAction): SelectionAction

        @Binds
        @IntoSet
        fun dialog(action: CopyAction): RootContent
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val SNACKBAR_MS = 5_000L
        const val ORIGINAL = "clip.mp4"
        const val COPY = "clip copy.mp4"
        const val LABEL = "사본 만들기"
        const val CONFIRM = "만들기"
        const val DONE = "사본을 만들었습니다"
        const val MORE = "더보기"
        const val ONE_SELECTED = "선택 해제 (1)"

        fun dialogTitle(name: String) = "$name 사본"
    }
}
