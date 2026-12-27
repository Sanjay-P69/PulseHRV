package com.pulsehrv.app.mobile.strap

import com.pulsehrv.app.mobile.MeasurementSession

/** Which device's readings are shown. It changes what is looked at, never what counts. Pure. */
enum class ReadingSource(val label: String) {
    BOTH("Both"), STRAP("Strap"), WATCH("Watch");

    companion object {
        fun isStrap(s: MeasurementSession) = s.sensorSource == StrapPairs.SOURCE
        fun isWatch(s: MeasurementSession) = !isStrap(s) && !s.isCamera
    }
}
