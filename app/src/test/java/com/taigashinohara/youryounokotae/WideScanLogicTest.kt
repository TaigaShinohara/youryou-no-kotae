package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * The wide scan's rules (v0.13): which non-media files become
 * candidates under the opt-in all-files grant, and which ranges
 * stay untouchable even with it. Pure decisions only — the
 * repository and activity tests cover the wiring and the gate.
 */
class WideScanLogicTest {

    private val nowSec = 1_700_000_000L
    private fun daysAgo(days: Long): Long = nowSec - TimeUnit.DAYS.toSeconds(days)

    private fun classify(
        name: String,
        mime: String = "",
        size: Long,
        added: Long = daysAgo(10),
        path: String = "Documents/",
    ): CandidateCategory? =
        WideScanLogic.classify(name, mime, size, added, nowSec, path)

    @Test
    fun largeArchiveIsCandidate() {
        assertEquals(
            CandidateCategory.ARCHIVE,
            classify("backup.zip", "application/zip", 60_000_000L),
        )
        assertEquals(
            "大きな圧縮ファイルです",
            WideScanLogic.reasonFor(
                CandidateCategory.ARCHIVE, 60_000_000L, daysAgo(10), nowSec,
            ),
        )
    }

    @Test
    fun oldArchiveIsCandidate() {
        assertEquals(
            CandidateCategory.ARCHIVE,
            classify("old.rar", size = 1_000_000L, added = daysAgo(200)),
        )
        assertEquals(
            "古い圧縮ファイルです",
            WideScanLogic.reasonFor(
                CandidateCategory.ARCHIVE, 1_000_000L, daysAgo(200), nowSec,
            ),
        )
    }

    @Test
    fun smallRecentArchiveIsNotCandidate() {
        assertNull(classify("tiny.zip", size = 1_000_000L))
    }

    @Test
    fun largeDocumentIsCandidate() {
        assertEquals(
            CandidateCategory.DOCUMENT,
            classify("report.pdf", "application/pdf", 30_000_000L),
        )
        assertEquals(
            "大きな書類です",
            WideScanLogic.reasonFor(
                CandidateCategory.DOCUMENT, 30_000_000L, daysAgo(10), nowSec,
            ),
        )
    }

    @Test
    fun oldDocumentIsCandidate() {
        assertEquals(
            CandidateCategory.DOCUMENT,
            classify("letter.docx", size = 100_000L, added = daysAgo(200)),
        )
        assertEquals(
            "古い書類です",
            WideScanLogic.reasonFor(
                CandidateCategory.DOCUMENT, 100_000L, daysAgo(200), nowSec,
            ),
        )
    }

    @Test
    fun smallRecentDocumentIsNotCandidate() {
        assertNull(classify("note.pdf", "application/pdf", 100_000L))
    }

    @Test
    fun hugeUnknownFileIsCandidateButOnlyBySize() {
        assertEquals(
            CandidateCategory.OTHER_FILE,
            classify("big.bin", size = 300_000_000L),
        )
        assertEquals(
            "大きなファイルです",
            WideScanLogic.reasonFor(
                CandidateCategory.OTHER_FILE, 300_000_000L, daysAgo(10), nowSec,
            ),
        )
        // No age rule for unknown kinds: an old medium file is
        // left alone — the app does not claim to know what it is.
        assertNull(classify("big.bin", size = 50_000_000L, added = daysAgo(400)))
    }

    @Test
    fun mediaIsNeverAWideCandidate() {
        // By mime and by extension alike — media belongs to the
        // media collections, however big or old the file is.
        assertNull(classify("photo.jpg", "image/jpeg", 100_000_000L, daysAgo(400)))
        assertNull(classify("clip.mp4", "", 500_000_000L, daysAgo(400)))
        assertNull(classify("song.mp3", "", 100_000_000L, daysAgo(400)))
        assertNull(WideScanLogic.kindOf("photo.png", ""))
    }

    @Test
    fun androidRangesStayUntouchableEvenWhenHuge() {
        // Concept v3's C, unchanged by the grant: other apps'
        // internal data (Android/data), app media (Android/media)
        // and obb are never candidates, whatever their size.
        assertNull(
            classify(
                "secret.zip", "application/zip", 500_000_000L,
                path = "Android/data/com.example/files/",
            ),
        )
        assertNull(
            classify(
                "media.bin", size = 500_000_000L,
                path = "Android/media/com.example/",
            ),
        )
        assertNull(
            classify(
                "game.obb", size = 500_000_000L,
                path = "Android/obb/com.example/",
            ),
        )
        assertTrue(WideScanLogic.isExcludedPath("Android/data/com.example/"))
        assertFalse(WideScanLogic.isExcludedPath("Download/"))
        assertFalse(WideScanLogic.isExcludedPath("Documents/Android-notes/"))
    }

    @Test
    fun hiddenRangesAndDotfilesAreNotCandidates() {
        assertNull(classify("backup.zip", size = 500_000_000L, path = ".hidden/"))
        assertNull(classify(".backup.zip", size = 500_000_000L))
        assertNull(classify("empty.zip", size = 0L))
    }

    @Test
    fun unknownDateIsNeverOld() {
        // A file whose date MediaStore does not report (0) must
        // not become a candidate by age — unknown is not old.
        assertNull(classify("note.pdf", "application/pdf", 100_000L, added = 0L))
    }

    @Test
    fun kindFallsBackToMimeWhenExtensionSaysNothing() {
        assertEquals(
            CandidateCategory.DOCUMENT,
            WideScanLogic.kindOf("download.bin", "application/pdf"),
        )
        assertEquals(
            CandidateCategory.ARCHIVE,
            WideScanLogic.kindOf("blob", "application/zip"),
        )
        assertEquals(
            CandidateCategory.OTHER_FILE,
            WideScanLogic.kindOf("blob", "application/octet-stream"),
        )
        assertEquals(
            CandidateCategory.INSTALLER,
            WideScanLogic.kindOf("app.apk", ""),
        )
    }

    @Test
    fun wideKindsAreStageBAndNeverOmakase() {
        // Unknown files are decided one by one (concept v3's B),
        // whatever the scan found — the wide grant never turns a
        // file into an omakase target.
        for (cat in listOf(
            CandidateCategory.DOCUMENT,
            CandidateCategory.ARCHIVE,
            CandidateCategory.OTHER_FILE,
        )) {
            val c = Candidate(
                "content://media/external/file/1", "f", cat,
                100_000_000L, 0L, BackupStatus.UNKNOWN, "理由",
            )
            assertEquals("$cat must be stage B", Tier.B, c.tier)
            assertFalse("$cat must not be omakase-safe", c.isOmakaseSafe)
        }
    }

    @Test
    fun scopeTextNamesFilesOnlyWithTheWideGrant() {
        assertEquals(
            "見えている範囲：写真・動画・ダウンロード・書類など",
            ScopeLogic.textFor(
                canSeeImages = true, canSeeVideos = true,
                canSeeDownloads = true, canSeeFiles = true,
            ),
        )
        // Without the grant the line is exactly what it was.
        assertEquals(
            "見えている範囲：写真・動画",
            ScopeLogic.textFor(
                canSeeImages = true, canSeeVideos = true, canSeeDownloads = false,
            ),
        )
    }
}
