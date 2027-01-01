package com.doggy.clip_manager.core.testing.compose

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule as createRuleForActivity
import androidx.compose.ui.test.junit4.createComposeRule as createRuleForContent
import androidx.compose.ui.test.junit4.createEmptyComposeRule as createRuleWithoutContent

@OptIn(ExperimentalTestApi::class)
fun createComposeRule(): ComposeContentTestRule = createRuleForContent(effectsRunWhenTheMainLooperIsIdle())

@OptIn(ExperimentalTestApi::class)
fun createEmptyComposeRule(): ComposeTestRule = createRuleWithoutContent(effectsRunWhenTheMainLooperIsIdle())

inline fun <reified A : ComponentActivity> createAndroidComposeRule() = createAndroidComposeRule(A::class.java)

@OptIn(ExperimentalTestApi::class)
fun <A : ComponentActivity> createAndroidComposeRule(activity: Class<A>): AndroidComposeTestRule<ActivityScenarioRule<A>, A> =
    createRuleForActivity(activity, effectsRunWhenTheMainLooperIsIdle())

@OptIn(ExperimentalCoroutinesApi::class)
private fun effectsRunWhenTheMainLooperIsIdle(): TestDispatcher {
    val effects = StandardTestDispatcher()
    Looper.getMainLooper().queue.addIdleHandler {
        Snapshot.sendApplyNotifications()
        effects.scheduler.runCurrent()
        true
    }
    return effects
}
