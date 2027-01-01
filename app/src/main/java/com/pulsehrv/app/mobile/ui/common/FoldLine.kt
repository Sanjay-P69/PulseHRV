package com.pulsehrv.app.mobile.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale

/**
 * One line of a detail page: its name, the one thing worth knowing, and what is behind it when open.
 * The page keeps which line is open, so that only one is at a time.
 */
@Composable
internal fun FoldLine(title: String, hint: String, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        // Closing a long line above can push this one off the screen.
        val here = remember { BringIntoViewRequester() }
        LaunchedEffect(open) { if (open) { withFrameNanos { }; here.bringIntoView() } }
        Surface(shape = RoundedCornerShape(20.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().bringIntoViewRequester(here)) {
            Row(
                Modifier.clickable(onClickLabel = if (open) "Close" else "Open", role = Role.Button, onClick = onToggle)
                    .semantics { stateDescription = if (open) "Open" else "Closed" }
                    .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text(hint, color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 8.dp))
                Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = HealthColors.subtitleColor)
            }
        }
        if (open) Column(Modifier.padding(top = 8.dp), content = content)
    }
