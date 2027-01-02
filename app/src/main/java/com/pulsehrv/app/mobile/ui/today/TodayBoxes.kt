package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.ui.common.AppIcons

/** The greeting and the one sentence that answers "how am I doing?". */
@Composable
internal fun Headline(greeting: String, sentence: String) =
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = Space.s)) {
        Text(greeting, color = HealthColors.subtitleColor, fontSize = TypeScale.body)
        Text(sentence, color = HealthColors.titleColor, fontSize = TypeScale.headline, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
    }

/** One line for a box that is not needed at this hour; a tap opens it, and another closes it. */
@Composable
internal fun FoldRow(title: String, summary: String, open: Boolean, onToggle: () -> Unit) =
    Surface(onClick = onToggle, shape = RoundedCornerShape(24.dp), color = HealthColors.row,
        modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth().semantics { stateDescription = if (open) "Open" else "Closed" }) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = Space.l, vertical = Space.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            Text(summary, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
            Icon(if (open) AppIcons.up else AppIcons.down, null, tint = HealthColors.subtitleColor)
        }
    }

@Composable
internal fun BoxCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) {
        Column(Modifier.padding(Space.l), content = content)
    }
