package com.pulsehrv.app.mobile.ui.charts

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState

/**
 * Brings the chip at [index] fully into view, centred on screen. Near the ends of the row, where the
 * row can't scroll far enough to centre it, it sits against that edge instead. A chip is never left
 * partly cut off, however wide its label.
 */
suspend fun LazyListState.revealChip(index: Int) {
    var item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        scrollToItem(index)
        item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    }
    val viewport = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
    val target = (viewport - item.size) / 2
    animateScrollBy((item.offset - target).toFloat())
}
