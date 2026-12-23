package com.pulsehrv.app.mobile.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The line icons of the approved design, one weight everywhere. */
object AppIcons {
    private fun line(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
    ).build()
    private fun solid(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(path), fill = SolidColor(Color.Black)).build()

    val home = line("home", "M4 11l8-7 8 7v9h-5v-6H9v6H4z")
    val breathe = line("breathe", "M3 9c3 0 3-2 6-2s3 2 6 2 3-2 6-2M3 15c3 0 3-2 6-2s3 2 6 2 3-2 6-2")
    val chart = line("chart", "M4 19V9M10 19V5M16 19v-7M22 19H2")
    val pulse = line("pulse", "M3 12h4l2-5 4 10 2-5h6")
    val close = line("close", "M6 6l12 12M18 6L6 18")
    val back = line("back", "M19 12H5M11 6l-6 6 6 6")
    val next = line("next", "M9 6l6 6-6 6")
    val previous = line("previous", "M15 6l-6 6 6 6")
    val down = line("down", "M6 9l6 6 6-6")
    val vibrate = line("vibrate", "M8 5h8v14H8zM4 8v8M20 8v8")
    val up = line("up", "M6 15l6-6 6 6")
    val search = line("search", "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM20 20l-4-4")
    val check = line("check", "M5 12l5 5 9-10")
    val plus = line("plus", "M12 5v14M5 12h14")
    val minus = line("minus", "M5 12h14")
    val play = solid("play", "M7 4.5v15l12-7.5z")
    val pause = solid("pause", "M6 5h4v14H6zM14 5h4v14h-4z")
    val more = solid("more", "M12 3a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM12 10a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM12 17a2 2 0 1 0 0 4 2 2 0 0 0 0-4z")
    val pdf = line("pdf", "M6 3h8l4 4v14H6zM9 13h6M9 17h4")
    val download = line("download", "M12 4v11M7 11l5 5 5-5M5 20h14")
    val redo = line("redo", "M20 12a8 8 0 1 1-2.5-5.8M20 4v5h-5")
    val bin = line("bin", "M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13")
    val calendar = line("calendar", "M4 6h16v14H4zM4 10h16M8 3v4M16 3v4")
    val star = line("star", "M12 4l2.4 5 5.6.7-4.1 3.8 1.1 5.5-5-2.8-5 2.8 1.1-5.5L4 9.700l5.6-.7z")
    val starFull = solid("starFull", "M12 4l2.4 5 5.6.7-4.1 3.8 1.1 5.5-5-2.8-5 2.8 1.1-5.5L4 9.700l5.6-.7z")

    // Practice groups
    val calm = line("calm", "M3 12c3 0 3-3 6-3s3 3 6 3 3-3 6-3M3 17c3 0 3-3 6-3s3 3 6 3 3-3 6-3")
    val moon = line("moon", "M20 14A8 8 0 1 1 10 4a6 6 0 0 0 10 10z")
    val scales = line("scales", "M12 4v16M5 8h14M5 8l-2 6h4zM19 8l-2 6h4z")
    val thermometer = line("thermometer", "M10 14V5a2 2 0 0 1 4 0v9a4 4 0 1 1-4 0z")
    val target = line("target", "M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z")
    val energy = line("energy", "M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8z")

    // Settings
    val clock = line("clock", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 7v5l3 2")
    val fire = line("fire", "M12 3c3 4 6 6 6 10a6 6 0 0 1-12 0c0-2 1-4 3-5 0 2 1 3 2 3 0-3 0-5 1-8z")
    val bell = line("bell", "M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 20h4")
    val battery = line("battery", "M4 8h14v8H4zM20 11v2M6 10h4v4H6z")
    val run = line("run", "M13 4a2 2 0 1 0 0.01 0M7 21l3-6 3 2v4M10 15l1-5 4 3 3-1M8 10l3-1")
    val feedback = line("feedback", "M4 5h16v11H8l-4 4zM8 9h8M8 12h5")
    val note = line("note", "M9 18V6l10-2v12M9 18a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0zM19 16a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0z")
    val voice = line("voice", "M4 10v4h4l5 4V6L8 10zM16.5 9a4 4 0 0 1 0 6M19 6.5a8 8 0 0 1 0 11")
    val sun = line("sun", "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 2v2M12 20v2M2 12h2M20 12h2")
    val watch = line("watch", "M8 6h8v12H8zM9 6V3h6v3M9 18v3h6v-3")
    val heart = line("heart", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z")
    val cloud = line("cloud", "M7 18h10a4 4 0 0 0 0-8 6 6 0 0 0-11.5 1.5A3.3 3.3 0 0 0 7 18z")
    val phone = line("phone", "M8 3h8v18H8zM11 18h2")
    val person = line("person", "M12 4a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM4 21a8 8 0 0 1 16 0")
    val sliders = line("sliders", "M4 7h10M18 7h2M4 17h4M12 17h8M14 5v4M8 15v4")
    val info = line("info", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 11v6M12 7.5v.5")

    // Breath cue pictures
    val nose = line("nose", "M13 3c0 5-5 9-5 13a3 3 0 0 0 4.5 2.6A3 3 0 0 0 17 17M8 16c-1.5 0-2 .8-2 1.5")
    val mouth = line("mouth", "M3 12c3-4 6-4 9-2 3-2 6-2 9 2-3 5-15 5-18 0zM3 12h18")
    val mouthWide = line("mouthWide", "M12 3c-4 0-6 4-6 9s2 9 6 9 6-4 6-9-2-9-6-9zM8 9h8")
    val hold = line("hold", "M9 6v12M15 6v12")
}
