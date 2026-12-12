package com.taigashinohara.youryounokotae

/**
 * Duplicate content verification (v0.12, competitor gap F1 + C1 —
 * the user adopted the survey's top recommendation on 2026-12-06).
 *
 * Until v0.11 a "duplicate" here meant only same display name +
 * same size, and its reason said so honestly: 「中身は未確認」.
 * Files by Google, SD Maid SE and AVG all verify the contents;
 * this is the pure decision half of doing the same. The repository
 * hashes the group members' contents (SHA-256, streamed — see
 * MediaStoreRepository) and hands the results here as
 * uri → hash (null = could not be read). This object decides:
 *
 * - A hash subgroup of 2+ inside one name+size group is a VERIFIED
 *   set: its contents are identical, and the app may now say so.
 * - The set's ORIGINAL — the copy that stays — is its oldest
 *   member (smallest dateAddedSec; ties broken by URI so the
 *   choice is stable across scans). The original is marked
 *   [Candidate.isDupOriginal] and leaves the deletable side: no
 *   trash pick on its card, no trash action in its preview.
 * - Everything else — a differing hash, a missing hash, a set of
 *   one — stays exactly as unverified as before, wording included.
 *   Verification only ever upgrades a claim it actually proved.
 *
 * Stages do not move: duplicates are stage B whether verified or
 * not, and never omakase targets. Verified only makes the B
 * decision concrete — "the original is this one; the copies are
 * these" — it never makes it automatic.
 */
object DuplicateLogic {

    /** Reason for a copy whose contents were proven identical. */
    const val VERIFIED_REASON = "中身が同じファイルがあります（確認済み）"

    /** Reason for the original of a verified set. */
    const val ORIGINAL_REASON = "原本です（中身が同じもののうち、いちばん古いもの）"

    /** The repository's duplicate rule, as a group key: same
     *  display name AND same size. */
    fun groupKey(c: Candidate): String = "${c.name}${c.sizeBytes}"

    /** Duplicate-category candidates grouped by [groupKey]. Only
     *  groups of 2+ can ever verify; singletons pass through. */
    fun groups(items: List<Candidate>): Map<String, List<Candidate>> =
        items.filter { it.category == CandidateCategory.DUPLICATE }
            .groupBy { groupKey(it) }

    /** The original of a set of identical copies: the oldest one.
     *  Age is MediaStore's date-added; the URI tie-break keeps the
     *  choice deterministic when two copies share a timestamp. */
    fun originalOf(members: List<Candidate>): Candidate =
        members.minWith(
            compareBy<Candidate> { it.dateAddedSec }.thenBy { it.uriString }
        )

    /**
     * Applies verification results to [items]. [hashByUri] maps a
     * candidate's URI string to its content hash, or null when the
     * content could not be read. Returns a new list; non-duplicate
     * categories and unverifiable duplicates come back unchanged.
     */
    fun applyVerification(
        items: List<Candidate>, hashByUri: Map<String, String?>,
    ): List<Candidate> {
        val byGroup = groups(items)
        if (byGroup.isEmpty()) return items
        val originals = HashSet<String>()
        val verified = HashSet<String>()
        for (members in byGroup.values) {
            if (members.size < 2) continue
            // Same name+size is not yet same content: split by the
            // actual hash. Only a subgroup of 2+ proves anything.
            val byHash = members
                .filter { hashByUri[it.uriString] != null }
                .groupBy { hashByUri[it.uriString]!! }
            for (same in byHash.values) {
                if (same.size < 2) continue
                val original = originalOf(same)
                originals += original.uriString
                for (copy in same) {
                    if (copy.uriString != original.uriString) {
                        verified += copy.uriString
                    }
                }
            }
        }
        if (originals.isEmpty() && verified.isEmpty()) return items
        return items.map { c ->
            when (c.uriString) {
                in originals -> c.copy(
                    dupVerified = true, isDupOriginal = true, reason = ORIGINAL_REASON,
                )
                in verified -> c.copy(dupVerified = true, reason = VERIFIED_REASON)
                else -> c
            }
        }
    }

    /**
     * One visual group on the Duplicate category screen (Phase 1):
     * places the original and its copies together so the user can
     * compare folder, date and thumbnail side by side before deciding.
     */
    data class DuplicateGroup(
        val key: String,
        val verified: Boolean,
        val original: Candidate?,
        val copies: List<Candidate>,
        val members: List<Candidate>,
    )

    /**
     * Groups duplicate-category items by [groupKey] for display.
     * In a verified group the original always comes first and its
     * copies follow in [sort] order; groups themselves are ordered
     * by [sort] (DEFAULT puts verified groups first, then largest).
     */
    fun groupedForDisplay(
        items: List<Candidate>,
        sort: DetailSort = DetailSort.DEFAULT,
    ): List<DuplicateGroup> {
        if (items.isEmpty()) return emptyList()
        val built = items.groupBy { groupKey(it) }.map { (key, rawMembers) ->
            val original = rawMembers.firstOrNull { it.isDupOriginal }
            val others = if (original != null) {
                rawMembers.filter { it.uriString != original.uriString }
            } else {
                rawMembers
            }
            val sortedOthers = CandidateLogic.sortedFor(sort, others)
            val members = if (original != null) listOf(original) + sortedOthers else sortedOthers
            val verifiedCopies = sortedOthers.filter { it.dupVerified && !it.isDupOriginal }
            val verified = original != null && verifiedCopies.isNotEmpty()
            DuplicateGroup(
                key = key,
                verified = verified,
                original = original,
                copies = if (verified) verifiedCopies else emptyList(),
                members = members,
            )
        }
        return when (sort) {
            DetailSort.DEFAULT -> built.sortedWith(
                compareByDescending<DuplicateGroup> { it.verified }
                    .thenByDescending { g -> g.members.maxOfOrNull { it.sizeBytes } ?: 0L }
                    .thenBy { g -> g.members.firstOrNull()?.name ?: "" }
            )
            DetailSort.SIZE_DESC -> built.sortedWith(
                compareByDescending<DuplicateGroup> { g -> g.members.maxOfOrNull { it.sizeBytes } ?: 0L }
                    .thenBy { g -> g.members.firstOrNull()?.name ?: "" }
            )
            DetailSort.OLD_FIRST -> built.sortedWith(
                compareBy<DuplicateGroup> { g -> g.members.minOfOrNull { it.dateAddedSec } ?: Long.MAX_VALUE }
                    .thenBy { g -> g.members.firstOrNull()?.name ?: "" }
            )
        }
    }
}
