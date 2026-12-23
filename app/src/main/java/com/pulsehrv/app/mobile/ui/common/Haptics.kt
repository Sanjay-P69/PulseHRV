package com.pulsehrv.app.mobile.ui.common

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Light touches the hand can feel, one per action and only when it has settled, never during a drag. They follow the
 * phone's own touch-feedback setting (Android leaves them out when it is off).
 * Tick: a tab, a History view, a choice, a step of a slider, − and +. Soft: a sheet or dialog. Firm: Start, and a finish.
 */
object Haptics {
    fun tick(v: View) { v.performHapticFeedback(if (Build.VERSION.SDK_INT >= 27) HapticFeedbackConstants.KEYBOARD_TAP else HapticFeedbackConstants.VIRTUAL_KEY) }
    fun soft(v: View) { v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
    fun firm(v: View) { v.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS) }
}
