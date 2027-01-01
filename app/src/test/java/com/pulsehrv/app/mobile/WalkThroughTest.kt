package com.pulsehrv.app.mobile

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole app, used as the owner uses it: swiping between tabs, and Back returning to the same place. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class WalkThroughTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    /** A new phone starts with the three questions: answer them as a Galaxy Watch and Fitify user. */
    @org.junit.Before fun pastFirstStart() {
        if (rule.onAllNodesWithText("How to use PulseHRV").fetchSemanticsNodes().isNotEmpty()) { rule.onNodeWithText("Skip").performClick(); rule.waitForIdle() }
        if (rule.onAllNodesWithText("Welcome to PulseHRV").fetchSemanticsNodes().isEmpty()) return
        repeat(3) { rule.onNodeWithText("Next").performClick(); rule.waitForIdle() }
        rule.onNodeWithText("Start using PulseHRV").performClick(); rule.waitForIdle()
    }

    private fun back() { rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    private fun tab(name: String) { rule.onNodeWithContentDescription(name).performClick(); rule.waitForIdle() }
    private fun swipe(left: Boolean) {
        rule.onRoot().performTouchInput { val y = height * 0.3f; if (left) swipe(Offset(width * 0.85f, y), Offset(width * 0.15f, y), 200) else swipe(Offset(width * 0.15f, y), Offset(width * 0.85f, y), 200) }
        rule.waitForIdle()
    }

    @Test fun aSwipeChangesTheTab() {
        rule.onNodeWithText("No readings yet").assertIsDisplayed()
        swipe(left = true); rule.onNodeWithText("Practices").assertIsDisplayed()
        swipe(left = true); rule.onNodeWithContentDescription("PDF report").assertIsDisplayed()
        swipe(left = false); rule.onNodeWithText("Practices").assertIsDisplayed()
        back(); rule.onNodeWithContentDescription("Settings").assertIsDisplayed()
    }

    @Test fun backFromAMudraReturnsToTheMudras() {
        tab("Breathe")
        rule.onNodeWithText("How do you feel? e.g. can't sleep").onAncestors().filter(hasScrollToIndexAction()).onFirst().performTouchInput { swipeUp(); swipeUp() }
        rule.onNodeWithText("All hand positions").assertIsDisplayed()
        rule.onNodeWithContentDescription("Gyan Mudra").performClick()
        rule.onNodeWithText("1 of 31").assertIsDisplayed()
        swipe(left = true); rule.onNodeWithText("2 of 31").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("Next mudra").onFirst().performClick(); rule.waitForIdle()
        rule.onNodeWithText("3 of 31").assertIsDisplayed()
        back()
        rule.onNodeWithText("All hand positions").assertIsDisplayed()
        // and the same after looking at another tab
        tab("History"); tab("Breathe")
        rule.onNodeWithText("All hand positions").assertIsDisplayed()
    }

    @Test fun listsInsideBreatheKeepTheirPlace() {
        tab("Breathe")
        rule.onNodeWithText("Sleep").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Sleep Unwind").assertIsDisplayed(); rule.onNodeWithText("Calm Six").assertDoesNotExist()
        back()
        rule.onNodeWithText("All exercises").performClick(); rule.waitForIdle()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Lung Builder"))
        rule.onNodeWithText("Lung Builder").performClick(); rule.waitForIdle()
        back()
        rule.onNodeWithText("Lung Builder").assertIsDisplayed()
        // opened afresh it starts at the top again
        back(); rule.onNodeWithText("All exercises").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Calm Six").assertIsDisplayed()
    }

    @Test fun settingsKeepTheirPlace() {
        rule.onNodeWithContentDescription("Settings").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Readings").performClick(); rule.waitForIdle()
        rule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp(); swipeUp() }
        rule.onNodeWithText("Beat settings").performClick(); rule.waitForIdle()
        back()
        rule.onNodeWithText("Beat settings").assertIsDisplayed()
        // From a group back to the seven rows, then out of Settings.
        back(); rule.onNodeWithText("Breathing sounds").assertIsDisplayed()
        back(); rule.onNodeWithContentDescription("Settings").assertIsDisplayed()
    }

    @Test fun anOldBackupStillOpens() {
        val now = System.currentTimeMillis()
        val rows = (0..40).joinToString(",") { i -> """{"id":"r$i","timestamp":${now - i * 9 * 3_600_000L},"heartRateAvg":60,"rmssdStandard":40.0,"sdnnStandard":50.0,"stressBaevsky":35,"energyWelltory":62,"triggerType":"HOURLY_SCHEDULED"}""" }
        val n = MeasurementHistoryRepository.importBackupSnapshotJson("""{"schemaVersion":1,"exportedAt":$now,"deviceModel":"samsung","sessionCount":41,"dailySummaries":[],"sessions":[$rows]}""", merge = true)
        assertEquals(41, n)
    }
}
