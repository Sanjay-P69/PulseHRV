package com.pulsehrv.app.mobile

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.ui.common.BackBar
import com.pulsehrv.app.mobile.ui.common.BigTitle

const val PRIVACY_POLICY_URL = "https://devasy.github.io/pulsehrv-privacy/"

/** The privacy policy, kept in the app so it opens without internet. Health Connect's "why" link and Settings open it. */
class PrivacyPolicyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = resources.openRawResource(R.raw.privacy_policy).bufferedReader().use { it.readText() }
        val phoneDark = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        HealthColors.isDark = ThemeChoice.dark(ThemeChoice.read(this), phoneDark)
        window.decorView.setBackgroundColor(HealthColors.background.toArgb())
        setContent { PulseHrvTheme { PrivacyPolicyScreen(text, onBack = ::finish) {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL))) }
        } } }
    }
}

/** [text] has one paragraph a line; "# " starts a heading. */
@Composable
internal fun PrivacyPolicyScreen(text: String, onBack: () -> Unit, onOpenWeb: () -> Unit) = Surface(Modifier.fillMaxSize(), color = HealthColors.background) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar("Back", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BigTitle("Privacy policy")
            text.lines().filter { it.isNotBlank() }.forEach { line ->
                if (line.startsWith("# ")) Text(line.drop(2), color = HealthColors.titleColor, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 14.dp).semantics { heading() })
                else Text(line, color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 24.sp)
            }
            OutlinedButton(onClick = onOpenWeb, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp).fillMaxWidth().heightIn(min = 52.dp)) {
                Text("Open on the web", color = HealthColors.teal, fontSize = TypeScale.body)
            }
        }
    }
}