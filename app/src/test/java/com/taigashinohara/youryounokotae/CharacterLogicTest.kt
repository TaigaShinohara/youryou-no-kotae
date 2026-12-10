package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Character state derivation (concept v3): the body follows the
 *  candidate total, with MacSouji's thresholds. */
class CharacterLogicTest {

    @Test
    fun moodThresholds() {
        assertEquals(CharacterMood.LIGHT, CharacterLogic.moodFor(0))
        assertEquals(CharacterMood.LIGHT, CharacterLogic.moodFor(999_999_999))
        assertEquals(CharacterMood.NORMAL, CharacterLogic.moodFor(1_000_000_000))
        assertEquals(CharacterMood.NORMAL, CharacterLogic.moodFor(4_999_999_999))
        assertEquals(CharacterMood.HEAVY, CharacterLogic.moodFor(5_000_000_000))
        assertEquals(CharacterMood.HEAVY, CharacterLogic.moodFor(50_000_000_000))
    }

    @Test
    fun moodLightensWhenTotalDrops() {
        // After a cleanup the trashed items leave the candidate list, so
        // the same derivation yields a lighter character.
        val before = CharacterLogic.moodFor(6_000_000_000)
        val after = CharacterLogic.moodFor(6_000_000_000 - 5_500_000_000)
        assertEquals(CharacterMood.HEAVY, before)
        assertEquals(CharacterMood.LIGHT, after)
    }

    // ---- UX-04: free-space pressure is an auxiliary floor (MacSouji)

    @Test
    fun squeezedDeviceNeverReadsLight() {
        // Almost no candidates, but the device itself is nearly full:
        // the character must not claim すっきり.
        assertEquals(CharacterMood.NORMAL, CharacterLogic.moodFor(0, 0.05))
        assertEquals(CharacterMood.NORMAL, CharacterLogic.moodFor(999_999_999, 0.09))
    }

    @Test
    fun pressureBoundaryAndNullFreeRatio() {
        // Exactly 10% free is not "squeezed" (< 10% is the rule).
        assertEquals(CharacterMood.LIGHT, CharacterLogic.moodFor(0, 0.10))
        assertEquals(CharacterMood.LIGHT, CharacterLogic.moodFor(0, 0.50))
        // Unknown free ratio falls back to the candidate total alone.
        assertEquals(CharacterMood.LIGHT, CharacterLogic.moodFor(0, null))
    }

    @Test
    fun pressureAloneNeverMakesHeavy() {
        // Pressure only lifts the floor to NORMAL; HEAVY still comes
        // from the candidate total.
        assertEquals(CharacterMood.NORMAL, CharacterLogic.moodFor(500_000_000, 0.01))
        assertEquals(CharacterMood.HEAVY, CharacterLogic.moodFor(6_000_000_000, 0.05))
        assertEquals(CharacterMood.NORMAL, CharacterLogic.moodFor(2_000_000_000, 0.05))
    }

    @Test
    fun linesAreShortCalmAndNumberFree() {
        for (mood in CharacterMood.entries) {
            val line = CharacterLogic.lineFor(mood, hasCandidates = true)
            assertTrue(line.isNotEmpty())
            assertTrue("line must not contain digits: $line", line.none { it.isDigit() })
        }
        assertEquals("何もない。落ち着く", CharacterLogic.lineFor(CharacterMood.LIGHT, hasCandidates = false))
    }
}
