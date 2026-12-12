package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * Pure JVM unit tests for Phase 3 enhancements:
 * - WideScanLogic temp/partial file detection (.tmp, .crdownload, .part, .bak, .log)
 * - CandidateLogic stage summary (Stage A vs Stage B counts & bytes)
 */
class Phase3EnhancementTest {

    private val nowSec = 1_750_000_000L
    private fun daysAgo(days: Long): Long = nowSec - TimeUnit.DAYS.toSeconds(days)

    @Test
    fun tempAndPartialFilesQualifyAtLowerThresholdAndKeepExcludedRangesSafe() {
        assertTrue(WideScanLogic.isTempOrPartialFile("download.crdownload"))
        assertTrue(WideScanLogic.isTempOrPartialFile("app.tmp"))
        assertTrue(WideScanLogic.isTempOrPartialFile("archive.part"))
        assertTrue(WideScanLogic.isTempOrPartialFile("db.bak"))
        assertTrue(WideScanLogic.isTempOrPartialFile("debug.log"))
        assertFalse(WideScanLogic.isTempOrPartialFile("notes.txt"))

        // 2 MB recent .crdownload qualifies as OTHER_FILE with dedicated reason
        val partialCat = WideScanLogic.classify(
            name = "movie.crdownload",
            mimeType = "application/octet-stream",
            sizeBytes = 2_000_000L,
            dateAddedSec = daysAgo(1),
            nowSec = nowSec,
            relativePath = "Download/",
        )
        assertEquals(CandidateCategory.OTHER_FILE, partialCat)
        assertEquals(
            "一時ファイル・ダウンロード途中のファイルです",
            WideScanLogic.reasonFor(CandidateCategory.OTHER_FILE, 2_000_000L, daysAgo(1), nowSec, "movie.crdownload"),
        )

        // Small (<1MB) but 10-day-old .log qualifies
        assertEquals(
            CandidateCategory.OTHER_FILE,
            WideScanLogic.classify(
                name = "old.log", mimeType = "", sizeBytes = 50_000L,
                dateAddedSec = daysAgo(10), nowSec = nowSec, relativePath = "Download/",
            ),
        )

        // Small recent .tmp (under 1MB and under 7 days) is left alone
        assertNull(
            WideScanLogic.classify(
                name = "active.tmp", mimeType = "", sizeBytes = 50_000L,
                dateAddedSec = daysAgo(1), nowSec = nowSec, relativePath = "Download/",
            ),
        )

        // Android/ excluded range stays strictly untouched even for large .tmp files
        assertNull(
            WideScanLogic.classify(
                name = "cache.tmp", mimeType = "", sizeBytes = 50_000_000L,
                dateAddedSec = daysAgo(30), nowSec = nowSec, relativePath = "Android/data/com.example/files/",
            ),
        )
    }

    @Test
    fun stageSummarySeparatesOmakaseSafeAndPerItemCandidatesExcludingKept() {
        val a1 = Candidate(
            "content://a/1", "app.apk", CandidateCategory.INSTALLER,
            50_000_000L, daysAgo(30), BackupStatus.UNKNOWN, "installer",
        )
        val a2Kept = Candidate(
            "content://a/2", "shot.png", CandidateCategory.SCREENSHOT,
            4_000_000L, daysAgo(30), BackupStatus.UNKNOWN, "shot",
        )
        val b1 = Candidate(
            "content://b/1", "Screen_Recording.mp4", CandidateCategory.SCREEN_RECORDING,
            30_000_000L, daysAgo(5), BackupStatus.UNKNOWN, "rec",
        )
        val summary = CandidateLogic.stageSummary(listOf(a1, a2Kept, b1), setOf(a2Kept.uriString))
        assertEquals(1, summary.stageACount)
        assertEquals(50_000_000L, summary.stageABytes)
        assertEquals(1, summary.stageBCount)
        assertEquals(30_000_000L, summary.stageBBytes)
        assertEquals(
            "おまかせ対象 1件（50 MB） · 1件ずつ確認 1件（30 MB）",
            CandidateLogic.formatStageSummary(summary),
        )
    }
}
