package com.pulsehrv.app.mobile

import com.pulsehrv.app.mobile.ReadingInsights.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TagContextTest {
    @Test fun noTagsNoSentence() = assertNull(TagContext.sentence(emptyList(), State.RECOVERED))

    @Test fun unknownTagNoSentence() = assertNull(TagContext.sentence(listOf("holiday"), State.RECOVERED))

    @Test fun pranayamWithGoodStatePraisesCalmSide() {
        val s = TagContext.sentence(listOf("pranayam"), State.RECOVERED)!!
        assertTrue(s, s.startsWith("After pranayam"))
        assertTrue(s, s.contains("rest-and-digest"))
    }

    @Test fun mealWithLowStateExplainsDigestion() {
        val s = TagContext.sentence(listOf("lunch"), State.BUSY)!!
        assertTrue(s, s.startsWith("After lunch"))
        assertTrue(s, s.contains("digest"))
    }

    @Test fun mealWithGoodStateSaysDigestingWell() {
        val s = TagContext.sentence(listOf("dinner"), State.BALANCED)!!
        assertTrue(s, s.contains("handling"))
    }

    @Test fun sleepAndNapAreRecovery() {
        assertTrue(TagContext.sentence(listOf("sleep"), State.RECOVERED)!!.startsWith("After sleep"))
        assertTrue(TagContext.sentence(listOf("nap"), State.STRAINED)!!.startsWith("After your nap"))
    }

    @Test fun firstKnownTagWinsAndCaseIgnored() {
        assertEquals(TagContext.sentence(listOf("pranayam"), State.RECOVERED), TagContext.sentence(listOf("holiday", "Pranayam", "lunch"), State.RECOVERED))
    }

    @Test fun meditationTreatedLikeBreathing() =
        assertTrue(TagContext.sentence(listOf("meditation"), State.RECOVERED)!!.startsWith("After meditation"))
}
