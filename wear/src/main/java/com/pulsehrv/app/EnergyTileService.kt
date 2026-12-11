package com.pulsehrv.app

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tile: latest Energy score, when it was taken, and a one-tap "Measure" button. */
class EnergyTileService : TileService() {
    private val resVersion = "1"

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val score = LatestScore.load(this)
        val energyText = score?.energy?.toString() ?: "--"
        val sub = score?.let { "RMSSD ${it.rmssd} ms · " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(it.timestamp)) }
            ?: "No reading yet"
        val label = when {
            score == null -> ""
            score.energy >= 80 -> "Calm"
            score.energy >= 65 -> "Balanced"
            score.energy >= 45 -> "Busy"
            else -> "Strained"
        }

        fun text(t: String, size: Float, color: Int, bold: Boolean = false) = LayoutElementBuilders.Text.Builder()
            .setText(t)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder().setSize(sp(size)).setColor(argb(color))
                    .setWeight(if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL)
                    .build()
            ).build()

        val launch = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(WearMainActivity::class.java.name)
                    .addKeyToExtraMapping(WearMainActivity.EXTRA_START_READING, ActionBuilders.booleanExtra(true))
                    .build()
            ).build()

        val button = LayoutElementBuilders.Box.Builder()
            .setWidth(dp(130f)).setHeight(dp(52f))
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(ModifiersBuilders.Background.Builder().setColor(argb(0xFF7DD3C7.toInt()))
                        .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(26f)).build()).build())
                    .setClickable(ModifiersBuilders.Clickable.Builder().setId("measure").setOnClick(launch).build())
                    .setSemantics(ModifiersBuilders.Semantics.Builder().setContentDescription("Start a 3-minute reading").build())
                    .build()
            )
            .addContent(text("Take reading", 15f, 0xFF0B1F1C.toInt(), bold = true))
            .build()

        val column = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(text("Energy", 13f, 0xFFA3B1C2.toInt()))
            .addContent(text(energyText, 40f, 0xFF2DD4BF.toInt(), bold = true))
            .addContent(text(label, 13f, 0xFFE6EDF3.toInt()))
            .addContent(text(sub, 12f, 0xFFA3B1C2.toInt()))
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(6f)).build())
            .addContent(weekStrip(LatestScore.week(this)))
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(6f)).build())
            .addContent(button)
            .build()

        val root = LayoutElementBuilders.Box.Builder()
            .setWidth(androidx.wear.protolayout.DimensionBuilders.expand())
            .setHeight(androidx.wear.protolayout.DimensionBuilders.expand())
            .addContent(column)
            .build()

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(resVersion)
            .setFreshnessIntervalMillis(30 * 60 * 1000L)
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root))
            .build()
        return Futures.immediateFuture(tile)
    }

    /** Seven small bars, one per day (latest Energy), oldest left; a dim stub for a day with no reading. */
    private fun weekStrip(days: List<Int?>): LayoutElementBuilders.LayoutElement {
        val row = LayoutElementBuilders.Row.Builder().setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_BOTTOM)
        val measured = days.count { it != null }
        days.forEachIndexed { i, e ->
            if (i > 0) row.addContent(LayoutElementBuilders.Spacer.Builder().setWidth(dp(4f)).build())
            val h = if (e == null) 3f else (6f + (e.coerceIn(0, 100) / 100f) * 18f)
            val color = when {
                e == null -> 0xFF3A4450.toInt()
                e >= 65 -> 0xFF2DD4BF.toInt()
                e >= 45 -> 0xFFFBBF24.toInt()
                else -> 0xFFFF8A5B.toInt()
            }
            row.addContent(
                LayoutElementBuilders.Box.Builder().setWidth(dp(8f)).setHeight(dp(h))
                    .setModifiers(ModifiersBuilders.Modifiers.Builder()
                        .setBackground(ModifiersBuilders.Background.Builder().setColor(argb(color))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(2f)).build()).build())
                        .build())
                    .build()
            )
        }
        return LayoutElementBuilders.Box.Builder()
            .setModifiers(ModifiersBuilders.Modifiers.Builder()
                .setSemantics(ModifiersBuilders.Semantics.Builder().setContentDescription("Energy over the last 7 days, $measured days measured").build())
                .build())
            .addContent(row.build()).build()
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion(resVersion).build())
}
