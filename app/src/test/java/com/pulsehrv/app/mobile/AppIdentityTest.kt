package com.pulsehrv.app.mobile

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The name the app has on Google Play, for good. The watch app must have the same one. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppIdentityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun theAppHasItsPlayName() = assertEquals("com.sanjay.pulsehrv", context.packageName)

    @Test fun fileSharingUsesTheSameName() =
        assertNotNull(context.packageManager.resolveContentProvider("com.sanjay.pulsehrv.fileprovider", 0))

    /** One number for phone and watch: Play refuses two uploads with the same version code. */
    @Test fun phoneAndWatchNumbersNeverMeet() {
        fun code(module: String) = Regex("""versionCode = (\d+)""").find(java.io.File("../$module/build.gradle.kts").readText())!!.groupValues[1].toInt()
        assertEquals(code("app") + 10_000, code("wear"))
    }
}