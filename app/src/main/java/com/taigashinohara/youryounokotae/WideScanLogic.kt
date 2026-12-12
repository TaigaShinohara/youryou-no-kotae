package com.taigashinohara.youryounokotae

import java.util.concurrent.TimeUnit

/**
 * The wide scan (v0.13, user instruction 2026-12-06: "ファイル
 * アプリのように、もっと広くスキャンできるように" — with an
 * opt-in permission path). Until v0.12 the app only ever looked at
 * the media collections (photos / videos / downloads). With the
 * user's all-files access grant (MANAGE_EXTERNAL_STORAGE, granted
 * in the OS settings — never requested at runtime, never required)
 * the scan also walks the MediaStore Files collection over the
 * whole shared storage and can nominate NON-media files: documents,
 * archives, and other large files.
 *
 * The lines this logic holds, all recorded in docs/FIX_v0.13.md:
 *
 * - No grant, no wide scan. The repository only queries the Files
 *   collection when the caller passes wideAccess = true, and the
 *   caller reads that from Environment.isExternalStorageManager().
 * - Media is not the wide scan's business. Image / video / audio
 *   rows are skipped here — the three media collections already
 *   cover them, and the wide scan never double-counts a photo.
 * - Other apps' areas stay untouched (concept v3's C, unchanged by
 *   the grant): anything under Android/ (data, obb, media alike)
 *   and anything inside a dot-folder is excluded, whatever its
 *   size. The grant widens what can be SEEN; it does not lift the
 *   code-fixed blacklist.
 * - Only MediaStore rows become candidates — which is exactly the
 *   set MediaStore can move to the trash. A file MediaStore does
 *   not know cannot be trashed through it, so it is never a
 *   candidate: seen, but not touched.
 * - Every wide kind is stage B (see Candidate.tier): an unknown
 *   file is decided one by one on Detail, never by omakase.
 *
 * Thresholds below are values the implementation set (in line
 * with the app's existing rules — 180 days is the old-download
 * rule's age), NOT user decisions; recorded as such in the fix doc.
 */
object WideScanLogic {

    /** An archive counts by size from this many bytes. */
    const val LARGE_ARCHIVE_BYTES = 50_000_000L

    /** A document counts by size from this many bytes (the large
     *  photo rule's threshold — a document that big is unusual). */
    const val LARGE_DOCUMENT_BYTES = 20_000_000L

    /** Any other non-media file counts only when truly large. */
    const val LARGE_OTHER_BYTES = 100_000_000L

    /** Partial/temp files (.tmp, .crdownload, .part, .bak, .log)
     *  qualify from 1 MB or after 7 days (Phase 3). */
    const val TEMP_FILE_BYTES = 1_000_000L
    const val TEMP_FILE_DAYS = 7L

    /** Age rule for documents and archives: the old-download
     *  rule's 180 days, applied to files of any folder. */
    const val OLD_FILE_DAYS = 180L

    private val TEMP_EXTS = setOf(
        "tmp", "temp", "crdownload", "part", "bak", "log",
    )

    private val ARCHIVE_EXTS = setOf(
        "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz",
    )

    private val DOCUMENT_EXTS = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "txt", "md", "csv", "rtf", "epub", "odt", "ods", "odp",
    )

    /** Extensions that are media whatever the mime column says —
     *  the media collections' territory, never the wide scan's. */
    private val MEDIA_EXTS = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif",
        "mp4", "mov", "mkv", "webm", "3gp", "avi",
        "mp3", "m4a", "aac", "flac", "ogg", "wav", "opus",
    )

    /** Lowercase extension without the dot; "" when there is none
     *  (or the name is a dotfile like ".nomedia"). */
    fun extensionOf(name: String): String {
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return ""
        return name.substring(dot + 1).lowercase()
    }

    fun isMediaMime(mimeType: String): Boolean =
        mimeType.startsWith("image/", ignoreCase = true) ||
            mimeType.startsWith("video/", ignoreCase = true) ||
            mimeType.startsWith("audio/", ignoreCase = true)

    /** Media by mime OR by extension (mime columns can be empty):
     *  such a file belongs to the media collections, not here. */
    fun isMedia(name: String, mimeType: String): Boolean =
        isMediaMime(mimeType) || extensionOf(name) in MEDIA_EXTS

    /**
     * The untouchable ranges, as a path test on MediaStore's
     * RELATIVE_PATH ("Download/", "Android/data/com.x/files/", …):
     * anything under the top-level Android/ folder (other apps'
     * internal data and app-media areas alike) and anything inside
     * a dot-folder (hidden / system-ish ranges). This is concept
     * v3's C for the wide scan — fixed in code, and the all-files
     * grant does not lift it.
     */
    fun isExcludedPath(relativePath: String): Boolean {
        val len = relativePath.length
        var i = 0
        var firstChecked = false
        while (i < len) {
            while (i < len && (relativePath[i] == '/' || relativePath[i] == '\\')) i++
            if (i >= len) break
            val start = i
            while (i < len && relativePath[i] != '/' && relativePath[i] != '\\') i++
            val segLen = i - start
            if (!firstChecked) {
                firstChecked = true
                if (segLen == 7 && relativePath.regionMatches(start, "Android", 0, 7, ignoreCase = true)) {
                    return true
                }
            }
            if (relativePath[start] == '.') return true
        }
        return false
    }

    /**
     * What kind of non-media file this is, by extension first and
     * mime second. Null for media (not the wide scan's business).
     * OTHER_FILE is the honest fallback: the kind is not claimed
     * to be anything more specific than "a file".
     */
    fun kindOf(name: String, mimeType: String): CandidateCategory? {
        if (isMedia(name, mimeType)) return null
        val ext = extensionOf(name)
        return when {
            ext == "apk" -> CandidateCategory.INSTALLER
            ext in ARCHIVE_EXTS -> CandidateCategory.ARCHIVE
            ext in DOCUMENT_EXTS -> CandidateCategory.DOCUMENT
            mimeType.equals("application/pdf", ignoreCase = true) ->
                CandidateCategory.DOCUMENT
            mimeType.equals("application/zip", ignoreCase = true) ||
                mimeType.equals("application/x-7z-compressed", ignoreCase = true) ||
                mimeType.equals("application/x-rar-compressed", ignoreCase = true) ||
                mimeType.equals("application/gzip", ignoreCase = true) ->
                CandidateCategory.ARCHIVE
            else -> CandidateCategory.OTHER_FILE
        }
    }

    /** True when the filename extension indicates a temporary,
     *  partial-download, backup, or log file (Phase 3). */
    fun isTempOrPartialFile(name: String): Boolean =
        extensionOf(name) in TEMP_EXTS

    /** True when [dateAddedSec] is strictly older than [days] days;
     *  an unknown date (0) is never considered old. */
    fun isOlderThanDays(dateAddedSec: Long, nowSec: Long, days: Long): Boolean =
        dateAddedSec in 1 until (nowSec - TimeUnit.DAYS.toSeconds(days))

    /** Old by the shared age rule; an unknown date (0) is never old. */
    fun isOld(dateAddedSec: Long, nowSec: Long): Boolean =
        isOlderThanDays(dateAddedSec, nowSec, OLD_FILE_DAYS)

    /**
     * The wide classification: the candidate category for one
     * non-media file, or null when it is not a candidate. A file
     * qualifies as an archive or a document when it is large for
     * its kind OR old; temporary/partial files qualify from 1 MB
     * or 7 days old; any other file qualifies only when truly large.
     * Installers are NOT decided here (the repository's extension
     * rule already claims .apk from every collection).
     */
    fun classify(
        name: String,
        mimeType: String,
        sizeBytes: Long,
        dateAddedSec: Long,
        nowSec: Long,
        relativePath: String,
    ): CandidateCategory? {
        if (sizeBytes <= 0L) return null
        if (name.startsWith(".")) return null
        if (isExcludedPath(relativePath)) return null
        val kind = kindOf(name, mimeType) ?: return null
        val old = isOld(dateAddedSec, nowSec)
        return when (kind) {
            CandidateCategory.ARCHIVE ->
                if (sizeBytes >= LARGE_ARCHIVE_BYTES || old) kind else null
            CandidateCategory.DOCUMENT ->
                if (sizeBytes >= LARGE_DOCUMENT_BYTES || old) kind else null
            CandidateCategory.OTHER_FILE -> when {
                sizeBytes >= LARGE_OTHER_BYTES -> kind
                isTempOrPartialFile(name) &&
                    (sizeBytes >= TEMP_FILE_BYTES || isOlderThanDays(dateAddedSec, nowSec, TEMP_FILE_DAYS)) -> kind
                else -> null
            }
            else -> null
        }
    }

    /** The candidate's one-line reason, matching its qualify rule. */
    fun reasonFor(
        category: CandidateCategory,
        sizeBytes: Long,
        dateAddedSec: Long,
        nowSec: Long,
        name: String = "",
    ): String = when (category) {
        CandidateCategory.ARCHIVE ->
            if (sizeBytes >= LARGE_ARCHIVE_BYTES) "大きな圧縮ファイルです"
            else "古い圧縮ファイルです"
        CandidateCategory.DOCUMENT ->
            if (sizeBytes >= LARGE_DOCUMENT_BYTES) "大きな書類です"
            else "古い書類です"
        CandidateCategory.OTHER_FILE ->
            if (isTempOrPartialFile(name)) "一時ファイル・ダウンロード途中のファイルです"
            else "大きなファイルです"
        else -> ""
    }
}
