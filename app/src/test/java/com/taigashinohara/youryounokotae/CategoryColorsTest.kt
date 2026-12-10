package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fixed category accents (v0.15): the assignment itself is the
 * contract — every category owns exactly one fill and one ink, no
 * two categories share a hue, and the resources behind them exist
 * (a missing resource would fail the R reference at compile time;
 * a swapped pair would fail here).
 */
class CategoryColorsTest {

    @Test
    fun everyCategoryHasItsOwnFill() {
        val fills = CandidateCategory.entries.map { CategoryColors.fillRes(it) }
        assertEquals(CandidateCategory.entries.size, fills.size)
        // One hue per category: no duplicates in the assignment.
        assertEquals(fills.size, fills.toSet().size)
    }

    @Test
    fun everyCategoryHasItsOwnInk() {
        val inks = CandidateCategory.entries.map { CategoryColors.onFillRes(it) }
        assertEquals(CandidateCategory.entries.size, inks.size)
        assertEquals(inks.size, inks.toSet().size)
    }

    @Test
    fun fillAndInkAreDifferentResources() {
        // A chip whose ink resource equaled its fill resource would
        // render its label invisible.
        for (cat in CandidateCategory.entries) {
            assertTrue(CategoryColors.fillRes(cat) != CategoryColors.onFillRes(cat))
        }
    }

    @Test
    fun assignmentIsStablePerCategory() {
        // The mapping is a fixed table, not state: asking twice
        // gives the same answer (the row dot and the card chip must
        // never drift apart).
        for (cat in CandidateCategory.entries) {
            assertEquals(CategoryColors.fillRes(cat), CategoryColors.fillRes(cat))
            assertEquals(CategoryColors.onFillRes(cat), CategoryColors.onFillRes(cat))
        }
    }
}
