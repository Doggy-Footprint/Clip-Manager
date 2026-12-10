package com.doggy.clip_manager.ui

import java.io.File
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

class BackDispatchManifestTest {

    @Test
    fun mergedManifest_routesBackThroughOnBackInvokedCallback() {
        val application = mergedManifest().getElementsByTagName("application").item(0) as Element

        assertEquals("true", application.getAttributeNS(ANDROID_NS, "enableOnBackInvokedCallback"))
    }

    private fun mergedManifest() = DocumentBuilderFactory.newInstance()
        .apply { isNamespaceAware = true }
        .newDocumentBuilder()
        .parse(File(unitTestConfig().getProperty("android_merged_manifest")))

    private fun unitTestConfig() = Properties().apply {
        BackDispatchManifestTest::class.java.getResourceAsStream("/com/android/tools/test_config.properties")!!.use(::load)
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
