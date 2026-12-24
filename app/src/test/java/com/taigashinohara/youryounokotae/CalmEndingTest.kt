package com.taigashinohara.youryounokotae

import android.Manifest
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** G7–G11 (docs/EXPERIENCE_GAP_v1.md). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1080dp-h2400dp")
class CalmEndingTest {

    private fun item(
        n: Int, category: CandidateCategory = CandidateCategory.LARGE_VIDEO,
        backup: BackupStatus = BackupStatus.UNKNOWN, durationMs: Long = 0L,
        original: Boolean = false, name: String = "file$n",
    ) = Candidate(
        "content://x/$n", name, category, 3_000_000_000L, 0L, backup, "理由",
        durationMs = durationMs, isDupOriginal = original,
    )

    private fun activity(vararg permissions: String): MainActivity {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(*permissions)
        return Robolectric.buildActivity(MainActivity::class.java).setup().get()
    }

    private fun views(v: View): List<View> =
        listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()

    private fun texts(v: View) = views(v).filterIsInstance<TextView>().map { it.text.toString() }
    private fun root(a: MainActivity): View = a.findViewById(android.R.id.content)

    private fun set(a: MainActivity, field: String, value: Any) =
        MainActivity::class.java.getDeclaredField(field).apply { isAccessible = true }.set(a, value)

    private fun approveManualTrash(a: MainActivity) =
        MainActivity::class.java.getDeclaredMethod(
            "onActivityResult", Int::class.java, Int::class.java, Intent::class.java,
        ).apply { isAccessible = true }.invoke(a, 2002, android.app.Activity.RESULT_OK, null)

    // G7
    @Test
    fun keptItemsAndOriginalsAreNotLuggage() {
        val all = listOf(item(1), item(2), item(3, original = true))
        assertEquals(listOf(all[0]), CandidateLogic.undecided(all, setOf("content://x/2")))
        assertEquals(
            "ぜんぶ、決め終わった",
            CharacterLogic.lineFor(CharacterMood.LIGHT, hasCandidates = true, hasUndecided = false),
        )
    }

    @Test
    fun keepingEverythingCalmsTheCharacter() {
        val a = activity(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        set(a, "allCandidates", listOf(item(1), item(2)))
        set(a, "hasScanned", true)
        views(root(a)).first { it.id == MainActivity.ID_NAV_DETAIL }.performClick()
        views(root(a)).first { it.id == MainActivity.ID_NAV_NOW }.performClick()
        assertTrue(texts(root(a)).any { it == "荷物が、たまっている" })
        val keep = MainActivity::class.java.getDeclaredMethod("markKept", String::class.java)
            .apply { isAccessible = true }
        keep.invoke(a, "content://x/1"); keep.invoke(a, "content://x/2")
        views(root(a)).first { it.id == MainActivity.ID_NAV_DETAIL }.performClick()
        views(root(a)).first { it.id == MainActivity.ID_NAV_NOW }.performClick()
        assertTrue(texts(root(a)).any { it == "ぜんぶ、決め終わった" })
    }

    // G8: the test device's media store is empty, so the reload after
    // the move leaves nothing to decide.
    @Test
    fun decidingTheLastOneByHandEndsOnNow() {
        val a = activity(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        Robolectric.buildContentProvider(EmptyMediaProvider::class.java).create("media")
        set(a, "hasScanned", true)
        set(a, "pendingMove", listOf(item(1)))
        approveManualTrash(a)
        assertNotNull(views(root(a)).firstOrNull { it.id == MainActivity.ID_LAST_MOVE })
        assertNotNull(views(root(a)).firstOrNull { it.id == MainActivity.ID_SCAN_BUTTON })
    }

    // G9
    @Test
    fun aVideoCanBePlayedAndAnInstallerCannotBeOpened() {
        val a = activity()
        val video = a.buildPreviewContent(item(1, durationMs = 5_000L), false) {}
        views(video).first { it.id == MainActivity.ID_OPEN_ITEM }.performClick()
        val sent = shadowOf(a).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, sent.action)
        assertEquals("content://x/1", sent.data.toString())
        assertTrue(sent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val apk = a.buildPreviewContent(item(2, CandidateCategory.INSTALLER, name = "a.apk"), false) {}
        assertNull(views(apk).firstOrNull { it.id == MainActivity.ID_OPEN_ITEM })
    }

    @Test
    fun theConfirmSheetListsEveryItemWithItsPicture() {
        val items = listOf(item(1), item(2), item(3, CandidateCategory.SCREENSHOT))
        val sheet = activity().buildConfirmContent(items)
        val rows = views(sheet).filterIsInstance<RecyclerView>()
            .flatMap { (it.adapter as OmakaseAdapter).rows }.map { it.uriString }
        assertEquals(items.map { it.uriString }.toSet(), rows.toSet())
        assertEquals(items.size, rows.size)
    }

    // G10
    @Test
    fun aScreenshotPickedByHandIsNotWarnedAbout() {
        val shot = listOf(item(1, CandidateCategory.SCREENSHOT))
        assertTrue(CandidateLogic.canProceed(shot, warningChecked = false, excludeRisky = false))
        assertFalse(texts(activity().buildConfirmContent(shot)).any { it.contains("バックアップなし") })
        // What is known to have no copy, and photos and videos, still stop.
        assertEquals(1, CandidateLogic.risky(listOf(item(2, CandidateCategory.SCREENSHOT, BackupStatus.NONE))).size)
        assertEquals(1, CandidateLogic.risky(listOf(item(3, CandidateCategory.LARGE_PHOTO))).size)
    }

    // G11
    @Test
    fun pickedPhotosAreNotCalledAllPhotos() {
        val a = activity(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        assertTrue(texts(root(a)).any { it == "見えている範囲：選んだ写真と動画だけ" })
        assertNotNull(views(root(a)).firstOrNull { it.id == MainActivity.ID_PICK_MEDIA })
        assertEquals(
            "選んだ中には、何もない",
            CharacterLogic.lineFor(CharacterMood.LIGHT, hasCandidates = false, partialAccess = true),
        )
    }

    @Test
    fun fullAccessIsNotCalledPicked() {
        val a = activity(
            Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        assertTrue(texts(root(a)).any { it == "見えている範囲：写真・動画" })
        assertNull(views(root(a)).firstOrNull { it.id == MainActivity.ID_PICK_MEDIA })
    }
}

class EmptyMediaProvider : android.content.ContentProvider() {
    override fun onCreate() = true
    override fun query(
        uri: android.net.Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): android.database.Cursor = android.database.MatrixCursor(projection ?: arrayOf("_id"))
    override fun getType(uri: android.net.Uri): String? = null
    override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
    override fun delete(uri: android.net.Uri, s: String?, a: Array<out String>?) = 0
    override fun update(
        uri: android.net.Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?,
    ) = 0
}
