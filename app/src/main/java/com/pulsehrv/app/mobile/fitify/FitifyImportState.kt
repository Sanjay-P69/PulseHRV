package com.pulsehrv.app.mobile.fitify

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.pulsehrv.app.mobile.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the Feed card shows about the current or last import. */
sealed interface FitifyImportState {
    data object Idle : FitifyImportState
    data class Running(val workout: String, val done: Int, val total: Int) : FitifyImportState
    data class Finished(val saved: Int, val problem: String?, /** Said instead of the count, after the long import. */ val note: String? = null) : FitifyImportState

    companion object {
        private val _state = MutableStateFlow<FitifyImportState>(Idle)
        val state: StateFlow<FitifyImportState> = _state.asStateFlow()
        internal fun set(s: FitifyImportState) { _state.value = s }
    }
}

/**
 * Strip at the bottom of the screen during an import: progress and a Stop button. It also keeps the screen
 * on, because nobody touches the phone while it reads. Plain Views: an overlay has no activity for Compose.
 */
internal class ImportBanner(private val service: AccessibilityService, onStop: () -> Unit) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private val dp = service.resources.displayMetrics.density
    private val label = TextView(service).apply { textSize = 18f; setTextColor(service.getColor(R.color.fitify_banner_text)) }
    private val view = LinearLayout(service).apply {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(service.getColor(R.color.fitify_banner_background))
        setPadding((16 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
        addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(Button(service).apply {
            text = service.getString(R.string.fitify_stop); textSize = 18f; isAllCaps = false
            minHeight = (48 * dp).toInt(); setOnClickListener { onStop() }
        })
    }
    private var shown = false

    fun show(text: String) {
        label.text = service.getString(R.string.fitify_reading, text)
        if (shown) return
        windows.addView(view, WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.OPAQUE
        ).apply { gravity = Gravity.BOTTOM })
        shown = true
    }

    fun hide() { if (shown) { windows.removeView(view); shown = false } }
}
