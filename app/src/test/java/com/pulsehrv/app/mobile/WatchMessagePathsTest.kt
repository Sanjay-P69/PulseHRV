package com.pulsehrv.app.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Android drops a watch message whose path the manifest does not list, with no error. */
class WatchMessagePathsTest {
    @Test fun everyMessageThePhoneHandlesIsRegistered() {
        val main = File("src/main")
        val handled = Regex("\"(/pulse[a-z_]*)\"\\s*->").findAll(File(main, "java/com/pulsehrv/app/mobile/MobileWearableListenerService.kt").readText()).map { it.groupValues[1] }.toList()
        val listed = Regex("android:pathPrefix=\"([^\"]+)\"").findAll(File(main, "AndroidManifest.xml").readText()).map { it.groupValues[1] }.toList()
        assertTrue(handled.size > 5)
        assertEquals(emptyList<String>(), handled.filter { path -> listed.none { path.startsWith(it) } })
    }
}