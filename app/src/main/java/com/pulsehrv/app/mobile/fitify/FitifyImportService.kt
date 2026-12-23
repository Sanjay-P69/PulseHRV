package com.pulsehrv.app.mobile.fitify

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.pulsehrv.app.mobile.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.coroutines.resume

/**
 * Reads the text on Fitify's own screens, because Fitify shares no exercise data any other way.
 * It does nothing until the owner taps Import, and it is limited to Fitify twice: the service config only
 * asks for Fitify's events, and [fitifyRoot] refuses any window that belongs to another app.
 */
class FitifyImportService : AccessibilityService(), FitifyScreen {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var stoppedByOwner = false
    private val banner by lazy { ImportBanner(this) { stopImport() } }

    override fun onServiceConnected() { running = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onUnbind(intent: Intent?): Boolean { running = null; return super.onUnbind(intent) }
    override fun onDestroy() { running = null; banner.hide(); scope.cancel(); super.onDestroy() }

    /**
     * Everything since [FitifyHistoryStore.FIRST_YEAR], or a [testMinutes] long trial of it. It goes on where the last one stopped.
     */
    fun startFullImport(testMinutes: Int?) {
        if (job?.isActive == true) return
        val store = FitifyStore(this); val kept = FitifyHistoryStore(this); val log = FitifyRunStore(this)
        stoppedByOwner = false
        val run = FitifyRun(started = System.currentTimeMillis(), testMinutes = testMinutes)
        longRun = run.started
        log.save(run)
        job = scope.launch {
            val began = SystemClock.elapsedRealtime()
            var count = 0
            var importer: FitifyHistoryImporter? = null
            fun soFar() = run.copy(lastSaved = System.currentTimeMillis(), workouts = count,
                weeks = importer?.weeksRead ?: 0, weeksFailed = importer?.weeksFailed ?: 0, exercises = importer?.exercisesRead ?: 0)
            fun logEnd(outcome: String, why: String) = log.save(soFar().copy(ended = System.currentTimeMillis(), outcome = outcome, why = why))
            fun end(text: String, problem: Boolean) { FitifyImportState.set(FitifyImportState.Finished(count, text.takeIf { problem }, note = text.takeIf { !problem })) }
            try {
                val reading = FitifyHistoryImporter(this@FitifyImportService, dayFirst = dayFirst(), today = LocalDate.now(), until = LocalDate.of(FitifyHistoryStore.FIRST_YEAR, 1, 1),
                    goOn = { testMinutes == null || SystemClock.elapsedRealtime() - began < testMinutes * 60_000L },
                    onProgress = { FitifyImportState.set(FitifyImportState.Running(it, 0, 0)); banner.show(it) }
                ) { workouts, muscles, progress ->
                    withContext(Dispatchers.IO) { if (workouts.isNotEmpty() || muscles.isNotEmpty()) store.save(workouts, muscles); kept.save(progress) }
                    count += workouts.size
                    log.save(soFar())
                }
                importer = reading
                val result = reading.run(store.data.value.workouts, kept.read())
                if (result.finished) logEnd(FitifyRun.FINISHED, "Finished.") else logEnd(FitifyRun.TIME_UP, "The test time was over.")
                val minutes = ((SystemClock.elapsedRealtime() - began) / 60_000.0).let { "%.1f".format(it) }
                end("$minutes min: ${result.workouts} workouts and ${result.exercises} exercises read" + (result.reached?.let { ", back to $it" } ?: "") +
                    (if (result.weeksFailed > 0) ". ${result.weeksFailed} weeks could not be read" else "") + when {
                        !result.finished -> ". It goes on from here next time."
                        result.weeksFailed > 0 -> ". Those weeks are tried again next time."
                        else -> ". Everything is in."
                    }, problem = false)
            } catch (e: CancellationException) {
                logEnd(FitifyRun.STOPPED, if (stoppedByOwner) "You tapped Stop." else "Android turned the import off (its permission was switched off, or the app closed).")
                end("Stopped. $count workouts are saved; it goes on from here next time.", problem = false)
                banner.hide()
                throw e
            } catch (e: FitifyImportException) {
                logEnd(FitifyRun.PROBLEM, e.message.orEmpty())
                end("${e.message} $count workouts are saved.", problem = true)
            } catch (e: Exception) {
                Log.w(TAG, "Full Fitify import failed", e)
                logEnd(FitifyRun.PROBLEM, "It stopped unexpectedly (${e.javaClass.simpleName}).")
                end("The import stopped unexpectedly. $count workouts are saved.", problem = true)
            }
            Log.i(TAG, "Full import: ${(FitifyImportState.state.value as? FitifyImportState.Finished)?.let { it.note ?: it.problem }}")
            banner.hide()
            backToApp()
        }
    }

    private fun dayFirst() = DateFormat.getDateFormatOrder(this).firstOrNull() != 'M'
    private fun backToApp() = startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))

    fun startImport() {
        if (job?.isActive == true) return
        val store = FitifyStore(this)
        job = scope.launch {
            var saved = 0
            val result = try {
                FitifyImporter(this@FitifyImportService, dayFirst = dayFirst(), onProgress = { workout, done, total ->
                    FitifyImportState.set(FitifyImportState.Running(workout, done, total))
                    banner.show(if (total > 0) "$workout: $done of $total exercises" else workout)
                }, knownMuscles = store.data.value.muscles.keys, onMuscles = { name, m -> store.save(emptyList(), mapOf(name to m)) }).run(store.data.value.workouts) { store.save(it); saved++ }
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
            backToApp()
        }
    }

    private fun stopImport() { stoppedByOwner = true; job?.cancel() }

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

    /** A finger drawn from left to right over the Workouts chart, between its title and the Steps card. */
    override fun olderWeek(): Boolean {
        val all = elements()
        val top = all.firstOrNull { it.text == "Workouts" }?.bounds() ?: return false
        val bottom = all.firstOrNull { it.text == "Steps" && it.bounds().top > top.bottom }?.bounds()?.top ?: (top.bottom + 420 * resources.displayMetrics.density).toInt()
        val y = top.bottom + (bottom - top.bottom) * 0.62f; val w = resources.displayMetrics.widthPixels
        val line = Path().apply { moveTo(w * 0.22f, y); lineTo(w * 0.82f, y) }
        return dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(line, 0, 260)).build(), null, null)
    }

    private fun Element.bounds() = Rect().also(node::getBoundsInScreen)

    override suspend fun muscles(): Muscles? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        delay(SHOT_GAP_MS) // Android allows about one picture a second
        val shot = suspendCancellableCoroutine<Bitmap?> { go ->
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(s: ScreenshotResult) {
                    val b = runCatching { s.hardwareBuffer.use { Bitmap.wrapHardwareBuffer(it, s.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false) } }.getOrNull()
                    if (go.isActive) go.resume(b)
                }
                override fun onFailure(code: Int) { if (go.isActive) go.resume(null) }
            })
        } ?: return null
        // Only Fitify is ever looked at, and the picture itself is not kept.
        if (fitifyRoot() == null) return null
        return withContext(Dispatchers.Default) {
            val px = IntArray(shot.width * shot.height).also { shot.getPixels(it, 0, shot.width, 0, 0, shot.width, shot.height) }
            MuscleReader.read(px, shot.width, shot.height).also { shot.recycle() }
        }
    }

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
        private const val SHOT_GAP_MS = 400L

        /** When the long import now running (or last run by this process) started, to tell it from one that was cut off. */
        @Volatile var longRun: Long? = null
            private set

        /** The connected service, or null while the Accessibility permission is off. */
        @Volatile var running: FitifyImportService? = null
            private set
    }
}
