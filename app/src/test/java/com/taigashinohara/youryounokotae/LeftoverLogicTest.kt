package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.20 (Mix Cleaner gap M1): leftover-folder detection. The
 * claims pinned here are the honest ones: a package-shaped top
 * folder whose app is verifiably NOT installed is a leftover;
 * anything else — a still-installed app's folder, a person's own
 * folder name, the untouchable ranges — is not, ever.
 */
class LeftoverLogicTest {

    private val installed = setOf(
        "com.example.alive",
        "jp.co.someapp",
        "com.taigashinohara.youryounokotae",
    )

    @Test
    fun packageLikeShape() {
        assertTrue(LeftoverLogic.isPackageLikeFolder("com.example.gone"))
        assertTrue(LeftoverLogic.isPackageLikeFolder("jp.co.someapp"))
        assertTrue(LeftoverLogic.isPackageLikeFolder("a.b"))
        // Not package-shaped: single segment, uppercase, spaces,
        // a leading digit, a trailing dot.
        assertFalse(LeftoverLogic.isPackageLikeFolder("Download"))
        assertFalse(LeftoverLogic.isPackageLikeFolder("Com.Example.App"))
        assertFalse(LeftoverLogic.isPackageLikeFolder("my photos"))
        assertFalse(LeftoverLogic.isPackageLikeFolder("1com.example"))
        assertFalse(LeftoverLogic.isPackageLikeFolder("com.example."))
        assertFalse(LeftoverLogic.isPackageLikeFolder(""))
    }

    @Test
    fun topFolderOfPath() {
        assertEquals("com.example.gone", LeftoverLogic.topFolderOf("com.example.gone/files/"))
        assertEquals("com.example.gone", LeftoverLogic.topFolderOf("com.example.gone/"))
        assertEquals("Download", LeftoverLogic.topFolderOf("Download/sub/"))
        assertEquals("", LeftoverLogic.topFolderOf(""))
        assertEquals("", LeftoverLogic.topFolderOf("/"))
    }

    @Test
    fun uninstalledPackageFolderIsLeftover() {
        assertEquals(
            "com.example.gone",
            LeftoverLogic.leftoverFolderOf("com.example.gone/cache/", installed),
        )
        assertTrue(LeftoverLogic.isLeftover("com.example.gone/", installed))
    }

    @Test
    fun installedPackageFolderIsNotLeftover() {
        // The app is still here: its folder is a living folder,
        // never a remnant, however package-shaped it looks.
        assertNull(LeftoverLogic.leftoverFolderOf("com.example.alive/files/", installed))
        assertFalse(LeftoverLogic.isLeftover("jp.co.someapp/data/", installed))
    }

    @Test
    fun plainFoldersAreNotLeftovers() {
        assertNull(LeftoverLogic.leftoverFolderOf("Download/", installed))
        assertNull(LeftoverLogic.leftoverFolderOf("Pictures/Screenshots/", installed))
        assertNull(LeftoverLogic.leftoverFolderOf("", installed))
    }

    @Test
    fun untouchableRangesStayUntouchable() {
        // Android/ is another app's area whatever the folder is
        // named; a dot-folder is a hidden range. The wide scan's
        // code-fixed exclusion wins over the leftover claim.
        assertNull(LeftoverLogic.leftoverFolderOf("Android/data/com.example.gone/", installed))
        assertNull(LeftoverLogic.leftoverFolderOf(".hidden/com.example.gone/", installed))
    }

    @Test
    fun emptyInstalledSetClaimsNothing() {
        // An empty set means the installed list could not be
        // read — not that nothing is installed. Judging against
        // it would claim living apps' folders as remnants, so an
        // empty set claims nothing at all.
        assertNull(LeftoverLogic.leftoverFolderOf("com.example.gone/", emptySet()))
        assertFalse(LeftoverLogic.isLeftover("com.example.gone/", emptySet()))
    }

    @Test
    fun reasonNamesTheFolderAsPossibility() {
        val reason = LeftoverLogic.reasonFor("com.example.gone")
        assertTrue(reason.contains("com.example.gone"))
        assertTrue(reason.contains("かもしれません"))
    }
}
