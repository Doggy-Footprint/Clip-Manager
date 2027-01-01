package com.doggy.clip_manager.feature.fileinfo

import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private const val TIMEOUT_MS = 5_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FavoritingFlowTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val fixture = FileInfoFixture()
    private val messages = mutableListOf<String>()
    private val viewModel = fixture.favoriting()

    private fun file(path: String): File = File(folder.root, path).also {
        it.parentFile?.mkdirs()
        it.createNewFile()
        fixture.readable(it.path)
    }

    private fun show() = rule.setContent { ClipTheme(dynamicColor = false) { FavoritingFlow(viewModel) { messages += it } } }

    private fun toggle(vararg sources: FileOperationSource): String {
        messages.clear()
        rule.runOnUiThread { viewModel.toggle(sources.toList()) }
        rule.waitRunningMain(TIMEOUT_MS) { messages.isNotEmpty() }
        return messages.single()
    }

    @Test
    fun folder_becomesAFavoriteItselfAndItsFilesDoNot() {
        val inside = file("album/a.mp4")
        val outside = file("b.jpg")
        val album = checkNotNull(inside.parentFile)
        show()

        val message = toggle(FileOperationSource.Local(album), FileOperationSource.Local(outside))

        assertEquals("2개를 즐겨찾기에 추가했습니다", message)
        assertEquals(setOf(album.path), fixture.favoriteFolders())
        assertEquals(true, fixture.infoOf(outside.path).favorite)
        assertEquals(false, fixture.infoOf(inside.path).favorite)
    }

    @Test
    fun selectionWithSomeFavorites_becomesAllFavoritesAndASecondTimeNone() {
        val files = listOf(file("a.mp4"), file("b.mp3"))
        val sources = files.map { FileOperationSource.Local(it) }
        show()
        toggle(sources.first())

        assertEquals("2개를 즐겨찾기에 추가했습니다", toggle(*sources.toTypedArray()))
        assertEquals(listOf(true, true), files.map { fixture.infoOf(it.path).favorite })

        assertEquals("2개를 즐겨찾기에서 뺐습니다", toggle(*sources.toTypedArray()))
        assertEquals(listOf(false, false), files.map { fixture.infoOf(it.path).favorite })
    }

    @Test
    fun itemsThatCannotBeFavorites_areNamedInTheMessage() {
        val document = FileOperationSource.Local(file("note.pdf"))
        val withoutPath = FileOperationSource.Content("content://media/1", "c.mp4")
        show()

        assertEquals(
            "1개를 즐겨찾기에 추가했습니다. 즐겨찾기할 수 없는 항목 2개는 뺐습니다",
            toggle(FileOperationSource.Local(file("a.mp4")), document, withoutPath),
        )
        assertEquals("즐겨찾기할 수 있는 항목이 없습니다", toggle(document, withoutPath))
    }
}
