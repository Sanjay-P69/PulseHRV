package com.pulsehrv.app.mobile.ui.fitify

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pulsehrv.app.mobile.fitify.FitifyData
import com.pulsehrv.app.mobile.fitify.FitifyHistoryStore
import com.pulsehrv.app.mobile.fitify.FitifyImportService
import com.pulsehrv.app.mobile.fitify.FitifyImportState
import com.pulsehrv.app.mobile.fitify.FitifyRunStore
import com.pulsehrv.app.mobile.fitify.FitifyRuns
import com.pulsehrv.app.mobile.fitify.FitifyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** The progress line, and each past run as a heading and its details. */
data class FitifyRecord(val progress: String? = null, val runs: List<Pair<String, String>> = emptyList())

private const val SHOWN_RUNS = 5

/** Data and actions of the Fitify card. */
class FitifyViewModel(app: Application) : AndroidViewModel(app) {
    val data: StateFlow<FitifyData> = FitifyStore(app).data
    val importState: StateFlow<FitifyImportState> = FitifyImportState.state

    /** How far the long import got, and its past runs; read again each time the import says something new. */
    val record: StateFlow<FitifyRecord> = importState.map {
        val runs = FitifyRunStore(app).read()
        val running = FitifyImportService.longRun.takeIf { _ -> it is FitifyImportState.Running }
        FitifyRecord(
            progress = FitifyRuns.progressLine(FitifyHistoryStore(app).read().reached, runs, LocalDate.now()),
            runs = runs.take(SHOWN_RUNS).map { r -> FitifyRuns.describe(r, running = r.started == running) }
        )
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FitifyRecord())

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
