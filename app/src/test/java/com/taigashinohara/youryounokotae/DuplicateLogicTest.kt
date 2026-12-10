package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.12 (competitor gap F1 + C1): duplicate content verification.
 * Same name+size only nominates; the hash decides. These tests pin
 * the honest edges: a match verifies and elects an original, a
 * mismatch or an unreadable file verifies NOTHING.
 */
class DuplicateLogicTest {

    private val unverifiedReason = "同じ名前・同じ大きさが複数（中身は未確認）"

    private fun dup(uri: String, dateAdded: Long, name: String = "IMG_1.jpg", size: Long = 5_000L) =
        Candidate(
            uriString = uri, name = name,
            category = CandidateCategory.DUPLICATE,
            sizeBytes = size, dateAddedSec = dateAdded,
            backup = BackupStatus.UNKNOWN, reason = unverifiedReason,
        )

    @Test
    fun matchingHashesVerifyAndOldestBecomesOriginal() {
        val older = dup("content://x/1", dateAdded = 100)
        val newer = dup("content://x/2", dateAdded = 200)
        val out = DuplicateLogic.applyVerification(
            listOf(newer, older),
            mapOf("content://x/1" to "hashA", "content://x/2" to "hashA"),
        )
        val byUri = out.associateBy { it.uriString }
        // The oldest copy is the original: verified, marked, and
        // carrying the original's reason.
        val original = byUri.getValue("content://x/1")
        assertTrue(original.dupVerified)
        assertTrue(original.isDupOriginal)
        assertEquals(DuplicateLogic.ORIGINAL_REASON, original.reason)
        // The other copy is a verified duplicate.
        val copy = byUri.getValue("content://x/2")
        assertTrue(copy.dupVerified)
        assertFalse(copy.isDupOriginal)
        assertEquals(DuplicateLogic.VERIFIED_REASON, copy.reason)
        // Verification never promotes a duplicate out of stage B:
        // it stays a one-by-one decision, never an omakase target.
        assertEquals(Tier.B, copy.tier)
        assertFalse(copy.isOmakaseSafe)
        assertFalse(original.isOmakaseSafe)
    }

    @Test
    fun differentHashesVerifyNothing() {
        val a = dup("content://x/1", dateAdded = 100)
        val b = dup("content://x/2", dateAdded = 200)
        val out = DuplicateLogic.applyVerification(
            listOf(a, b),
            mapOf("content://x/1" to "hashA", "content://x/2" to "hashB"),
        )
        // Same name+size but different contents: both stay exactly
        // as unverified as before, wording included, no original.
        assertTrue(out.none { it.dupVerified })
        assertTrue(out.none { it.isDupOriginal })
        assertTrue(out.all { it.reason == unverifiedReason })
    }

    @Test
    fun unreadableContentVerifiesNothing() {
        val a = dup("content://x/1", dateAdded = 100)
        val b = dup("content://x/2", dateAdded = 200)
        // One hash missing (could not be read): a set of one proves
        // nothing, so neither side is upgraded.
        val out = DuplicateLogic.applyVerification(
            listOf(a, b),
            mapOf("content://x/1" to "hashA", "content://x/2" to null),
        )
        assertTrue(out.none { it.dupVerified })
        assertTrue(out.none { it.isDupOriginal })
        assertTrue(out.all { it.reason == unverifiedReason })
    }

    @Test
    fun subgroupWithDifferentContentGetsItsOwnOriginal() {
        // Three same-name+size items: the oldest overall has
        // DIFFERENT content; the other two match each other. The
        // matched pair forms its own verified set — its oldest is
        // the original — and the odd one out stays unverified.
        val odd = dup("content://x/1", dateAdded = 100)
        val pairOld = dup("content://x/2", dateAdded = 200)
        val pairNew = dup("content://x/3", dateAdded = 300)
        val out = DuplicateLogic.applyVerification(
            listOf(odd, pairOld, pairNew),
            mapOf(
                "content://x/1" to "hashX",
                "content://x/2" to "hashY",
                "content://x/3" to "hashY",
            ),
        )
        val byUri = out.associateBy { it.uriString }
        assertFalse(byUri.getValue("content://x/1").dupVerified)
        assertEquals(unverifiedReason, byUri.getValue("content://x/1").reason)
        assertTrue(byUri.getValue("content://x/2").isDupOriginal)
        assertTrue(byUri.getValue("content://x/3").dupVerified)
        assertFalse(byUri.getValue("content://x/3").isDupOriginal)
    }

    @Test
    fun originalTieBreakIsStableByUri() {
        // Same timestamp on both copies: the URI decides, so the
        // original does not flip between scans.
        val a = dup("content://x/a", dateAdded = 100)
        val b = dup("content://x/b", dateAdded = 100)
        assertEquals("content://x/a", DuplicateLogic.originalOf(listOf(b, a)).uriString)
        assertEquals("content://x/a", DuplicateLogic.originalOf(listOf(a, b)).uriString)
    }

    @Test
    fun twoSeparateGroupsVerifyIndependently() {
        val a1 = dup("content://x/1", dateAdded = 100, name = "A.jpg", size = 10)
        val a2 = dup("content://x/2", dateAdded = 200, name = "A.jpg", size = 10)
        val b1 = dup("content://x/3", dateAdded = 100, name = "B.jpg", size = 20)
        val b2 = dup("content://x/4", dateAdded = 200, name = "B.jpg", size = 20)
        val out = DuplicateLogic.applyVerification(
            listOf(a1, a2, b1, b2),
            mapOf(
                "content://x/1" to "h1", "content://x/2" to "h1",
                "content://x/3" to "h2", "content://x/4" to "h2",
            ),
        )
        assertEquals(
            setOf("content://x/1", "content://x/3"),
            out.filter { it.isDupOriginal }.map { it.uriString }.toSet(),
        )
        assertEquals(4, out.count { it.dupVerified })
    }

    @Test
    fun nonDuplicatesAndSingletonsAreUntouched() {
        val photo = Candidate(
            "content://x/p", "IMG_1.jpg", CandidateCategory.LARGE_PHOTO,
            5_000L, 100L, BackupStatus.UNKNOWN, "大きな写真です",
        )
        val lone = dup("content://x/9", dateAdded = 100, name = "ONLY.jpg", size = 7)
        val out = DuplicateLogic.applyVerification(
            listOf(photo, lone),
            mapOf("content://x/p" to "h", "content://x/9" to "h"),
        )
        // A photo that merely shares a hash value with a lone
        // duplicate is not part of any duplicate group.
        assertFalse(out[0].dupVerified)
        assertFalse(out[0].isDupOriginal)
        assertEquals("大きな写真です", out[0].reason)
        assertFalse(out[1].dupVerified)
        assertEquals(unverifiedReason, out[1].reason)
    }
}
