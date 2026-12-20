package com.pulsehrv.app.mobile.ui.fitify

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.pulsehrv.app.mobile.fitify.FitifyData
import com.pulsehrv.app.mobile.fitify.FitifyImportService
import com.pulsehrv.app.mobile.fitify.FitifyImportState
import com.pulsehrv.app.mobile.fitify.FitifyStore
import kotlinx.coroutines.flow.StateFlow

/** Data and actions of Today's Fitify card. */
class FitifyViewModel(app: Application) : AndroidViewModel(app) {
    val data: StateFlow<FitifyData> = FitifyStore(app).data
    val importState: StateFlow<FitifyImportState> = FitifyImportState.state

    /** Starts the import; false when the Accessibility permission is still off. */
    fun startImport(): Boolean {
        val service = FitifyImportService.running ?: return false
        service.startImport()
        return true
    }

    /** Every workout since 2023, or a short test of it; false when the Accessibility permission is off. */
    fun startFullImport(testMinutes: Int?): Boolean {
        val service = FitifyImportService.running ?: return false
        service.startFullImport(testMinutes)
        return true
    }
}
