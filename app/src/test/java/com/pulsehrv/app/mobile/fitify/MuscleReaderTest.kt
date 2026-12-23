package com.pulsehrv.app.mobile.fitify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MuscleReaderTest {
    private val w = 1080; private val h = 2400

    private fun IntArray.box(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) { for (y in y0 until y1) for (x in x0 until x1) this[y * w + x] = c }
    private fun figures() = IntArray(w * h) { 0xF5F5F5 }.apply { box(55, 1200, 518, 2075, 0xEBEBEB); box(563, 1200, 1026, 2075, 0xEBEBEB) }

    @Test fun readsTheMusclesAndHowStrongly() {
        val px = figures()
        px.box(215, 1360, 360, 1425, 0xFF531E) // chest, 2 of 5
        px.box(690, 1410, 705, 1480, 0xEE3800) // back of the arm, 3 of 5
        assertEquals(Muscles(false, mapOf("Chest" to 2, "Back of arms" to 3)), MuscleReader.read(px, w, h))
    }

    @Test fun blueIsAStretch() {
        val px = figures().apply { box(215, 1360, 360, 1425, 0x0043B8) }
        assertEquals(Muscles(true, mapOf("Chest" to 5)), MuscleReader.read(px, w, h))
    }

    @Test fun nothingWithoutTheFigures() {
        assertNull(MuscleReader.read(IntArray(w * h) { 0xF5F5F5 }, w, h))
        assertNull(MuscleReader.read(figures(), w, h))
    }
}
