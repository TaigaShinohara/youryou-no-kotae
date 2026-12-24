package com.taigashinohara.youryounokotae

/** The character's state on the Now screen (concept v3, zen). */
enum class CharacterMood {
    /** Lots of luggage: candidates total 5 GB or more. */
    HEAVY,
    /** Some luggage: 1 GB to under 5 GB. */
    NORMAL,
    /** Light: under 1 GB (including nothing at all). */
    LIGHT,
}

/**
 * Character state derivation, following MacSouji's CharacterState idea:
 * the body is driven mainly by the TOTAL of what could be let go (the
 * candidate total); the device's free-space ratio is only an auxiliary
 * floor (MacSouji's rule, UX-04). Because trashed items leave the
 * candidate list, the character is guaranteed to lighten right after
 * a cleanup. Thresholds are MacSouji's:
 * >= 5 GB heavy / 1–5 GB normal / < 1 GB light.
 */
object CharacterLogic {
    const val HEAVY_BYTES = 5_000_000_000L
    const val LIGHT_BYTES = 1_000_000_000L

    /** Free-space ratio below which the device counts as squeezed
     *  (MacSouji's auxiliary rule: under 10% free). */
    const val PRESSURE_FREE_RATIO = 0.10

    fun moodFor(candidateTotalBytes: Long): CharacterMood =
        moodFor(candidateTotalBytes, null)

    /**
     * @param freeRatio the device's free-space ratio (0.0–1.0), or
     * null when unknown. Auxiliary rule ported from MacSouji (UX-04):
     * when free space is squeezed (< 10%), the character never reads
     * LIGHT on the candidate total alone — it stays at NORMAL at
     * least, so a nearly full device is never greeted as "すっきり"
     * just because the rule-based candidate list happens to be small.
     * Pressure alone never makes it HEAVY either.
     */
    fun moodFor(candidateTotalBytes: Long, freeRatio: Double?): CharacterMood {
        val base = when {
            candidateTotalBytes >= HEAVY_BYTES -> CharacterMood.HEAVY
            candidateTotalBytes >= LIGHT_BYTES -> CharacterMood.NORMAL
            else -> CharacterMood.LIGHT
        }
        return if (base == CharacterMood.LIGHT && freeRatio != null && freeRatio < PRESSURE_FREE_RATIO)
            CharacterMood.NORMAL
        else base
    }

    /** The single line shown under the character. Short, calm, and
     *  never a number, a gauge, or a warning (concept v3).
     *  [hasUndecided] is false once everything found was kept or let
     *  go; [partialAccess] when only picked photos were visible, so
     *  "nothing" is said of those and not of the whole device. */
    fun lineFor(
        mood: CharacterMood,
        hasCandidates: Boolean,
        hasUndecided: Boolean = hasCandidates,
        partialAccess: Boolean = false,
    ): String = when {
        !hasCandidates && partialAccess -> "選んだ中には、何もない"
        !hasCandidates -> "何もない。落ち着く"
        !hasUndecided -> "ぜんぶ、決め終わった"
        mood == CharacterMood.HEAVY -> "荷物が、たまっている"
        mood == CharacterMood.NORMAL -> "少し、身軽にできそう"
        else -> "すっきり、落ち着いている"
    }
}
