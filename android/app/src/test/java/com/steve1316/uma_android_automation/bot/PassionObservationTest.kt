package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.campaigns.PassionObservation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PassionObservationTest {
    private val gain = "Acquired Pure Passion: Progenitors and Guides ."
    private val loss = "Pure Passion: Progenitors and Guides lost."

    @Test fun interruptedResultsCannotCarryAnOldGuarantee() {
        val s = PassionObservation()
        for (fragment in listOf("Pure Passion: Progeni", "Pure Passion:", "Acquired Pure Passion:", "Pure Passion",
            "Chance: $gain", "Acquired Pure Passion: Progenitors and Guides (50%).", "50% $gain",
            "Pure Passion: Progenitors and Guides lost?", "$gain Pure Passion: Progeni",
            "May acquire Pure Passion: Progenitors and Guides. $gain", "$gain $loss")) {
            assertTrue(s.observe(gain, 1))
            assertFalse(s.observe(fragment, 1), fragment)
            assertNull(s.read(1), fragment)
        }
        assertTrue(s.observe("Failure chance: 0%. $gain", 2))
        assertTrue(s.observe("Failure chance: 0%. $loss", 3))
        assertEquals(false,s.read(3))
        assertTrue(s.observe("Acquired Pure Passion: Other Group. $gain", 4))
        assertTrue(s.observe(loss.replace("Guides lost", "Guides\nlost"), 5))
        assertEquals(false,s.read(5))
    }

    @Test fun onlyObservedEffectsChangeTheCurrentGroup() {
        val state = PassionObservation()
        for (text in listOf("Goddess See, Goddess Do", "May acquire Pure Passion: Progenitors and Guides", "Chance: $gain", "Acquired Pure Passion: Other Group.")) {
            assertFalse(state.observe(text, 0))
            assertNull(state.read(0))
        }
        assertTrue(state.observe("Speed went up by 4 . $gain", 1))
        assertEquals(true, state.read(2))
        assertFalse(state.observe("Pure Passion: Other Group lost.", 2))
        assertEquals(true, state.read(3))
        assertTrue(state.observe(loss, 4))
        assertEquals(false, state.read(4))
        assertTrue(state.observe(gain, 4))
        assertEquals(true, state.read(4))
        state.observe("", 5)
        assertNull(state.read(5))
        state.observe(gain, 5)
        assertNull(state.read(7))
        state.observe(gain, 7)
        state.clear()
        assertNull(state.read(7))
        state.observe("$gain $loss", 7)
        assertNull(state.read(7))
    }
}
