package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.Space

/**
 * Today keeps the figures on the page and the words about them behind a mark: an amber "!" when something
 * happened (a reading skipped or missed), a grey "i" for how to read what is there.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Mark(label: String, alert: Boolean = false, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier) {
        Icon(if (alert) Icons.Outlined.ErrorOutline else Icons.Outlined.Info, if (alert) "$label, something to check" else label,
            tint = if (alert) HealthColors.moderate else HealthColors.subtitleColor, modifier = Modifier.size(22.dp))
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }, containerColor = HealthColors.background) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = Space.l, end = Space.l, bottom = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(label, color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Medium, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}

/** A sentence inside a mark's sheet. */
@Composable
internal fun MarkLine(text: String) = Text(text, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp)