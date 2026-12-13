package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

/**
 * Pure JVM unit tests for Phase 1 enhancements:
 * - Recent screenshot grace window (14 days -> Stage B)
 * - Folder + relative date metadata formatting
 * - Trash expiry countdown, urgent threshold, and soonest-first ordering
 * - Duplicate group display ordering and original-first guarantee
 */
class Phase1EnhancementTest {

    private val nowSec = 1_750_000_000L
    private val day = CandidateLogic.SECONDS_PER_DAY

    private fun cand(
        id: String,
        name: String = "file_$id.jpg",
        cat: CandidateCategory = CandidateCategory.SCREENSHOT,
        size: Long = 2_000_000L,
        dateAddedSec: Long = nowSec - 30 * day,
        relativePath: String = "Pictures/Screenshots/",
        dateExpiresSec: Long = 0L,
        isRecentScreenshot: Boolean = false,
        dupVerified: Boolean = false,
        isDupOriginal: Boolean = false,
    ) = Candidate(
        uriString = "content://media/$id",
        name = name,
        category = cat,
        sizeBytes = size,
        dateAddedSec = dateAddedSec,
        backup = BackupStatus.UNKNOWN,
        reason = "test",
        dupVerified = dupVerified,
        isDupOriginal = isDupOriginal,
        relativePath = relativePath,
        dateExpiresSec = dateExpiresSec,
        isRecentScreenshot = isRecentScreenshot,
    )

    @Test
    fun recentScreenshotBoundaryIs14DaysInclusive() {
        assertTrue(CandidateLogic.isRecentScreenshot(nowSec, nowSec))
        assertTrue(CandidateLogic.isRecentScreenshot(nowSec - 14 * day, nowSec))
        assertFalse(CandidateLogic.isRecentScreenshot(nowSec - 14 * day - 1L, nowSec))
        assertFalse(CandidateLogic.isRecentScreenshot(nowSec - 30 * day, nowSec))
        assertFalse(CandidateLogic.isRecentScreenshot(0L, nowSec))
        assertFalse(CandidateLogic.isRecentScreenshot(nowSec, 0L))
    }

    @Test
    fun recentScreenshotIsStageBAndExcludedFromOmakase() {
        val recent = cand("1", isRecentScreenshot = true)
        val old = cand("2", isRecentScreenshot = false)
        assertEquals(Tier.B, recent.tier)
        assertFalse(recent.isOmakaseSafe)
        assertEquals(Tier.A, old.tier)
        assertTrue(old.isOmakaseSafe)
        assertEquals(listOf(old), CandidateLogic.omakaseTargets(listOf(recent, old), emptySet()))
    }

    @Test
    fun omakaseEmptyLineExplainsWhenOnlyRecentScreenshotsRemain() {
        val recent = cand("1", isRecentScreenshot = true)
        assertEquals(
            "最近のスクショ（14日以内）は、1件ずつ確認してね",
            CandidateLogic.omakaseEmptyLine(listOf(recent), emptySet()),
        )
    }

    @Test
    fun metadataFormatsFolderAndRelativeDateCleanly() {
        assertEquals("Pictures/Screenshots", CandidateLogic.formatFolder(" /Pictures/Screenshots/ "))
        assertEquals("", CandidateLogic.formatFolder("  /  "))

        assertEquals("今日", CandidateLogic.formatRelativeDate(nowSec - 3600L, nowSec))
        assertEquals("5日前", CandidateLogic.formatRelativeDate(nowSec - 5 * day, nowSec))

        val threeMonthsAgo = nowSec - 95 * day
        val cal3 = Calendar.getInstance(Locale.JAPAN).apply { timeInMillis = threeMonthsAgo * 1000L }
        assertEquals(
            "${cal3.get(Calendar.YEAR)}年${cal3.get(Calendar.MONTH) + 1}月（3か月前）",
            CandidateLogic.formatRelativeDate(threeMonthsAgo, nowSec),
        )

        val twoYearsAgo = nowSec - 740 * day
        val cal2 = Calendar.getInstance(Locale.JAPAN).apply { timeInMillis = twoYearsAgo * 1000L }
        assertEquals(
            "${cal2.get(Calendar.YEAR)}年${cal2.get(Calendar.MONTH) + 1}月（2年前）",
            CandidateLogic.formatRelativeDate(twoYearsAgo, nowSec),
        )

        assertEquals(
            "Download · 3日前",
            CandidateLogic.formatMetaLine("Download/", nowSec - 3 * day, nowSec),
        )
        assertEquals("Download", CandidateLogic.formatMetaLine("Download/", 0L, nowSec))
        assertEquals("3日前", CandidateLogic.formatMetaLine("", nowSec - 3 * day, nowSec))
        assertEquals("", CandidateLogic.formatMetaLine("", 0L, nowSec))
    }

    @Test
    fun trashExpiryCountdownAndUrgencyThresholds() {
        assertNull(CandidateLogic.trashRemainingDays(0L, nowSec))
        assertEquals("", CandidateLogic.trashExpiryLabel(0L, nowSec))
        assertFalse(CandidateLogic.isTrashExpiringSoon(0L, nowSec))

        // Expired / 0 seconds left
        assertEquals(0, CandidateLogic.trashRemainingDays(nowSec, nowSec))
        assertEquals("まもなく自動消去", CandidateLogic.trashExpiryLabel(nowSec, nowSec))
        assertTrue(CandidateLogic.isTrashExpiringSoon(nowSec, nowSec))

        // Partial day (<24h) rounds up to 1 day
        assertEquals(1, CandidateLogic.trashRemainingDays(nowSec + 3600L, nowSec))
        assertEquals("あと1日で自動消去", CandidateLogic.trashExpiryLabel(nowSec + 3600L, nowSec))
        assertTrue(CandidateLogic.isTrashExpiringSoon(nowSec + 3600L, nowSec))

        // 7 days is urgent; 8 days is calm
        assertTrue(CandidateLogic.isTrashExpiringSoon(nowSec + 7 * day, nowSec))
        assertFalse(CandidateLogic.isTrashExpiringSoon(nowSec + 8 * day, nowSec))
        assertEquals("あと20日で自動消去", CandidateLogic.trashExpiryLabel(nowSec + 20 * day, nowSec))
    }

    @Test
    fun trashOrderPlacesSoonestExpiringFirstAndUnknownLast() {
        val unknown = cand("u", size = 9_000_000L, dateExpiresSec = 0L)
        val later = cand("l", size = 5_000_000L, dateExpiresSec = nowSec + 20 * day)
        val soon = cand("s", size = 1_000_000L, dateExpiresSec = nowSec + 2 * day)
        val ordered = listOf(unknown, later, soon).sortedWith(CandidateLogic.trashOrder)
        assertEquals(listOf(soon, later, unknown), ordered)
    }

    @Test
    fun duplicateGroupsKeepOriginalFirstAndSortVerifiedGroupsAheadOnDefault() {
        val orig = cand(
            "v1", name = "photo.jpg", cat = CandidateCategory.DUPLICATE,
            size = 4_000_000L, dateAddedSec = nowSec - 100 * day,
            dupVerified = true, isDupOriginal = true,
        )
        val copyA = cand(
            "v2", name = "photo.jpg", cat = CandidateCategory.DUPLICATE,
            size = 4_000_000L, dateAddedSec = nowSec - 50 * day,
            dupVerified = true, isDupOriginal = false,
        )
        val unverified1 = cand(
            "u1", name = "big.jpg", cat = CandidateCategory.DUPLICATE,
            size = 10_000_000L, dateAddedSec = nowSec - 10 * day,
            dupVerified = false, isDupOriginal = false,
        )
        val unverified2 = cand(
            "u2", name = "big.jpg", cat = CandidateCategory.DUPLICATE,
            size = 10_000_000L, dateAddedSec = nowSec - 5 * day,
            dupVerified = false, isDupOriginal = false,
        )

        val defaultGroups = DuplicateLogic.groupedForDisplay(
            listOf(copyA, unverified1, orig, unverified2),
            DetailSort.DEFAULT,
        )
        assertEquals(2, defaultGroups.size)
        // DEFAULT puts verified group first even though unverified group is larger
        assertTrue(defaultGroups[0].verified)
        assertEquals(orig, defaultGroups[0].original)
        assertEquals(listOf(copyA), defaultGroups[0].copies)
        assertEquals(listOf(orig, copyA), defaultGroups[0].members)

        assertFalse(defaultGroups[1].verified)
        assertNull(defaultGroups[1].original)
        assertTrue(defaultGroups[1].copies.isEmpty())

        // SIZE_DESC puts larger group first regardless of verification
        val bySize = DuplicateLogic.groupedForDisplay(
            listOf(copyA, unverified1, orig, unverified2),
            DetailSort.SIZE_DESC,
        )
        assertEquals("big.jpg\u001f10000000", bySize[0].key)
        assertEquals("photo.jpg\u001f4000000", bySize[1].key)
    }
}
