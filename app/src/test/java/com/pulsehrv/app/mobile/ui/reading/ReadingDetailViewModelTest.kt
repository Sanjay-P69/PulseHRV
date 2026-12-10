package com.pulsehrv.app.mobile.ui.reading

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.SessionIbiEntity
import com.pulsehrv.app.mobile.ui.FakeReadings
import com.pulsehrv.app.mobile.ui.advance
import com.pulsehrv.app.mobile.ui.idle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ReadingDetailViewModelTest {

    private val reading = MeasurementSession(id = "r1", timestamp = 0L, rmssdStandard = 20f, energyWelltory = 50, tags = "")
    // Alternating 800/860 ms beats: RMSSD 60 ms, far from the stored 20 ms.
    private val beats = SessionIbiEntity("r1", (0 until 200).joinToString(",") { "$it:${if (it % 2 == 0) 800 else 860}" }, 200, 72)

    @Test fun oldReadingWithoutBeats_saysNotStored_andDoesNotRetry() {
        val repo = FakeReadings(listOf(reading))
        val vm = ReadingDetailViewModel(reading, repo) { 60 * 60_000L } // an hour after the reading
        idle(); advance(15_000)
        assertEquals(BeatsState.NotStored, vm.state.value.beats)
        assertEquals(1, repo.beatLoads)
    }

    @Test fun justArrivedReading_looksAgainUntilBeatsAreWritten() {
        val repo = FakeReadings(listOf(reading))
        val vm = ReadingDetailViewModel(reading, repo) { 10_000L } // 10 s after the reading
        idle()
        assertEquals(BeatsState.NotStored, vm.state.value.beats)
        repo.beats = beats
        advance(1_100)
        val loaded = vm.state.value.beats as BeatsState.Loaded
        assertEquals(200, loaded.beats.size)
        assertEquals(200, loaded.kept.size)
    }

    @Test fun recalcPreview_thenSave_writesTheNewValues() {
        val repo = FakeReadings(listOf(reading)).apply { this.beats = this@ReadingDetailViewModelTest.beats }
        val vm = ReadingDetailViewModel(reading, repo) { 60 * 60_000L }
        idle()
        vm.previewRecalc()
        val preview = vm.state.value.preview
        assertNotNull(preview)
        assertEquals(60f, preview!!.rmssdStandard, 1f)
        assertTrue(repo.recalculated.isEmpty()) // nothing saved until the user taps Save
        vm.saveRecalc()
        assertEquals(listOf("r1" to preview), repo.recalculated)
        assertNull(vm.state.value.preview)
    }

    @Test fun recalcCancel_savesNothing() {
        val repo = FakeReadings(listOf(reading)).apply { this.beats = this@ReadingDetailViewModelTest.beats }
        val vm = ReadingDetailViewModel(reading, repo) { 60 * 60_000L }
        idle()
        vm.previewRecalc()
        vm.cancelRecalc()
        vm.saveRecalc()
        assertTrue(repo.recalculated.isEmpty())
    }

    @Test fun setTags_updatesTheStoredReadingNotTheOldCopy() {
        // Another screen changed the reading after the sheet opened; the tag edit must keep that change.
        val repo = FakeReadings(listOf(reading.copy(rmssdStandard = 42f)))
        val vm = ReadingDetailViewModel(reading, repo) { 60 * 60_000L }
        vm.setTags(setOf("coffee"))
        val saved = repo.sessions.value.single()
        assertEquals(42f, saved.rmssdStandard)
        assertEquals(listOf("coffee"), saved.tagList)
        assertEquals(setOf("coffee"), vm.state.value.tags)
    }
}
