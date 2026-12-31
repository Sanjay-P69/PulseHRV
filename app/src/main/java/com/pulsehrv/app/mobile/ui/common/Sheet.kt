package com.pulsehrv.app.mobile.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale

/** A page over the whole screen, with the way back staying put while it scrolls. */
@Composable
fun FullPage(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        com.pulsehrv.app.mobile.MatchBars()
        Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) { PageBody(title, onClose, content) }
    }

@Composable
fun PageBody(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.systemBarsPadding().imePadding()) {
    BackBar(title, onClose, strong = true)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.l).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(Space.m), content = content)
}

/** The plain card of the new pages. */
@Composable
fun PageCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) { Column(Modifier.padding(20.dp), content = content) }

/** Small print. */
@Composable
fun Small(text: String, modifier: Modifier = Modifier) = Text(text, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 20.sp, modifier = modifier)

@Composable
fun Body(text: String, modifier: Modifier = Modifier) = Text(text, color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 23.sp, modifier = modifier)
