package com.taigashinohara.youryounokotae

import java.time.Instant
import java.time.ZoneId
import java.util.EnumMap

/** Backup state, three values (user decision 2026-12-01). Never fake a
 *  "none" we cannot verify: anything not positively confirmed is UNKNOWN. */
enum class BackupStatus(val label: String) {
    CONFIRMED("バックアップあり"),
    NONE("バックアップなし"),
    UNKNOWN("バックアップ不明");

    /** UNKNOWN is treated on the safe side (same as NONE) in the confirm sheet. */
    val requiresCheck: Boolean get() = this != CONFIRMED
}

enum class CandidateCategory(val label: String, val hasBackupConcept: Boolean) {
    INSTALLER("インストーラ", false),
    SCREENSHOT("スクショ", false),
    OLD_DOWNLOAD("古いダウンロード", false),
    SCREEN_RECORDING("画面録画", true),
    MESSENGER_MEDIA("SNS・トーク保存", true),
    LARGE_VIDEO("大容量動画", true),
    LARGE_PHOTO("大きな写真", true),
    DUPLICATE("重複の可能性", true),
    // The wide scan's kinds (v0.13): non-media files that only
    // become visible with the opt-in all-files access. None of
    // them is in the stage-A list in [Candidate.tier], so all
    // three are stage B — unknown files are decided one by one,
    // never by omakase (concept v3's B includes 大きな古いファイル).
    DOCUMENT("書類", false),
    ARCHIVE("圧縮ファイル", false),
    OTHER_FILE("その他のファイル", false),
    // Leftover-folder contents (v0.20, Mix Cleaner gap M1): files
    // inside a top-level folder named like a package whose app is
    // no longer installed (LeftoverLogic). Wide-scan only, and —
    // like every wide kind — not in the stage-A list in
    // [Candidate.tier], so stage B: a guess about someone else's
    // filing is decided one by one, never by omakase.
    LEFTOVER("残りフォルダ", false),
}

/**
 * Safety stage (concept v3, MacSouji-style A/B/C).
 * A = fine in principle, may be an omakase target.
 * B = decide one by one on the Detail screen only.
 * C = never touch: system areas and ranges outside the granted
 * permissions. C never materializes as a [Candidate] at all — the
 * repository only ever sees the permitted, visible range, and that
 * boundary IS the C implementation (concept v3, principle 5: the
 * blacklist is fixed in code and cannot be lifted by settings).
 */
enum class Tier(val chipLabel: String) {
    A("A・おまかせ対象"),
    B("B・1件ずつ確認"),
}

data class Candidate(
    val uriString: String,
    val name: String,
    val category: CandidateCategory,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val backup: BackupStatus,
    val reason: String,
    /** Video length in milliseconds (v0.11), shown with the large
     *  preview — playback itself stays with the OS apps. 0 for
     *  non-videos and whenever MediaStore did not report one. */
    val durationMs: Long = 0L,
    /** Content verified identical to another copy by hash (v0.12,
     *  competitor gap F1). Only ever set by DuplicateLogic after a
     *  real hash comparison; unverifiable items stay false and keep
     *  the honest 「中身は未確認」 wording. */
    val dupVerified: Boolean = false,
    /** This item is the "original" of a verified duplicate set
     *  (v0.12, gap C1): the copy that stays. An original is never a
     *  trash target — its card offers no trash pick and its preview
     *  no trash action. */
    val isDupOriginal: Boolean = false,
    /** A verified copy of this item sits in the escape
     *  destination the user picked (v0.17, 「SSDにコピーして残す」). Set
     *  only from the app's own escape records (EscapeRecords),
     *  whose verification — size + SHA-256 read back from the
     *  destination — happened at escape time; never inferred from
     *  a name or a hope. It does not move the item's stage and
     *  never makes it an omakase target; it retires the confirm
     *  sheet's no-backup warning for this item, whose premise
     *  (no copy anywhere) is no longer true. */
    val escapedVerified: Boolean = false,
    /** Relative folder path reported by MediaStore (Phase 1),
     *  e.g. "Pictures/Screenshots/". Empty when unavailable. */
    val relativePath: String = "",
    /** Expiration timestamp in epoch seconds for trashed items
     *  (MediaStore.MediaColumns.DATE_EXPIRES). 0 when unknown or
     *  not in the trash. */
    val dateExpiresSec: Long = 0L,
    /** Screenshot added within the recent grace window (14 days):
     *  demoted to stage B so newly captured screenshots (tickets,
     *  receipts, temporary notes) are never swept by omakase. */
    val isRecentScreenshot: Boolean = false,
) {
    /**
     * Ordering tier inside a list (kept from concept v2): safer / easier
     * to decide first, size descending inside a tier, so the riskiest
     * item is never structurally pushed to the top just for being big.
     * 0 = backup confirmed; 1 = easy-to-decide kinds (screenshot /
     * duplicate); 2 = everything else (backup unknown or none).
     */
    val safetyTier: Int
        get() = when {
            backup == BackupStatus.CONFIRMED -> 0
            category == CandidateCategory.SCREENSHOT ||
                category == CandidateCategory.DUPLICATE -> 1
            else -> 2
        }

    /**
     * Concept-v3 stage. A covers the kinds that are fine in principle:
     * installers, screenshots and old downloads — kinds with no backup
     * concept. Everything else is B: photos and videos (whatever their
     * backup state), duplicates whose contents are unverified, and —
     * as a hard override — anything positively known to have NO backup,
     * whatever its kind.
     */
    val tier: Tier
        get() = when {
            backup == BackupStatus.NONE -> Tier.B
            isRecentScreenshot -> Tier.B
            category == CandidateCategory.INSTALLER ||
                category == CandidateCategory.SCREENSHOT ||
                category == CandidateCategory.OLD_DOWNLOAD -> Tier.A
            else -> Tier.B
        }

    /**
     * May omakase move this item without a per-item decision?
     * Definition (concept v3): stage A AND the backup condition holds.
     * Kinds with no backup concept (installers etc.) satisfy the
     * condition by being stage A. Media kinds are stage B by
     * definition, so photos/videos are never omakase targets — the
     * backup clause below is a second, defensive gate in case a kind
     * ever changes stage.
     */
    val isOmakaseSafe: Boolean
        get() = tier == Tier.A &&
            (!category.hasBackupConcept || backup == BackupStatus.CONFIRMED)
}

/**
 * How a Detail category list is ordered (v0.12, competitor gap U1:
 * sorting is basic equipment in every competitor; this app had a
 * fixed order only). DEFAULT is the long-standing order — safety
 * tier first, then size — and the alternatives change only the
 * order, never what is shown or how much of it.
 */
enum class DetailSort(val label: String) {
    DEFAULT("標準の順"),
    SIZE_DESC("大きい順"),
    OLD_FIRST("古い順"),
}

object CandidateLogic {

    /** List ordering: safety tier first, then size descending, then name.
     *  Used for every candidate list on the Detail screen. */
    val detailOrder: Comparator<Candidate> =
        compareBy<Candidate> { it.safetyTier }
            .thenByDescending { it.sizeBytes }
            .thenBy { it.name }

    fun byCategory(all: List<Candidate>): Map<CandidateCategory, List<Candidate>> =
        all.groupBy { it.category }
            .mapValues { (_, v) -> v.sortedWith(detailOrder) }

    /** [items] in the order [sort] asks for. DEFAULT is exactly
     *  [detailOrder]; the others are single-key orders with the
     *  name as a stable tie-break. */
    fun sortedFor(sort: DetailSort, items: List<Candidate>): List<Candidate> = when (sort) {
        DetailSort.DEFAULT -> items.sortedWith(detailOrder)
        DetailSort.SIZE_DESC -> items.sortedWith(
            compareByDescending<Candidate> { it.sizeBytes }.thenBy { it.name }
        )
        DetailSort.OLD_FIRST -> items.sortedWith(
            compareBy<Candidate> { it.dateAddedSec }.thenBy { it.name }
        )
    }

    /** [byCategory] with a caller-chosen order inside each category.
     *  The category set and the category rows' own order never
     *  change — sorting lives inside a category's list, where the
     *  picking happens (v0.12; recorded in docs/FIX_v0.12.md). */
    fun byCategory(
        all: List<Candidate>, sort: DetailSort,
    ): Map<CandidateCategory, List<Candidate>> =
        all.groupBy { it.category }
            .mapValues { (_, v) -> sortedFor(sort, v) }

    /**
     * The omakase target set: individually identified items (stable
     * URIs — never a pattern sweep) that are omakase-safe and not
     * marked "keep". B-stage items are never included, whatever their
     * backup state. Sorted biggest first for the confirm sheet total.
     */
    fun omakaseTargets(all: List<Candidate>, keptUris: Set<String>): List<Candidate> =
        all.filter { it.uriString !in keptUris && it.isOmakaseSafe }
            .sortedWith(compareByDescending<Candidate> { it.sizeBytes }.thenBy { it.name })

    /** True when at least one active item is omakase-safe, without
     *  allocating or sorting the full target list. */
    fun hasOmakaseTargets(all: List<Candidate>, keptUris: Set<String>): Boolean {
        for (c in all) {
            if (c.uriString !in keptUris && c.isOmakaseSafe) return true
        }
        return false
    }

    /** Total bytes of all omakase-safe active items without sorting. */
    fun omakaseTotalBytes(all: List<Candidate>, keptUris: Set<String>): Long {
        var sum = 0L
        for (c in all) {
            if (c.uriString !in keptUris && c.isOmakaseSafe) sum += c.sizeBytes
        }
        return sum
    }

    /** Groups active (non-kept) items by category in a single pass
     *  without sorting each bucket (used by Detail's category summary
     *  rows; showCategory sorts the selected category on open). */
    fun activeByCategoryUnsorted(
        all: List<Candidate>, keptUris: Set<String>,
    ): Map<CandidateCategory, List<Candidate>> {
        val map = EnumMap<CandidateCategory, MutableList<Candidate>>(CandidateCategory::class.java)
        for (c in all) {
            if (c.uriString in keptUris) continue
            map.getOrPut(c.category) { ArrayList() }.add(c)
        }
        return map
    }

    /**
     * One row of the omakase sheet's content list (v0.7): everything
     * the row renders — thumbnail source URI, name, size, kind — in a
     * plain value the adapter and the tests can both read.
     */
    data class OmakaseRow(
        val uriString: String,
        val name: String,
        val sizeBytes: Long,
        val category: CandidateCategory,
    )

    /**
     * The content list's data: EVERY omakase target becomes a row,
     * 1:1 and in the same order — no sampling, no cap. With 400+
     * targets the sheet must still let the user scroll through all
     * of them and check the actual items (user feedback 2026-12-02:
     * the OS trash dialog shows only two thumbnails and "他421件",
     * so the check has to happen here, before that dialog).
     */
    fun omakaseRows(targets: List<Candidate>): List<OmakaseRow> =
        targets.map { OmakaseRow(it.uriString, it.name, it.sizeBytes, it.category) }

    /** Items still awaiting a decision (not marked "keep"). The Detail
     *  category rows and their counts are built from these only, so a
     *  kept item never inflates a category count (UX-05). */
    fun activeItems(all: List<Candidate>, keptUris: Set<String>): List<Candidate> =
        all.filter { it.uriString !in keptUris }

    /** Items the user decided to keep. They live in their own list at
     *  the end of Detail, visibly marked, instead of silently
     *  reappearing among undecided candidates (UX-05). */
    fun keptItems(all: List<Candidate>, keptUris: Set<String>): List<Candidate> =
        all.filter { it.uriString in keptUris }

    /** The stage chip's text. A kept item is no longer an omakase
     *  target, so its chip must not keep saying so (UX-12): it reads
     *  「残した」 instead. */
    fun tierChipText(c: Candidate, isKept: Boolean): String =
        if (isKept) "残した" else c.tier.chipLabel

    /** The chip text a card actually shows (v0.12): a kept item
     *  reads 「残した」 (UX-12, unchanged); the original of a
     *  verified duplicate set reads 「原本」 — it is the side that
     *  stays, never a trash target, so neither stage label fits it;
     *  everything else reads its stage label via [tierChipText]. */
    fun stageChipText(c: Candidate, isKept: Boolean): String = when {
        isKept -> tierChipText(c, isKept)
        c.isDupOriginal -> "原本"
        else -> tierChipText(c, isKept)
    }

    /** The spoken name of the status chip (v0.14, meaningful audit
     *  L6): the chip in the stage slot is a STATUS chip. For most
     *  items it names the stage, but a verified duplicate's original
     *  carries a ROLE （残す側), not a third stage, and a kept item a
     *  decision state. The visible text is unchanged — only the
     *  accessible name stops calling a role a stage. */
    fun statusChipDescription(c: Candidate, isKept: Boolean): String = when {
        isKept -> "状態：残した"
        c.isDupOriginal -> "役割：原本（残す側）"
        else -> "段階：${c.tier.chipLabel}"
    }

    /** The kind chip's label (v0.14, meaningful audit L3): a
     *  duplicate whose contents were hash-verified no longer wears
     *  the unverified era's name. Only the verified item itself
     *  upgrades — an unverified duplicate keeps 「重複の可能性」. */
    fun kindChipLabel(c: Candidate): String =
        if (c.category == CandidateCategory.DUPLICATE && c.dupVerified) "重複（確認済み）"
        else c.category.label

    /** A category row's display label (v0.14, meaningful audit L3):
     *  the duplicate category upgrades to 「重複（確認済み）」 only
     *  when EVERY item in it is verified — a mixed set keeps the
     *  honest unverified name rather than overclaiming. */
    fun categoryLabel(cat: CandidateCategory, items: List<Candidate>): String =
        if (cat == CandidateCategory.DUPLICATE && items.isNotEmpty() &&
            items.all { it.dupVerified }
        ) "重複（確認済み）" else cat.label

    /** Whether the card shows a backup chip at all (v0.14,
     *  meaningful audit L2): kinds with no backup concept
     *  (screenshots, installers, the wide kinds) have nothing to
     *  say about backup, and a 「バックアップ不明」 chip for them is
     *  a frame of non-information occupying the chip row — worse,
     *  next to a stage-A chip it asks "unknown, yet omakase may
     *  take it?" A positively known state （あり／なし） is always
     *  shown, whatever the kind: it drives the stage override. */
    fun showsBackupChip(c: Candidate): Boolean =
        c.category.hasBackupConcept || c.backup != BackupStatus.UNKNOWN

    /**
     * Why omakase has nothing to move, in one short line (UX-08).
     * Called only when there ARE candidates but no omakase targets.
     * - everything left is kept → the kept set is all that remains
     * - everything undecided is a photo / video / duplicate → media is
     *   never moved here (it waits on Detail, one by one)
     * - otherwise (e.g. stage-A kinds forced to B by a positively
     *   missing backup) → the plain fallback line
     */
    const val RECENT_SCREENSHOT_DAYS = 14L
    const val TRASH_URGENT_DAYS = 7L
    const val SECONDS_PER_DAY = 86_400L

    /** True when a screenshot was added within the recent grace
     *  window (14 days). Unknown timestamps (<= 0) stay false so
     *  tests or providers without a date keep the default behavior. */
    fun isRecentScreenshot(dateAddedSec: Long, nowSec: Long): Boolean {
        if (dateAddedSec <= 0L || nowSec <= 0L) return false
        return (nowSec - dateAddedSec) <= RECENT_SCREENSHOT_DAYS * SECONDS_PER_DAY
    }

    /** Normalizes a MediaStore relative path for quiet single-line
     *  display (strips leading/trailing slashes and whitespace). */
    fun formatFolder(relativePath: String): String =
        relativePath.trim().trim('/', '\\')

    /** Formats an item's added date as a calm, scannable Japanese
     *  label (e.g. "今日", "3日前", "2024年3月（2年前）"). Returns
     *  empty when the timestamp is unknown. */
    fun formatRelativeDate(dateAddedSec: Long, nowSec: Long): String {
        if (dateAddedSec <= 0L || nowSec <= 0L) return ""
        val diffSec = (nowSec - dateAddedSec).coerceAtLeast(0L)
        val days = diffSec / SECONDS_PER_DAY
        if (days == 0L) return "今日"
        if (days < 30L) return "${days}日前"
        val date = Instant.ofEpochSecond(dateAddedSec).atZone(ZoneId.systemDefault())
        val year = date.year
        val month = date.monthValue
        val suffix = if (days < 365L) {
            "${(days / 30L).coerceAtLeast(1L)}か月前"
        } else {
            "${days / 365L}年前"
        }
        return "${year}年${month}月（${suffix}）"
    }

    /** Combined folder + date metadata line for cards and previews.
     *  Returns empty when neither folder nor date is available. */
    fun formatMetaLine(relativePath: String, dateAddedSec: Long, nowSec: Long): String {
        val folder = formatFolder(relativePath)
        val date = formatRelativeDate(dateAddedSec, nowSec)
        return when {
            folder.isNotEmpty() && date.isNotEmpty() -> "$folder · $date"
            folder.isNotEmpty() -> folder
            date.isNotEmpty() -> date
            else -> ""
        }
    }

    /** Whole days remaining until MediaStore auto-deletes a trashed
     *  item (ceiling division so <24h still reads 1 day), or null
     *  when DATE_EXPIRES is unavailable. */
    fun trashRemainingDays(dateExpiresSec: Long, nowSec: Long): Int? {
        if (dateExpiresSec <= 0L || nowSec <= 0L) return null
        val remainingSec = dateExpiresSec - nowSec
        if (remainingSec <= 0L) return 0
        return ((remainingSec + SECONDS_PER_DAY - 1L) / SECONDS_PER_DAY).toInt()
    }

    /** Human-readable countdown for a trashed item on the Freed
     *  screen, or empty when DATE_EXPIRES is unavailable. */
    fun trashExpiryLabel(dateExpiresSec: Long, nowSec: Long): String {
        val days = trashRemainingDays(dateExpiresSec, nowSec) ?: return ""
        return if (days <= 0) "まもなく自動消去" else "あと${days}日で自動消去"
    }

    /** True when a trashed item will be auto-deleted within
     *  [TRASH_URGENT_DAYS] days and deserves quiet error-text emphasis. */
    fun isTrashExpiringSoon(dateExpiresSec: Long, nowSec: Long): Boolean {
        val days = trashRemainingDays(dateExpiresSec, nowSec) ?: return false
        return days <= TRASH_URGENT_DAYS
    }

    /** Trash list ordering on the Freed screen: soonest-expiring
     *  items first, unknown expiry after them, then largest first. */
    val trashOrder: Comparator<Candidate> =
        compareBy<Candidate> { it.dateExpiresSec <= 0L }
            .thenBy { if (it.dateExpiresSec > 0L) it.dateExpiresSec else Long.MAX_VALUE }
            .thenByDescending { it.sizeBytes }
            .thenBy { it.name }

    private val MESSENGER_FOLDERS = setOf(
        "line", "whatsapp", "whatsapp images", "whatsapp video",
        "telegram", "telegram images", "telegram video",
        "discord", "messenger", "kakaotalk", "wechat",
        "twitter", "instagram", "tiktok", "snapchat",
    )

    /** True when a video looks like a device screen recording by
     *  folder name or common Android filename prefix (Phase 2). */
    fun isScreenRecording(name: String, relativePath: String): Boolean {
        if ((relativePath.contains("screen", ignoreCase = true) &&
                (relativePath.contains("record", ignoreCase = true) ||
                    relativePath.contains("capture", ignoreCase = true))) ||
            relativePath.contains("画面録画")
        ) return true
        return name.startsWith("screen_recording", ignoreCase = true) ||
            name.startsWith("screenrecording", ignoreCase = true) ||
            name.startsWith("screenrecorder", ignoreCase = true) ||
            name.startsWith("screen-", ignoreCase = true) ||
            name.startsWith("svid_", ignoreCase = true)
    }

    /** True when a media item sits in a known SNS or messenger save
     *  folder (e.g. Pictures/LINE/, WhatsApp Images/) (Phase 2). */
    fun isMessengerMediaPath(relativePath: String): Boolean {
        val len = relativePath.length
        if (len == 0) return false
        var i = 0
        while (i < len) {
            while (i < len && (relativePath[i] == '/' || relativePath[i] == '\\' || relativePath[i] <= ' ')) i++
            if (i >= len) break
            val start = i
            while (i < len && relativePath[i] != '/' && relativePath[i] != '\\') i++
            var end = i
            while (end > start && relativePath[end - 1] <= ' ') end--
            val segLen = end - start
            if (segLen in 4..15) {
                val seg = relativePath.substring(start, end).lowercase()
                if (seg in MESSENGER_FOLDERS) return true
            }
        }
        return false
    }

    /** Top distinct folders in [items] for the Detail category
     *  folder filter bar. Returns empty when fewer than 2 distinct
     *  folders exist so single-folder lists stay uncluttered. */
    fun topFolders(items: List<Candidate>, maxFolders: Int = 5): List<String> {
        val counts = HashMap<String, Int>()
        for (c in items) {
            val f = formatFolder(c.relativePath)
            if (f.isNotEmpty()) counts[f] = (counts[f] ?: 0) + 1
        }
        if (counts.size < 2) return emptyList()
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(maxFolders)
            .map { it.key }
    }

    /** Filters [items] to those in [folder], or returns [items]
     *  unchanged when [folder] is null or blank. */
    fun filterByFolder(items: List<Candidate>, folder: String?): List<Candidate> {
        if (folder.isNullOrBlank()) return items
        return items.filter { formatFolder(it.relativePath) == folder }
    }

    /** Per-category summary for confirm and omakase sheets (Phase 2). */
    data class CategoryBreakdown(
        val category: CandidateCategory,
        val label: String,
        val count: Int,
        val totalBytes: Long,
    )

    fun breakdownByCategory(items: List<Candidate>): List<CategoryBreakdown> {
        if (items.isEmpty()) return emptyList()
        val grouped = items.groupBy { it.category }
        val out = ArrayList<CategoryBreakdown>(grouped.size)
        for (cat in CandidateCategory.entries) {
            val group = grouped[cat] ?: continue
            out += CategoryBreakdown(
                category = cat,
                label = categoryLabel(cat, group),
                count = group.size,
                totalBytes = group.sumOf { it.sizeBytes },
            )
        }
        return out
    }

    fun formatBreakdownLine(items: List<Candidate>): String =
        breakdownByCategory(items).joinToString("・") {
            "${it.label} ${it.count}件（${formatSize(it.totalBytes)}）"
        }

    /** High-level safety-stage breakdown for the Detail screen (Phase 3):
     *  separates omakase-safe (stage A) from per-item (stage B) counts
     *  and bytes so the user sees the overall shape at a glance. */
    data class StageSummary(
        val stageACount: Int,
        val stageABytes: Long,
        val stageBCount: Int,
        val stageBBytes: Long,
    )

    fun stageSummary(all: List<Candidate>, keptUris: Set<String>): StageSummary {
        var aCount = 0
        var aBytes = 0L
        var bCount = 0
        var bBytes = 0L
        for (c in all) {
            if (c.uriString in keptUris) continue
            if (c.isOmakaseSafe) {
                aCount++
                aBytes += c.sizeBytes
            } else {
                bCount++
                bBytes += c.sizeBytes
            }
        }
        return StageSummary(aCount, aBytes, bCount, bBytes)
    }

    fun formatStageSummary(summary: StageSummary): String {
        val parts = ArrayList<String>(2)
        if (summary.stageACount > 0) {
            parts += "おまかせ対象 ${summary.stageACount}件（${formatSize(summary.stageABytes)}）"
        }
        if (summary.stageBCount > 0) {
            parts += "1件ずつ確認 ${summary.stageBCount}件（${formatSize(summary.stageBBytes)}）"
        }
        return parts.joinToString(" · ")
    }

    private val OMAKASE_MEDIA_KINDS = setOf(
        CandidateCategory.SCREEN_RECORDING,
        CandidateCategory.MESSENGER_MEDIA,
        CandidateCategory.LARGE_PHOTO,
        CandidateCategory.LARGE_VIDEO,
        CandidateCategory.DUPLICATE,
    )

    fun omakaseEmptyLine(all: List<Candidate>, keptUris: Set<String>): String {
        var hasActive = false
        var allRecentShot = true
        var allMedia = true
        for (c in all) {
            if (c.uriString in keptUris) continue
            hasActive = true
            if (!c.isRecentScreenshot) allRecentShot = false
            if (c.category !in OMAKASE_MEDIA_KINDS) allMedia = false
        }
        if (!hasActive) return "残したものだけが、残っているよ"
        if (allRecentShot) {
            return "最近のスクショ（${RECENT_SCREENSHOT_DAYS}日以内）は、1件ずつ確認してね"
        }
        if (allMedia) return "写真と動画は、ここでは動かさないよ"
        return "おまかせで空けられるものは、今はないよ"
    }

    /**
     * The Freed screen's cumulative counter (UX-01): "how much this
     * app has moved to the trash", accumulated by the app itself every
     * time a trash move (manual or omakase) is approved. It never
     * claims to be space actually freed on the device — items still
     * sit in the OS trash until the user empties it there.
     */
    fun newTrashedTotal(currentBytes: Long, justMovedBytes: Long): Long =
        currentBytes + justMovedBytes.coerceAtLeast(0L)

    /** Items that must be shown in the separate frame of the manual
     *  confirm sheet (backup-based; the manual flow is unchanged).
     *  Since v0.17 an item with a VERIFIED escape copy is not
     *  risky: the frame's warning — "バックアップがありません" —
     *  is false for it, and a warning whose premise is false is
     *  noise that trains the user to ignore the true ones. The
     *  copy's existence is the app's own verified record
     *  (EscapeRecords), not a scan guess. safe() is the exact
     *  complement, so every item is in exactly one of the two. */
    fun risky(items: List<Candidate>): List<Candidate> =
        items.filter { it.backup.requiresCheck && !it.escapedVerified }
    fun safe(items: List<Candidate>): List<Candidate> =
        items.filter { !it.backup.requiresCheck || it.escapedVerified }

    /** The manual confirm action is allowed only when there is nothing
     *  risky, or the user checked the warning, or the risky items were
     *  excluded. */
    fun canProceed(selected: List<Candidate>, warningChecked: Boolean, excludeRisky: Boolean): Boolean {
        if (selected.isEmpty()) return false
        if (excludeRisky) return safe(selected).isNotEmpty()
        return risky(selected).isEmpty() || warningChecked
    }

    /** Video length for the large preview (v0.11): m:ss, or h:mm:ss
     *  past an hour. Non-positive values render as empty — the
     *  preview simply omits a length it does not know. */
    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSec = durationMs / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
        else String.format("%d:%02d", m, s)
    }

    /**
     * A size in KB / MB / GB, the units a non-technical reader already
     * knows. Zero is "0 KB" (never a bare "0 B"). A few hundred bytes
     * is "1 KB 未満" — smaller than a kilobyte, said in plain words.
     */
    fun formatSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1_000_000_000L -> String.format("%.1f GB", safe / 1_000_000_000.0)
            safe >= 1_000_000L -> String.format("%.0f MB", safe / 1_000_000.0)
            safe >= 1_000L -> String.format("%.0f KB", safe / 1_000.0)
            safe == 0L -> "0 KB"
            else -> "1 KB 未満"
        }
    }
}

/**
 * The honest "visible range" line (UX-06). It names only the ranges
 * the granted permissions actually cover: on API 33+ the media
 * permissions alone do not promise other apps' downloads, so
 * ダウンロード is claimed only when a permission that covers it
 * (legacy storage) is in hand.
 */
object ScopeLogic {
    fun textFor(
        canSeeImages: Boolean,
        canSeeVideos: Boolean,
        canSeeDownloads: Boolean,
        canSeeFiles: Boolean = false,
    ): String {
        val parts = mutableListOf<String>()
        if (canSeeImages) parts += "写真"
        if (canSeeVideos) parts += "動画"
        if (canSeeDownloads) parts += "ダウンロード"
        // The wide scan's range (v0.13): non-media files — documents,
        // archives, other large files — visible only under the
        // opt-in all-files access.
        if (canSeeFiles) parts += "書類など"
        return if (parts.isEmpty()) "見えている範囲：まだ許可がありません"
        else "見えている範囲：" + parts.joinToString("・")
    }
}
