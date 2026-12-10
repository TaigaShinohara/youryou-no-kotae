package com.taigashinohara.youryounokotae

/**
 * The scan's progress, as reported by the repository while it
 * works (v0.16). Until v0.15 the scan hid behind one indeterminate
 * spinner and one static line; the user asked for a wait that
 * feels alive. The repository now reports what it is actually
 * doing — which collection it is reading, how many files it has
 * examined, what it has found, and (for the duplicate hash pass)
 * how far the verification has come — and the scanning screen
 * shows exactly that, nothing invented.
 *
 * Every number here is real: [examinedCount] counts rows actually
 * read, [foundCount] / [foundBytes] are the classified candidates
 * once classification has run, and the verify counters are the
 * hash pass's own progress. The screen never animates a number
 * the scan has not produced.
 */
enum class ScanStage {
    IMAGES,
    VIDEOS,
    DOWNLOADS,
    /** The wide scan's Files collection (only under the grant). */
    FILES,
    /** Classification of everything read into candidates. */
    CLASSIFY,
    /** The duplicate content-hash pass (only when duplicates exist). */
    VERIFY,
}

data class ScanProgress(
    val stage: ScanStage,
    /** Raw rows read so far, across all collections. */
    val examinedCount: Int = 0,
    /** Candidates found; null until classification has run. */
    val foundCount: Int? = null,
    val foundBytes: Long = 0L,
    /** Duplicate verification progress (VERIFY stage only). */
    val verifyDone: Int = 0,
    val verifyTotal: Int = 0,
)

object ScanProgressLogic {

    /** What the scan is looking at right now, in the user's words. */
    fun stageLabel(stage: ScanStage): String = when (stage) {
        ScanStage.IMAGES -> "写真を見ています"
        ScanStage.VIDEOS -> "動画を見ています"
        ScanStage.DOWNLOADS -> "ダウンロードを見ています"
        ScanStage.FILES -> "書類などを見ています"
        ScanStage.CLASSIFY -> "候補を仕分けています"
        ScanStage.VERIFY -> "重複を確かめています"
    }

    /** The stages a scan with these properties passes through, in
     *  order. FILES exists only under the wide grant; VERIFY only
     *  when a duplicate group was found. */
    fun stages(wide: Boolean, hasVerify: Boolean): List<ScanStage> {
        val out = mutableListOf(ScanStage.IMAGES, ScanStage.VIDEOS, ScanStage.DOWNLOADS)
        if (wide) out += ScanStage.FILES
        out += ScanStage.CLASSIFY
        if (hasVerify) out += ScanStage.VERIFY
        return out
    }

    /**
     * Overall progress, 0.0–1.0. Each stage owns an equal share;
     * a stage's share fills when the stage completes — for VERIFY
     * it fills with the hash pass itself, and the classification
     * event that carries the found counts completes CLASSIFY.
     * Events arrive at stage starts (share not yet filled) and at
     * those two completions, so the value is monotonic across a
     * real scan's event sequence.
     */
    fun fraction(progress: ScanProgress, wide: Boolean): Double {
        val stages = stages(wide, hasVerify = progress.verifyTotal > 0)
        val index = stages.indexOf(progress.stage).coerceAtLeast(0)
        val inner = when {
            progress.stage == ScanStage.VERIFY && progress.verifyTotal > 0 ->
                progress.verifyDone.toDouble() / progress.verifyTotal
            progress.stage == ScanStage.CLASSIFY && progress.foundCount != null -> 1.0
            else -> 0.0
        }
        return ((index + inner) / stages.size).coerceIn(0.0, 1.0)
    }

    /**
     * The one counts line under the stage label. While the scan is
     * still reading, it reports the examined count — the number
     * that visibly grows on a big device. Once classification has
     * run, it reports what was found instead: the real candidate
     * count and size.
     */
    fun countsLine(progress: ScanProgress): String =
        if (progress.foundCount != null) {
            "見つけた候補 ${progress.foundCount}件・${CandidateLogic.formatSize(progress.foundBytes)}"
        } else {
            "調べたファイル ${progress.examinedCount}件"
        }

    /**
     * Whether the scanning screen may move. The OS animator
     * duration scale is 0 when the user has turned animations off
     * (or a reduce-motion setting has): the light and the character
     * then hold still and the bar steps without a tween — the
     * information (stage, counts, fraction) is identical, only the
     * motion is gone (pleasant-motion principle 7: shrink the
     * motion, never the signal).
     */
    fun animationsEnabled(animatorDurationScale: Float): Boolean =
        animatorDurationScale > 0f
}
