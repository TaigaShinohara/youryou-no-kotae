package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidateLogicTest {

    private fun cand(
        name: String, size: Long, backup: BackupStatus,
        cat: CandidateCategory = CandidateCategory.LARGE_VIDEO,
    ) = Candidate("content://x/$name", name, cat, size, 0L, backup, "reason")

    // ---- list ordering (was: Today's list in v0.4; the same ordering now
    // drives every list on the Detail screen via CandidateLogic.detailOrder)

    @Test
    fun safetyTierBeatsSize() {
        val riskyBig = cand("risky.mp4", 900_000_000, BackupStatus.UNKNOWN)
        val safeSmall = cand("safe.mp4", 100_000_000, BackupStatus.CONFIRMED)
        val sorted = listOf(riskyBig, safeSmall).sortedWith(CandidateLogic.detailOrder)
        assertEquals("safe.mp4", sorted[0].name)
        assertEquals("risky.mp4", sorted[1].name)
    }

    @Test
    fun sizeDescendingInsideTier() {
        val a = cand("a.mp4", 100, BackupStatus.UNKNOWN)
        val b = cand("b.mp4", 300, BackupStatus.UNKNOWN)
        val sorted = listOf(a, b).sortedWith(CandidateLogic.detailOrder)
        assertEquals("b.mp4", sorted[0].name)
    }

    @Test
    fun screenshotIsEasierTierThanUnknownVideo() {
        val shot = cand("Screenshot_1.png", 10, BackupStatus.UNKNOWN, CandidateCategory.SCREENSHOT)
        val video = cand("v.mp4", 999_999, BackupStatus.UNKNOWN)
        val sorted = listOf(video, shot).sortedWith(CandidateLogic.detailOrder)
        assertEquals(shot.name, sorted[0].name)
    }

    @Test
    fun detailShowsAllCandidatesNoCap() {
        // v0.4's Today list capped at 10; the Detail screen shows every
        // candidate (grouping must not drop any).
        val many = (1..15).map { cand("f$it.mp4", it.toLong(), BackupStatus.UNKNOWN) }
        val grouped = CandidateLogic.byCategory(many)
        assertEquals(15, grouped.values.sumOf { it.size })
    }

    // ---- backup 3-value / manual confirm rules (unchanged from v0.4)

    @Test
    fun unknownBackupRequiresCheck() {
        assertTrue(BackupStatus.UNKNOWN.requiresCheck)
        assertTrue(BackupStatus.NONE.requiresCheck)
        assertFalse(BackupStatus.CONFIRMED.requiresCheck)
    }

    @Test
    fun canProceedRules() {
        val risky = listOf(cand("r.mp4", 1, BackupStatus.UNKNOWN))
        val safe = listOf(cand("s.mp4", 1, BackupStatus.CONFIRMED))
        assertFalse(CandidateLogic.canProceed(risky, warningChecked = false, excludeRisky = false))
        assertTrue(CandidateLogic.canProceed(risky, warningChecked = true, excludeRisky = false))
        assertTrue(CandidateLogic.canProceed(safe, warningChecked = false, excludeRisky = false))
        assertFalse(CandidateLogic.canProceed(emptyList(), warningChecked = true, excludeRisky = false))
        // Excluding the risky part leaves nothing to proceed with here.
        assertFalse(CandidateLogic.canProceed(risky, warningChecked = false, excludeRisky = true))
        val mixed = risky + safe
        assertTrue(CandidateLogic.canProceed(mixed, warningChecked = false, excludeRisky = true))
    }

    @Test
    fun formatSizeUnits() {
        assertEquals("1.5 GB", CandidateLogic.formatSize(1_500_000_000))
        assertEquals("200 MB", CandidateLogic.formatSize(200_000_000))
        assertEquals("1 KB", CandidateLogic.formatSize(1_000))
        assertEquals("0 KB", CandidateLogic.formatSize(0))
        assertEquals("1 KB 未満", CandidateLogic.formatSize(512))
        assertFalse(CandidateLogic.formatSize(0).contains(" B"))
        assertFalse(CandidateLogic.formatSize(512).contains(" B"))
    }

    // ---- v0.11: video length for the large preview

    @Test
    fun formatDurationForPreview() {
        // Unknown length renders as nothing (the preview omits it).
        assertEquals("", CandidateLogic.formatDuration(0L))
        assertEquals("", CandidateLogic.formatDuration(-1L))
        assertEquals("0:59", CandidateLogic.formatDuration(59_000L))
        assertEquals("3:24", CandidateLogic.formatDuration(204_000L))
        assertEquals("10:00", CandidateLogic.formatDuration(600_000L))
        assertEquals("1:01:01", CandidateLogic.formatDuration(3_661_000L))
    }

    @Test
    fun byCategoryGroups() {
        val items = listOf(
            cand("a.png", 1, BackupStatus.UNKNOWN, CandidateCategory.SCREENSHOT),
            cand("b.png", 2, BackupStatus.UNKNOWN, CandidateCategory.SCREENSHOT),
            cand("c.mp4", 3, BackupStatus.UNKNOWN, CandidateCategory.LARGE_VIDEO),
        )
        val grouped = CandidateLogic.byCategory(items)
        assertEquals(2, grouped[CandidateCategory.SCREENSHOT]?.size)
        assertEquals(1, grouped[CandidateCategory.LARGE_VIDEO]?.size)
    }

    // ---- concept v3 stages (A / B; C never becomes a candidate)

    @Test
    fun stageAForInstallerAndScreenshotButNotOldDownload() {
        assertEquals(Tier.A, cand("app.apk", 1, BackupStatus.UNKNOWN, CandidateCategory.INSTALLER).tier)
        assertEquals(Tier.A, cand("s.png", 1, BackupStatus.UNKNOWN, CandidateCategory.SCREENSHOT).tier)
        // Age alone does not tell a contract from a leftover (G3).
        assertEquals(Tier.B, cand("old.zip", 1, BackupStatus.UNKNOWN, CandidateCategory.OLD_DOWNLOAD).tier)
    }

    @Test
    fun stageBForPhotosVideosAndDuplicates() {
        assertEquals(Tier.B, cand("p.jpg", 1, BackupStatus.CONFIRMED, CandidateCategory.LARGE_PHOTO).tier)
        assertEquals(Tier.B, cand("v.mp4", 1, BackupStatus.CONFIRMED, CandidateCategory.LARGE_VIDEO).tier)
        assertEquals(Tier.B, cand("d.jpg", 1, BackupStatus.CONFIRMED, CandidateCategory.DUPLICATE).tier)
        assertEquals(Tier.B, cand("p2.jpg", 1, BackupStatus.UNKNOWN, CandidateCategory.LARGE_PHOTO).tier)
    }

    @Test
    fun leftoverIsStageBAndNeverOmakase() {
        // v0.20 (gap M1): a leftover is a guess about someone
        // else's filing — one by one on Detail, never swept by
        // omakase, whatever its backup state claims.
        val left = cand("cache.dat", 1, BackupStatus.CONFIRMED, CandidateCategory.LEFTOVER)
        assertEquals(Tier.B, left.tier)
        assertFalse(left.isOmakaseSafe)
        assertTrue(CandidateLogic.omakaseTargets(listOf(left), emptySet()).isEmpty())
    }

    @Test
    fun backupNoneForcesStageBWhateverTheKind() {
        // The hard override: positively no backup means one-by-one,
        // even for kinds that are normally stage A.
        assertEquals(Tier.B, cand("s.png", 1, BackupStatus.NONE, CandidateCategory.SCREENSHOT).tier)
        assertEquals(Tier.B, cand("app.apk", 1, BackupStatus.NONE, CandidateCategory.INSTALLER).tier)
    }

    // ---- omakase safe selection

    @Test
    fun omakaseSelectsOnlySafeAItems() {
        val installer = cand("app.apk", 50, BackupStatus.UNKNOWN, CandidateCategory.INSTALLER)
        val shot = cand("s.png", 10, BackupStatus.UNKNOWN, CandidateCategory.SCREENSHOT)
        val oldDl = cand("old.zip", 30, BackupStatus.UNKNOWN, CandidateCategory.OLD_DOWNLOAD)
        val photoConfirmed = cand("p.jpg", 999, BackupStatus.CONFIRMED, CandidateCategory.LARGE_PHOTO)
        val videoUnknown = cand("v.mp4", 888, BackupStatus.UNKNOWN, CandidateCategory.LARGE_VIDEO)
        val dup = cand("d.jpg", 777, BackupStatus.UNKNOWN, CandidateCategory.DUPLICATE)
        val targets = CandidateLogic.omakaseTargets(
            listOf(photoConfirmed, videoUnknown, dup, shot, installer, oldDl), emptySet(),
        )
        assertEquals(listOf("app.apk", "s.png"), targets.map { it.name })
    }

    @Test
    fun omakaseNeverIncludesStageBEvenWhenBackupConfirmed() {
        val photo = cand("p.jpg", 100, BackupStatus.CONFIRMED, CandidateCategory.LARGE_PHOTO)
        assertTrue(CandidateLogic.omakaseTargets(listOf(photo), emptySet()).isEmpty())
        assertFalse(photo.isOmakaseSafe)
    }

    @Test
    fun omakaseExcludesKeptItems() {
        val installer = cand("app.apk", 50, BackupStatus.UNKNOWN, CandidateCategory.INSTALLER)
        val targets = CandidateLogic.omakaseTargets(listOf(installer), setOf("content://x/app.apk"))
        assertTrue(targets.isEmpty())
    }

    @Test
    fun omakaseExcludesBackupNoneItems() {
        val shotNone = cand("s.png", 10, BackupStatus.NONE, CandidateCategory.SCREENSHOT)
        assertFalse(shotNone.isOmakaseSafe)
        assertTrue(CandidateLogic.omakaseTargets(listOf(shotNone), emptySet()).isEmpty())
    }

    // ---- UX-01: the cumulative "moved to trash by this app" counter.
    // Manual and omakase moves both accumulate through this one writer
    // (MainActivity.addTrashedByApp), so the Freed number moves on
    // either path and never claims to be actually-freed space.

    @Test
    fun trashedTotalAccumulatesAcrossMoves() {
        var total = 0L
        total = CandidateLogic.newTrashedTotal(total, 50_000_000) // manual move
        assertEquals(50_000_000L, total)
        total = CandidateLogic.newTrashedTotal(total, 120_000_000) // omakase move
        assertEquals(170_000_000L, total)
    }

    @Test
    fun trashedTotalNeverShrinks() {
        assertEquals(100L, CandidateLogic.newTrashedTotal(100L, 0L))
        assertEquals(100L, CandidateLogic.newTrashedTotal(100L, -5L))
    }

    // ---- UX-05 / UX-12: kept items leave the undecided lists and the
    // omakase wording, and stay visible as decided.

    @Test
    fun keptItemsLeaveCategoryCounts() {
        val shot = cand("s.png", 10, BackupStatus.UNKNOWN, CandidateCategory.SCREENSHOT)
        val video = cand("v.mp4", 20, BackupStatus.UNKNOWN)
        val all = listOf(shot, video)
        val kept = setOf("content://x/s.png")
        val activeGrouped = CandidateLogic.byCategory(CandidateLogic.activeItems(all, kept))
        // The kept screenshot no longer inflates its category count.
        assertEquals(null, activeGrouped[CandidateCategory.SCREENSHOT])
        assertEquals(1, activeGrouped[CandidateCategory.LARGE_VIDEO]?.size)
        // …and it is exactly what the kept list shows.
        assertEquals(listOf("s.png"), CandidateLogic.keptItems(all, kept).map { it.name })
        assertEquals(listOf("v.mp4"), CandidateLogic.activeItems(all, kept).map { it.name })
    }

    @Test
    fun keptCardChipSaysKeptNotOmakaseTarget() {
        val installer = cand("app.apk", 50, BackupStatus.UNKNOWN, CandidateCategory.INSTALLER)
        assertEquals("おまかせできる", CandidateLogic.tierChipText(installer, isKept = false))
        assertEquals("残した", CandidateLogic.tierChipText(installer, isKept = true))
        val video = cand("v.mp4", 20, BackupStatus.UNKNOWN)
        assertEquals("1件ずつ確かめる", CandidateLogic.tierChipText(video, isKept = false))
        assertEquals("残した", CandidateLogic.tierChipText(video, isKept = true))
    }

    // ---- UX-08: the no-omakase line says why

    @Test
    fun omakaseEmptyLineSplitsByReason() {
        val shot = cand("s.png", 10, BackupStatus.UNKNOWN, CandidateCategory.SCREENSHOT)
        // Everything left is kept.
        assertEquals(
            "残したものだけが、残っているよ",
            CandidateLogic.omakaseEmptyLine(listOf(shot), setOf("content://x/s.png")),
        )
        // Only media is left undecided: photos/videos/duplicates.
        val photo = cand("p.jpg", 10, BackupStatus.CONFIRMED, CandidateCategory.LARGE_PHOTO)
        val dup = cand("d.jpg", 10, BackupStatus.UNKNOWN, CandidateCategory.DUPLICATE)
        assertEquals(
            "写真と動画は、ここでは動かさないよ",
            CandidateLogic.omakaseEmptyLine(listOf(photo, dup), emptySet()),
        )
        // A stage-A kind forced to B by a positively missing backup.
        val shotNone = cand("s2.png", 10, BackupStatus.NONE, CandidateCategory.SCREENSHOT)
        assertEquals(
            "おまかせで空けられるものは、今はないよ",
            CandidateLogic.omakaseEmptyLine(listOf(shotNone), emptySet()),
        )
    }

    // ---- UX-06: the visible-range line names only covered ranges

    @Test
    fun scopeTextNamesOnlyCoveredRanges() {
        assertEquals(
            "見えている範囲：まだ許可がありません",
            ScopeLogic.textFor(canSeeImages = false, canSeeVideos = false, canSeeDownloads = false),
        )
        // Media permissions only (API 33+): downloads are NOT claimed.
        assertEquals(
            "見えている範囲：写真・動画",
            ScopeLogic.textFor(canSeeImages = true, canSeeVideos = true, canSeeDownloads = false),
        )
        assertEquals(
            "見えている範囲：写真",
            ScopeLogic.textFor(canSeeImages = true, canSeeVideos = false, canSeeDownloads = false),
        )
        assertEquals(
            "見えている範囲：動画",
            ScopeLogic.textFor(canSeeImages = false, canSeeVideos = true, canSeeDownloads = false),
        )
        // Legacy storage permission covers downloads too.
        assertEquals(
            "見えている範囲：写真・動画・ダウンロード",
            ScopeLogic.textFor(canSeeImages = true, canSeeVideos = true, canSeeDownloads = true),
        )
    }

    // ---- v0.7: the omakase content list carries EVERY target

    @Test
    fun omakaseRowsCarryEveryTargetWithThumbnailData() {
        // A 423-scale list, like the user's device: the row data the
        // thumbnail list renders must cover all of them, 1:1 and in
        // order — the OS dialog cannot be checked, so this list is
        // the only place the user can verify the actual items.
        val targets = (1..423).map { i ->
            Candidate(
                uriString = "content://media/external/images/media/$i",
                name = "Screenshot_$i.png",
                category = CandidateCategory.SCREENSHOT,
                sizeBytes = i * 1_000L,
                dateAddedSec = 0L,
                backup = BackupStatus.UNKNOWN,
                reason = "スクリーンショットです",
            )
        }
        val rows = CandidateLogic.omakaseRows(targets)
        assertEquals(targets.size, rows.size)
        for (i in targets.indices) {
            assertEquals(targets[i].uriString, rows[i].uriString)
            assertEquals(targets[i].name, rows[i].name)
            assertEquals(targets[i].sizeBytes, rows[i].sizeBytes)
            assertEquals(targets[i].category, rows[i].category)
        }
    }

    @Test
    fun omakaseRowsOfEmptyIsEmpty() {
        assertEquals(0, CandidateLogic.omakaseRows(emptyList()).size)
    }

    // ---- v0.12 (gap U1): list ordering — the default is unchanged,
    // the alternatives change only the order

    private fun dated(name: String, size: Long, dateAdded: Long, backup: BackupStatus) =
        Candidate("content://x/$name", name, CandidateCategory.LARGE_VIDEO, size, dateAdded, backup, "reason")

    @Test
    fun sortDefaultKeepsSafetyFirstOrder() {
        // The default order is the long-standing one: a small
        // backup-confirmed item still beats a big unknown one.
        val bigRisky = dated("big.mp4", 900, 100, BackupStatus.UNKNOWN)
        val smallSafe = dated("small.mp4", 100, 300, BackupStatus.CONFIRMED)
        val sorted = CandidateLogic.sortedFor(DetailSort.DEFAULT, listOf(bigRisky, smallSafe))
        assertEquals(listOf("small.mp4", "big.mp4"), sorted.map { it.name })
        assertEquals(
            listOf(bigRisky, smallSafe).sortedWith(CandidateLogic.detailOrder),
            sorted,
        )
    }

    @Test
    fun sortBySizeDescendingIgnoresSafetyTier() {
        val bigRisky = dated("big.mp4", 900, 100, BackupStatus.UNKNOWN)
        val smallSafe = dated("small.mp4", 100, 300, BackupStatus.CONFIRMED)
        val sorted = CandidateLogic.sortedFor(DetailSort.SIZE_DESC, listOf(smallSafe, bigRisky))
        assertEquals(listOf("big.mp4", "small.mp4"), sorted.map { it.name })
    }

    @Test
    fun sortByOldestFirst() {
        val newest = dated("new.mp4", 100, 300, BackupStatus.UNKNOWN)
        val oldest = dated("old.mp4", 900, 100, BackupStatus.UNKNOWN)
        val middle = dated("mid.mp4", 500, 200, BackupStatus.UNKNOWN)
        val sorted = CandidateLogic.sortedFor(DetailSort.OLD_FIRST, listOf(newest, oldest, middle))
        assertEquals(listOf("old.mp4", "mid.mp4", "new.mp4"), sorted.map { it.name })
    }

    @Test
    fun byCategoryAppliesSortInsideEachCategory() {
        // Size and age pull in opposite directions here, so the two
        // orders are observably different.
        val items = listOf(
            dated("new.mp4", 900, 300, BackupStatus.UNKNOWN),
            dated("old.mp4", 100, 100, BackupStatus.UNKNOWN),
        )
        val grouped = CandidateLogic.byCategory(items, DetailSort.OLD_FIRST)
        assertEquals(
            listOf("old.mp4", "new.mp4"),
            grouped[CandidateCategory.LARGE_VIDEO]?.map { it.name },
        )
        // …while the default overload keeps the default (size-led) order.
        val groupedDefault = CandidateLogic.byCategory(items)
        assertEquals(
            listOf("new.mp4", "old.mp4"),
            groupedDefault[CandidateCategory.LARGE_VIDEO]?.map { it.name },
        )
    }

    // ---- v0.12 (gap C1): the original's chip

    @Test
    fun stageChipTextForOriginal() {
        val original = cand("d.jpg", 1, BackupStatus.UNKNOWN, CandidateCategory.DUPLICATE)
            .copy(isDupOriginal = true, dupVerified = true)
        assertEquals("原本", CandidateLogic.stageChipText(original, isKept = false))
        // A kept original reads as kept, like everything else (UX-12).
        assertEquals("残した", CandidateLogic.stageChipText(original, isKept = true))
        // Non-originals read their stage label, unchanged.
        val plain = cand("d2.jpg", 1, BackupStatus.UNKNOWN, CandidateCategory.DUPLICATE)
        assertEquals("1件ずつ確かめる", CandidateLogic.stageChipText(plain, isKept = false))
    }

    // ---- v0.14 (meaningful audit L6): the status chip's SPOKEN name.
    // The visible text is unchanged; the accessible name stops
    // calling the original's role a third stage.

    @Test
    fun statusChipDescriptionNamesRolesNotStages() {
        val original = cand("d.jpg", 1, BackupStatus.UNKNOWN, CandidateCategory.DUPLICATE)
            .copy(isDupOriginal = true, dupVerified = true)
        assertEquals("役割：原本（残す側）", CandidateLogic.statusChipDescription(original, isKept = false))
        assertEquals("状態：残した", CandidateLogic.statusChipDescription(original, isKept = true))
        val plain = cand("v.mp4", 1, BackupStatus.UNKNOWN)
        assertEquals("段階：1件ずつ確かめる", CandidateLogic.statusChipDescription(plain, isKept = false))
        val installer = cand("app.apk", 1, BackupStatus.UNKNOWN, CandidateCategory.INSTALLER)
        assertEquals("段階：おまかせできる", CandidateLogic.statusChipDescription(installer, isKept = false))
    }

    // ---- v0.14 (meaningful audit L3): verified duplicates stop
    // wearing the unverified era's name — per item, and per
    // category only when the WHOLE set is verified.

    @Test
    fun kindChipLabelUpgradesOnlyVerifiedDuplicates() {
        val verified = cand("d.jpg", 1, BackupStatus.UNKNOWN, CandidateCategory.DUPLICATE)
            .copy(dupVerified = true)
        assertEquals("重複（確認済み）", CandidateLogic.kindChipLabel(verified))
        val unverified = cand("d2.jpg", 1, BackupStatus.UNKNOWN, CandidateCategory.DUPLICATE)
        assertEquals("重複の可能性", CandidateLogic.kindChipLabel(unverified))
        // Other kinds never change their name.
        val shot = cand("s.png", 1, BackupStatus.UNKNOWN, CandidateCategory.SCREENSHOT)
        assertEquals("スクショ", CandidateLogic.kindChipLabel(shot))
    }

    @Test
    fun categoryLabelUpgradesOnlyWhenEveryDuplicateIsVerified() {
        val v1 = cand("a.jpg", 1, BackupStatus.UNKNOWN, CandidateCategory.DUPLICATE)
            .copy(dupVerified = true)
        val v2 = cand("b.jpg", 1, BackupStatus.UNKNOWN, CandidateCategory.DUPLICATE)
            .copy(dupVerified = true, isDupOriginal = true)
        val unverified = cand("c.jpg", 1, BackupStatus.UNKNOWN, CandidateCategory.DUPLICATE)
        assertEquals(
            "重複（確認済み）",
            CandidateLogic.categoryLabel(CandidateCategory.DUPLICATE, listOf(v1, v2)),
        )
        // A mixed set keeps the honest unverified name.
        assertEquals(
            "重複の可能性",
            CandidateLogic.categoryLabel(CandidateCategory.DUPLICATE, listOf(v1, unverified)),
        )
        // An empty set and other categories keep their plain label.
        assertEquals(
            "重複の可能性",
            CandidateLogic.categoryLabel(CandidateCategory.DUPLICATE, emptyList()),
        )
        assertEquals(
            "スクショ",
            CandidateLogic.categoryLabel(CandidateCategory.SCREENSHOT, listOf(v1)),
        )
    }

    // ---- v0.14 (meaningful audit L2): the backup chip exists only
    // where backup is a real judgement input. Kinds with no backup
    // concept and nothing known show no chip at all; a positively
    // known state is always shown (it drives the stage override).

    @Test
    fun backupChipOnlyWhereBackupMeansSomething() {
        // Media kinds: backup is the B-stage judgement core — shown
        // in every state, UNKNOWN included.
        assertTrue(CandidateLogic.showsBackupChip(cand("v.mp4", 1, BackupStatus.UNKNOWN)))
        assertTrue(CandidateLogic.showsBackupChip(cand("p.jpg", 1, BackupStatus.CONFIRMED, CandidateCategory.LARGE_PHOTO)))
        // No-concept kinds with UNKNOWN: no chip (non-information).
        assertFalse(CandidateLogic.showsBackupChip(cand("s.png", 1, BackupStatus.UNKNOWN, CandidateCategory.SCREENSHOT)))
        assertFalse(CandidateLogic.showsBackupChip(cand("app.apk", 1, BackupStatus.UNKNOWN, CandidateCategory.INSTALLER)))
        assertFalse(CandidateLogic.showsBackupChip(cand("doc.pdf", 1, BackupStatus.UNKNOWN, CandidateCategory.DOCUMENT)))
        // A positively known state is shown even for no-concept
        // kinds — NONE is what forces stage B there.
        assertTrue(CandidateLogic.showsBackupChip(cand("s.png", 1, BackupStatus.NONE, CandidateCategory.SCREENSHOT)))
        assertTrue(CandidateLogic.showsBackupChip(cand("app.apk", 1, BackupStatus.CONFIRMED, CandidateCategory.INSTALLER)))
    }
}
