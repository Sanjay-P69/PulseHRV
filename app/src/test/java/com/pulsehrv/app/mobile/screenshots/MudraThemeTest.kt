package com.pulsehrv.app.mobile.screenshots

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.PulseHrvTheme
import com.pulsehrv.app.mobile.ThemeChoice
import com.pulsehrv.app.mobile.pranayama.MudraCatalog
import com.pulsehrv.app.mobile.ui.pranayama.MudraPicture
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The hand drawings with the app set to Light while the phone is dark. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-night-xxhdpi", sdk = [35])
class MudraThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun lightOnADarkPhone() {
        java.io.File("build/screenshots").mkdirs()
        androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("pulse_prefs", 0).edit().putString("theme", ThemeChoice.LIGHT).commit()
        compose.setContent {
            PulseHrvTheme {
                Surface(color = HealthColors.background) {
                    Column(Modifier.padding(16.dp)) {
                        listOf("gyan", "vishnu").forEach { MudraPicture(MudraCatalog.byId(it)!!, Modifier.size(220.dp)) }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/mudra_light.png")
    }
}
