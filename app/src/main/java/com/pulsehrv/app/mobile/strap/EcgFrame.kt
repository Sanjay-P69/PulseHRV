package com.pulsehrv.app.mobile.strap

/** A Polar measurement-data ECG packet: type 0, 8 bytes of time, frame type 0, then 3-byte signed microvolts. Pure. */
object EcgFrame {
    fun parse(v: ByteArray): IntArray? {
        if (v.size < 13 || v[0].toInt() != 0 || v[9].toInt() != 0) return null
        return IntArray((v.size - 10) / 3) { i ->
            val at = 10 + i * 3
            (v[at].toInt() and 0xFF) or ((v[at + 1].toInt() and 0xFF) shl 8) or (v[at + 2].toInt() shl 16)
        }
    }
    const val PER_SECOND = 130
}
