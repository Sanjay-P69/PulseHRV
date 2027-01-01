package com.pulsehrv.app.mobile

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulsehrv.app.mobile.fitify.FitifyImportState
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.ui.fitify.FitifyCardContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What Google Play and Health Connect look at: the policy, and no screen reading in the Play version. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PrivacyPolicyTest {
    @get:Rule val compose = createComposeRule()
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun target(intent: Intent) = app.packageManager.queryIntentActivities(intent.setPackage(app.packageName), 0)
        .map { it.activityInfo.targetActivity ?: it.activityInfo.name }

    @Test fun healthConnectOpensThePolicy() {
        val policy = listOf(PrivacyPolicyActivity::class.java.name)
        assertEquals(policy, target(Intent("androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE")))
        assertEquals(policy, target(Intent("android.intent.action.VIEW_PERMISSION_USAGE").addCategory("android.intent.category.HEALTH_PERMISSIONS")))
    }

    @Test fun thePolicyNamesEveryHealthTypeWeRead() {
        val text = app.resources.openRawResource(R.raw.privacy_policy).bufferedReader().readText().lowercase()
        for (t in listOf("sleep", "exercise", "heart rate", "vo2 max", "steps", "floors", "weight")) assertTrue(t, t in text)
        assertTrue("height is no longer read", "height" !in text)
        // A new Health Connect permission must be added to the policy first.
        assertEquals(setOf("READ_SLEEP", "READ_EXERCISE", "READ_HEART_RATE", "READ_VO2_MAX", "READ_STEPS", "READ_FLOORS_CLIMBED", "READ_WEIGHT",
            "READ_HEALTH_DATA_HISTORY", "WRITE_HEART_RATE_VARIABILITY", "WRITE_MINDFULNESS"),
            app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions!!
                .filter { it.startsWith("android.permission.health.") }.map { it.substringAfterLast('.') }.toSet())
    }

    @Test fun importButtonsAreHiddenWhenTheServiceIsMissing() {
        compose.setContent { PulseHrvTheme {
            FitifyCardContent(listOf(FitifyWorkout(System.currentTimeMillis(), "Tabata", 7, 60, emptyList(), 0)), FitifyImportState.Idle, canImport = false, onImport = {})
        } }
        compose.onNodeWithText("Tabata").assertExists()
        compose.onNodeWithText("Import from Fitify").assertDoesNotExist()
        compose.onNodeWithText("All workouts since 2023").assertDoesNotExist()
    }
}