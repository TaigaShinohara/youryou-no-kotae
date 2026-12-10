package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The scan's progress math (v0.16). The repository reports real
 * stages and counts; this logic turns them into the stage label,
 * the counts line, and the bar's fraction. The properties that
 * matter: the fraction never goes backwards across a real scan's
 * event sequence, it reaches exactly 1.0 when the last stage
 * completes, and the counts line switches from "examined" to
 * "found" only when classification has actually produced counts.
 */
class ScanProgressLogicTest {

    @Test
    fun stageLabelsNameWhatIsBeingLookedAt() {
        assertEquals("写真を見ています", ScanProgressLogic.stageLabel(ScanStage.IMAGES))
        assertEquals("動画を見ています", ScanProgressLogic.stageLabel(ScanStage.VIDEOS))
        assertEquals("ダウンロードを見ています", ScanProgressLogic.stageLabel(ScanStage.DOWNLOADS))
        assertEquals("書類などを見ています", ScanProgressLogic.stageLabel(ScanStage.FILES))
        assertEquals("候補を仕分けています", ScanProgressLogic.stageLabel(ScanStage.CLASSIFY))
        assertEquals("重複を確かめています", ScanProgressLogic.stageLabel(ScanStage.VERIFY))
    }

    @Test
    fun stagesReflectTheScanShape() {
        // Plain media scan: no Files stage, no verify stage.
        assertEquals(
            listOf(ScanStage.IMAGES, ScanStage.VIDEOS, ScanStage.DOWNLOADS, ScanStage.CLASSIFY),
            ScanProgressLogic.stages(wide = false, hasVerify = false),
        )
        // Wide grant adds Files before classification.
        assertEquals(
            listOf(
                ScanStage.IMAGES, ScanStage.VIDEOS, ScanStage.DOWNLOADS,
                ScanStage.FILES, ScanStage.CLASSIFY,
            ),
            ScanProgressLogic.stages(wide = true, hasVerify = false),
        )
        // Duplicates add the verify stage at the end.
        assertEquals(
            listOf(
                ScanStage.IMAGES, ScanStage.VIDEOS, ScanStage.DOWNLOADS,
                ScanStage.CLASSIFY, ScanStage.VERIFY,
            ),
            ScanProgressLogic.stages(wide = false, hasVerify = true),
        )
    }

    @Test
    fun fractionIsMonotonicAcrossARealScanAndEndsAtOne() {
        // The exact event shape MediaStoreRepository emits for a
        // scan with duplicates: stage starts, row ticks, the
        // found-count event, then verify ticks.
        val events = listOf(
            ScanProgress(ScanStage.IMAGES, examinedCount = 0),
            ScanProgress(ScanStage.IMAGES, examinedCount = 3000),
            ScanProgress(ScanStage.VIDEOS, examinedCount = 3200),
            ScanProgress(ScanStage.DOWNLOADS, examinedCount = 3400),
            ScanProgress(ScanStage.DOWNLOADS, examinedCount = 66000),
            ScanProgress(ScanStage.CLASSIFY, examinedCount = 66100),
            ScanProgress(
                ScanStage.VERIFY, examinedCount = 66100,
                foundCount = 40, foundBytes = 1_000_000, verifyDone = 0, verifyTotal = 16,
            ),
            ScanProgress(
                ScanStage.VERIFY, examinedCount = 66100,
                foundCount = 40, foundBytes = 1_000_000, verifyDone = 8, verifyTotal = 16,
            ),
            ScanProgress(
                ScanStage.VERIFY, examinedCount = 66100,
                foundCount = 40, foundBytes = 1_000_000, verifyDone = 16, verifyTotal = 16,
            ),
        )
        var previous = -1.0
        for (event in events) {
            val f = ScanProgressLogic.fraction(event, wide = false)
            assertTrue("fraction must be within 0..1, was $f", f in 0.0..1.0)
            assertTrue(
                "fraction must never go backwards ($previous -> $f at ${event.stage})",
                f >= previous,
            )
            previous = f
        }
        assertEquals(1.0, previous, 0.0001)
    }

    @Test
    fun fractionEndsAtOneWithoutVerifyToo() {
        // No duplicates: the classification-completion event is the
        // last one and completes the bar.
        val done = ScanProgress(
            ScanStage.CLASSIFY, examinedCount = 100,
            foundCount = 3, foundBytes = 5_000_000,
        )
        assertEquals(1.0, ScanProgressLogic.fraction(done, wide = false), 0.0001)
        // Mid-scan it is strictly between.
        val mid = ScanProgress(ScanStage.VIDEOS, examinedCount = 50)
        val f = ScanProgressLogic.fraction(mid, wide = false)
        assertTrue(f > 0.0 && f < 1.0)
    }

    @Test
    fun countsLineSwitchesFromExaminedToFoundOnlyWhenReal() {
        // While reading: the examined count, nothing invented.
        assertEquals(
            "調べたファイル 1234件",
            ScanProgressLogic.countsLine(ScanProgress(ScanStage.DOWNLOADS, examinedCount = 1234)),
        )
        // After classification: the real found counts.
        assertEquals(
            "見つけた候補 12件・3.4 GB",
            ScanProgressLogic.countsLine(
                ScanProgress(
                    ScanStage.VERIFY, examinedCount = 5000,
                    foundCount = 12, foundBytes = 3_400_000_000L,
                )
            ),
        )
    }

    @Test
    fun animationsFollowTheOsScale() {
        // Scale 0 = the user turned animations off: still.
        assertFalse(ScanProgressLogic.animationsEnabled(0f))
        // Anything above 0: motion allowed.
        assertTrue(ScanProgressLogic.animationsEnabled(1f))
        assertTrue(ScanProgressLogic.animationsEnabled(0.5f))
    }
}
