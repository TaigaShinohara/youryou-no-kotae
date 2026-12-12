package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Phase 2 enhancements:
 * - Screen recording detection (folder & filename patterns)
 * - SNS / messenger media folder detection
 * - Stage B / omakase exclusion for new media categories
 * - Category folder filter helpers (topFolders & filterByFolder)
 * - Confirm / omakase per-category breakdown summary
 */
class Phase2EnhancementTest {

    private fun cand(
        id: String,
        cat: CandidateCategory,
        size: Long = 3_000_000L,
        relativePath: String = "",
        dupVerified: Boolean = false,
    ) = Candidate(
        uriString = "content://media/$id",
        name = "item_$id",
        category = cat,
        sizeBytes = size,
        dateAddedSec = 1_700_000_000L,
        backup = BackupStatus.UNKNOWN,
        reason = "test",
        dupVerified = dupVerified,
        relativePath = relativePath,
    )

    @Test
    fun screenRecordingDetectionMatchesCommonAndroidFoldersAndPrefixes() {
        assertTrue(CandidateLogic.isScreenRecording("vid.mp4", "Movies/Screen recordings/"))
        assertTrue(CandidateLogic.isScreenRecording("vid.mp4", "DCIM/ScreenCapture/"))
        assertTrue(CandidateLogic.isScreenRecording("vid.mp4", "Movies/画面録画/"))
        assertTrue(CandidateLogic.isScreenRecording("Screen_Recording_20250101.mp4", "Movies/"))
        assertTrue(CandidateLogic.isScreenRecording("Screenrecorder-2025-01-01.mp4", "DCIM/"))
        assertTrue(CandidateLogic.isScreenRecording("screen-20250101-120000.mp4", "Movies/"))
        assertTrue(CandidateLogic.isScreenRecording("SVID_20250101.mp4", "Movies/"))

        assertFalse(CandidateLogic.isScreenRecording("VID_20250101.mp4", "DCIM/Camera/"))
        assertFalse(CandidateLogic.isScreenRecording("vacation.mp4", "Movies/Trip/"))
    }

    @Test
    fun messengerMediaDetectionMatchesKnownSnsFoldersBySegment() {
        assertTrue(CandidateLogic.isMessengerMediaPath("Pictures/LINE/"))
        assertTrue(CandidateLogic.isMessengerMediaPath("Android/media/WhatsApp/WhatsApp Images/"))
        assertTrue(CandidateLogic.isMessengerMediaPath("Movies/Telegram Video/"))
        assertTrue(CandidateLogic.isMessengerMediaPath("Pictures/Discord/"))
        assertTrue(CandidateLogic.isMessengerMediaPath("Pictures/Twitter/"))
        assertTrue(CandidateLogic.isMessengerMediaPath("Movies/Instagram/"))

        assertFalse(CandidateLogic.isMessengerMediaPath("DCIM/Camera/"))
        assertFalse(CandidateLogic.isMessengerMediaPath("Pictures/Screenshots/"))
        assertFalse(CandidateLogic.isMessengerMediaPath("Pictures/Outline/"))
        assertFalse(CandidateLogic.isMessengerMediaPath(""))
    }

    @Test
    fun newMediaCategoriesAreAlwaysStageBAndNeverOmakaseTargets() {
        val rec = cand("1", CandidateCategory.SCREEN_RECORDING, size = 40_000_000L)
        val msg = cand("2", CandidateCategory.MESSENGER_MEDIA, size = 5_000_000L)
        assertEquals(Tier.B, rec.tier)
        assertEquals(Tier.B, msg.tier)
        assertFalse(rec.isOmakaseSafe)
        assertFalse(msg.isOmakaseSafe)
        assertTrue(CandidateLogic.omakaseTargets(listOf(rec, msg), emptySet()).isEmpty())
        assertEquals(
            "写真と動画は、ここでは動かさないよ",
            CandidateLogic.omakaseEmptyLine(listOf(rec, msg), emptySet()),
        )
    }

    @Test
    fun topFoldersRequiresAtLeastTwoDistinctFoldersAndFiltersAccurately() {
        val singleFolder = listOf(
            cand("1", CandidateCategory.MESSENGER_MEDIA, relativePath = "Pictures/LINE/"),
            cand("2", CandidateCategory.MESSENGER_MEDIA, relativePath = "Pictures/LINE/"),
        )
        assertTrue(CandidateLogic.topFolders(singleFolder).isEmpty())

        val multiFolder = listOf(
            cand("1", CandidateCategory.MESSENGER_MEDIA, relativePath = "Pictures/LINE/"),
            cand("2", CandidateCategory.MESSENGER_MEDIA, relativePath = "Pictures/LINE/"),
            cand("3", CandidateCategory.MESSENGER_MEDIA, relativePath = "Pictures/Discord/"),
            cand("4", CandidateCategory.MESSENGER_MEDIA, relativePath = "Pictures/Twitter/"),
        )
        val top = CandidateLogic.topFolders(multiFolder, maxFolders = 2)
        assertEquals(listOf("Pictures/LINE", "Pictures/Discord"), top)

        assertEquals(4, CandidateLogic.filterByFolder(multiFolder, null).size)
        assertEquals(2, CandidateLogic.filterByFolder(multiFolder, "Pictures/LINE").size)
        assertEquals(1, CandidateLogic.filterByFolder(multiFolder, "Pictures/Discord").size)
    }

    @Test
    fun categoryBreakdownAggregatesCountsAndSubtotalsInCategoryOrder() {
        val items = listOf(
            cand("1", CandidateCategory.SCREENSHOT, size = 2_000_000L),
            cand("2", CandidateCategory.SCREENSHOT, size = 3_000_000L),
            cand("3", CandidateCategory.INSTALLER, size = 50_000_000L),
            cand("4", CandidateCategory.DUPLICATE, size = 4_000_000L, dupVerified = true),
        )
        val breakdown = CandidateLogic.breakdownByCategory(items)
        assertEquals(3, breakdown.size)
        assertEquals(CandidateCategory.INSTALLER, breakdown[0].category)
        assertEquals(1, breakdown[0].count)
        assertEquals(50_000_000L, breakdown[0].totalBytes)

        assertEquals(CandidateCategory.SCREENSHOT, breakdown[1].category)
        assertEquals(2, breakdown[1].count)
        assertEquals(5_000_000L, breakdown[1].totalBytes)

        assertEquals("重複（確認済み）", breakdown[2].label)
        assertEquals(
            "インストーラ 1件（50 MB）・スクショ 2件（5 MB）・重複（確認済み） 1件（4 MB）",
            CandidateLogic.formatBreakdownLine(items),
        )
    }
}
