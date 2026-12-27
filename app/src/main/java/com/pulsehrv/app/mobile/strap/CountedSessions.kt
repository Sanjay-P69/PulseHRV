package com.pulsehrv.app.mobile.strap

import com.pulsehrv.app.mobile.MeasurementSession
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [all] as the app counts it, always in step with it (also when read at once through [value]). */
@OptIn(kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi::class)
class CountedSessions(private val all: StateFlow<List<MeasurementSession>>) : StateFlow<List<MeasurementSession>> {
    override val value get() = StrapPairs.counted(all.value)
    override val replayCache get() = listOf(value)
    override suspend fun collect(collector: FlowCollector<List<MeasurementSession>>): Nothing {
        all.map(StrapPairs::counted).distinctUntilChanged().collect(collector)
        awaitCancellation()
    }
}
