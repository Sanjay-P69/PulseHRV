package com.pulsehrv.app.mobile.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.ReadingSource

@Composable
internal fun SourceChips(picked: ReadingSource, onPick: (ReadingSource) -> Unit, modifier: Modifier = Modifier) =
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        ReadingSource.entries.forEach { s -> FilterChip(picked == s, { onPick(s) }, { Text(s.label, fontSize = TypeScale.body) }, Modifier.heightIn(min = 48.dp)) }
    }
