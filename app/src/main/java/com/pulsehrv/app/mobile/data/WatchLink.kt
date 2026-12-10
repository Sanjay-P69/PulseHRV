package com.pulsehrv.app.mobile.data

import android.content.Context
import com.pulsehrv.app.mobile.TelemetryPacket
import com.pulsehrv.app.mobile.TelemetryRepository
import kotlinx.coroutines.flow.StateFlow

/** The watch is on its charger (either flag can say so). */
val TelemetryPacket.isWatchCharging get() = isCharging || hardwareState == "CHARGING"

/** The live link to the watch: what it reports, and the commands the phone sends it. Replaced by a fake in tests. */
interface WatchLink {
    val packet: StateFlow<TelemetryPacket>
    val history: StateFlow<List<TelemetryPacket>>
    val connectionStatus: StateFlow<String>
    val isConnected: StateFlow<Boolean>
    /** The watch refused or stopped a reading: (reason, when). Reason "CHARGING" or "OFF_BODY". */
    val startRejected: StateFlow<Pair<String, Long>?>

    /** Tags and activity are attached to the next reading that arrives from the watch. */
    fun setPendingTags(tags: String)
    fun setPendingActivity(activity: String)
    fun startReading()
    fun cancelReading()
    /** The watch never confirmed the start: take down the phone's countdown notification. */
    fun clearUnconfirmedStart()
    fun reconnect()
    fun setExercise(start: Boolean)
}

/** The real link, through [TelemetryRepository] (Wear Data Layer messages), as before. */
class TelemetryWatchLink(context: Context) : WatchLink {
    private val app = context.applicationContext

    override val packet get() = TelemetryRepository.currentPacket
    override val history get() = TelemetryRepository.history
    override val connectionStatus get() = TelemetryRepository.connectionStatus
    override val isConnected get() = TelemetryRepository.isConnected
    override val startRejected get() = TelemetryRepository.startRejected

    override fun setPendingTags(tags: String) = TelemetryRepository.setPendingTags(tags)
    override fun setPendingActivity(activity: String) = TelemetryRepository.setPendingActivityContext(activity)
    override fun startReading() = TelemetryRepository.triggerWatch180sTest(app)
    override fun cancelReading() = TelemetryRepository.cancelWatch180sTest(app)
    override fun clearUnconfirmedStart() = TelemetryRepository.clearUnconfirmedStart(app)
    override fun reconnect() = TelemetryRepository.reconnect(app)
    override fun setExercise(start: Boolean) = TelemetryRepository.triggerWatchExercise(app, start)
}
