package com.pulsehrv.app.mobile.ui.pranayama

import com.pulsehrv.app.mobile.pranayama.Mudra
import com.pulsehrv.app.mobile.pranayama.SessionConfig

/** Which breathing screen is open over the tabs. */
sealed interface PranayamaRoute {
    data class Extra(val kind: BreathingExtra) : PranayamaRoute
    data class Setup(val practiceId: String) : PranayamaRoute
    data class Pacer(val config: SessionConfig, val mudras: List<Mudra>, val startMudra: Int) : PranayamaRoute
}
