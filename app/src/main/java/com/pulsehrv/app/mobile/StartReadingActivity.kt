package com.pulsehrv.app.mobile

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow

/** A reading asked for from outside the app: the "Pulse Reading" icon, or saying "Open Pulse Reading". */
object ReadingRequest {
    const val EXTRA = "start_reading"
    val asked = MutableStateFlow(false)
}

/** Only passes the request on to the app, then closes. */
class StartReadingActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) startActivity(Intent(this, MainActivity::class.java).putExtra(ReadingRequest.EXTRA, true)
            // The same shape as the app icon's own start, so the icon later returns here and does not stack a second copy.
            .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }
}
