package com.pulsehrv.app.mobile.ui.common

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import com.pulsehrv.app.mobile.insights.TodayCustom

private const val PREFS = "today_layout"
private val kept = mutableStateMapOf<TodayCustom.Slot, List<TodayCustom.Row>>()

/** The saved order for [slot]; screens that read it redraw when it changes. */
internal fun todayRows(context: Context, slot: TodayCustom.Slot): List<TodayCustom.Row> =
    kept[slot] ?: TodayCustom.read(slot, context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(slot.name, null))

/** After a restore: the choices are read from the store again. */
internal fun reloadScreenChoices(context: Context) {
    BarChoice.reload(context)
    kept.clear()
    reloadAverages()
}

/** Null goes back to the standard order. */
internal fun saveTodayRows(context: Context, slot: TodayCustom.Slot, rows: List<TodayCustom.Row>?) {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
    if (rows == null) prefs.remove(slot.name) else prefs.putString(slot.name, TodayCustom.write(rows))
    prefs.apply()
    kept[slot] = rows ?: TodayCustom.standard(slot)
}
