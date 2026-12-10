package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The v0.8 storage figure's math: ratios, clamps and the failure
 * fallback (no figure at all when storage cannot be measured).
 */
class StorageLogicTest {

    @Test
    fun sharesSplitUsedFreeableAndFree() {
        val s = StorageLogic.shares(
            totalBytes = 100_000_000_000L,
            usedBytes = 62_000_000_000L,
            freeableBytes = 8_000_000_000L,
        )!!
        assertEquals(0.62, s.usedRatio, 1e-9)
        assertEquals(0.08, s.freeableRatio, 1e-9)
        assertEquals(0.38, s.freeRatio, 1e-9)
        // The freeable part is a slice OF the used part, never extra.
        assertEquals(62_000_000_000L, s.usedBytes)
        assertEquals(8_000_000_000L, s.freeableBytes)
    }

    @Test
    fun sharesAreNullWhenTotalCannotBeRead() {
        // The fallback contract: total <= 0 means "unknown", and the
        // caller shows no figure rather than a made-up one.
        assertNull(StorageLogic.shares(0L, 0L, 0L))
        assertNull(StorageLogic.shares(-1L, 10L, 5L))
    }

    @Test
    fun freeableIsClampedIntoUsed() {
        // Omakase can only free what is actually stored: a freeable
        // figure above the used amount (stale scan, race) is clamped.
        val s = StorageLogic.shares(100L, 40L, 90L)!!
        assertEquals(40L, s.freeableBytes)
        assertEquals(0.40, s.freeableRatio, 1e-9)
        assertEquals(0.40, s.usedRatio, 1e-9)
    }

    @Test
    fun usedIsClampedIntoTotalAndNegativesToZero() {
        val over = StorageLogic.shares(100L, 250L, 0L)!!
        assertEquals(100L, over.usedBytes)
        assertEquals(1.0, over.usedRatio, 1e-9)
        assertEquals(0.0, over.freeRatio, 1e-9)
        val negative = StorageLogic.shares(100L, -5L, -5L)!!
        assertEquals(0L, negative.usedBytes)
        assertEquals(0L, negative.freeableBytes)
        assertEquals(0.0, negative.usedRatio, 1e-9)
    }

    @Test
    fun percentOfRoundsAndClamps() {
        assertEquals(62, StorageLogic.percentOf(0.62))
        assertEquals(63, StorageLogic.percentOf(0.625))
        assertEquals(0, StorageLogic.percentOf(0.0))
        assertEquals(100, StorageLogic.percentOf(1.0))
        assertEquals(100, StorageLogic.percentOf(1.4))
        assertEquals(0, StorageLogic.percentOf(-0.2))
    }

    @Test
    fun captionStatesRealGbAmountsNotPercents() {
        // v0.15 (the user's on-device request): the Now caption
        // states real amounts in the app's one size format —
        // used / total, plus the freeable amount — and no percent
        // appears anywhere in it.
        val s = StorageLogic.shares(
            totalBytes = 100_000_000_000L,
            usedBytes = 62_000_000_000L,
            freeableBytes = 8_000_000_000L,
        )!!
        val caption = StorageLogic.storageCaption(s)
        assertEquals("使用中 62.0 GB / 全体 100.0 GB　おまかせで空けられる分 約8.0 GB", caption)
        assertFalse(caption.contains("%"))
        assertFalse(caption.contains("パーセント"))
    }

    @Test
    fun captionOmitsFreeableWhenNothingToFree() {
        val s = StorageLogic.shares(
            totalBytes = 100_000_000_000L,
            usedBytes = 40_000_000_000L,
            freeableBytes = 0L,
        )!!
        assertEquals("使用中 40.0 GB / 全体 100.0 GB", StorageLogic.storageCaption(s))
    }

    @Test
    fun captionUsesTheAppsOneSizeFormatBelowGb() {
        // The same formatSize every card uses: sub-GB amounts keep
        // their MB/KB dress instead of rounding into "0.0 GB".
        val s = StorageLogic.shares(
            totalBytes = 16_000_000_000L,
            usedBytes = 900_000_000L,
            freeableBytes = 12_000_000L,
        )!!
        assertEquals(
            "使用中 900 MB / 全体 16.0 GB　おまかせで空けられる分 約12 MB",
            StorageLogic.storageCaption(s),
        )
    }

    @Test
    fun descriptionTellsTheSameGbFactsAsTheCaption() {
        // Accessibility hears what the eye reads (v0.15): the same
        // GB amounts, never a second percent-based account.
        val s = StorageLogic.shares(
            totalBytes = 100_000_000_000L,
            usedBytes = 62_000_000_000L,
            freeableBytes = 8_000_000_000L,
        )!!
        val desc = StorageLogic.storageDescription(s)
        assertEquals("ストレージ：使用中62.0 GB（全体100.0 GB）、おまかせで空けられる分は約8.0 GB", desc)
        assertFalse(desc.contains("パーセント"))
        val noFreeable = StorageLogic.shares(100_000_000_000L, 40_000_000_000L, 0L)!!
        assertEquals(
            "ストレージ：使用中40.0 GB（全体100.0 GB）",
            StorageLogic.storageDescription(noFreeable),
        )
    }

    @Test
    fun shareOfComparesAgainstTheWhole() {
        assertEquals(0.5, StorageLogic.shareOf(50L, 100L), 1e-9)
        assertEquals(1.0, StorageLogic.shareOf(100L, 100L), 1e-9)
        assertEquals(0.25, StorageLogic.shareOf(1_000_000L, 4_000_000L), 1e-9)
    }

    @Test
    fun shareOfNeverDividesByZero() {
        assertEquals(0.0, StorageLogic.shareOf(10L, 0L), 1e-9)
        assertEquals(0.0, StorageLogic.shareOf(10L, -3L), 1e-9)
        assertEquals(0.0, StorageLogic.shareOf(0L, 100L), 1e-9)
        // A part above the whole clamps to a full bar, never beyond.
        assertEquals(1.0, StorageLogic.shareOf(300L, 100L), 1e-9)
    }
}
