package com.doggy.clip_manager.core.operation

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MasterRed26Test {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun selected_answersMembershipWithoutComparingAgainstEverySelectedSource() {
        val archives = ArchiveRepository()
        val viewModel = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        val comparisons = AtomicInteger()
        val sources = (1..3000).map { FileOperationSource.Local(RedCountingFile("/storage/many/f$it.txt", comparisons)) }
        viewModel.selectAll(sources)
        val lastTen = sources.takeLast(10).map { FileOperationSource.Local(RedCountingFile(it.file.path, comparisons)) }
        comparisons.set(0)

        val found = lastTen.count { it in viewModel.selected.value }

        assertEquals(10, found)
        assertTrue("compared ${comparisons.get()} times for 10 lookups", comparisons.get() <= 20)
    }

    @Test
    fun selectionBar_whenOneSourceIsToggled_doesNotRecheckTheOthersOnDisk() {
        val stats = AtomicInteger()
        val photos = (1..300).map { FileOperationSource.Local(RedStatCountingFile(tempFolder.newFile("p$it.jpg").path, stats)) }
        var share by mutableStateOf(photos)
        composeTestRule.setContent { SelectionBottomBar(true, {}, {}, {}, {}, {}, share = share) }
        composeTestRule.onNodeWithText("공유").assertIsEnabled()
        stats.set(0)

        share = photos - photos[150]
        composeTestRule.waitForIdle()
        share = photos
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("공유").assertIsEnabled()
        assertEquals(0, stats.get())
    }
}

private class RedCountingFile(path: String, private val comparisons: AtomicInteger) : File(path) {
    override fun equals(other: Any?): Boolean {
        comparisons.incrementAndGet()
        return super.equals(other)
    }

    override fun hashCode(): Int = super.hashCode()
}

private class RedStatCountingFile(path: String, private val stats: AtomicInteger) : File(path) {
    override fun isDirectory(): Boolean {
        stats.incrementAndGet()
        return super.isDirectory()
    }
}
