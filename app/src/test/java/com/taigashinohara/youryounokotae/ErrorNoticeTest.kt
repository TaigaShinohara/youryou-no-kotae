package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The v0.18 error-notice contract, proven on the JVM: every
 * failure the UI can announce has friendly Japanese wording —
 * never a raw exception — the failures that could be mistaken
 * for data loss say the data is untouched, retries are offered
 * only where re-running is a pure read, and the load verdict's
 * boundaries are exact (a load that read nothing is FAILED,
 * never an "empty result").
 */
class ErrorNoticeTest {

    @Test
    fun everyKindHasShortFriendlyWording() {
        for (kind in ErrorKind.entries) {
            val text = ErrorMessages.text(kind)
            assertTrue("$kind must have wording", text.isNotBlank())
            assertTrue(
                "$kind wording must stay one short breath, was: $text",
                text.length <= 40,
            )
            // No raw technical leakage: no exception names, no
            // English error vocabulary, no stack-trace furniture.
            for (banned in listOf(
                "Exception", "Error", "error", "failed", "null",
                "java.", "android.", "at com.", "Caused by",
            )) {
                assertFalse("$kind wording leaks '$banned': $text", text.contains(banned))
            }
        }
    }

    @Test
    fun failuresThatCouldLookLikeLossSayTheDataIsUntouched() {
        // The reassurance is part of the wording, not a hope:
        // a failed scan, a failed trash launch and a failed
        // restore launch each state where the files stand.
        assertTrue(ErrorMessages.text(ErrorKind.SCAN_FAILED).contains("そのまま"))
        assertTrue(ErrorMessages.text(ErrorKind.TRASH_FAILED).contains("そのまま"))
        assertTrue(ErrorMessages.text(ErrorKind.UNTRASH_FAILED).contains("ままです"))
        assertTrue(ErrorMessages.text(ErrorKind.RELOAD_FAILED).contains("前のまま"))
        assertTrue(ErrorMessages.text(ErrorKind.RECORD_SAVE_FAILED).contains("ままです"))
        // The escape record failure must not deny the copy: it
        // says the copy itself succeeded.
        assertTrue(
            ErrorMessages.text(ErrorKind.ESCAPE_RECORD_SAVE_FAILED)
                .contains("コピーはできました"),
        )
    }

    @Test
    fun retryIsOfferedOnlyForPureReads() {
        // Re-running a scan or a trash listing can never
        // double-apply anything; re-running an action could.
        assertTrue(ErrorMessages.offersRetry(ErrorKind.SCAN_FAILED))
        assertTrue(ErrorMessages.offersRetry(ErrorKind.SCAN_PARTIAL))
        assertTrue(ErrorMessages.offersRetry(ErrorKind.TRASH_LIST_FAILED))
        for (kind in listOf(
            ErrorKind.RELOAD_FAILED,
            ErrorKind.TRASH_FAILED,
            ErrorKind.UNTRASH_FAILED,
            ErrorKind.TRASH_LIST_PARTIAL,
            ErrorKind.RECORD_SAVE_FAILED,
            ErrorKind.ESCAPE_RECORD_SAVE_FAILED,
            ErrorKind.ESCAPE_RUN_FAILED,
            ErrorKind.DESTINATION_SAVE_FAILED,
        )) {
            assertFalse("$kind must not offer a blind retry", ErrorMessages.offersRetry(kind))
        }
    }

    @Test
    fun loadVerdictBoundaries() {
        // Nothing attempted, nothing failed: fine (degenerate).
        assertEquals(LoadVerdict.OK, LoadOutcomeLogic.verdict(attempted = 0, failed = 0))
        // Everything read: fine, whatever the candidate count.
        assertEquals(LoadVerdict.OK, LoadOutcomeLogic.verdict(attempted = 3, failed = 0))
        assertEquals(LoadVerdict.OK, LoadOutcomeLogic.verdict(attempted = 4, failed = 0))
        // Some ranges failed: partial — what was read is shown,
        // the gap is announced.
        assertEquals(LoadVerdict.PARTIAL, LoadOutcomeLogic.verdict(attempted = 3, failed = 1))
        assertEquals(LoadVerdict.PARTIAL, LoadOutcomeLogic.verdict(attempted = 4, failed = 3))
        // EVERY range failed: the load read nothing at all and
        // must never be presented as an empty result.
        assertEquals(LoadVerdict.FAILED, LoadOutcomeLogic.verdict(attempted = 3, failed = 3))
        assertEquals(LoadVerdict.FAILED, LoadOutcomeLogic.verdict(attempted = 1, failed = 1))
        assertEquals(LoadVerdict.FAILED, LoadOutcomeLogic.verdict(attempted = 4, failed = 4))
    }
}
