package com.taigashinohara.youryounokotae

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * G4–G6 (docs/EXPERIENCE_GAP_v1.md): what was moved in one step comes
 * back in one step, the result says where free space is really made,
 * and the buttons name what they do.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1080dp-h2400dp")
class UndoMoveTest {

    private lateinit var activity: MainActivity
    private val root: View get() = activity.findViewById(android.R.id.content)

    @Before
    fun setUp() {
        TrashingProvider.trashed.clear()
        TrashingProvider.asked = emptyList()
        // Material's one Snackbar queue is static: a message left by an
        // earlier test's activity would hold this test's back forever.
        Class.forName("com.google.android.material.snackbar.SnackbarManager")
            .getDeclaredField("snackbarManager").apply { isAccessible = true }.set(null, null)
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(
            Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
        )
        Robolectric.buildContentProvider(TrashingProvider::class.java).create("media")
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    }

    private fun views(v: View): List<View> =
        listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()

    private fun byId(id: Int): View? = views(root).firstOrNull { it.id == id }

    private fun texts(v: View = root) = views(v).filterIsInstance<TextView>().map { it.text.toString() }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    /** The OS dialog's answer; on OK the provider applies the request. */
    private fun answer(code: Int, request: Int) {
        if (code == Activity.RESULT_OK) TrashingProvider.apply()
        MainActivity::class.java.getDeclaredMethod(
            "onActivityResult", Int::class.java, Int::class.java, Intent::class.java,
        ).apply { isAccessible = true }.invoke(activity, request, code, null)
        settle()
    }

    private fun omakase() {
        byId(MainActivity.ID_SCAN_BUTTON)!!.performClick()
        val end = System.currentTimeMillis() + 20_000
        while (byId(MainActivity.ID_OMAKASE_BUTTON) == null) {
            check(System.currentTimeMillis() < end) { "scan did not finish" }
            settle(); Thread.sleep(20)
        }
        byId(MainActivity.ID_OMAKASE_BUTTON)!!.performClick()
        settle()
        val sheet = ShadowDialog.getLatestDialog()!!.window!!.decorView
        views(sheet).first { it is TextView && it.text.toString() == "ゴミ箱へ移す" }.performClick()
        settle()
        assertEquals(setOf(1L, 2L), TrashingProvider.asked.toSet())
        answer(Activity.RESULT_OK, OMAKASE)
    }

    @Test
    fun omakaseCanBeTakenBackInOneStep() {
        omakase()
        assertNotNull(byId(MainActivity.ID_LAST_MOVE))
        assertTrue(texts().any { it.startsWith("2件をゴミ箱へ移したよ") })

        byId(MainActivity.ID_UNDO_MOVE)!!.performClick()
        assertEquals(setOf(1L, 2L), TrashingProvider.asked.toSet())
        answer(Activity.RESULT_OK, UNTRASH)

        assertTrue(TrashingProvider.trashed.isEmpty())
        assertNull(byId(MainActivity.ID_LAST_MOVE))
        assertNotNull("undo returns to the screen it was asked on", byId(MainActivity.ID_SCAN_BUTTON))
    }

    @Test
    fun cancelledUndoKeepsTheWayBack() {
        omakase()
        byId(MainActivity.ID_UNDO_MOVE)!!.performClick()
        answer(Activity.RESULT_CANCELED, UNTRASH)
        assertEquals(setOf(1L, 2L), TrashingProvider.trashed)
        assertNotNull(byId(MainActivity.ID_UNDO_MOVE))
    }

    @Test
    fun undoAfterTheTrashWasEmptiedSaysSo() {
        omakase()
        TrashingProvider.trashed.clear()
        TrashingProvider.asked = emptyList()
        byId(MainActivity.ID_UNDO_MOVE)!!.performClick()
        settle()
        assertTrue("nothing may be claimed restored", TrashingProvider.asked.isEmpty())
        assertNull(byId(MainActivity.ID_LAST_MOVE))
        assertTrue(texts().any { it == activity.getString(R.string.undo_gone) })
    }

    @Test
    fun trashScreenRestoresTogetherAndShowsWhereToEmpty() {
        omakase()
        byId(MainActivity.ID_SEE_TRASH)!!.performClick()
        settle()
        assertTrue(texts().any { it == activity.getString(R.string.empty_trash_how) })
        byId(MainActivity.ID_OPEN_STORAGE_SETTINGS)!!.performClick()
        assertEquals(
            Settings.ACTION_INTERNAL_STORAGE_SETTINGS, shadowOf(activity).nextStartedActivity.action,
        )
        TrashingProvider.asked = emptyList()
        assertTrue(texts().any { it == "2件をまとめて復元" })
        byId(MainActivity.ID_RESTORE_ALL_BUTTON)!!.performClick()
        assertEquals(setOf(1L, 2L), TrashingProvider.asked.toSet())
        answer(Activity.RESULT_OK, UNTRASH)
        assertTrue(TrashingProvider.trashed.isEmpty())
        assertNull(byId(MainActivity.ID_RESTORE_ALL_BUTTON))
        assertNull("an empty trash needs no way to empty it", byId(MainActivity.ID_OPEN_STORAGE_SETTINGS))
    }

    private companion object {
        const val UNTRASH = 2004
        const val OMAKASE = 2005
    }
}

/** Two old screenshots that a trash request really moves. */
class TrashingProvider : ContentProvider() {

    companion object {
        val trashed = mutableSetOf<Long>()
        var asked: List<Long> = emptyList()
        private var toTrash = true
        fun apply() { if (toTrash) trashed += asked else trashed -= asked.toSet() }
    }

    override fun onCreate(): Boolean = true

    @Suppress("DEPRECATION")
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != "create_trash_request") return null
        val clip = extras!!.getParcelable<ClipData>("clip_data")!!
        asked = (0 until clip.itemCount).map { ContentUris.parseId(clip.getItemAt(it).uri) }
        toTrash = extras.getParcelable<ContentValues>("content_values")!!
            .getAsInteger(MediaStore.MediaColumns.IS_TRASHED) == 1
        return Bundle().apply {
            putParcelable("result", PendingIntent.getActivity(
                context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE,
            ))
        }
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor {
        val columns = projection!!.map { it }.toTypedArray()
        val cursor = MatrixCursor(columns)
        if (!uri.toString().contains("/images/")) return cursor
        val onlyTrashed =
            queryArgs?.getInt(MediaStore.QUERY_ARG_MATCH_TRASHED) == MediaStore.MATCH_ONLY
        for (id in 1L..2L) {
            if ((id in trashed) != onlyTrashed) continue
            val values = mapOf<String, Any>(
                MediaStore.MediaColumns._ID to id,
                MediaStore.MediaColumns.DISPLAY_NAME to "Screenshot_$id.png",
                MediaStore.MediaColumns.SIZE to 5_000L + id,
                MediaStore.MediaColumns.DATE_ADDED to 1_700_000_000L,
                MediaStore.MediaColumns.RELATIVE_PATH to "Pictures/Screenshots/",
                MediaStore.MediaColumns.MIME_TYPE to "image/png",
            )
            cursor.addRow(columns.map { values[it] ?: 0L }.toTypedArray())
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor = query(uri, projection, null, null)

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0
}
