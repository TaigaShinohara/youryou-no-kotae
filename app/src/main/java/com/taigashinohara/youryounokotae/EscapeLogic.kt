package com.taigashinohara.youryounokotae

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * "Escape to SSD" (v0.17, the user's own proposal, adopted
 * 2026-12-08): instead of — or before — moving a candidate to the
 * trash, copy it to external storage the user picks (an SSD over
 * USB, an SD card, any SAF tree) and verify the copy. It is the
 * safety policy's own extension: the fear this app exists to calm
 * is "gone for good", and a verified copy outside the phone is
 * the root-level answer to it. The concept note lives in
 * docs/CONCEPT_v3.md; the fix record in docs/FIX_v0.17.md.
 *
 * This file is the pure half: the copy engine works against the
 * [EscapeDest] seam (streams in, streams out), so every decision
 * — verify, skip, rename, fail, cancel — is provable on the JVM.
 * The Android half (SAF / DocumentFile) is EscapeRepository.kt.
 *
 * The honesty rules, all enforced here rather than in the UI:
 * - A copy counts as escaped ONLY after its contents verify
 *   (size AND SHA-256, read back from the destination). A copy
 *   that fails verification is removed again (it is this app's
 *   own unfinished artifact, never the user's file) and reported
 *   as failed — never silently counted.
 * - An existing destination file is NEVER overwritten. Same
 *   name + provably identical contents → the item is already
 *   there (a skip, and it counts as escaped: the copy exists and
 *   is verified). Same name + anything else → the copy goes to
 *   a fresh "name (1).ext" style name.
 * - The original is only ever READ here. What happens to it
 *   afterwards (the trash, through the existing confirm flow) is
 *   not this engine's business.
 */

/** One candidate to escape: its stable URI, its display name and
 *  the size the scan measured. */
data class EscapeItem(
    val uriString: String,
    val name: String,
    val sizeBytes: Long,
)

/** One file already living in the destination, as the engine
 *  needs to see it: a stable [ref] the [EscapeDest] understands,
 *  its name, and its size as the destination reports it. */
data class DestEntry(
    val ref: String,
    val name: String,
    val sizeBytes: Long,
)

/**
 * The destination side of the escape, abstracted so the engine
 * runs on the JVM against a fake. The production implementation
 * wraps a SAF document tree (EscapeRepository.kt). Every method
 * may fail softly (null / false): the engine turns that into an
 * honest [EscapeOutcome.Failed], never into a guess.
 */
interface EscapeDest {
    /** Files currently in the destination root, by name. Null
     *  when the destination cannot even be listed (unplugged,
     *  permission lost): the whole run then fails honestly. */
    fun listByName(): Map<String, DestEntry>?

    /** Creates a new empty file named [name]. The caller has
     *  already chosen a name that does not collide. */
    fun create(name: String): DestEntry?

    fun openRead(entry: DestEntry): InputStream?
    fun openWrite(entry: DestEntry): OutputStream?

    /** Removes a file THIS app created during this run (an
     *  unfinished or unverifiable copy). Never called on a file
     *  that was already in the destination before the run. */
    fun delete(entry: DestEntry): Boolean
}

/** The outcome of escaping one item. Only [Verified] and
 *  [AlreadyThere] may ever be recorded as "escaped". */
sealed class EscapeOutcome {
    abstract val item: EscapeItem

    /** Copied now, and the copy read back identical. */
    data class Verified(
        override val item: EscapeItem,
        val destName: String,
        val hash: String,
    ) : EscapeOutcome()

    /** An identical copy was already in the destination —
     *  proven by size + hash, not assumed from the name. */
    data class AlreadyThere(
        override val item: EscapeItem,
        val destName: String,
        val hash: String,
    ) : EscapeOutcome()

    /** Not escaped. [partialLeft] is true only when an unfinished
     *  copy this run created could not be removed again (the
     *  drive vanished mid-cleanup, say) — the UI says so plainly. */
    data class Failed(
        override val item: EscapeItem,
        val reason: String,
        val partialLeft: Boolean = false,
    ) : EscapeOutcome()

    /** The user cancelled while this item was copying. Its
     *  unfinished copy was removed (or [partialLeft] says it
     *  could not be). Earlier items keep their own outcomes. */
    data class Cancelled(
        override val item: EscapeItem,
        val partialLeft: Boolean = false,
    ) : EscapeOutcome()

    /** True for the two states that may be recorded as escaped. */
    val isEscaped: Boolean get() = this is Verified || this is AlreadyThere
}

/** SHA-256 hex of everything [open] streams, plus the byte count
 *  actually read. Null when the stream cannot be opened or read:
 *  an unverifiable file is never a match. Shared shape with the
 *  repository's duplicate hashing (same digest, same 64KB
 *  streaming — a large file is never held in memory). */
object EscapeHash {
    fun of(open: () -> InputStream?): Pair<String, Long>? {
        return try {
            open()?.use { input ->
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read > 0) {
                        digest.update(buffer, 0, read)
                        total += read
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) } to total
            }
        } catch (e: Exception) {
            null
        }
    }
}

object EscapeLogic {

    /** The name a copy takes when [name] is already used in the
     *  destination by something else: "IMG.jpg" → "IMG (1).jpg",
     *  then "(2)", … A leading dot (a hidden-file style name) is
     *  part of the stem, not an extension. The first free number
     *  wins, so the sequence has no gaps the user must decode. */
    fun uniqueName(name: String, taken: Set<String>): String {
        if (name !in taken) return name
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var n = 1
        while (true) {
            val candidate = "$stem ($n)$ext"
            if (candidate !in taken) return candidate
            n++
        }
    }
}

/**
 * The copy engine. One instance per run; [escape] handles one
 * item against the run's working view of the destination
 * ([taken], which the engine keeps current as copies land, so
 * two same-named items in one run cannot collide with each
 * other either).
 *
 * [openSource] opens the ORIGINAL for reading (the activity
 * passes a ContentResolver stream). [isCancelled] is polled
 * while bytes move. [onBytes] reports this item's copied bytes
 * for the progress display; it never gates the copy.
 */
class EscapeEngine(private val dest: EscapeDest) {

    fun escape(
        item: EscapeItem,
        taken: MutableMap<String, DestEntry>,
        openSource: () -> InputStream?,
        isCancelled: () -> Boolean,
        onBytes: (Long) -> Unit = {},
    ): EscapeOutcome {
        // The source's own truth first: hash it once, streaming.
        // An unreadable original fails before the destination is
        // touched at all. The counted bytes — not the scan's
        // claim — are what verification must match.
        val source = EscapeHash.of(openSource)
            ?: return EscapeOutcome.Failed(item, "元のファイルが読めませんでした")

        // A same-named file already there: prove or rename, never
        // overwrite. Identical contents (size + hash) mean the
        // escape already happened — possibly by an earlier run —
        // and the honest answer is "already there", not a second
        // copy under a new name.
        val existing = taken[item.name]
        var targetName = item.name
        if (existing != null) {
            val existingHash = if (existing.sizeBytes == source.second) {
                EscapeHash.of { dest.openRead(existing) }
            } else {
                null
            }
            if (existingHash != null && existingHash.first == source.first &&
                existingHash.second == source.second
            ) {
                return EscapeOutcome.AlreadyThere(item, existing.name, source.first)
            }
            targetName = EscapeLogic.uniqueName(item.name, taken.keys)
        }

        val created = dest.create(targetName)
            ?: return EscapeOutcome.Failed(item, "コピー先にファイルを作れませんでした")
        // From here the file is OURS: any failure before
        // verification removes it again, so the destination never
        // keeps a copy this app cannot vouch for.
        taken[created.name] = created

        var copied = 0L
        var copyError = false
        var cancelled = false
        try {
            val input = openSource()
            val output = dest.openWrite(created)
            if (input == null || output == null) {
                copyError = true
            } else {
                input.use { inp ->
                    output.use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (isCancelled()) {
                                cancelled = true
                                break
                            }
                            val read = inp.read(buffer)
                            if (read < 0) break
                            if (read > 0) {
                                out.write(buffer, 0, read)
                                copied += read
                                onBytes(copied)
                            }
                        }
                        if (!cancelled) out.flush()
                    }
                }
            }
        } catch (e: Exception) {
            copyError = true
        }
        if (cancelled) {
            val removed = dest.delete(created)
            if (removed) taken.remove(created.name)
            return EscapeOutcome.Cancelled(item, partialLeft = !removed)
        }
        if (copyError || copied != source.second) {
            val removed = dest.delete(created)
            if (removed) taken.remove(created.name)
            return EscapeOutcome.Failed(
                item,
                if (copyError) "コピーの途中で止まりました" else "コピーした大きさが元と合いませんでした",
                partialLeft = !removed,
            )
        }

        // Verification: read the copy back and compare size +
        // hash with the source's. Only a match is "escaped" —
        // anything else is removed and reported, never recorded.
        val back = EscapeHash.of { dest.openRead(created) }
        if (back == null || back.first != source.first || back.second != source.second) {
            val removed = dest.delete(created)
            if (removed) taken.remove(created.name)
            return EscapeOutcome.Failed(
                item, "コピー後の確認で、元と一致しませんでした", partialLeft = !removed,
            )
        }
        return EscapeOutcome.Verified(item, created.name, source.first)
    }
}

/**
 * One escaped item, as the app remembers it (v0.17): which
 * candidate, under what name it sits in the destination, the
 * source size and content hash at escape time, and when. The
 * record is what lets a later scan show 「SSDにコピー済み」 and
 * lets the confirm sheet stop demanding the no-backup warning
 * for an item that provably has a copy.
 */
data class EscapeRecord(
    val uriString: String,
    val destName: String,
    val sizeBytes: Long,
    val hash: String,
    val escapedAtMs: Long,
)

object EscapeRecords {

    // Field separator: a control character that cannot appear in
    // a MediaStore URI or a display name in practice. Records are
    // stored as a SharedPreferences string set, one record per
    // entry — the same storage shape as the kept set.
    private const val SEP = ""

    fun encode(records: Collection<EscapeRecord>): Set<String> =
        records.map {
            listOf(it.uriString, it.destName, it.sizeBytes.toString(), it.hash, it.escapedAtMs.toString())
                .joinToString(SEP)
        }.toSet()

    /** Decodes the stored set; malformed entries are dropped,
     *  never guessed at. Keyed by the candidate's URI. */
    fun decode(stored: Set<String>): Map<String, EscapeRecord> {
        val out = LinkedHashMap<String, EscapeRecord>()
        for (entry in stored) {
            val parts = entry.split(SEP)
            if (parts.size != 5) continue
            val size = parts[2].toLongOrNull() ?: continue
            val at = parts[4].toLongOrNull() ?: continue
            out[parts[0]] = EscapeRecord(parts[0], parts[1], size, parts[3], at)
        }
        return out
    }

    /**
     * Marks the candidates that have a verified escape on
     * record. The record applies only while the candidate is
     * still the file that was escaped: the size must match the
     * record exactly (a replaced or edited file is a different
     * file wearing the same URI, and the honest state for it is
     * "not escaped"). The hash is not re-read here — that is
     * what the escape run itself verified; the scan does not
     * re-hash the world to re-prove it (see docs/FIX_v0.17.md).
     */
    fun applyTo(
        candidates: List<Candidate>, records: Map<String, EscapeRecord>,
    ): List<Candidate> {
        if (records.isEmpty()) return candidates
        return candidates.map { c ->
            val record = records[c.uriString]
            if (record != null && record.sizeBytes == c.sizeBytes && !c.escapedVerified) {
                c.copy(escapedVerified = true)
            } else {
                c
            }
        }
    }
}
