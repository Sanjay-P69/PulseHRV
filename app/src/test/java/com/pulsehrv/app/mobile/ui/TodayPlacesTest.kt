package com.pulsehrv.app.mobile.ui

import com.pulsehrv.app.mobile.data.DayEntry
import com.pulsehrv.app.mobile.insights.ExerciseQuestion.Show
import com.pulsehrv.app.mobile.ui.today.DayPlace
import com.pulsehrv.app.mobile.ui.today.dayPlace
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayPlacesTest {
    private val open = DayEntry("2026-12-26"); private val felt = open.copy(feel = 2)

    @Test fun `on top only in the morning and only until answered`() {
        assertEquals(DayPlace.TOP, dayPlace(open, Show.NOTHING, morning = true))
        assertEquals(DayPlace.BOTTOM, dayPlace(felt, Show.NOTHING, morning = true))
        assertEquals(DayPlace.BOTTOM, dayPlace(open, Show.NOTHING, morning = false))
    }

    @Test fun `the exercise question does not wait at the bottom`() {
        assertEquals(DayPlace.UNDER_READING, dayPlace(felt, Show.QUESTION, morning = false))
        assertEquals(DayPlace.BOTTOM, dayPlace(felt, Show.ANSWER, morning = false))
    }
}
