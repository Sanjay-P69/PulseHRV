package com.pulsehrv.app.mobile.strap

/** One message of the standard Bluetooth Heart Rate Measurement (0x2A37). Pure. */
data class HeartRatePacket(val bpm: Int, val rrMs: List<Int>, /** False only when the sensor says it has lost the skin. */ val contact: Boolean) {
    companion object {
        fun parse(b: ByteArray): HeartRatePacket? {
            fun u8(i: Int) = b[i].toInt() and 0xFF
            fun u16(i: Int) = u8(i) or (u8(i + 1) shl 8)
            if (b.size < 2) return null
            val flags = u8(0)
            var i = 1
            val bpm = if (flags and 0x01 != 0) { if (b.size < 3) return null; u16(i).also { i += 2 } } else u8(i).also { i += 1 }
            val contact = flags and 0x04 == 0 || flags and 0x02 != 0
            if (flags and 0x08 != 0) i += 2
            val rr = ArrayList<Int>()
            // R-R intervals come in 1/1024 s.
            if (flags and 0x10 != 0) while (i + 1 < b.size) { rr += (u16(i) * 1000 + 512) / 1024; i += 2 }
            return HeartRatePacket(bpm, rr, contact)
        }
    }
}
