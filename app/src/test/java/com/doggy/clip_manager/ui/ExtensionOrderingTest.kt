package com.doggy.clip_manager.ui

import com.doggy.clip_manager.core.extension.BuiltInTab
import com.doggy.clip_manager.ui.fakes.FakeBuiltInTabOverride
import com.doggy.clip_manager.ui.fakes.FakeRailAction
import com.doggy.clip_manager.ui.fakes.FakeSelectionAction
import com.doggy.clip_manager.ui.fakes.FakeSettingsSection
import com.doggy.clip_manager.ui.fakes.FakeTabExtension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class OrderedTabExtensionsTest {

    @Test
    fun distinctOrders_sortsAscendingByOrder() {
        val b = FakeTabExtension(id = "b", order = 2)
        val a = FakeTabExtension(id = "a", order = 1)

        val result = orderedTabExtensions(setOf(b, a))

        assertEquals(listOf(a, b), result)
    }

    @Test
    fun equalOrders_tieBreaksByIdAscending() {
        val y = FakeTabExtension(id = "y", order = 5)
        val x = FakeTabExtension(id = "x", order = 5)

        val result = orderedTabExtensions(setOf(y, x))

        assertEquals(listOf(x, y), result)
    }

    @Test
    fun empty_returnsEmptyList() {
        val result = orderedTabExtensions(emptySet())

        assertTrue(result.isEmpty())
    }
}

class OrderedSettingsSectionsTest {

    @Test
    fun distinctOrders_sortsAscendingByOrder() {
        val z = FakeSettingsSection(id = "z", order = 5)
        val a = FakeSettingsSection(id = "a", order = 1)

        val result = orderedSettingsSections(setOf(z, a))

        assertEquals(listOf(a, z), result)
    }

    @Test
    fun equalOrders_tieBreaksByIdAscending() {
        val b = FakeSettingsSection(id = "b", order = 3)
        val a = FakeSettingsSection(id = "a", order = 3)

        val result = orderedSettingsSections(setOf(b, a))

        assertEquals(listOf(a, b), result)
    }

    @Test
    fun empty_returnsEmptyList() {
        val result = orderedSettingsSections(emptySet())

        assertTrue(result.isEmpty())
    }
}

class OverridesByTabIdTest {

    @Test
    fun empty_returnsEmptyMap() {
        val result = overridesByTabId(emptySet())

        assertTrue(result.isEmpty())
    }

    @Test
    fun uniqueTargets_mapsEachTargetTabIdToItsInstance() {
        val images = FakeBuiltInTabOverride(target = BuiltInTab.IMAGES)
        val files = FakeBuiltInTabOverride(target = BuiltInTab.FILES)

        val result = overridesByTabId(setOf(images, files))

        assertEquals(2, result.size)
        assertTrue(result[BuiltInTab.IMAGES.tabId] === images)
        assertTrue(result[BuiltInTab.FILES.tabId] === files)
    }

    @Test
    fun duplicateTarget_throwsIllegalStateExceptionNamingTarget() {
        val first = FakeBuiltInTabOverride(target = BuiltInTab.IMAGES)
        val second = FakeBuiltInTabOverride(target = BuiltInTab.IMAGES)

        try {
            overridesByTabId(setOf(first, second))
            fail("Expected IllegalStateException for duplicate IMAGES override target")
        } catch (e: IllegalStateException) {
            assertTrue(
                "exception message should mention IMAGES, was: ${e.message}",
                e.message?.contains("IMAGES") == true,
            )
        }
    }
}

class OrderedRailActionsTest {

    @Test
    fun sortsByOrderThenId() {
        val late = FakeRailAction(id = "a", order = 2)
        val tieB = FakeRailAction(id = "b", order = 1)
        val tieA = FakeRailAction(id = "a", order = 1)

        val result = orderedRailActions(setOf(late, tieB, tieA))

        assertEquals(listOf(tieA, tieB, late), result)
    }
}

class OrderedSelectionActionsTest {

    @Test
    fun sortsByOrderThenId() {
        val late = FakeSelectionAction(id = "a", order = 2)
        val tieB = FakeSelectionAction(id = "b", order = 1)
        val tieA = FakeSelectionAction(id = "a", order = 1)

        assertEquals(listOf(tieA, tieB, late), orderedSelectionActions(setOf(late, tieB, tieA)))
    }
}
