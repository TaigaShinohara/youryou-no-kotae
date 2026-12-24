package com.taigashinohara.youryounokotae

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Reads real cleanup candidates from MediaStore with deliberately simple,
 * honest rules (v0.1): screenshots by folder/name, large videos by size,
 * old downloads by date, duplicates by same name+size. No pHash, no fake
 * "similar photo" claims. Backup state cannot be verified from another app,
 * so everything defaults to UNKNOWN (never a fabricated NONE).
 *
 * Since v0.12 the duplicate rule is finished, not just started:
 * same name+size only nominates a group; the members' contents are
 * then hashed (SHA-256, streamed) and DuplicateLogic marks the
 * sets that are provably identical — and their original — as such.
 * Anything the hash cannot prove keeps the 「未確認」 wording.
 *
 * Since v0.13 there is also the wide scan (docs/FIX_v0.13.md):
 * with the user's opt-in all-files access, the Files collection
 * is walked too and non-media files (documents, archives, other
 * large files) can become candidates — WideScanLogic holds the
 * rules and the untouchable ranges. Without the grant the Files
 * collection is never queried: no grant, no wide scan.
 */
class MediaStoreRepository(private val resolver: ContentResolver) {

    companion object {
        val LARGE_VIDEO_BYTES = 200_000_000L
        val LARGE_PHOTO_BYTES = 20_000_000L
        val MESSENGER_MEDIA_MIN_BYTES = 1_000_000L
        val OLD_DOWNLOAD_DAYS = 180L

        /** Scan progress is reported every this many read rows
         *  (v0.16): frequent enough that a huge collection's count
         *  visibly ticks, rare enough that the callbacks stay
         *  negligible next to the reading itself. */
        const val ROW_PROGRESS_INTERVAL = 1000

        /** Same idea for the duplicate hash pass: an event every
         *  this many verified items, plus the final one. */
        const val VERIFY_PROGRESS_INTERVAL = 8

        /**
         * Content hashes already computed in this process (v0.12),
         * keyed by URI + size + last-modified: a reload after a
         * keep/pick action re-verifies from this cache instead of
         * re-reading file contents, and a file whose size or
         * modified time changed is simply a different key.
         */
        private val hashCache = ConcurrentHashMap<String, String>()
        private const val MAX_HASH_CACHE_ENTRIES = 4096
        private const val HASH_BUFFER_SIZE = 128 * 1024
        private const val PREFIX_CHECK_THRESHOLD_BYTES = 64 * 1024L
        private const val PREFIX_CHECK_BYTES = 8 * 1024

        /**
         * Maps raw trashed items from every collection to candidates.
         * Split out as a pure function so tests can prove that a
         * trashed installer from Downloads appears (as INSTALLER) in
         * the Freed screen's data (UX-02).
         */
        fun trashedCandidates(
            images: List<RawItem>, videos: List<RawItem>, downloads: List<RawItem>,
        ): List<Candidate> {
            fun map(
                item: RawItem, category: CandidateCategory, trashable: Boolean = true,
            ) = Candidate(
                uriString = item.uri.toString(),
                name = item.name,
                category = category,
                sizeBytes = item.size,
                dateAddedSec = item.dateAddedSec,
                backup = BackupStatus.UNKNOWN,
                reason = "ゴミ箱の中",
                relativePath = item.path,
                dateExpiresSec = item.dateExpiresSec,
                trashable = trashable,
            )
            val out = ArrayList<Candidate>(images.size + videos.size + downloads.size)
            for (item in images) out += map(item, CandidateCategory.LARGE_PHOTO)
            for (item in videos) out += map(item, CandidateCategory.LARGE_VIDEO)
            for (item in downloads) {
                out += map(
                    item,
                    if (item.name.endsWith(".apk", ignoreCase = true))
                        CandidateCategory.INSTALLER
                    else CandidateCategory.OLD_DOWNLOAD,
                    trashable = false,
                )
            }
            return out
        }

        /**
         * Trashed non-media files from the Files collection (v0.13),
         * mapped to the wide kinds so a trashed document or archive
         * is restorable from the Freed screen like anything else.
         * The caller (loadTrashed) has already dropped media rows
         * and rows the other collections reported — this only maps.
         * Pure, like [trashedCandidates], so the mapping is testable.
         */
        fun wideTrashedCandidates(items: List<RawItem>): List<Candidate> =
            items.map { item ->
                Candidate(
                    uriString = item.uri.toString(),
                    name = item.name,
                    category = WideScanLogic.kindOf(item.name, item.mimeType)
                        ?: CandidateCategory.OTHER_FILE,
                    sizeBytes = item.size,
                    dateAddedSec = item.dateAddedSec,
                    backup = BackupStatus.UNKNOWN,
                    reason = "ゴミ箱の中",
                    relativePath = item.path,
                    dateExpiresSec = item.dateExpiresSec,
                    trashable = false,
                )
            }

        /**
         * [downloads] without the rows [images] or [videos] already
         * hold. A photo saved in Download/ is ONE file that MediaStore
         * lists in two collections under the same id; read twice, it
         * would be its own duplicate, and its "copy" the only file.
         * The media row is the one kept: Android moves that one.
         */
        fun withoutMediaRows(
            downloads: List<RawItem>, images: List<RawItem>, videos: List<RawItem>,
        ): List<RawItem> {
            if (downloads.isEmpty()) return downloads
            val mediaIds = HashSet<Long>(images.size + videos.size)
            for (item in images) mediaIds.add(item.id)
            for (item in videos) mediaIds.add(item.id)
            return downloads.filter { it.id !in mediaIds }
        }
    }

    private data class DupKey(val name: String, val size: Long)

    data class RawItem(
        val uri: Uri, val name: String, val size: Long,
        val dateAddedSec: Long, val path: String, val isVideo: Boolean,
        /** Video length (v0.11); 0 when the provider does not report one. */
        val durationMs: Long = 0L,
        /** Last-modified seconds (v0.12): part of the hash cache key,
         *  so an edited file is re-hashed instead of trusted stale.
         *  0 when the provider does not report one. */
        val dateModifiedSec: Long = 0L,
        /** MIME type (v0.13): the wide scan's media / non-media
         *  split reads this. Empty when the provider does not
         *  report one — WideScanLogic then falls back to the
         *  extension, never to a guess. */
        val mimeType: String = "",
        /** Underlying MediaStore _ID for O(1) deduplication without URI string parsing. */
        val id: Long = 0L,
        /** MediaStore IS_FAVORITE == 1 (Phase 1): protected from cleanup nomination. */
        val isFavorite: Boolean = false,
        /** MediaStore DATE_EXPIRES in epoch seconds for trashed items (Phase 1). */
        val dateExpiresSec: Long = 0L,
    )

    /** One collection query's result (v0.18): the rows that
     *  could be read, and whether the query itself failed. A
     *  failed query returns what was read before the failure —
     *  usually nothing — and says so, so callers can tell "this
     *  range is empty" from "this range could not be read" and
     *  the UI can say the same (ErrorNotice.kt). */
    private data class QueryOutcome(
        val items: List<RawItem>,
        val failed: Boolean,
    )

    private fun queryMedia(
        collection: Uri, isVideo: Boolean, trashedOnly: Boolean = false,
        onRows: ((Int) -> Unit)? = null,
    ): QueryOutcome {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.IS_FAVORITE,
            MediaStore.MediaColumns.DATE_EXPIRES,
        )
        val args = Bundle().apply {
            putInt(
                MediaStore.QUERY_ARG_MATCH_TRASHED,
                if (trashedOnly) MediaStore.MATCH_ONLY else MediaStore.MATCH_EXCLUDE,
            )
        }
        var out = ArrayList<RawItem>()
        var failed = false
        try {
            // A null cursor is the provider's "nothing here"
            // (and the test harness's answer for collections it
            // does not serve): an empty range, not a failed one.
            // Only an exception marks the range failed.
            resolver.query(collection, projection, args, null)?.use { c ->
                val expected = c.count
                if (expected > 0) out = ArrayList(expected)
                val idI = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameI = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeI = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateI = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val pathI = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                val durationI = c.getColumnIndex(MediaStore.MediaColumns.DURATION)
                val modifiedI = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val mimeI = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val favI = c.getColumnIndex(MediaStore.MediaColumns.IS_FAVORITE)
                val expiresI = c.getColumnIndex(MediaStore.MediaColumns.DATE_EXPIRES)
                while (c.moveToNext()) {
                    // Row progress for the scan's live counter
                    // (v0.16): reported every 1,000 rows, so a
                    // 62,702-row downloads query ticks visibly
                    // instead of arriving as one jump.
                    if (onRows != null && out.size % ROW_PROGRESS_INTERVAL == 0) {
                        onRows(out.size)
                    }
                    val rowId = c.getLong(idI)
                    out += RawItem(
                        uri = ContentUris.withAppendedId(collection, rowId),
                        name = c.getString(nameI) ?: "(名前なし)",
                        size = c.getLong(sizeI),
                        dateAddedSec = c.getLong(dateI),
                        path = if (pathI >= 0) c.getString(pathI) ?: "" else "",
                        isVideo = isVideo,
                        durationMs = if (durationI >= 0 && !c.isNull(durationI))
                            c.getLong(durationI) else 0L,
                        dateModifiedSec = if (modifiedI >= 0 && !c.isNull(modifiedI))
                            c.getLong(modifiedI) else 0L,
                        mimeType = if (mimeI >= 0 && !c.isNull(mimeI))
                            c.getString(mimeI) ?: "" else "",
                        id = rowId,
                        isFavorite = favI >= 0 && !c.isNull(favI) && c.getInt(favI) == 1,
                        dateExpiresSec = if (expiresI >= 0 && !c.isNull(expiresI))
                            c.getLong(expiresI) else 0L,
                    )
                }
            }
        } catch (e: Exception) {
            // Permission missing or provider quirk: return what we
            // have, marked failed — the UI says honestly that this
            // range could not be read (v0.18; before, this catch
            // silently dressed a failed range up as an empty one).
            failed = true
        }
        return QueryOutcome(out, failed)
    }

    /** The Files collection through the same query path (v0.13):
     *  every file MediaStore knows, media and non-media alike.
     *  Callers filter; this only reads. */
    private fun queryFiles(
        trashedOnly: Boolean = false, onRows: ((Int) -> Unit)? = null,
    ): QueryOutcome =
        queryMedia(MediaStore.Files.getContentUri("external"), false, trashedOnly, onRows)

    /** The candidate load's full result (v0.18): the candidates
     *  AND which ranges could not be read (keys: "images",
     *  "videos", "downloads", "files"). Before v0.18 a range
     *  whose query failed simply contributed nothing, so a scan
     *  that read NOTHING AT ALL landed as 「候補はまだありま
     *  せん」 — an empty result and a total failure wore the
     *  same face. [LoadOutcomeLogic] turns the counts into the
     *  verdict the UI reports. */
    data class CandidateLoad(
        val candidates: List<Candidate>,
        val failedRanges: List<String>,
        val attemptedRanges: Int,
    )

    /** The trash listing's full result (v0.18), same shape. */
    data class TrashedLoad(
        val candidates: List<Candidate>,
        val failedRanges: List<String>,
        val attemptedRanges: Int,
    )

    /**
     * All candidates. [wideAccess] is the user's all-files grant
     * (v0.13): false — the default, and the state of anyone who
     * never opted in — means the Files collection is not queried
     * at all and the scan is exactly the media scan it has always
     * been. True adds the wide scan's non-media files.
     *
     * [onProgress] (v0.16) reports the scan's real progress —
     * stage starts, examined-row counts while a collection is
     * being read, the found counts once classification has run,
     * and the duplicate hash pass's own progress — for the
     * scanning screen's live display. It changes nothing about
     * what is collected or how long it takes: the callbacks are
     * plain posts, throttled by [ROW_PROGRESS_INTERVAL] during
     * queries and by [VERIFY_PROGRESS_INTERVAL] during hashing.
     */
    fun loadCandidates(
        wideAccess: Boolean = false,
        onProgress: ((ScanProgress) -> Unit)? = null,
        installedPackages: Set<String> = emptySet(),
    ): List<Candidate> =
        loadCandidateLoad(wideAccess, onProgress, installedPackages).candidates

    fun loadCandidateLoad(
        wideAccess: Boolean = false,
        onProgress: ((ScanProgress) -> Unit)? = null,
        installedPackages: Set<String> = emptySet(),
    ): CandidateLoad {
        val failedRanges = mutableListOf<String>()
        var attemptedRanges = 0
        var examined = 0
        fun emit(progress: ScanProgress) {
            onProgress?.invoke(progress)
        }
        emit(ScanProgress(ScanStage.IMAGES, examinedCount = 0))
        attemptedRanges++
        val imagesOutcome = queryMedia(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false,
        ) { rows -> emit(ScanProgress(ScanStage.IMAGES, examinedCount = rows)) }
        if (imagesOutcome.failed) failedRanges += "images"
        val images = imagesOutcome.items
        examined += images.size
        emit(ScanProgress(ScanStage.VIDEOS, examinedCount = examined))
        attemptedRanges++
        val videosOutcome = queryMedia(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true,
        ) { rows -> emit(ScanProgress(ScanStage.VIDEOS, examinedCount = examined + rows)) }
        if (videosOutcome.failed) failedRanges += "videos"
        val videos = videosOutcome.items
        examined += videos.size
        emit(ScanProgress(ScanStage.DOWNLOADS, examinedCount = examined))
        attemptedRanges++
        val downloadsOutcome = queryMedia(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, false,
        ) { rows -> emit(ScanProgress(ScanStage.DOWNLOADS, examinedCount = examined + rows)) }
        if (downloadsOutcome.failed) failedRanges += "downloads"
        val downloads = withoutMediaRows(downloadsOutcome.items, images, videos)
        examined += downloads.size

        // The wide scan's extra rows (v0.13): Files-collection rows
        // the three media collections did not already report (same
        // underlying id), minus media rows — media stays the media
        // collections' business, so a photo is never double-counted
        // or claimed twice. Downloads rows are wide-eligible too:
        // a large recent document sitting in Download/ was nobody's
        // candidate before, and the wide rules are what claim it.
        val wideNew: List<RawItem>
        if (wideAccess) {
            val seenIds = HashSet<Long>(images.size + videos.size + downloads.size)
            for (item in images) seenIds.add(item.id)
            for (item in videos) seenIds.add(item.id)
            for (item in downloads) seenIds.add(item.id)
            emit(ScanProgress(ScanStage.FILES, examinedCount = examined))
            attemptedRanges++
            val wideOutcome = queryFiles { rows ->
                emit(ScanProgress(ScanStage.FILES, examinedCount = examined + rows))
            }
            if (wideOutcome.failed) failedRanges += "files"
            val wideRows = wideOutcome.items
            examined += wideRows.size
            val filtered = ArrayList<RawItem>()
            for (item in wideRows) {
                if (item.id !in seenIds && !WideScanLogic.isMedia(item.name, item.mimeType)) {
                    filtered += item
                }
            }
            wideNew = filtered
        } else {
            wideNew = emptyList()
        }

        emit(ScanProgress(ScanStage.CLASSIFY, examinedCount = examined))
        // Duplicate candidates: same display name AND same size, size > 0.
        // Counting occurrences in a single HashMap avoids allocating a
        // concatenated list and avoids per-key ArrayLists for singletons.
        val dupCounts = HashMap<DupKey, Int>(
            (images.size + videos.size + downloads.size + wideNew.size).coerceAtLeast(16)
        )
        var hasDups = false
        fun countDups(list: List<RawItem>) {
            for (item in list) {
                if (item.isFavorite) continue
                if (item.size > 0L) {
                    val key = DupKey(item.name, item.size)
                    val prev = dupCounts[key]
                    if (prev == null) {
                        dupCounts[key] = 1
                    } else {
                        dupCounts[key] = prev + 1
                        hasDups = true
                    }
                }
            }
        }
        countDups(images)
        countDups(videos)
        countDups(downloads)
        countDups(wideNew)

        val dupKeys: Set<DupKey> = if (hasDups) {
            val set = HashSet<DupKey>()
            for ((k, count) in dupCounts) {
                if (count > 1) set.add(k)
            }
            set
        } else {
            emptySet()
        }

        val nowSec = System.currentTimeMillis() / 1000
        val oldCutoff = nowSec - TimeUnit.DAYS.toSeconds(OLD_DOWNLOAD_DAYS)

        val out = ArrayList<Candidate>()
        val dupPairs = ArrayList<Pair<Candidate, RawItem>>()
        var foundBytes = 0L
        // Cache leftover-folder lookups per relative path: tens of thousands of
        // rows typically share a few dozen folders.
        val leftoverByPath = if (wideAccess && installedPackages.isNotEmpty()) {
            HashMap<String, String?>()
        } else {
            null
        }
        fun cachedLeftoverFolder(path: String): String? {
            val cache = leftoverByPath ?: return null
            if (cache.containsKey(path)) return cache[path]
            val resolved = LeftoverLogic.leftoverFolderOf(path, installedPackages)
            cache[path] = resolved
            return resolved
        }

        fun classifyList(
            list: List<RawItem>,
            isImageCollection: Boolean,
            isDownloadCollection: Boolean,
            allowWide: Boolean,
        ) {
            for (item in list) {
                // OS-favorited items (IS_FAVORITE == 1) are never
                // nominated for cleanup or included in duplicate sets.
                if (item.isFavorite) continue
                val isScreenshot = isImageCollection &&
                    (item.path.contains("screenshot", ignoreCase = true) ||
                        item.name.startsWith("Screenshot", ignoreCase = true))
                var isRecentShot = false
                val category: CandidateCategory
                val reason: String
                when {
                    // Downloaded installers are unambiguous by extension and
                    // are a stage-A kind in concept v3, so they are classified
                    // before the duplicate / old-download rules.
                    item.name.endsWith(".apk", ignoreCase = true) -> {
                        category = CandidateCategory.INSTALLER
                        reason = "ダウンロードしたインストーラです"
                    }
                    hasDups && item.size > 0L && DupKey(item.name, item.size) in dupKeys -> {
                        category = CandidateCategory.DUPLICATE
                        reason = "同じ名前・同じ大きさが複数（中身は未確認）"
                    }
                    isScreenshot -> {
                        category = CandidateCategory.SCREENSHOT
                        isRecentShot = CandidateLogic.isRecentScreenshot(item.dateAddedSec, nowSec)
                        reason = if (isRecentShot) {
                            "最近のスクリーンショット（${CandidateLogic.RECENT_SCREENSHOT_DAYS}日以内）"
                        } else {
                            "スクリーンショットです"
                        }
                    }
                    item.isVideo && item.size > 0L &&
                        CandidateLogic.isScreenRecording(item.name, item.path) -> {
                        category = CandidateCategory.SCREEN_RECORDING
                        reason = if (CandidateLogic.isRecentScreenshot(item.dateAddedSec, nowSec)) {
                            "最近の画面録画（${CandidateLogic.RECENT_SCREENSHOT_DAYS}日以内）"
                        } else {
                            "画面録画です"
                        }
                    }
                    item.isVideo && item.size >= LARGE_VIDEO_BYTES -> {
                        category = CandidateCategory.LARGE_VIDEO
                        // No size here: the card's chip already shows it
                        // (duplicate display, MINIMAL_AUDIT_v1).
                        reason = "大きな動画です"
                    }
                    isDownloadCollection && item.dateAddedSec in 1 until oldCutoff -> {
                        category = CandidateCategory.OLD_DOWNLOAD
                        reason = "${OLD_DOWNLOAD_DAYS}日以上前のダウンロード"
                    }
                    isImageCollection && item.size >= LARGE_PHOTO_BYTES -> {
                        category = CandidateCategory.LARGE_PHOTO
                        reason = "大きな写真です"
                    }
                    (isImageCollection || item.isVideo) &&
                        CandidateLogic.isMessengerMediaPath(item.path) &&
                        ((item.isVideo && item.size > 0L) || item.size >= MESSENGER_MEDIA_MIN_BYTES) -> {
                        category = CandidateCategory.MESSENGER_MEDIA
                        reason = "SNS・メッセージアプリから保存されたファイルです"
                    }
                    // Leftover-folder contents (v0.20, gap M1): a
                    // file — media or not — inside a top-level
                    // folder named like a package whose app is no
                    // longer installed. The leftover-ness is the
                    // reason it is here, so this claim comes before
                    // the wide size/age rules (a small recent file
                    // in a dead app's folder is still a leftover);
                    // LeftoverLogic holds the exclusions, and the
                    // claim needs the wide grant like every wide
                    // kind. Media files can be leftovers too — the
                    // media rules above had their chance first, so
                    // a screenshot in a live folder keeps its own
                    // category, and only unclaimed rows land here.
                    allowWide && cachedLeftoverFolder(item.path) != null -> {
                        category = CandidateCategory.LEFTOVER
                        reason = LeftoverLogic.reasonFor(cachedLeftoverFolder(item.path)!!)
                    }
                    // The wide scan (v0.13): a non-media file none of
                    // the media rules claimed. WideScanLogic decides —
                    // excluded ranges (Android/ and friends), media and
                    // small recent files all come back null and are
                    // simply not candidates.
                    allowWide && !WideScanLogic.isMedia(item.name, item.mimeType) -> {
                        val wideCategory = WideScanLogic.classify(
                            item.name, item.mimeType, item.size,
                            item.dateAddedSec, nowSec, item.path,
                        ) ?: continue
                        category = wideCategory
                        reason = WideScanLogic.reasonFor(
                            wideCategory, item.size, item.dateAddedSec, nowSec, item.name,
                        )
                    }
                    else -> continue
                }
                val candidate = Candidate(
                    uriString = item.uri.toString(),
                    name = item.name,
                    category = category,
                    sizeBytes = item.size,
                    dateAddedSec = item.dateAddedSec,
                    backup = BackupStatus.UNKNOWN,
                    reason = reason,
                    durationMs = if (item.isVideo) item.durationMs else 0L,
                    relativePath = item.path,
                    isRecentScreenshot = isRecentShot,
                    trashable = isImageCollection || item.isVideo,
                )
                out += candidate
                foundBytes += candidate.sizeBytes
                if (category == CandidateCategory.DUPLICATE) {
                    dupPairs += candidate to item
                }
            }
        }

        // allowWide reaches the media collections too (v0.20): the
        // wide branch itself still refuses media rows (its isMedia
        // guard), so all this enables there is the leftover claim —
        // a photo sitting in a dead app's folder can be nominated
        // as a leftover, while the media rules above keep first
        // claim on anything they cover.
        classifyList(images, isImageCollection = true, isDownloadCollection = false, allowWide = wideAccess)
        classifyList(videos, isImageCollection = false, isDownloadCollection = false, allowWide = wideAccess)
        classifyList(downloads, isImageCollection = false, isDownloadCollection = true, allowWide = wideAccess)
        classifyList(wideNew, isImageCollection = false, isDownloadCollection = false, allowWide = wideAccess)

        // Duplicate content verification (v0.12, gap F1): hash ONLY
        // the duplicate-category items — the one place a claim was
        // still unverified — and let DuplicateLogic decide what the
        // hashes prove. Runs inside the scan's load, so the reading
        // happens on the scan's background thread; the process-wide
        // cache keeps later reloads from re-reading contents.
        if (dupPairs.isEmpty()) {
            // Classification was the last stage: this event
            // completes it (ScanProgressLogic.fraction).
            emit(
                ScanProgress(
                    ScanStage.CLASSIFY, examinedCount = examined,
                    foundCount = out.size, foundBytes = foundBytes,
                )
            )
            return CandidateLoad(out, failedRanges, attemptedRanges)
        }
        emit(
            ScanProgress(
                ScanStage.VERIFY, examinedCount = examined,
                foundCount = out.size, foundBytes = foundBytes,
                verifyDone = 0, verifyTotal = dupPairs.size,
            )
        )
        val hashes = HashMap<String, String?>(dupPairs.size)
        val buffer = ByteArray(HASH_BUFFER_SIZE)
        val digest = MessageDigest.getInstance("SHA-256")
        var done = 0
        fun recordProgress() {
            done++
            if (done % VERIFY_PROGRESS_INTERVAL == 0 || done == dupPairs.size) {
                emit(
                    ScanProgress(
                        ScanStage.VERIFY, examinedCount = examined,
                        foundCount = out.size, foundBytes = foundBytes,
                        verifyDone = done, verifyTotal = dupPairs.size,
                    )
                )
            }
        }

        val groups = dupPairs.groupBy { DupKey(it.second.name, it.second.size) }
        for ((key, group) in groups) {
            if (key.size > PREFIX_CHECK_THRESHOLD_BYTES && group.size > 1) {
                // Fast 8 KB prefix pre-check for large files: if a
                // member's first 8 KB hash is unique within its
                // (name, size) group, its full SHA-256 cannot match
                // any sibling — skip reading the remaining megabytes.
                val prefixes = ArrayList<String?>(group.size)
                val prefixCounts = HashMap<String, Int>(group.size)
                for ((_, raw) in group) {
                    val cached = hashCache[cacheKey(raw)]
                    if (cached != null) {
                        prefixes += null
                    } else {
                        val p = prefixHash(raw, digest, buffer)
                        prefixes += p
                        if (p != null) {
                            prefixCounts[p] = (prefixCounts[p] ?: 0) + 1
                        }
                    }
                }
                for (i in group.indices) {
                    val (candidate, raw) = group[i]
                    val p = prefixes[i]
                    hashes[candidate.uriString] = if (p != null && (prefixCounts[p] ?: 0) == 1) {
                        "prefix:$p"
                    } else {
                        contentHash(raw, digest, buffer)
                    }
                    recordProgress()
                }
            } else {
                for ((candidate, raw) in group) {
                    hashes[candidate.uriString] = contentHash(raw, digest, buffer)
                    recordProgress()
                }
            }
        }
        return CandidateLoad(
            DuplicateLogic.applyVerification(out, hashes),
            failedRanges, attemptedRanges,
        )
    }

    private fun cacheKey(item: RawItem): String =
        "${item.uri}|${item.size}|${item.dateModifiedSec}"

    private fun prefixHash(item: RawItem, digest: MessageDigest, buffer: ByteArray): String? {
        return try {
            resolver.openInputStream(item.uri)?.use { input ->
                digest.reset()
                var remaining = PREFIX_CHECK_BYTES
                while (remaining > 0) {
                    val read = input.read(buffer, 0, remaining)
                    if (read < 0) break
                    if (read > 0) {
                        digest.update(buffer, 0, read)
                        remaining -= read
                    }
                }
                EscapeHash.toHex(digest.digest())
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * SHA-256 of one item's contents, streamed in fixed-size
     * chunks — a large file is never held in memory, and the scan
     * only ever pays this for duplicate-group members. Null when
     * the content cannot be opened or read: that item then stays
     * honestly 「未確認」, never a guessed match.
     */
    private fun contentHash(item: RawItem, digest: MessageDigest, buffer: ByteArray): String? {
        val key = cacheKey(item)
        hashCache[key]?.let { return it }
        val hash = try {
            resolver.openInputStream(item.uri)?.use { input ->
                digest.reset()
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read > 0) digest.update(buffer, 0, read)
                }
                EscapeHash.toHex(digest.digest())
            }
        } catch (e: Exception) {
            null
        }
        if (hash != null) {
            if (hashCache.size >= MAX_HASH_CACHE_ENTRIES) hashCache.clear()
            hashCache[key] = hash
        }
        return hash
    }

    /**
     * Items currently in the OS trash (MediaStore trashed): images,
     * videos AND downloads (UX-02). The Downloads collection matters:
     * omakase's main targets are downloaded installers, and without
     * this query they landed in the trash invisibly — the Freed screen
     * showed neither their count nor a way to restore them.
     */
    fun loadTrashed(): List<Candidate> = loadTrashedLoad().candidates

    fun loadTrashedLoad(): TrashedLoad {
        val failedRanges = mutableListOf<String>()
        var attemptedRanges = 0
        attemptedRanges++
        val imagesOutcome = queryMedia(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, trashedOnly = true,
        )
        if (imagesOutcome.failed) failedRanges += "images"
        val images = imagesOutcome.items
        attemptedRanges++
        val videosOutcome = queryMedia(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, trashedOnly = true,
        )
        if (videosOutcome.failed) failedRanges += "videos"
        val videos = videosOutcome.items
        attemptedRanges++
        val downloadsOutcome = queryMedia(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, false, trashedOnly = true,
        )
        if (downloadsOutcome.failed) failedRanges += "downloads"
        val downloads = withoutMediaRows(downloadsOutcome.items, images, videos)
        val base = trashedCandidates(images, videos, downloads)
        // Trashed non-media files (v0.13): the wide kinds this app
        // itself may have trashed must be restorable from the Freed
        // screen. The Files query sees them too — keep only the
        // rows the three collections did not report (same id) and
        // only non-media ones (media is the collections' business).
        // Reading the trash needs no all-files grant: these are
        // items already in the OS trash, shown for restoring.
        val seenIds = HashSet<Long>(images.size + videos.size + downloads.size)
        for (item in images) seenIds.add(item.id)
        for (item in videos) seenIds.add(item.id)
        for (item in downloads) seenIds.add(item.id)
        attemptedRanges++
        val wideOutcome = queryFiles(trashedOnly = true)
        if (wideOutcome.failed) failedRanges += "files"
        val wideTrashed = wideOutcome.items.filter { item ->
            item.id !in seenIds &&
                !WideScanLogic.isMedia(item.name, item.mimeType)
        }
        return TrashedLoad(
            base + wideTrashedCandidates(wideTrashed),
            failedRanges, attemptedRanges,
        )
    }
}
