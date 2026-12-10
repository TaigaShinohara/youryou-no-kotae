package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * The escape engine's decisions, proven against an in-memory
 * destination (v0.17): a copy counts only when its contents read
 * back identical; an existing file is never overwritten; a
 * failure or a cancel never leaves a copy the app would vouch
 * for. The fake lives here and is shared with MainActivityTest's
 * end-to-end escape test (same package).
 */
class EscapeLogicTest {

    private val bytes = ByteArray(200_000) { (it % 251).toByte() }
    private val item = EscapeItem("content://x/1", "movie.mp4", bytes.size.toLong())

    private fun runOne(
        dest: FakeEscapeDest,
        target: EscapeItem = item,
        source: ByteArray = bytes,
        openSource: () -> InputStream? = { ByteArrayInputStream(source) },
        isCancelled: () -> Boolean = { false },
        onBytes: (Long) -> Unit = {},
    ): EscapeOutcome {
        val taken = dest.listByName().toMutableMap()
        return EscapeEngine(dest).escape(target, taken, openSource, isCancelled, onBytes)
    }

    @Test
    fun copyVerifiesWhenBytesMatch() {
        val dest = FakeEscapeDest()
        val outcome = runOne(dest)
        assertTrue(outcome is EscapeOutcome.Verified)
        assertEquals("movie.mp4", (outcome as EscapeOutcome.Verified).destName)
        assertTrue(outcome.isEscaped)
        assertTrue(dest.files["movie.mp4"]!!.contentEquals(bytes))
    }

    @Test
    fun corruptedCopyIsRemovedAndNotEscaped() {
        val dest = FakeEscapeDest()
        dest.corruptWrites = true
        val outcome = runOne(dest)
        assertTrue(outcome is EscapeOutcome.Failed)
        assertFalse(outcome.isEscaped)
        assertFalse((outcome as EscapeOutcome.Failed).partialLeft)
        assertTrue("the unverifiable copy must be removed", dest.files.isEmpty())
    }

    @Test
    fun unreadableSourceFailsBeforeTouchingTheDestination() {
        val dest = FakeEscapeDest()
        val outcome = runOne(dest, openSource = { null })
        assertTrue(outcome is EscapeOutcome.Failed)
        assertTrue(dest.files.isEmpty())
    }

    @Test
    fun createFailureIsAnHonestFailure() {
        val dest = FakeEscapeDest()
        dest.failCreate = true
        val outcome = runOne(dest)
        assertTrue(outcome is EscapeOutcome.Failed)
        assertFalse(outcome.isEscaped)
        assertTrue(dest.files.isEmpty())
    }

    @Test
    fun identicalExistingFileIsAlreadyThere() {
        val dest = FakeEscapeDest()
        dest.files["movie.mp4"] = bytes.copyOf()
        val outcome = runOne(dest)
        assertTrue(outcome is EscapeOutcome.AlreadyThere)
        assertTrue(outcome.isEscaped)
        assertEquals(1, dest.files.size)
    }

    @Test
    fun secondRunFindsTheFirstRunsCopy() {
        val dest = FakeEscapeDest()
        assertTrue(runOne(dest) is EscapeOutcome.Verified)
        val second = runOne(dest)
        assertTrue(second is EscapeOutcome.AlreadyThere)
        assertEquals(1, dest.files.size)
    }

    @Test
    fun sameNameDifferentContentCopiesUnderANewName() {
        val dest = FakeEscapeDest()
        val other = ByteArray(100) { 7 }
        dest.files["movie.mp4"] = other
        val outcome = runOne(dest)
        assertTrue(outcome is EscapeOutcome.Verified)
        assertEquals("movie (1).mp4", (outcome as EscapeOutcome.Verified).destName)
        assertTrue("the existing file is never overwritten", dest.files["movie.mp4"]!!.contentEquals(other))
        assertTrue(dest.files["movie (1).mp4"]!!.contentEquals(bytes))
    }

    @Test
    fun sameSizeDifferentContentIsNotMistakenForIdentical() {
        val dest = FakeEscapeDest()
        dest.files["movie.mp4"] = ByteArray(bytes.size) { 3 }
        val outcome = runOne(dest)
        assertTrue(outcome is EscapeOutcome.Verified)
        assertEquals("movie (1).mp4", (outcome as EscapeOutcome.Verified).destName)
    }

    @Test
    fun cancelDuringCopyRemovesThePartialCopy() {
        val dest = FakeEscapeDest()
        var cancel = false
        val outcome = runOne(
            dest,
            isCancelled = { cancel },
            onBytes = { cancel = true },
        )
        assertTrue(outcome is EscapeOutcome.Cancelled)
        assertFalse(outcome.isEscaped)
        assertFalse((outcome as EscapeOutcome.Cancelled).partialLeft)
        assertTrue("the partial copy must be removed", dest.files.isEmpty())
    }

    @Test
    fun cancelWithFailingDeleteReportsThePartialLeft() {
        val dest = FakeEscapeDest()
        dest.failDelete = true
        var cancel = false
        val outcome = runOne(
            dest,
            isCancelled = { cancel },
            onBytes = { cancel = true },
        )
        assertTrue(outcome is EscapeOutcome.Cancelled)
        assertTrue((outcome as EscapeOutcome.Cancelled).partialLeft)
        assertTrue("the partial is still there — and the outcome says so", dest.files.containsKey("movie.mp4"))
    }

    @Test
    fun uniqueNameSequence() {
        assertEquals("a.jpg", EscapeLogic.uniqueName("a.jpg", emptySet()))
        assertEquals("a (1).jpg", EscapeLogic.uniqueName("a.jpg", setOf("a.jpg")))
        assertEquals("a (2).jpg", EscapeLogic.uniqueName("a.jpg", setOf("a.jpg", "a (1).jpg")))
        assertEquals("file (1)", EscapeLogic.uniqueName("file", setOf("file")))
        assertEquals(".foo (1)", EscapeLogic.uniqueName(".foo", setOf(".foo")))
    }

    @Test
    fun recordsRoundTripAndApplyOnlyToTheSameFile() {
        val record = EscapeRecord("content://x/1", "movie.mp4", 500L, "abc123", 42L)
        val decoded = EscapeRecords.decode(EscapeRecords.encode(listOf(record)))
        assertEquals(record, decoded["content://x/1"])

        fun cand(uri: String, size: Long) = Candidate(
            uri, "movie.mp4", CandidateCategory.LARGE_VIDEO,
            size, 0L, BackupStatus.UNKNOWN, "大きな動画です",
        )
        val applied = EscapeRecords.applyTo(
            listOf(cand("content://x/1", 500L), cand("content://x/1", 999L), cand("content://x/2", 500L)),
            decoded,
        )
        assertTrue("the escaped file itself is marked", applied[0].escapedVerified)
        assertFalse("a same-URI file of a different size is a different file", applied[1].escapedVerified)
        assertFalse("an unrecorded URI is untouched", applied[2].escapedVerified)

        // Malformed stored entries are dropped, never guessed at.
        assertTrue(EscapeRecords.decode(setOf("garbage", "a\tb")).isEmpty())
    }

    @Test
    fun escapedItemRetiresTheNoBackupWarning() {
        fun cand(escaped: Boolean) = Candidate(
            "content://x/1", "movie.mp4", CandidateCategory.LARGE_VIDEO,
            500_000_000, 0L, BackupStatus.UNKNOWN, "大きな動画です",
            escapedVerified = escaped,
        )
        val escaped = listOf(cand(true))
        assertTrue(CandidateLogic.risky(escaped).isEmpty())
        assertEquals(escaped, CandidateLogic.safe(escaped))
        assertTrue(
            "no warning check is demanded for an item with a verified copy",
            CandidateLogic.canProceed(escaped, warningChecked = false, excludeRisky = false),
        )
        // The guard against overreach: the same item WITHOUT the
        // verified escape is exactly as risky as before.
        val plain = listOf(cand(false))
        assertEquals(plain, CandidateLogic.risky(plain))
        assertFalse(CandidateLogic.canProceed(plain, warningChecked = false, excludeRisky = false))
    }
}

/**
 * An in-memory [EscapeDest]: a name → bytes map with switches
 * for the failure modes the engine must survive honestly.
 * [create] registers the file immediately (as SAF does), writes
 * land on stream close.
 */
class FakeEscapeDest : EscapeDest {
    val files = LinkedHashMap<String, ByteArray>()
    var corruptWrites = false
    var failCreate = false
    var failDelete = false

    override fun listByName(): Map<String, DestEntry> =
        files.map { (name, data) -> name to DestEntry(name, name, data.size.toLong()) }.toMap()

    override fun create(name: String): DestEntry? {
        if (failCreate) return null
        files[name] = ByteArray(0)
        return DestEntry(name, name, 0L)
    }

    override fun openRead(entry: DestEntry): InputStream? =
        files[entry.ref]?.let { ByteArrayInputStream(it) }

    override fun openWrite(entry: DestEntry): OutputStream =
        object : ByteArrayOutputStream() {
            override fun close() {
                var data = toByteArray()
                if (corruptWrites && data.isNotEmpty()) {
                    data = data.copyOf()
                    data[0] = (data[0] + 1).toByte()
                }
                files[entry.ref] = data
                super.close()
            }
        }

    override fun delete(entry: DestEntry): Boolean {
        if (failDelete) return false
        return files.remove(entry.ref) != null
    }
}
