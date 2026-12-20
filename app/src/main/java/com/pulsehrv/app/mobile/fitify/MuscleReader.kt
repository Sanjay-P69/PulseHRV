package com.pulsehrv.app.mobile.fitify

import kotlin.math.abs

/**
 * Reads the muscles an exercise uses from a picture of Fitify's "Muscle Focus": two grey figures, front and
 * back, with the used muscles in one of five reds (or five blues for a stretch). Pure, no Android.
 */
object MuscleReader {
    // Fitify's scale, light to strong.
    private val reds = intArrayOf(0xFF855F, 0xFF531E, 0xEE3800, 0xC52E00, 0x9E2400)
    private val blues = intArrayOf(0x60AAFD, 0x2089FE, 0x016DFD, 0x0158DB, 0x0043B8)

    /** A point inside a muscle: which figure, and where in it (0 to 1 from its top left). The other side is its mirror. */
    private class Spot(val muscle: String, val back: Boolean, val x: Float, val y: Float)
    private val spots = listOf(
        Spot("Chest", false, .422f, .223f), Spot("Shoulders", false, .292f, .197f), Spot("Front of arms", false, .277f, .280f), Spot("Abs", false, .461f, .354f),
        Spot("Side waist", false, .394f, .394f), Spot("Front thighs", false, .400f, .560f), Spot("Front thighs", false, .368f, .503f), Spot("Shins", false, .400f, .754f),
        Spot("Upper back", true, .437f, .211f), Spot("Shoulders", true, .302f, .200f), Spot("Back of arms", true, .253f, .286f), Spot("Back of arms", true, .279f, .269f), Spot("Back", true, .405f, .297f),
        Spot("Lower back", true, .459f, .386f), Spot("Glutes", true, .416f, .480f), Spot("Hamstrings", true, .409f, .611f), Spot("Calves", true, .409f, .743f)
    )

    private fun r(c: Int) = c shr 16 and 255
    private fun g(c: Int) = c shr 8 and 255
    private fun b(c: Int) = c and 255
    private fun spread(c: Int) = maxOf(r(c), g(c), b(c)) - minOf(r(c), g(c), b(c))

    /** [px] is the screen, row by row. Null when the two figures are not on it. */
    fun read(px: IntArray, w: Int, h: Int): Muscles? {
        val (front, back) = figures(px, w, h) ?: return null
        val found = LinkedHashMap<String, Int>()
        var blue = 0; var red = 0
        for (s in spots) {
            val f = if (s.back) back else front
            for (x in floatArrayOf(s.x, 1 - s.x)) {
                val c = colourAt(px, w, h, (f[0] + x * f[2]).toInt(), (f[1] + s.y * f[3]).toInt())
                if (spread(c) < 50) continue
                val isBlue = b(c) > r(c)
                if (isBlue) blue++ else red++
                val scale = if (isBlue) blues else reds
                val level = 1 + scale.indices.minByOrNull { abs(r(c) - r(scale[it])) + abs(g(c) - g(scale[it])) + abs(b(c) - b(scale[it])) }!!
                found[s.muscle] = maxOf(found[s.muscle] ?: 0, level)
            }
        }
        return if (found.isEmpty()) null else Muscles(stretch = blue > red, levels = found)
    }

    /** The middle colour of a small square, so one odd pixel doesn't count. */
    private fun colourAt(px: IntArray, w: Int, h: Int, cx: Int, cy: Int): Int {
        val near = buildList { for (y in cy - 2..cy + 2) for (x in cx - 2..cx + 2) if (x in 0 until w && y in 0 until h) add(px[y * w + x]) }
        fun mid(v: (Int) -> Int) = near.map(v).sorted()[near.size / 2]
        return if (near.isEmpty()) 0 else (mid(::r) shl 16) or (mid(::g) shl 8) or mid(::b)
    }

    /** Boxes (left, top, width, height) of the two tall shapes that stand out from the background, left one first. */
    private fun figures(px: IntArray, w: Int, h: Int): Pair<IntArray, IntArray>? {
        val step = 3; val sw = w / step; val sh = h / step
        val shape = BooleanArray(sw * sh) { i -> px[(i / sw) * step * w + (i % sw) * step].let { c -> maxOf(r(c), g(c), b(c)) < 238 || spread(c) > 50 } }
        val tall = mutableListOf<IntArray>()
        val stack = IntArray(sw * sh)
        for (start in shape.indices) {
            if (!shape[start]) continue
            var n = 0; stack[n++] = start; shape[start] = false
            var l = sw; var r = 0; var t = sh; var b = 0
            while (n > 0) {
                val i = stack[--n]; val x = i % sw; val y = i / sw
                if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx; val ny = y + dy
                    if (nx in 0 until sw && ny in 0 until sh) { val k = ny * sw + nx; if (shape[k]) { shape[k] = false; stack[n++] = k } }
                }
            }
            val bw = (r - l + 1) * step; val bh = (b - t + 1) * step
            // About twice as tall as wide, and nearly half the screen's width.
            if (bw in w * 3 / 10..w * 55 / 100 && bh in bw * 3 / 2..bw * 5 / 2) tall += intArrayOf(l * step, t * step, bw, bh)
        }
        return if (tall.size == 2) tall.sortedBy { it[0] }.let { it[0] to it[1] } else null
    }
}
