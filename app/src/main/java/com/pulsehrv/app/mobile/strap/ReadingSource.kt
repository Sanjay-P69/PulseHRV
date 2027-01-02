package com.pulsehrv.app.mobile.strap

import com.pulsehrv.app.mobile.MeasurementSession

/** Which device a reading came from. Pure. */
object ReadingSource {
    fun isStrap(s: MeasurementSession) = s.sensorSource == StrapPairs.SOURCE
    fun isWatch(s: MeasurementSession) = !isStrap(s) && !s.isCamera
}
