package com.taigashinohara.youryounokotae

/**
 * Leftover-folder detection (v0.20, Mix Cleaner gap M1 — the part
 * of its "junk / leftover" claim this app did not cover).
 *
 * When an app is uninstalled, a folder it kept in shared storage
 * sometimes stays behind: typically a top-level folder named
 * exactly like the app's package (`com.example.app/`). Files
 * inside such a folder are nobody's business anymore — but "the
 * package is gone" is all this logic can actually prove, so the
 * wording stays a possibility （かもしれません), never a claim,
 * and the category is stage B: decided one by one on Detail,
 * never by omakase.
 *
 * The lines this logic holds:
 *
 * - Wide scan only. The caller passes rows in only when the
 *   user's all-files grant is in hand (same gate as every other
 *   wide kind), and [installedPackages] is the device's real
 *   installed set, read on the scan thread.
 * - Only the TOP folder of a file's relative path is judged: a
 *   package-named folder nested deeper is some other app's or
 *   the user's own filing, not an uninstall remnant.
 * - The untouchable ranges stay untouchable: [WideScanLogic]'s
 *   exclusion (Android/, dot-folders) is applied first, so a
 *   leftover claim can never reach into another app's area.
 * - A folder that merely LOOKS like a package name but whose app
 *   is still installed is not a leftover — it is that app's
 *   living folder, and it is never nominated from here. And an
 *   EMPTY installed set claims nothing at all: it means the set
 *   could not be read, and an unverified "gone" is not a claim
 *   this app makes.
 * - Empty folders themselves are NOT candidates: MediaStore's
 *   Files collection does not reliably report directory rows,
 *   and a candidate this app cannot move to the trash through
 *   MediaStore would break the wide scan's founding rule (only
 *   MediaStore rows become candidates). What is nominated is the
 *   leftover folder's CONTENT — ordinary files, trashable like
 *   any other wide candidate. Recorded in docs/FIX_v0.20.md.
 */
object LeftoverLogic {

    /** A package name's shape: at least two dot-separated
     *  segments, each starting with a lowercase letter and made
     *  of lowercase letters, digits and underscores — the form
     *  Android package names actually take. A folder named any
     *  other way (a person's own "Photos2024", say) is not read
     *  as an app's remnant. */
    fun isPackageLikeFolder(name: String): Boolean {
        val len = name.length
        if (len < 3) return false
        var segments = 0
        var i = 0
        while (i < len) {
            val first = name[i]
            if (first !in 'a'..'z') return false
            i++
            while (i < len) {
                val ch = name[i]
                if (ch == '.') break
                if (ch !in 'a'..'z' && ch !in '0'..'9' && ch != '_') return false
                i++
            }
            segments++
            if (i < len) {
                // Consume '.'; must not end with a trailing dot.
                i++
                if (i == len) return false
            }
        }
        return segments >= 2
    }

    /** The top-level folder of a MediaStore relative path
     *  ("com.example.app/files/" → "com.example.app"), or "" when
     *  the file sits at the storage root (no folder to judge). */
    fun topFolderOf(relativePath: String): String {
        val len = relativePath.length
        var start = 0
        while (start < len && (relativePath[start] <= ' ' || relativePath[start] == '/' || relativePath[start] == '\\')) {
            start++
        }
        if (start >= len) return ""
        var end = start
        while (end < len && relativePath[end] != '/' && relativePath[end] != '\\') {
            end++
        }
        while (end > start && relativePath[end - 1] <= ' ') {
            end--
        }
        return if (start == 0 && end == len) relativePath else relativePath.substring(start, end)
    }

    /**
     * The leftover folder a file lives in, or null when the file
     * is not a leftover candidate: no top folder, an excluded
     * range, a folder that is not package-shaped, or a package
     * that is still installed.
     */
    fun leftoverFolderOf(
        relativePath: String,
        installedPackages: Set<String>,
    ): String? {
        // An empty installed set means "could not be read", not
        // "nothing is installed": a real device always has apps,
        // and judging against an unread set would dress every
        // living app's folder up as a remnant. No set, no claim.
        if (installedPackages.isEmpty()) return null
        if (relativePath.isBlank()) return null
        if (WideScanLogic.isExcludedPath(relativePath)) return null
        val top = topFolderOf(relativePath)
        if (top.isEmpty()) return null
        if (!isPackageLikeFolder(top)) return null
        if (top in installedPackages) return null
        return top
    }

    /** True when [relativePath]'s file is a leftover candidate. */
    fun isLeftover(
        relativePath: String,
        installedPackages: Set<String>,
    ): Boolean = leftoverFolderOf(relativePath, installedPackages) != null

    /** The candidate's one-line reason: names the folder, and
     *  claims only what was proven — the app is not installed. */
    fun reasonFor(folder: String): String =
        "「$folder」は、もう入っていないアプリの残りフォルダかもしれません"
}
