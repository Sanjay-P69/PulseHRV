package com.pulsehrv.app.mobile.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.gson.Gson
import com.pulsehrv.app.mobile.GoogleDriveBackupManager
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.PulseHrvBackupSnapshot
import com.pulsehrv.app.mobile.strap.StrapBeats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** What a move to another phone, or to the app's new name, must bring along. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FullBackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val night = """{"start":1,"end":2,"kind":"Night","beats":[[0,900,1]]}"""
    private fun file(path: String) = File(context.filesDir, path)
    private fun put(path: String, text: String) = file(path).apply { parentFile!!.mkdirs() }.writeText(text)
    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Before fun clean() {
        file("strap_beats").deleteRecursively(); file("strap_memory").deleteRecursively()
        (SettingsBackup.FILES + "received").forEach { prefs(it).edit().clear().commit() }
        // The repository outlives a test, but each test has its own folders.
        MeasurementHistoryRepository::class.java.getDeclaredField("appContext").apply { isAccessible = true }.set(MeasurementHistoryRepository, context)
    }

    @Test fun oneDamagedRecordingDoesNotStopTheRest() {
        StrapBeats.importFiles(context, mapOf("strap_beats/1.json" to "gzip:***", "strap_beats/2.json" to "fine"), merge = true)
        assertFalse(file("strap_beats/1.json").exists())
        assertEquals("fine", file("strap_beats/2.json").readText())
    }

    /** Full eight-hour nights, kept both live and from the strap's memory. The file on the phone holds them; the Drive copy made with every reading must not. */
    @Test fun aMonthOfNightsStaysSmall() {
        val chance = java.util.Random(1)
        val ms = List(30_000) { (950 + 60 * Math.sin(it / 4.0) + 25 * chance.nextGaussian()).toInt() }
        val beats = ms.withIndex().joinToString(",", "[", "]") { (i, v) -> "[$i,$v,${i * 95 / 100}]" }
        val raw = ms.joinToString("\n")
        repeat(30) { put("strap_beats/${it + 100}.json", """{"start":$it,"end":2,"kind":"Night","beats":$beats}"""); put("strap_beats/$it.json", """{"start":$it,"end":2,"kind":"Night","beats":$beats}"""); put("strap_memory/$it.txt", raw) }
        val size = MeasurementHistoryRepository.createBackupSnapshotJson().toByteArray().size / 1e6
        println("BACKUP_MB one night ${file("strap_beats/1.json").length() / 1000} KB + raw ${file("strap_memory/1.txt").length() / 1000} KB, 30 nights $size MB")
        assertTrue("$size MB", size < 20)
        assertTrue(MeasurementHistoryRepository.createBackupSnapshotJson(strapFiles = false).length < 100_000)
    }

    @Test fun strapNightsSurviveBackupAndRestore() {
        put("strap_beats/1.json", night); put("strap_memory/1.txt", "900\n910")
        val saved = MeasurementHistoryRepository.createBackupSnapshotJson()
        file("strap_beats").deleteRecursively(); file("strap_memory").deleteRecursively()
        MeasurementHistoryRepository.importBackupSnapshotJson(saved, merge = true)
        assertEquals(night, file("strap_beats/1.json").readText())
        assertEquals("900\n910", file("strap_memory/1.txt").readText())
    }

    @Test fun mergeKeepsTheLocalFileWhenBothExist() {
        put("strap_beats/1.json", "local")
        StrapBeats.importFiles(context, mapOf("strap_beats/1.json" to "backup"), merge = true)
        assertEquals("local", file("strap_beats/1.json").readText())
    }

    @Test fun replaceKeepsNightsTheBackupDoesNotHave() {
        put("strap_beats/1.json", "old"); put("strap_beats/2.json", "only here")
        StrapBeats.importFiles(context, mapOf("strap_beats/1.json" to "backup"), merge = false)
        assertEquals("backup", file("strap_beats/1.json").readText())
        assertEquals("only here", file("strap_beats/2.json").readText())
    }

    @Test fun aFileNameCannotLeaveItsFolder() {
        val bad = listOf("strap_beats/../x.json", "strap_beats/a/1.json", "other/1.json", "/1.json", "strap_beats/x.json", "strap_memory/1.json")
        StrapBeats.importFiles(context, bad.associateWith { "x" }, merge = false)
        assertFalse(file("x.json").exists())
        assertTrue(StrapBeats.exportFiles(context).isEmpty())
    }

    @Test fun settingsKeepTheirTypes() {
        prefs("pulse_prefs").edit().putBoolean("b", true).putInt("i", 7).putLong("l", 9_000_000_000L).putFloat("f", 1.5f)
            .putString("s", "x|y").putStringSet("set", setOf("3d", "7d")).commit()
        val before = prefs("pulse_prefs").all.toMap()
        val saved = SettingsBackup.export(context)
        prefs("pulse_prefs").edit().clear().commit()
        SettingsBackup.import(context, saved)
        assertEquals(before, prefs("pulse_prefs").all)
    }

    @Test fun everyKindOfChoiceIsIncluded() {
        prefs("graph_lines").edit().putStringSet("today", setOf("30d")).commit()
        prefs("bottom_bar").edit().putString("mode", "stay").commit()
        prefs("today_layout").edit().putString("MORNING", "x").commit()
        prefs("pranayama_prefs").edit().putBoolean("end_bell", false).commit()
        val saved = SettingsBackup.export(context)
        SettingsBackup.FILES.forEach { prefs(it).edit().clear().commit() }
        SettingsBackup.import(context, saved)
        assertEquals(setOf("30d"), prefs("graph_lines").getStringSet("today", null))
        assertEquals("stay", prefs("bottom_bar").getString("mode", null))
        assertEquals("x", prefs("today_layout").getString("MORNING", null))
        assertFalse(prefs("pranayama_prefs").getBoolean("end_bell", true))
    }

    @Test fun trialAndInstallStateAreNotCopied() {
        val p = prefs("pulse_prefs")
        p.edit().putLong("strap_night_until", 5L).putLong("strap_memory_since", 5L).putBoolean("strap_memory_night", true)
            .putBoolean("strap_exercise_finished", true).putString("theme", "DARK").commit()
        // The breathing log has its own place in the backup, where it is merged and not overwritten.
        prefs("pranayama_prefs").edit().putString("data_v2", "{}").commit()
        val saved = SettingsBackup.export(context)
        listOf("strap_night_until", "strap_memory_since", "strap_memory_night", "strap_exercise_finished", "data_v2").forEach { assertFalse(it, saved.contains(it)) }
        assertTrue(saved.contains("theme"))
        // Nor taken from a file that has them anyway.
        p.edit().clear().commit()
        SettingsBackup.import(context, """{"pulse_prefs":{"strap_night_until":{"type":"Long","value":"5"}},"received":{"x":{"type":"Long","value":"5"}}}""")
        assertFalse(p.contains("strap_night_until"))
        assertTrue(prefs("received").all.isEmpty())
    }

    @Test fun mergingKeepsChoicesMadeOnThisPhone() {
        val p = prefs("pulse_prefs")
        p.edit().putString("theme", "DARK").putInt("profile_age", 50).commit()
        val saved = SettingsBackup.export(context)
        p.edit().clear().putString("theme", "LIGHT").commit()
        SettingsBackup.import(context, saved, merge = true)
        assertEquals("LIGHT", p.getString("theme", null))
        assertEquals(50, p.getInt("profile_age", 0))
    }

    @Test fun aBackupWithoutTheNewFieldsStillRestores() {
        put("strap_beats/1.json", "local")
        val old = """{"schemaVersion":1,"exportedAt":1,"deviceModel":"x","sessionCount":1,"dailySummaries":[],"sessions":[{"id":"old","timestamp":1,"heartRateAvg":60,"rmssdStandard":40.0,"sdnnStandard":50.0,"stressBaevsky":35,"energyWelltory":62,"triggerType":"MANUAL"}]}"""
        assertEquals(1, MeasurementHistoryRepository.importBackupSnapshotJson(old, merge = true))
        assertTrue(MeasurementHistoryRepository.allSessions.value.any { it.id == "old" })
        assertEquals("local", file("strap_beats/1.json").readText())
    }

    @Test fun damagedSettingsDoNotStopARestore() {
        SettingsBackup.import(context, "not json")
        SettingsBackup.import(context, """{"pulse_prefs":{"a":{"type":"Int","value":"many"},"b":{"type":"Int","value":"3"}}}""")
        assertFalse(prefs("pulse_prefs").contains("a"))
        assertEquals(3, prefs("pulse_prefs").getInt("b", 0))
    }

    @Test fun aSmallCopyLeavesTheNightsOut() {
        put("strap_beats/1.json", night)
        val snap = Gson().fromJson(MeasurementHistoryRepository.createBackupSnapshotJson(strapFiles = false), PulseHrvBackupSnapshot::class.java)
        assertNull(snap.strapFiles)
        assertNotNull(snap.settings)
    }

    @Test fun eachRecordingGoesToDriveOnce() {
        val here = mapOf("strap_beats/10.json" to 100L, "strap_beats/20.json" to 200L, "strap_memory/10.txt" to 50L)
        assertEquals(here.keys.sorted(), GoogleDriveBackupManager.missing(here, emptyList(), skipNewest = false))
        assertTrue(GoogleDriveBackupManager.missing(here, here.toList(), skipNewest = false).isEmpty())
        // Grown since it was sent: again. Still being written: later.
        val before = here.toList() - ("strap_beats/20.json" to 200L) + ("strap_beats/20.json" to 90L)
        assertEquals(listOf("strap_beats/20.json"), GoogleDriveBackupManager.missing(here, before, skipNewest = false))
        assertTrue(GoogleDriveBackupManager.missing(here, before, skipNewest = true).isEmpty())
    }
}
