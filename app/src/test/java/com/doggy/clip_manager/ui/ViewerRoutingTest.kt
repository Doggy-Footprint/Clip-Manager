package com.doggy.clip_manager.ui

import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.ui.fakes.FakeViewerProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class OpenRequestKindTest {

    @Test
    fun kind_followsTheRequestTypeOrTheFileName() {
        val expected = mapOf(
            OpenRequest.Video("/storage/clip.ts") to ViewerKind.VIDEO,
            OpenRequest.Image("content://media/external/images/1") to ViewerKind.IMAGE,
            OpenRequest.File(FileOperationSource.Content("content://media/external/video/2", "clip.mkv")) to ViewerKind.VIDEO,
            OpenRequest.File(FileOperationSource.Local(File("/music/song.MP3"))) to ViewerKind.AUDIO,
            OpenRequest.File(FileOperationSource.Archived(File("/a.zip"), "pics/photo.png")) to ViewerKind.IMAGE,
            OpenRequest.File(FileOperationSource.Local(File("/docs/manual.pdf"))) to ViewerKind.PDF,
            OpenRequest.File(FileOperationSource.Local(File("/docs/notes.txt"))) to ViewerKind.TEXT,
            OpenRequest.File(FileOperationSource.Local(File("/comics/vol1.cbz"))) to ViewerKind.CBZ,
            OpenRequest.File(FileOperationSource.Archived(File("/a.zip"), "dir/data.bin")) to ViewerKind.UNSUPPORTED,
            OpenRequest.File(FileOperationSource.Local(File("/movies/mp4"))) to ViewerKind.UNSUPPORTED,
        )

        assertEquals(expected, expected.mapValues { (request, _) -> request.kind })
    }
}

class ViewersByKindTest {

    @Test
    fun disjointKinds_mapEachKindToTheViewerThatDeclaresIt() {
        val player = FakeViewerProvider(setOf(ViewerKind.VIDEO))
        val reader = FakeViewerProvider(setOf(ViewerKind.CBZ, ViewerKind.PDF))

        val result = viewersByKind(setOf(player, reader))

        assertEquals(mapOf(ViewerKind.VIDEO to player, ViewerKind.CBZ to reader, ViewerKind.PDF to reader), result)
    }

    @Test(expected = IllegalStateException::class)
    fun twoViewersDeclaringOneKind_fail() {
        viewersByKind(
            setOf(
                FakeViewerProvider(setOf(ViewerKind.VIDEO, ViewerKind.AUDIO)),
                FakeViewerProvider(setOf(ViewerKind.AUDIO)),
            ),
        )
    }

    @Test
    fun nothingOpen_goesToTheVideoViewer() {
        val player = FakeViewerProvider(setOf(ViewerKind.VIDEO))
        val registry = ExtensionsViewModel(emptySet(), emptySet(), emptySet(), emptySet(), emptySet(), setOf(player), emptySet())

        assertSame(player, registry.viewerFor(null))
    }
}

/**
 * The viewers the production build binds. A kind that two of them declare fails while the table is
 * built, and a kind that none of them declares fails the coverage check.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class BoundViewersTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var viewers: Set<@JvmSuppressWildcards ViewerProvider>

    @Test
    fun everyKind_hasExactlyOneBoundViewer() {
        hiltRule.inject()

        assertEquals(ViewerKind.entries.toSet(), viewersByKind(viewers).keys)
    }
}
