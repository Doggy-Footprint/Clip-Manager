package com.doggy.clip_manager.ui

import java.io.File
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class PictureInPictureManifestTest {

    @Test
    fun mergedManifest_letsMainActivityEnterPictureInPictureWithoutRestarting() {
        val activity = mainActivity()

        assertEquals("true", activity.getAttributeNS(ANDROID_NS, "supportsPictureInPicture"))
        val handled = activity.getAttributeNS(ANDROID_NS, "configChanges").split("|").toSet()
        assertTrue("PiP resizes the window, so a missing one restarts the player: $handled", handled.containsAll(PIP_RESIZE_CHANGES))
    }

    private fun mainActivity(): Element {
        val activities = mergedManifest().getElementsByTagName("activity")
        return (0 until activities.length).map { activities.item(it) as Element }
            .single { it.getAttributeNS(ANDROID_NS, "name") == "com.doggy.clip_manager.MainActivity" }
    }

    private fun mergedManifest() = DocumentBuilderFactory.newInstance()
        .apply { isNamespaceAware = true }
        .newDocumentBuilder()
        .parse(File(unitTestConfig().getProperty("android_merged_manifest")))

    private fun unitTestConfig() = Properties().apply {
        checkNotNull(PictureInPictureManifestTest::class.java.getResourceAsStream("/com/android/tools/test_config.properties")).use(::load)
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        val PIP_RESIZE_CHANGES = setOf("screenSize", "smallestScreenSize", "screenLayout", "orientation")
    }
}
