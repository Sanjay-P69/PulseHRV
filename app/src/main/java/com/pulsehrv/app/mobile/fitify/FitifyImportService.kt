package com.pulsehrv.app.mobile.fitify

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.pulsehrv.app.mobile.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Reads the text on Fitify's own screens, because Fitify shares no exercise data any other way.
 * It does nothing until the owner taps Import, and it is limited to Fitify twice: the service config only
 * asks for Fitify's events, and [fitifyRoot] refuses any window that belongs to another app.
 */
class FitifyImportService : AccessibilityService(), FitifyScreen {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private val banner by lazy { ImportBanner(this) { stopImport() } }

    override fun onServiceConnected() { running = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onUnbind(intent: Intent?): Boolean { running = null; return super.onUnbind(intent) }
    override fun onDestroy() { running = null; banner.hide(); scope.cancel(); super.onDestroy() }

    fun startImport() {
        if (job?.isActive == true) return
        val store = FitifyStore(this)
        job = scope.launch {
            var saved = 0
            val result = try {
                FitifyImporter(this@FitifyImportService, dayFirst = DateFormat.getDateFormatOrder(this@FitifyImportService).firstOrNull() != 'M') { workout, done, total ->
                    FitifyImportState.set(FitifyImportState.Running(workout, done, total))
                    banner.show(if (total > 0) "$workout: $done of $total exercises" else workout)
                }.run(store.data.value.workouts) { store.save(it); saved++ }
                FitifyImportState.Finished(saved, problem = null)
            } catch (e: CancellationException) {
                FitifyImportState.set(FitifyImportState.Finished(saved, "Import stopped."))
                banner.hide()
                throw e
            } catch (e: FitifyImportException) {
                FitifyImportState.Finished(saved, e.message)
            } catch (e: Exception) {
                Log.w(TAG, "Fitify import failed", e)
                FitifyImportState.Finished(saved, "The import stopped unexpectedly.")
            }
            FitifyImportState.set(result)
            banner.hide()
            startActivity(Intent(this@FitifyImportService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    private fun stopImport() { job?.cancel() }

    // ---- FitifyScreen ----

    private class Element(val text: String, val id: String, val node: AccessibilityNodeInfo)

    private fun fitifyRoot(): AccessibilityNodeInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) clearCache()
        return rootInActiveWindow?.takeIf { it.packageName == FITIFY_PACKAGE }
    }

    private fun elements(): List<Element> {
        val out = mutableListOf<Element>()
        fun walk(n: AccessibilityNodeInfo) {
            out += Element(n.text?.let(FitifyParser::clean).orEmpty(), n.viewIdResourceName?.substringAfter(":id/").orEmpty(), n)
            for (i in 0 until n.childCount) n.getChild(i)?.let(::walk)
        }
        fitifyRoot()?.let(::walk)
        return out
    }

    override fun texts() = elements().mapNotNull { e -> e.text.ifEmpty { null } }
    override fun textsById(id: String) = elements().filter { it.id == id && it.text.isNotEmpty() }.map { it.text }
    override fun hasId(id: String) = elements().any { it.id == id }
    override fun tap(text: String, id: String?) = click(elements().firstOrNull { it.text == text && (id == null || it.id == id) }?.node)
    override fun tapId(id: String) = click(elements().firstOrNull { it.id == id }?.node)

    private fun click(node: AccessibilityNodeInfo?): Boolean =
        generateSequence(node) { it.parent }.firstOrNull { it.isClickable }?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false

    override fun scroll(forward: Boolean): Boolean =
        elements().firstOrNull { it.node.isScrollable }?.node?.performAction(
            if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        ) ?: false

    override fun reveal(text: String): Boolean =
        elements().lastOrNull { it.text == text }?.node?.parent
            ?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.id) ?: false

    override fun back() { performGlobalAction(GLOBAL_ACTION_BACK) }

    override fun openStats() {
        try {
            startActivity(Intent("$FITIFY_PACKAGE.STATS").setPackage(FITIFY_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: android.content.ActivityNotFoundException) {
            throw FitifyImportException("Fitify isn't installed, or this version of it no longer has the Stats screen.")
        }
    }

    companion object {
        const val FITIFY_PACKAGE = "com.fitifyworkouts.bodyweight.workoutapp"
        private const val TAG = "FitifyImport"

        /** The connected service, or null while the Accessibility permission is off. */
        @Volatile var running: FitifyImportService? = null
            private set
    }
}
