package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The v0.18 error-handling structure, pinned against
 * MainActivity's source the way TrashFlowStructureTest pins
 * the confirm flow: the trash launchers — the one place an
 * exception used to become a crash with the byte counter
 * already armed — must stay guarded (try/catch) and must
 * report through the shared error channel; and error wording
 * must never be composed from an exception itself, anywhere
 * in the activity.
 *
 * The working directory of the test run is the app module dir
 * (see tools/run-unit-tests.sh), so the source is read
 * relative to it.
 */
class ErrorHandlingStructureTest {

    private fun mainActivitySource(): String {
        val rel = "src/main/java/com/taigashinohara/youryounokotae/MainActivity.kt"
        val candidates = listOf(File(rel), File("app/$rel"), File("../app/$rel"))
        val file = candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("MainActivity.kt not found from ${File(".").absolutePath}")
        return file.readText()
    }

    /** The source span of one function: from its declaration to
     *  the next top-level member declaration. */
    private fun functionSpan(code: String, name: String): String {
        val start = code.indexOf("private fun $name(")
        assertTrue("$name must exist", start >= 0)
        val next = Regex("""\n    (private |internal |public |override |fun )""")
            .find(code, start + 1)?.range?.first ?: code.length
        return code.substring(start, next)
    }

    @Test
    fun trashLaunchersAreGuardedAndReportThroughTheSharedChannel() {
        val code = mainActivitySource()
        for ((launcher, kind) in listOf(
            "launchTrash" to "TRASH_FAILED",
            "launchOmakase" to "TRASH_FAILED",
            "launchUntrash" to "UNTRASH_FAILED",
        )) {
            val span = functionSpan(code, launcher)
            assertTrue(
                "$launcher must guard the OS request with try/catch",
                span.contains("try {") && span.contains("catch"),
            )
            assertTrue(
                "$launcher must announce a failed launch via showErrorSnack($kind)",
                span.contains("showErrorSnack(ErrorKind.$kind)"),
            )
        }
        // A failed trash-in launch must disarm the byte counter:
        // bytes are counted only on an approved result, and a
        // counter left armed by a launch that never happened
        // would credit a later approval with phantom bytes.
        for (launcher in listOf("launchTrash", "launchOmakase")) {
            val span = functionSpan(code, launcher)
            val catchAt = span.indexOf("catch")
            assertTrue(
                "$launcher must reset pendingTrashBytes in its catch",
                catchAt >= 0 && span.substring(catchAt).contains("pendingTrashBytes = 0L"),
            )
        }
    }

    @Test
    fun errorsAreShownOnlyThroughTheTwoSnackChannels() {
        val code = mainActivitySource()
        // Snackbar.make exists exactly twice: the calm success
        // line (showSnack) and the shared error channel
        // (showErrorSnack). No call site builds its own.
        val makes = code.split("Snackbar.make(").size - 1
        assertEquals("Snackbar.make must live only in showSnack/showErrorSnack", 2, makes)
        // And no error text is ever composed from the exception
        // itself — the raw-message leak this version exists to
        // close.
        assertFalse("no exception message may reach the UI", code.contains("e.message"))
        assertFalse("no exception may be printed to the UI path", code.contains("printStackTrace"))
    }
}
