package com.taigashinohara.youryounokotae

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The three gaps found on 2026-12-24 (docs/EXPERIENCE_GAP_v1.md, G1–G3),
 * with the same files the emulator had: one photo in Download/ that
 * MediaStore lists in two collections, a contract, an installer and an
 * old screenshot.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrashableTest {

    private lateinit var repo: MediaStoreRepository

    @Before
    fun setUp() {
        Robolectric.buildContentProvider(OneFileTwoListsProvider::class.java).create("media")
        repo = MediaStoreRepository(RuntimeEnvironment.getApplication().contentResolver)
    }

    @Test
    fun onePhotoListedTwiceIsNotItsOwnDuplicate() {
        val all = repo.loadCandidates(wideAccess = true)
        assertTrue(all.none { it.category == CandidateCategory.DUPLICATE })
        assertTrue(all.none { it.name == "family_photo.png" })
    }

    @Test
    fun oneTrashedPhotoIsListedOnceAndRestorable() {
        val photo = repo.loadTrashed().single { it.name == "family_photo.png" }
        assertEquals(CandidateCategory.LARGE_PHOTO, photo.category)
        assertTrue(photo.trashable)
    }

    @Test
    fun omakaseHoldsOnlyWhatAndroidAccepts() {
        val all = repo.loadCandidates(wideAccess = true)
        val targets = CandidateLogic.omakaseTargets(all, emptySet())
        assertEquals(listOf("Screenshot_old.png"), targets.map { it.name })
        assertTrue(targets.all { it.uriString.contains("/images/media/") })
    }

    @Test
    fun documentsAndInstallersStayVisibleForCheckingOneByOne() {
        val byName = repo.loadCandidates(wideAccess = true).associateBy { it.name }
        for (name in listOf("contract.pdf", "setup.apk")) {
            val c = byName.getValue(name)
            assertFalse("$name must not be offered for the trash", c.trashable)
            assertEquals(Tier.B, c.tier)
        }
    }

    @Test
    fun trashedDocumentsAreNotOfferedForRestoring() {
        assertFalse(repo.loadTrashed().single { it.name == "contract.pdf" }.trashable)
    }

    @Test
    fun oldDownloadIsNeverOmakaseByAgeAlone() {
        val c = Candidate(
            "content://media/external/images/media/9", "receipt.png",
            CandidateCategory.OLD_DOWNLOAD, 1L, 0L, BackupStatus.UNKNOWN, "reason",
        )
        assertEquals(Tier.B, c.tier)
        assertFalse(c.isOmakaseSafe)
    }
}

/** One row set per collection; ids are shared the way MediaStore shares
 *  them, and trashed queries get the same rows. */
class OneFileTwoListsProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor {
        val columns = projection!!.map { it }.toTypedArray()
        val cursor = MatrixCursor(columns)
        val old = System.currentTimeMillis() / 1000 - 300L * 86_400L
        fun row(id: Long, name: String, path: String, mime: String) {
            val values = mapOf<String, Any>(
                MediaStore.MediaColumns._ID to id,
                MediaStore.MediaColumns.DISPLAY_NAME to name,
                MediaStore.MediaColumns.SIZE to 300_000L,
                MediaStore.MediaColumns.DATE_ADDED to old,
                MediaStore.MediaColumns.DATE_MODIFIED to old,
                MediaStore.MediaColumns.RELATIVE_PATH to path,
                MediaStore.MediaColumns.MIME_TYPE to mime,
            )
            cursor.addRow(columns.map { values[it] ?: 0L }.toTypedArray())
        }
        val list = uri.toString()
        if (list.contains("/images/")) {
            row(19, "Screenshot_old.png", "Pictures/Screenshots/", "image/png")
        }
        if (list.contains("/images/") || list.contains("/downloads")) {
            row(21, "family_photo.png", "Download/", "image/png")
        }
        if (list.contains("/downloads")) {
            row(22, "contract.pdf", "Download/", "application/pdf")
            row(23, "setup.apk", "Download/", "application/vnd.android.package-archive")
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor = query(uri, projection, null, null)

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val same = File.createTempFile("same", ".bin").apply { writeText("same") }
        return ParcelFileDescriptor.open(same, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0
}
