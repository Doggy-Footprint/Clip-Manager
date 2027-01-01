package com.doggy.clip_manager.feature.videoplayer.engine

import java.io.File
import org.junit.Assert.assertThrows
import org.junit.Test

class NativeExporterTest {
    @Test
    fun theEngine_isLoadedByTheFirstExportAndNotByTheAppThatOffersIt() {
        val exporter = NativeExporter()

        assertThrows(UnsatisfiedLinkError::class.java) {
            exporter.saveFrame(File("video.mp4"), positionMs = 0, maxSide = 1_280, target = File("frame.jpg"), monitor = { true })
        }
    }
}
