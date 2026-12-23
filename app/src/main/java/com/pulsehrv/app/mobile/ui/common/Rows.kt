package com.pulsehrv.app.mobile.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale

// The grouped lists, buttons and titles every screen shares, so the app looks like one app.

/** Corners of row [i] of [n] in a group: round outside, nearly square where rows meet. */
fun rowShape(i: Int, n: Int): Shape {
    val r = 24.dp; val k = 4.dp
    return when { n == 1 -> RoundedCornerShape(r); i == 0 -> RoundedCornerShape(r, r, k, k); i == n - 1 -> RoundedCornerShape(k, k, r, r); else -> RoundedCornerShape(k) }
}

/** Title of a tab. */
@Composable
fun BigTitle(text: String, modifier: Modifier = Modifier) = Text(text, color = HealthColors.titleColor, fontSize = TypeScale.page, lineHeight = 38.sp,
    fontWeight = FontWeight.Medium, modifier = modifier.semantics { heading() })

@Composable
fun SectionHead(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) =
    Row(modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 12.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = HealthColors.titleColor, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).semantics { heading() })
        action?.let { TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 4.dp), modifier = Modifier.heightIn(min = 48.dp)) {
            Text(it, color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium) } }
    }

/** Small teal heading above a group. */
@Composable
fun GroupHead(text: String, modifier: Modifier = Modifier) = Text(text, color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold,
    modifier = modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp).semantics { heading() })

/** Back arrow and where it goes, or the page's own name. */
@Composable
fun BackBar(text: String, onBack: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = false, trailing: @Composable () -> Unit = {}) =
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(AppIcons.back, "Back", tint = HealthColors.titleColor) }
        Text(text, color = if (strong) HealthColors.titleColor else HealthColors.subtitleColor, fontSize = if (strong) TypeScale.section else TypeScale.body,
            fontWeight = if (strong) FontWeight.Medium else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp).weight(1f))
        trailing()
    }

@Composable
fun IconTile(icon: ImageVector) = Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(HealthColors.tile), contentAlignment = Alignment.Center) {
    Icon(icon, null, tint = HealthColors.onTile, modifier = Modifier.size(22.dp))
}

/** One row of a group. [below] is drawn under the row inside the same shape (choices, an open chart). */
@Composable
fun ListRow(
    title: String, sub: String?, index: Int, count: Int, modifier: Modifier = Modifier, icon: ImageVector? = null,
    onClick: (() -> Unit)? = null, color: Color = HealthColors.row, value: String? = null, valueColor: Color = HealthColors.titleColor,
    arrow: ImageVector? = if (onClick != null) AppIcons.next else null, trailing: (@Composable () -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null
) = Surface(shape = rowShape(index, count), color = color, modifier = modifier.fillMaxWidth().padding(bottom = if (index < count - 1) 2.dp else 0.dp)) {
    Column {
        Row((if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { IconTile(icon); Spacer(Modifier.width(12.dp)) } else Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, lineHeight = 21.sp)
                sub?.let { Text(it, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 18.sp, modifier = Modifier.padding(top = 1.dp)) }
            }
            value?.let { Text(it, color = valueColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, textAlign = TextAlign.End, modifier = Modifier.padding(start = 8.dp)) }
            trailing?.let { Spacer(Modifier.width(8.dp)); it() }
            arrow?.let { Icon(it, null, tint = HealthColors.subtitleColor, modifier = Modifier.padding(start = 8.dp).size(20.dp)) }
        }
        below?.invoke(this)
    }
}

/** A row that switches something on or off; the whole row is the button. */
@Composable
fun SwitchRow(title: String, sub: String?, checked: Boolean, index: Int, count: Int, icon: ImageVector? = null, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) =
    ListRow(title, sub, index, count, modifier.clip(rowShape(index, count)).toggleable(checked, role = Role.Switch, onValueChange = onChange), icon = icon,
        trailing = { Switch(checked = checked, onCheckedChange = null) })

/** Connected buttons: pick one. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, (v, label) ->
            val on = v == selected; val r = 24.dp; val k = 8.dp
            val shape = when { on || options.size == 1 -> CircleShape; i == 0 -> RoundedCornerShape(r, k, k, r); i == options.size - 1 -> RoundedCornerShape(k, r, r, k); else -> RoundedCornerShape(k) }
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(shape).background(if (on) HealthColors.teal else HealthColors.innerSurface)
                .selectable(on, role = Role.RadioButton) { if (!on) Haptics.tick(view); onPick(v) }.padding(horizontal = 4.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (on) HealthColors.onAccent else HealthColors.titleColor, fontSize = TypeScale.body, textAlign = TextAlign.Center, lineHeight = 18.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2)
            }
        }
    }
}

/** Round − and + buttons with the value between them. */
@Composable
fun Stepper(value: String, onLess: () -> Unit, onMore: () -> Unit, what: String, width: Dp = 84.dp) = Row(verticalAlignment = Alignment.CenterVertically) {
    RoundButton(AppIcons.minus, "Less: $what", onLess)
    Text(value, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.widthIn(min = width))
    RoundButton(AppIcons.plus, "More: $what", onMore)
}

@Composable
fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val view = androidx.compose.ui.platform.LocalView.current
    FilledIconButton(onClick = { Haptics.tick(view); onClick() }, modifier = modifier.size(48.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = HealthColors.tile, contentColor = HealthColors.onTile)) {
        Icon(icon, label, Modifier.size(20.dp))
    }
}

/** The one main button of a page. */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    Button(onClick = { Haptics.firm(view); onClick() }, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 60.dp),
        colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) {
        icon?.let { Icon(it, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

/** Numbered steps in a group. */
@Composable
fun Steps(steps: List<String>) = Column {
    steps.forEachIndexed { i, s ->
        Surface(shape = rowShape(i, steps.size), color = HealthColors.row, modifier = Modifier.fillMaxWidth().padding(bottom = if (i < steps.size - 1) 2.dp else 0.dp)) {
            Row(Modifier.padding(12.dp)) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(HealthColors.tile), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = HealthColors.onTile, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                }
                Text(s, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 24.sp, modifier = Modifier.padding(start = 12.dp, top = 2.dp))
            }
        }
    }
}

@Composable
fun Ticks(items: List<String>) = Column(Modifier.padding(horizontal = 4.dp)) {
    items.forEach { Row(Modifier.padding(vertical = 4.dp)) {
        Icon(AppIcons.check, null, tint = HealthColors.teal, modifier = Modifier.padding(top = 3.dp).size(18.dp))
        Text(it, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 24.sp, modifier = Modifier.padding(start = 10.dp))
    } }
}

/** "When not to do it" box. */
@Composable
fun Restrictions(items: List<String>) = Surface(shape = RoundedCornerShape(24.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { Row {
            Box(Modifier.padding(top = 8.dp).size(8.dp).clip(CircleShape).background(HealthColors.moderate))
            Text(it, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 24.sp, modifier = Modifier.padding(start = 10.dp))
        } }
    }
}

fun Modifier.clickableRow(onClick: () -> Unit) = clickable(role = Role.Button, onClick = onClick)

/** Lets a child that brings its own side margins use the full width of a padded list. */
fun Modifier.layoutWide(side: Dp) = layout { m, c ->
    val extra = (side * 2).roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
    layout(c.maxWidth, p.height) { p.place(-side.roundToPx(), 0) }
}

/** A slim bar with a round knob: used for the time of day and for how long a practice lasts. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlimSlider(value: Float, range: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier, steps: Int = 0, onChange: (Float) -> Unit) {
    val done = ((value - range.start) / (range.endInclusive - range.start).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
    val view = androidx.compose.ui.platform.LocalView.current
    Slider(
        value = value, onValueChange = { v -> if (steps > 0 && v != value) Haptics.tick(view); onChange(v) }, valueRange = range, steps = steps, modifier = modifier,
        thumb = { Box(Modifier.size(20.dp).background(HealthColors.teal, CircleShape)) },
        track = {
            Box(Modifier.fillMaxWidth().height(8.dp).background(HealthColors.track, CircleShape)) {
                Box(Modifier.fillMaxWidth(done).height(8.dp).background(HealthColors.teal, CircleShape))
            }
        }
    )
}
