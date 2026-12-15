package com.taigashinohara.youryounokotae

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.R as MaterialR
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * JVM screen verification (no emulator in this VM): the activity builds,
 * the three screens switch, and no screen collapses to zero height
 * (the Migakeru blank-screen failure mode).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityTest {

    private fun allText(root: View): List<String> {
        val out = mutableListOf<String>()
        fun walk(v: View) {
            if (v is TextView) out += v.text.toString()
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    private fun findById(root: View, id: Int): View? {
        if (root.id == id) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findById(root.getChildAt(i), id)?.let { return it }
            }
        }
        return null
    }

    private fun findAll(root: View, cls: Class<*>): List<View> {
        val out = mutableListOf<View>()
        fun walk(v: View) {
            if (cls.isInstance(v)) out += v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    private fun findByContentDescription(root: View, part: String): View? {
        if (root.contentDescription?.toString()?.contains(part) == true) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findByContentDescription(root.getChildAt(i), part)?.let { return it }
            }
        }
        return null
    }

    private fun findButtonWithText(root: View, text: String): View? =
        findAll(root, TextView::class.java)
            .firstOrNull { (it as TextView).text.toString() == text }

    @Test
    fun launchesAndShowsPermissionGateOrNow() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2400)
        assertTrue("root must not collapse", root.height > 0)
        val content = findById(root, MainActivity.ID_CONTENT)
        assertTrue("content area must have height", (content?.height ?: 0) > 0)
        val texts = allText(root)
        assertTrue(texts.any { it.contains("容量のこたえ") })
        // Bottom navigation for the three v3 screens is always present.
        assertTrue(findById(root, MainActivity.ID_NAV_NOW) != null)
        assertTrue(findById(root, MainActivity.ID_NAV_DETAIL) != null)
        assertTrue(findById(root, MainActivity.ID_NAV_FREED) != null)
        // The character is on the front screen (gate and Now alike).
        assertTrue(findAll(root, CharacterView::class.java).isNotEmpty())
    }

    @Test
    fun navigationSwitchesScreens() {
        grantMediaPermissions()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        // v0.10: Detail before the first scan is NOT an empty list —
        // it says nothing has been scanned yet and offers the scan
        // right there. The candidate list (and its sleeping-apps
        // note) appears only after a scan.
        findById(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        val detailTexts = allText(root)
        assertTrue(detailTexts.any { it.contains("まだスキャンしていません") })
        assertTrue(findById(root, MainActivity.ID_SCAN_BUTTON) != null)
        assertFalse(detailTexts.any { it.contains("眠ったアプリ") })

        findById(root, MainActivity.ID_NAV_FREED)!!.performClick()
        val freedTexts = allText(root)
        // UX-01: the cumulative number is labeled by what it counts —
        // what this app moved to the trash — not the old claim.
        assertTrue(freedTexts.any { it.contains("ゴミ箱へ移した量") })
        assertFalse(freedTexts.any { it.contains("本当に空いた") })
        assertTrue(freedTexts.any { it.contains("ゴミ箱の中") })

        findById(root, MainActivity.ID_NAV_NOW)!!.performClick()
        val nowTexts = allText(root)
        // v0.10: Now's hero is the big scan button, and the pre-scan
        // line honestly says nothing has been looked at yet. Omakase
        // is not on Now anymore — it lives at the top of Detail.
        assertTrue(nowTexts.any { it.contains("まだ見ていないよ") })
        assertTrue(findById(root, MainActivity.ID_SCAN_BUTTON) != null)
        assertFalse(nowTexts.any { it.contains("おまかせで空ける") })
        // MINIMAL_AUDIT_v2 (noise #1): no 「詳細を見る」 button — the
        // bottom navigation's 詳細 item is the one canonical path.
        assertFalse(nowTexts.any { it.contains("詳細を見る") })
        assertTrue(findById(root, MainActivity.ID_OMAKASE_BUTTON) == null)
        assertTrue(findAll(root, CharacterView::class.java).isNotEmpty())
    }

    private fun grantMediaPermissions() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        )
    }

    /** The scan runs on a background thread and posts its result to
     *  the main looper; pump the looper while waiting for it. */
    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("timed out waiting for: $what", condition())
    }

    @Test
    fun scanFromHomeLandsOnDetailWithOmakaseAtTop() {
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        // Home: the scan button is the hero; omakase is not here.
        assertTrue(findById(root, MainActivity.ID_SCAN_BUTTON) != null)
        assertTrue(findById(root, MainActivity.ID_OMAKASE_BUTTON) == null)

        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        // The scan finishes by itself and lands on the list.
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("スクショ") }
        }
        // The seeded screenshot is listed by category, omakase sits
        // at the top of Detail (its one and only place), and the
        // rescan path is at the end of the same screen.
        assertTrue(findById(root, MainActivity.ID_OMAKASE_BUTTON) != null)
        assertTrue(findById(root, MainActivity.ID_RESCAN_BUTTON) != null)
        assertTrue(allText(root).any { it.contains("もう一度スキャンする") })
        assertFalse(allText(root).any { it.contains("まだスキャンしていません") })

        // Back on Now, even with omakase targets in hand, the button
        // stays on Detail — Now keeps only the scan button.
        findById(root, MainActivity.ID_NAV_NOW)!!.performClick()
        assertTrue(findById(root, MainActivity.ID_SCAN_BUTTON) != null)
        assertTrue(findById(root, MainActivity.ID_OMAKASE_BUTTON) == null)
    }

    @Test
    fun scanFromDetailPromptLandsOnList() {
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        findById(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        assertTrue(allText(root).any { it.contains("まだスキャンしていません") })
        // The scan can start from Detail's prompt, no trip back to Now.
        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan from Detail prompt") {
            allText(root).any { it.contains("スクショ") }
        }
        assertTrue(findById(root, MainActivity.ID_OMAKASE_BUTTON) != null)
    }

    @Test
    fun scanWithNoCandidatesShowsEmptyListNotPrompt() {
        grantMediaPermissions()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("empty scan to land on Detail") {
            allText(root).any { it.contains("候補はまだありません") }
        }
        // Scanned, but nothing found: the empty list, not the
        // not-scanned prompt, and no omakase button.
        assertFalse(allText(root).any { it.contains("まだスキャンしていません") })
        assertTrue(findById(root, MainActivity.ID_OMAKASE_BUTTON) == null)
        assertTrue(findById(root, MainActivity.ID_RESCAN_BUTTON) != null)
    }

    @Test
    fun confirmSheetSeparatesRiskyAndRequiresCheck() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val risky = Candidate(
            "content://x/1", "movie.mp4", CandidateCategory.LARGE_VIDEO,
            500_000_000, 0L, BackupStatus.UNKNOWN, "大きな動画です",
        )
        val safe = Candidate(
            "content://x/2", "photo.jpg", CandidateCategory.LARGE_PHOTO,
            30_000_000, 0L, BackupStatus.CONFIRMED, "大きな写真です",
        )
        val sheet = activity.buildConfirmContent(listOf(risky, safe))
        val texts = allText(sheet)
        // MINIMAL_AUDIT_v2 (noise #2): no 「ゴミ箱へ入れるもの」
        // heading — it only restated the ［ゴミ箱へ入れる］ action.
        assertFalse(texts.any { it.contains("ゴミ箱へ入れるもの") })
        assertTrue(texts.any { it.contains("バックアップなし／不明") })
        assertTrue(texts.any { it.contains("30日を過ぎると戻せません") })
        // Concept v3: permanent deletion is gone from the app entirely.
        assertFalse(texts.any { it.contains("完全削除") })
        assertEquals(
            listOf(false, true),
            listOf(
                CandidateLogic.canProceed(listOf(risky, safe), warningChecked = false, excludeRisky = false),
                CandidateLogic.canProceed(listOf(risky, safe), warningChecked = true, excludeRisky = false),
            ),
        )
    }

    @Test
    fun omakaseSheetShowsBreakdownAndPeekableNames() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val targets = listOf(
            Candidate(
                "content://x/1", "app.apk", CandidateCategory.INSTALLER,
                50_000_000, 0L, BackupStatus.UNKNOWN, "ダウンロードしたインストーラです",
            ),
            Candidate(
                "content://x/2", "Screenshot_1.png", CandidateCategory.SCREENSHOT,
                10_000_000, 0L, BackupStatus.UNKNOWN, "スクリーンショットです",
            ),
        )
        val sheet = activity.buildOmakaseContent(targets)
        val texts = allText(sheet)
        // The total first: count + size, then the action.
        assertTrue(texts.any { it.contains("2件") })
        assertTrue(texts.any { it == "空ける" })
        // UX-03(b): the per-kind breakdown is on the sheet.
        assertTrue(texts.any { it.contains("インストーラ　1件") })
        assertTrue(texts.any { it.contains("スクショ　1件") })
        // UX-07: the reassurance names the 30 days.
        assertTrue(texts.any { it.contains("30日は戻せます") })
        // v0.7: one short line announces the OS confirmation screen
        // that follows, so it never feels sudden.
        assertTrue(texts.any { it.contains("このあと Android の確認画面が出ます") })
        // UX-03(a) + v0.7: the items themselves stay hidden behind
        // the 「中身を見る」 toggle — the 2-tap flow is unchanged —
        // but the thumbnail list's data covers EVERY target (URI,
        // name, size, kind), so all of them can be checked here.
        val namesBox = findById(sheet, MainActivity.ID_OMAKASE_NAMES)
        assertTrue(namesBox != null)
        assertFalse(namesBox!!.visibility == View.VISIBLE)
        val list = findById(sheet, MainActivity.ID_OMAKASE_LIST) as RecyclerView
        val adapter = list.adapter as OmakaseAdapter
        assertEquals(targets.size, adapter.itemCount)
        assertEquals(
            targets.map { it.uriString },
            adapter.rows.map { it.uriString },
        )
        val toggle = findAll(sheet, TextView::class.java)
            .firstOrNull { (it as TextView).text.toString() == "中身を見る" }
        assertTrue(toggle != null)
        toggle!!.performClick()
        assertTrue(namesBox.visibility == View.VISIBLE)
        // Once open and laid out, the visible rows render the actual
        // names (rows beyond the window bind on scroll).
        sheet.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        sheet.layout(0, 0, 1080, 2400)
        val openTexts = allText(sheet)
        assertTrue(openTexts.any { it.contains("app.apk") })
        assertTrue(openTexts.any { it.contains("Screenshot_1.png") })
        // And still no permanent-delete path.
        assertFalse(texts.any { it.contains("完全削除") })
    }

    @Test
    fun omakaseContentListHoldsAllTargetsAtDeviceScale() {
        // The user's device case (423 screenshots): the sheet's list
        // must hold all 423 rows as data — no sampling, no cap — so
        // the user can scroll through every item before the OS dialog.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val targets = (1..423).map { i ->
            Candidate(
                "content://media/external/images/media/$i", "Screenshot_$i.png",
                CandidateCategory.SCREENSHOT, i * 1_000L, 0L,
                BackupStatus.UNKNOWN, "スクリーンショットです",
            )
        }
        val sheet = activity.buildOmakaseContent(targets)
        val texts = allText(sheet)
        assertTrue(texts.any { it.contains("423件") })
        val list = findById(sheet, MainActivity.ID_OMAKASE_LIST) as RecyclerView
        val adapter = list.adapter as OmakaseAdapter
        assertEquals(423, adapter.itemCount)
        assertEquals("content://media/external/images/media/423", adapter.rows.last().uriString)
        assertEquals("Screenshot_423.png", adapter.rows.last().name)
        // The list height is capped, so the sheet's total and actions
        // stay reachable no matter how many targets there are.
        assertTrue(list.layoutParams.height <=
            (OmakaseAdapter.MAX_LIST_HEIGHT_DP * activity.resources.displayMetrics.density).toInt())
    }

    @Test
    fun storageFigureShowsBarAndGbCaption() {
        // v0.8: the Now figure — one bar over the whole storage, the
        // freeable slice inside the used part. v0.15 (the user's
        // on-device request): the caption states real GB amounts —
        // used / total, plus the freeable amount — instead of the
        // percents it used to carry; the bar and the caption's
        // small, subordinate place are unchanged.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val shares = StorageLogic.shares(
            totalBytes = 100_000_000_000L,
            usedBytes = 62_000_000_000L,
            freeableBytes = 8_000_000_000L,
        )!!
        val figure = activity.buildStorageFigure(shares)
        val bar = findById(figure, MainActivity.ID_STORAGE_BAR) as StorageBarView
        assertEquals(0.62, bar.shares!!.usedRatio, 1e-9)
        assertEquals(0.08, bar.shares!!.freeableRatio, 1e-9)
        val texts = allText(figure)
        assertTrue(texts.any { it.contains("使用中 62.0 GB / 全体 100.0 GB") })
        assertTrue(texts.any { it.contains("空けられる分 約8.0 GB") })
        // No percent survives in the figure's visible text.
        assertFalse(texts.any { it.contains("%") })
        // The bar carries the same GB facts for accessibility.
        assertTrue(bar.contentDescription.contains("使用中62.0 GB"))
        assertTrue(bar.contentDescription.contains("全体100.0 GB"))
        assertTrue(bar.contentDescription.contains("約8.0 GB"))
        assertFalse(bar.contentDescription.contains("パーセント"))
    }

    @Test
    fun storageFigureOmitsFreeableWhenNothingToFree() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val shares = StorageLogic.shares(
            totalBytes = 100_000_000_000L,
            usedBytes = 40_000_000_000L,
            freeableBytes = 0L,
        )!!
        val texts = allText(activity.buildStorageFigure(shares))
        assertTrue(texts.any { it.contains("使用中 40.0 GB / 全体 100.0 GB") })
        assertFalse(texts.any { it.contains("空けられる分") })
        assertFalse(texts.any { it.contains("%") })
    }

    @Test
    fun kindChipWearsTheCategorysFixedAccent() {
        // v0.15: the kind chip's fill is the category's FIXED accent
        // resource — resolved from R.color, not from a theme role,
        // so the Dynamic Color overlay cannot repaint it — and its
        // ink is the checked pair. Another category wears another
        // hue.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        fun kindChipFor(cat: CandidateCategory): Chip {
            val c = Candidate(
                "content://x/f", "f", cat, 10_000_000L, 0L,
                BackupStatus.UNKNOWN, "理由",
            )
            return activity.factChipRow(c, isKept = false).getChildAt(0) as Chip
        }
        val video = kindChipFor(CandidateCategory.LARGE_VIDEO)
        assertEquals(
            androidx.core.content.ContextCompat.getColor(activity, R.color.cat_large_video),
            video.chipBackgroundColor!!.defaultColor,
        )
        assertEquals(
            androidx.core.content.ContextCompat.getColor(activity, R.color.cat_on_large_video),
            video.textColors.defaultColor,
        )
        val photo = kindChipFor(CandidateCategory.LARGE_PHOTO)
        assertTrue(
            video.chipBackgroundColor!!.defaultColor !=
                photo.chipBackgroundColor!!.defaultColor
        )
    }

    @Test
    fun stageChipFillTellsAFromB() {
        // v0.15: stage A — the side omakase may move — wears a
        // quiet secondaryContainer fill, so the stages differ in
        // fill as well as words; stage B keeps the long-standing
        // outlined form. The words themselves are untouched.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        fun statusChipFor(c: Candidate): Chip {
            val row = activity.factChipRow(c, isKept = false)
            return row.getChildAt(row.childCount - 1) as Chip
        }
        val a = statusChipFor(
            Candidate(
                "content://x/a.apk", "a.apk", CandidateCategory.INSTALLER,
                10_000_000L, 0L, BackupStatus.UNKNOWN, "理由",
            )
        )
        assertEquals("A・おまかせ対象", a.text.toString())
        assertEquals(
            MaterialColors.getColor(activity, MaterialR.attr.colorSecondaryContainer, 0),
            a.chipBackgroundColor!!.defaultColor,
        )
        assertEquals(
            MaterialColors.getColor(activity, MaterialR.attr.colorOnSecondaryContainer, 0),
            a.textColors.defaultColor,
        )
        val b = statusChipFor(
            Candidate(
                "content://x/v.mp4", "v.mp4", CandidateCategory.LARGE_VIDEO,
                10_000_000L, 0L, BackupStatus.UNKNOWN, "理由",
            )
        )
        assertEquals("B・1件ずつ確認", b.text.toString())
        assertEquals(
            MaterialColors.getColor(activity, MaterialR.attr.colorSurfaceContainerLowest, 0),
            b.chipBackgroundColor!!.defaultColor,
        )
        assertTrue(b.chipStrokeWidth > 0f)
    }

    @Test
    fun categoryRowDotWearsTheCategoryAccent() {
        // v0.15: the Detail category row opens with a dot in the
        // category's fixed accent — the same hue as the kind chips
        // inside — next to the category's name in words.
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("スクショ") }
        }
        val row = findByContentDescription(root, "スクショ")
        assertNotNull(row)
        val dot = findById(row!!, MainActivity.ID_CATEGORY_DOT)
        assertNotNull("category row must carry its accent dot", dot)
        val bg = dot!!.background as android.graphics.drawable.GradientDrawable
        assertEquals(
            androidx.core.content.ContextCompat.getColor(activity, R.color.cat_screenshot),
            bg.color!!.defaultColor,
        )
    }

    @Test
    fun freedScreenShowsBothAmountsAsBars() {
        // v0.8: the Freed screen's two amounts also read visually —
        // one proportion bar under each number.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_NAV_FREED)!!.performClick()
        assertTrue(findAll(root, ProportionBarView::class.java).size >= 2)
    }

    @Test
    fun previewContentShowsItemLargeWithFactsAndDecisions() {
        // v0.11: one item, large — the big image view, the facts the
        // card already carries (kind / size / backup / reason), the
        // video's length, and the two decisions leading onward.
        // v0.14 (meaningful audit M4): the facts ride in the card's
        // own chip language — kind+size on the filled chip, backup
        // and status on outlined chips — not one flat grey line
        // where the backup state sank.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val video = Candidate(
            "content://x/v.mp4", "movie.mp4", CandidateCategory.LARGE_VIDEO,
            500_000_000, 0L, BackupStatus.UNKNOWN, "大きな動画です",
            durationMs = 204_000L,
        )
        val sheet = activity.buildPreviewContent(video, isKept = false) {}
        assertNotNull(findById(sheet, MainActivity.ID_PREVIEW_IMAGE))
        val texts = allText(sheet)
        assertTrue(texts.any { it.contains("movie.mp4") })
        assertTrue(texts.any { it == "大容量動画　500 MB" })
        assertTrue(texts.any { it == "バックアップ不明" })
        assertTrue(texts.any { it == "B・1件ずつ確認" })
        // The video's length, the one fact the card does not carry,
        // as its own small line.
        assertTrue(texts.any { it == "長さ 3:24" })
        // The old flat meta line is gone.
        assertFalse(texts.any { it == "大容量動画　500 MB　3:24　バックアップ不明" })
        assertTrue(texts.any { it.contains("大きな動画です") })
        assertTrue(texts.any { it == "残す" })
        assertTrue(texts.any { it == "ゴミ箱候補に入れる" })
        // The preview is a place to LOOK and decide — it is not
        // itself a confirm sheet and fires nothing from here.
        assertFalse(texts.any { it.contains("ゴミ箱へ入れる") })
        assertFalse(texts.any { it.contains("完全削除") })

        // Kinds without a thumbnail still preview (kind icon, no
        // length line), and a kept item offers to undo the keep.
        val installer = Candidate(
            "content://x/a.apk", "app.apk", CandidateCategory.INSTALLER,
            50_000_000, 0L, BackupStatus.UNKNOWN, "ダウンロードしたインストーラです",
        )
        val keptSheet = activity.buildPreviewContent(installer, isKept = true) {}
        val keptTexts = allText(keptSheet)
        assertTrue(keptTexts.any { it == "インストーラ　50 MB" })
        // v0.14 (audit L2): an installer has no backup concept and
        // nothing is known — no backup chip, no flat line either.
        assertFalse(keptTexts.any { it == "バックアップ不明" })
        assertFalse(keptTexts.any { it.contains("長さ") })
        assertTrue(keptTexts.any { it == "もどす" })
    }

    @Test
    fun cardThumbnailOpensPreviewAndTrashGoesThroughConfirmSheet() {
        // v0.11 end to end: scan → category → the card carries a
        // thumbnail; tapping ONLY it opens the large preview; the
        // preview's trash action lands on the manual confirm sheet
        // (never a direct trash move).
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("スクショ") }
        }
        // Into the screenshot category, where the cards live.
        val categoryRow = findByContentDescription(root, "スクショ")
        assertNotNull(categoryRow)
        categoryRow!!.performClick()
        // v0.16: the cards live in a RecyclerView — the visible
        // window binds on layout.
        layoutRoot(root)
        val thumb = findById(root, MainActivity.ID_CARD_THUMB) as ImageView?
        assertNotNull("candidate card must carry a thumbnail", thumb)
        assertTrue(thumb!!.contentDescription.toString().contains("Screenshot_1.png"))

        thumb.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val preview = ShadowDialog.getLatestDialog()
        assertNotNull("tapping the thumbnail must open the preview", preview)
        val previewRoot = preview.window!!.decorView
        assertNotNull(findById(previewRoot, MainActivity.ID_PREVIEW_IMAGE))
        val previewTexts = allText(previewRoot)
        assertTrue(previewTexts.any { it.contains("Screenshot_1.png") })
        assertTrue(previewTexts.any { it == "ゴミ箱候補に入れる" })

        // The preview's trash action opens the confirm sheet: its
        // own action and reassurance are what shows next.
        findButtonWithText(previewRoot, "ゴミ箱候補に入れる")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val confirm = ShadowDialog.getLatestDialog()
        assertNotNull(confirm)
        assertTrue("preview must be replaced by the confirm sheet", confirm !== preview)
        val confirmTexts = allText(confirm.window!!.decorView)
        assertTrue(confirmTexts.any { it.contains("Screenshot_1.png") })
        assertTrue(confirmTexts.any { it == "ゴミ箱へ入れる" })
        assertTrue(confirmTexts.any { it.contains("30日は復元できます") })
    }

    // v0.16: this screen's cards live in a RecyclerView, which
    // binds only the visible window — the test display is made
    // tall enough for the whole (small) list to bind.
    @Config(qualifiers = "w411dp-h2000dp")
    @Test
    fun duplicateContentsAreVerifiedAndOriginalIsProtected() {
        // v0.12 end to end (gap F1 + C1): the provider serves two
        // same-name+size photos with IDENTICAL bytes behind real
        // file descriptors, so the scan's hash pass can actually
        // read them. The older copy becomes the original — marked
        // 原本， with no trash pick — and the newer copy is the
        // verified duplicate.
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeDupMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("重複（確認済み）") }
        }
        // v0.14 (audit L3): with the whole set verified, the
        // category itself upgrades its name — 「重複の可能性」 was
        // the unverified era's word.
        assertFalse(allText(root).any { it == "重複の可能性" })
        val categoryRow = findByContentDescription(root, "重複（確認済み）")
        assertNotNull(categoryRow)
        categoryRow!!.performClick()
        layoutRoot(root)
        val texts = allText(root)
        // The original is marked and explained; the copy is stated
        // as verified — the 「未確認」 wording is gone for this set.
        assertTrue(texts.any { it == "原本" })
        assertTrue(texts.any { it.contains("原本です") })
        assertTrue(texts.any { it == DuplicateLogic.VERIFIED_REASON })
        assertFalse(texts.any { it.contains("中身は未確認") })
        // The kind chips speak the verified language too.
        assertTrue(texts.any { it.startsWith("重複（確認済み）　") })
        // Exactly ONE card offers the trash pick: the copy's. The
        // original left the deletable side.
        assertEquals(1, texts.count { it == "選ぶ" })
        assertEquals(2, texts.count { it == "残す" })
    }

    @Test
    fun previewAndConfirmSheetOfferEscape() {
        // v0.17: the escape's two entries — the preview (one item)
        // and the manual confirm sheet (the picked set). Omakase's
        // sheet is checked elsewhere and does not offer it.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val video = Candidate(
            "content://x/v.mp4", "movie.mp4", CandidateCategory.LARGE_VIDEO,
            500_000_000, 0L, BackupStatus.UNKNOWN, "大きな動画です",
        )
        val preview = activity.buildPreviewContent(video, isKept = false) {}
        assertNotNull(findById(preview, MainActivity.ID_ESCAPE_BUTTON))
        assertTrue(allText(preview).any { it == "SSDにコピーして残す" })

        val sheet = activity.buildConfirmContent(listOf(video))
        assertNotNull(findById(sheet, MainActivity.ID_ESCAPE_BUTTON))
        assertTrue(allText(sheet).any { it == "SSDにコピーして残す" })
        assertTrue(allText(sheet).any { it.contains("コピーだけなら、元は残ります") })

        // Omakase never offers it: escaping is a per-decision act,
        // not a bulk-safe shortcut.
        val safeOne = Candidate(
            "content://x/old.apk", "old.apk", CandidateCategory.INSTALLER,
            10_000_000, 0L, BackupStatus.CONFIRMED, "インストーラです",
        )
        val omakase = activity.buildOmakaseContent(listOf(safeOne))
        assertTrue(findById(omakase, MainActivity.ID_ESCAPE_BUTTON) == null)
        assertFalse(allText(omakase).any { it.contains("SSDにコピーして残す") })
    }

    @Test
    fun escapeSheetPreflightAsksForDestinationWhenUnset() {
        // v0.17: with no destination picked, the escape sheet says
        // so and offers the folder picker — there is no start
        // button to press into a void.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val item = Candidate(
            "content://x/v.mp4", "movie.mp4", CandidateCategory.LARGE_VIDEO,
            500_000_000, 0L, BackupStatus.UNKNOWN, "大きな動画です",
        )
        val sheet = activity.buildEscapeContent(listOf(item))
        val texts = allText(sheet)
        assertTrue(texts.any { it.contains("コピー先がまだ決まっていません") })
        assertTrue(texts.any { it.contains("元のファイルは端末にそのまま残ります") })
        assertNotNull(findById(sheet, MainActivity.ID_ESCAPE_PICK_BUTTON))
        assertTrue(findById(sheet, MainActivity.ID_ESCAPE_START_BUTTON) == null)
    }

    // v0.17 end to end, on the v0.12 duplicate provider (real
    // bytes behind real file descriptors): scan → the copy's
    // preview → [SSDにコピーして残す] → the sheet names the injected
    // destination → the run copies, verifies, and reports → the
    // item then wears 「SSDにコピー済み」.
    @Config(qualifiers = "w411dp-h2000dp")
    @Test
    fun escapeFromPreviewCopiesVerifiesAndMarksTheItem() {
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeDupMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val dest = FakeEscapeDest()
        activity.escapeDestForTest = dest
        activity.escapeDestLabelForTest = "テストSSD"
        val root = activity.findViewById<View>(android.R.id.content)

        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("重複（確認済み）") }
        }
        findByContentDescription(root, "重複（確認済み）")!!.performClick()
        layoutRoot(root)
        val thumbs = findAll(root, ImageView::class.java)
            .filter { it.id == MainActivity.ID_CARD_THUMB }
        assertEquals(2, thumbs.size)
        // The original sorts first; the second card is the copy.
        thumbs[1].performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val preview = ShadowDialog.getLatestDialog()
        assertNotNull(preview)
        findButtonWithText(preview!!.window!!.decorView, "SSDにコピーして残す")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val sheet = ShadowDialog.getLatestDialog()
        assertNotNull(sheet)
        assertTrue("the escape sheet replaces the preview", sheet !== preview)
        val sheetRoot = sheet!!.window!!.decorView
        assertTrue(allText(sheetRoot).any { it.contains("コピー先：テストSSD") })

        findById(sheetRoot, MainActivity.ID_ESCAPE_START_BUTTON)!!.performClick()
        waitFor("escape to finish") {
            allText(sheetRoot).any { it.contains("コピーできた（確認済み）：1件") }
        }
        // The copy really landed in the destination, byte for byte.
        assertTrue(
            dest.files["IMG_dup.jpg"]!!.contentEquals(FakeDupMediaProvider.CONTENT)
        )
        // The way onward for the original is offered — through the
        // existing confirm sheet, never directly.
        assertNotNull(findById(sheetRoot, MainActivity.ID_ESCAPE_TOTRASH_BUTTON))

        findButtonWithText(sheetRoot, "このまま閉じる")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        layoutRoot(root)
        val thumbsAfter = findAll(root, ImageView::class.java)
            .filter { it.id == MainActivity.ID_CARD_THUMB }
        assertEquals(2, thumbsAfter.size)
        thumbsAfter[1].performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val preview2 = ShadowDialog.getLatestDialog()
        assertNotNull(preview2)
        assertTrue(
            "the escaped item now wears its state",
            allText(preview2!!.window!!.decorView).any { it.contains("SSDにコピー済み") },
        )
    }

    // v0.16: this screen's cards live in a RecyclerView, which
    // binds only the visible window — the test display is made
    // tall enough for the whole (small) list to bind.
    @Config(qualifiers = "w411dp-h2000dp")
    @Test
    fun categoryListSortsBySizeAndByAge() {
        // v0.12 (gap U1): the category list's chip row reorders the
        // cards. Three screenshots whose size order and age order
        // disagree, so each order is observably different.
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeSortMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("スクショ") }
        }
        val categoryRow = findByContentDescription(root, "スクショ")
        assertNotNull(categoryRow)
        categoryRow!!.performClick()
        assertNotNull(findById(root, MainActivity.ID_SORT_ROW))
        fun shotOrder(): List<String> {
            // v0.16: cards bind on layout inside the RecyclerView.
            layoutRoot(root)
            return allText(root).filter { it.startsWith("Shot") && it.endsWith(".png") }
        }
        // Default order (unchanged from before v0.12): within the
        // same safety tier, biggest first.
        assertEquals(listOf("ShotB.png", "ShotC.png", "ShotA.png"), shotOrder())
        findButtonWithText(root, "古い順")!!.performClick()
        assertEquals(listOf("ShotA.png", "ShotC.png", "ShotB.png"), shotOrder())
        findButtonWithText(root, "大きい順")!!.performClick()
        assertEquals(listOf("ShotB.png", "ShotC.png", "ShotA.png"), shotOrder())
        findButtonWithText(root, "標準の順")!!.performClick()
        assertEquals(listOf("ShotB.png", "ShotC.png", "ShotA.png"), shotOrder())
    }

    @Test
    @Config(qualifiers = "w1080dp-h2400dp")
    fun wideScanFindsNonMediaFilesOnlyWithTheGrant() {
        // v0.13 end to end: the provider serves ONLY the Files
        // collection (documents, an archive, an unknown big file,
        // plus rows that must never become candidates). Without
        // the all-files grant the scan is the media scan it has
        // always been — the Files collection is not even queried
        // for candidates — and with the grant the wide kinds land
        // on Detail as stage-B categories.
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeFilesProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        activity.wideAccessForTest = false
        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("media-only scan to land on Detail") {
            allText(root).any { it.contains("候補はまだありません") }
        }
        assertFalse(allText(root).any { it.contains("書類") })
        assertFalse(allText(root).any { it.contains("その他のファイル") })

        activity.wideAccessForTest = true
        findById(root, MainActivity.ID_RESCAN_BUTTON)!!.performClick()
        waitFor("wide scan to land on Detail") {
            allText(root).any { it.contains("その他のファイル") }
        }
        val texts = allText(root)
        assertTrue(texts.any { it.contains("書類") })
        assertTrue(texts.any { it.contains("圧縮ファイル") })
        // The untouchable range and the unqualified files stay
        // out, grant or not — and media is not double-counted
        // through the Files collection.
        assertFalse(texts.any { it.contains("secret.zip") })
        assertFalse(texts.any { it.contains("note.pdf") })
        assertFalse(texts.any { it.contains("photo.jpg") })

        // Into the documents category: the actual file, its wide
        // reason, and the stage-B chip — never omakase.
        val categoryRow = findByContentDescription(root, "書類")
        assertNotNull(categoryRow)
        categoryRow!!.performClick()
        layoutRoot(root)
        val cardTexts = allText(root)
        assertTrue(cardTexts.any { it.contains("report.pdf") })
        assertTrue(cardTexts.any { it == "大きな書類です" })
        assertTrue(cardTexts.any { it == "B・1件ずつ確認" })
    }

    @Test
    @Config(qualifiers = "w1080dp-h2400dp")
    fun wideScanFindsLeftoverFolderContents() {
        // v0.20 (gap M1) end to end: the provider serves three
        // small recent files the wide size/age rules cannot
        // claim — one inside a folder named like an uninstalled
        // app's package, one inside a still-installed app's
        // folder, one in Download/. Only the first may land, as
        // a stage-B leftover with the honest possibility wording.
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeLeftoverFilesProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        activity.wideAccessForTest = true
        activity.installedPackagesForTest = setOf(
            "com.example.alive",
            "com.taigashinohara.youryounokotae",
        )
        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("wide scan with a leftover to land on Detail") {
            allText(root).any { it.contains("残りフォルダ") }
        }
        val texts = allText(root)
        assertFalse(texts.any { it.contains("alive.dat") })
        assertFalse(texts.any { it.contains("stray.bin") })

        val categoryRow = findByContentDescription(root, "残りフォルダ")
        assertNotNull(categoryRow)
        categoryRow!!.performClick()
        layoutRoot(root)
        val cardTexts = allText(root)
        assertTrue(cardTexts.any { it.contains("cache.dat") })
        assertTrue(cardTexts.any { it.contains("com.example.gone") })
        assertTrue(cardTexts.any { it.contains("かもしれません") })
        assertTrue(cardTexts.any { it == "B・1件ずつ確認" })
    }

    @Test
    fun allAppsCardForSystemAppOffersInfoOnlyAndNoInventedLastUse() {
        // v0.20 (gaps M2/M4): a system app cannot be uninstalled,
        // so its card does not offer the button; and an unknown
        // last-used time is shown as nothing, never dressed up
        // as a period or as "recently used".
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val now = System.currentTimeMillis()
        val app = UnusedApp(
            packageName = "com.android.systemui",
            label = "システムUI例",
            sizeBytes = 500_000_000L,
            lastUsedMs = 0L,
            isSystem = true,
        )
        val card = activity.buildAppCard(app, now)
        card.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        card.layout(0, 0, card.measuredWidth, card.measuredHeight)
        val texts = allText(card)
        assertTrue(texts.any { it.contains("システムUI例") })
        assertTrue(texts.any { it.contains("500 MB") })
        assertTrue(texts.any { it == "アプリ情報" })
        assertFalse(texts.any { it == "アンインストール" })
        assertFalse(texts.any { it.contains("使っていません") })
        assertFalse(texts.any { it.contains("最近使われました") })
    }

    @Test
    fun nowShowsWideGrantPathUntilGranted() {
        // v0.13: while all-files access is missing, Now carries
        // the path — one honest line about what is not visible
        // yet, and the button into the OS settings. Once granted,
        // the block is gone and the range line itself names the
        // wider range.
        grantMediaPermissions()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        var texts = allText(root)
        assertTrue(texts.any { it.contains("書類や圧縮ファイルなど") })
        assertTrue(texts.any { it == "もっと広く見る" })
        assertTrue(findById(root, MainActivity.ID_WIDE_GRANT_BUTTON) != null)
        assertFalse(texts.any { it.contains("書類など") })

        activity.wideAccessForTest = true
        findById(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        findById(root, MainActivity.ID_NAV_NOW)!!.performClick()
        texts = allText(root)
        assertFalse(texts.any { it.contains("もっと広く見る") })
        assertTrue(findById(root, MainActivity.ID_WIDE_GRANT_BUTTON) == null)
        assertTrue(texts.any { it.contains("見えている範囲：写真・動画・ダウンロード・書類など") })
    }

    @Test
    fun sleepingAppCardIsCompactAndComplete() {
        // v0.13: the sleeping-app card is one dense row — small
        // icon, name and facts in two tight lines, the two ways
        // out stacked at the end — instead of a third of the
        // screen. Nothing is dropped: name, size, period, both
        // actions are all still there.
        // v0.14 (meaningful audit M3): the buttons meet the 48dp
        // touch floor (v0.13's exact 40dp was a look height, not a
        // target) with a real gap between them, and they are
        // graded — uninstall Outlined, app info Text — while the
        // card stays compact (about 116dp, half the v0.12 card).
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val now = System.currentTimeMillis()
        val app = UnusedApp(
            packageName = "com.example.sleeping",
            label = "眠ったアプリ例",
            sizeBytes = 4_000_000_000L,
            lastUsedMs = now - TimeUnit.DAYS.toMillis(330),
            isSystem = false,
        )
        val card = activity.buildUnusedAppCard(app, now)
        card.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        card.layout(0, 0, card.measuredWidth, card.measuredHeight)
        val density = activity.resources.displayMetrics.density
        assertTrue("card must render", card.measuredHeight > 0)
        assertTrue(
            "compact card must stay near 116dp tall, was ${card.measuredHeight / density}dp",
            card.measuredHeight <= (120 * density).toInt(),
        )
        val texts = allText(card)
        assertTrue(texts.any { it.contains("眠ったアプリ例") })
        assertTrue(texts.any { it.contains("4.0 GB") })
        assertTrue(texts.any { it.contains("約11か月使っていません") })
        assertTrue(texts.any { it == "アンインストール" })
        assertTrue(texts.any { it == "アプリ情報" })
        // The touch floor, measured on the laid-out buttons.
        val buttons = findAll(card, MaterialButton::class.java)
            .map { it as MaterialButton }
        assertEquals(2, buttons.size)
        for (b in buttons) {
            assertTrue(
                "button '${b.text}' must reach the 48dp touch floor, was ${b.height / density}dp",
                b.height >= (48 * density).toInt() - 1,
            )
        }
        // The gap between the two is real space (a mis-tap
        // boundary), and the grading is visible in the styles:
        // uninstall carries an outline, app info does not.
        val uninstall = buttons.first { it.text.toString() == "アンインストール" }
        val info = buttons.first { it.text.toString() == "アプリ情報" }
        assertTrue(info.top - uninstall.bottom >= (4 * density).toInt() - 1)
        assertTrue("uninstall is the graded (outlined) action", uninstall.strokeWidth > 0)
        assertEquals("app info stays a plain text action", 0, info.strokeWidth)
    }

    // ---- v0.14: meaningful audit fixes (docs/MEANINGFUL_AUDIT_v1.md)

    @Test
    fun nowHeroIsTheScanButtonAndToolbarIsQuiet() {
        // H1/L7: the scan button is Now's first hero. The character
        // is companion-scale (120dp, not the old 200dp), the hero
        // keeps its 64dp, and the toolbar no longer wears the full
        // primary band that out-shouted every screen's hero — its
        // title now sits in onSurface on a surface bar.
        grantMediaPermissions()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2400)
        val density = activity.resources.displayMetrics.density
        val character = findById(root, MainActivity.ID_CHARACTER)
        assertNotNull(character)
        assertTrue(
            "character is companion-scale, was ${character!!.height / density}dp",
            character.height <= (130 * density).toInt(),
        )
        val scan = findById(root, MainActivity.ID_SCAN_BUTTON)
        assertNotNull(scan)
        assertTrue(
            "the hero keeps its 64dp, was ${scan!!.height / density}dp",
            scan.height >= (64 * density).toInt() - 1,
        )
        // The companion accompanies from above; the hero follows it.
        assertTrue(scan.top > character.top)
        val toolbar = findAll(root, MaterialToolbar::class.java)
            .first() as MaterialToolbar
        val titleView = findAll(toolbar, TextView::class.java)
            .map { it as TextView }
            .first { it.text.toString() == "容量のこたえ" }
        assertEquals(
            MaterialColors.getColor(activity, MaterialR.attr.colorOnSurface, 0),
            titleView.currentTextColor,
        )
    }

    @Test
    fun permissionGateCharacterSpeaksHonestly() {
        // L4: before anything has been seen, the companion must not
        // announce 「何もない。落ち着く」. The first screen explains
        // the app; postponing lands on a permission screen whose
        // spoken state still says the permission is missing.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        val intro = findById(root, MainActivity.ID_CHARACTER)
        assertNotNull(intro)
        assertFalse(intro!!.contentDescription.toString().contains("何もない"))
        findById(root, MainActivity.ID_INTRO_NEXT)!!.performClick()
        findById(root, MainActivity.ID_INTRO_LATER)!!.performClick()
        val character = findById(root, MainActivity.ID_CHARACTER)
        assertNotNull(character)
        val desc = character!!.contentDescription.toString()
        assertTrue(desc.contains("まだ許可がありません"))
        assertFalse(desc.contains("何もない"))
        assertTrue(findById(root, MainActivity.ID_SCAN_BUTTON) == null)
    }

    @Test
    fun sortChipShowsCheckMarkOnSelected() {
        // L1: the selected sort chip carries the M3 check mark, so
        // the current order reads at a glance.
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("スクショ") }
        }
        findByContentDescription(root, "スクショ")!!.performClick()
        val chips = findAll(root, Chip::class.java).map { it as Chip }
        val selected = chips.first { it.text.toString() == "標準の順" }
        assertTrue(selected.isChecked)
        assertTrue("selected sort chip must show its check mark", selected.isCheckedIconVisible)
        val other = chips.first { it.text.toString() == "大きい順" }
        assertFalse(other.isChecked)
    }

    // v0.16: this screen's cards live in a RecyclerView, which
    // binds only the visible window — the test display is made
    // tall enough for the whole (small) list to bind.
    @Config(qualifiers = "w411dp-h2000dp")
    @Test
    fun freedTrashCardsCarryTheItemsFace() {
        // M6: a trashed item keeps the candidate card's face — a
        // thumbnail and its kind — because restoring is re-deciding
        // the decision that put it there. The fake provider answers
        // the trashed query with its screenshot row, like the real
        // provider answers for an item in the OS trash.
        Robolectric.buildContentProvider(FakeMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_NAV_FREED)!!.performClick()
        // v0.16: the trash cards live in a RecyclerView — they
        // bind on layout.
        layoutRoot(root)
        assertNotNull(
            "trash card must carry a thumbnail",
            findById(root, MainActivity.ID_TRASH_THUMB),
        )
        val texts = allText(root)
        assertTrue(texts.any { it.contains("Screenshot_1.png") })
        assertTrue(texts.any { it.startsWith("大きな写真　") })
        assertTrue(texts.any { it == "復元" })
    }

    private fun colorClose(pixel: Int, color: Int, tol: Int = 12): Boolean =
        kotlin.math.abs(Color.red(pixel) - Color.red(color)) <= tol &&
            kotlin.math.abs(Color.green(pixel) - Color.green(color)) <= tol &&
            kotlin.math.abs(Color.blue(pixel) - Color.blue(color)) <= tol

    private fun drawToBitmap(view: View, widthPx: Int, heightPx: Int): Bitmap {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, widthPx, heightPx)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun confirmSheetWarningIsAFrameNotAFilledArea() {
        // M2: the risky frame used to be FILLED with errorContainer
        // — the largest warning-colored area in the app. Rendered
        // pixels now: the errorContainer color is essentially
        // absent (the frame is an outline; the heading is the
        // darker error role, a different color).
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val risky = Candidate(
            "content://x/1", "movie.mp4", CandidateCategory.LARGE_VIDEO,
            500_000_000, 0L, BackupStatus.UNKNOWN, "大きな動画です",
        )
        val sheet = activity.buildConfirmContent(listOf(risky))
        val bitmap = drawToBitmap(sheet, 1080, 1600)
        val errorContainer =
            MaterialColors.getColor(activity, MaterialR.attr.colorErrorContainer, 0)
        var matches = 0
        var total = 0
        for (x in 0 until bitmap.width step 4) {
            for (y in 0 until bitmap.height step 4) {
                total++
                if (colorClose(bitmap.getPixel(x, y), errorContainer)) matches++
            }
        }
        assertTrue(
            "errorContainer fill must be gone (was $matches of $total sampled pixels)",
            matches * 100 < total, // under 1%
        )
        // The frame and its facts are still there.
        val texts = allText(sheet)
        assertTrue(texts.any { it.contains("バックアップなし／不明") })
        assertTrue(texts.any { it.contains("30日を過ぎると戻せません") })
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun storageFigureFreeableSliceHasShapeCues() {
        // M1: the freeable slice is distinguished by SHAPE, not hue
        // alone — striped in onTertiary over the tertiary fill.
        // Rendered: the used part is one uniform primary; the
        // freeable slice contains BOTH its fill and the stripe
        // color.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val shares = StorageLogic.shares(
            totalBytes = 100_000_000_000L,
            usedBytes = 62_000_000_000L,
            freeableBytes = 8_000_000_000L,
        )!!
        val figure = activity.buildStorageFigure(shares)
        val bar = findById(figure, MainActivity.ID_STORAGE_BAR) as StorageBarView
        val bitmap = drawToBitmap(bar, 1000, 60)
        val primary = MaterialColors.getColor(activity, MaterialR.attr.colorPrimary, 0)
        val tertiary = MaterialColors.getColor(activity, MaterialR.attr.colorTertiary, 0)
        val onTertiary = MaterialColors.getColor(activity, MaterialR.attr.colorOnTertiary, 0)
        // Used part (x 60..500 of the 0..620 used span): uniform.
        var offPrimary = 0
        var usedSamples = 0
        for (x in 60..500 step 20) {
            for (y in 10..50 step 10) {
                usedSamples++
                if (!colorClose(bitmap.getPixel(x, y), primary)) offPrimary++
            }
        }
        assertEquals("used part must be uniform primary", 0, offPrimary)
        assertTrue(usedSamples > 0)
        // Freeable slice (x 548..614, inside the 540..620 span,
        // clear of the boundary gap line at ~540): both colors.
        var fillCount = 0
        var stripeCount = 0
        for (x in 548..614 step 3) {
            for (y in 6..54 step 3) {
                val p = bitmap.getPixel(x, y)
                if (colorClose(p, tertiary)) fillCount++
                if (colorClose(p, onTertiary)) stripeCount++
            }
        }
        assertTrue("freeable slice keeps its tertiary fill", fillCount > 0)
        assertTrue("freeable slice is patterned with stripes", stripeCount > 0)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun proportionBarAtFullStaysABar() {
        // M5: at 100% the fill used to span the full height and
        // read as a divider line. Rendered now: near the top edge
        // the TRACK shows (the fill is height-reduced), at the
        // center the fill shows — in the secondary role, not the
        // primary that belongs to buttons.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val bar = ProportionBarView(activity).apply { fraction = 1.0 }
        val bitmap = drawToBitmap(bar, 400, 40)
        val track = MaterialColors.getColor(activity, MaterialR.attr.colorSurfaceVariant, 0)
        val secondary = MaterialColors.getColor(activity, MaterialR.attr.colorSecondary, 0)
        val primary = MaterialColors.getColor(activity, MaterialR.attr.colorPrimary, 0)
        assertTrue(
            "top edge must be track, not fill",
            colorClose(bitmap.getPixel(200, 2), track),
        )
        assertTrue(
            "center must be the secondary fill",
            colorClose(bitmap.getPixel(200, 20), secondary),
        )
        assertFalse(
            "the fill must not be the buttons' primary",
            colorClose(bitmap.getPixel(200, 20), primary),
        )
    }

    /** Force a full layout pass so RecyclerView windows bind. */
    private fun layoutRoot(root: View) {
        shadowOf(Looper.getMainLooper()).idle()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2400)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun countViews(root: View): Int {
        var count = 1
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) count += countViews(root.getChildAt(i))
        }
        return count
    }

    /** [waitFor] with a device-scale deadline: loading 62,702 rows
     *  through the real repository takes longer than the small
     *  fixtures' scans. */
    private fun waitForLong(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 120_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("timed out waiting for: $what", condition())
    }

    // v0.16: this screen's cards live in a RecyclerView, which
    // binds only the visible window — the test display is made
    // tall enough for the whole (small) list to bind.
    @Config(qualifiers = "w411dp-h2000dp")
    @Test
    fun hugeOldDownloadCategoryOpensRecycledAndStaysUsable() {
        // The user's device case (v0.16 bug report, 2026-12-08):
        // 古いダウンロード held 62,702 items and tapping the
        // category killed the app. Root cause (pre-fix): the
        // category screen built one full card view per item —
        // 62,702 card hierarchies in a ScrollView, all inflated and
        // measured on the main thread. The list is a RecyclerView
        // now: the data holds every item, the views hold only the
        // visible window.
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeHugeDownloadsProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitForLong("huge scan to land on Detail") {
            allText(root).any { it.contains("古いダウンロード") }
        }
        val row = findByContentDescription(root, "古いダウンロード")
        assertNotNull(row)
        assertTrue(
            row!!.contentDescription.toString()
                .contains("${FakeHugeDownloadsProvider.ITEM_COUNT}件")
        )
        row.performClick()
        layoutRoot(root)
        val lists = findAll(root, RecyclerView::class.java)
            .map { it as RecyclerView }
        assertEquals("the category screen is one recycled list", 1, lists.size)
        val list = lists[0]
        assertEquals(
            FakeHugeDownloadsProvider.ITEM_COUNT, list.adapter!!.itemCount,
        )
        // The regression evidence: only a window of cards exists.
        assertTrue(
            "only the visible window is built, was ${list.childCount} rows",
            list.childCount in 1..40,
        )
        assertTrue(
            "the whole screen stays bounded, was ${countViews(root)} views",
            countViews(root) < 3000,
        )
        // The first item of the default order is on screen.
        assertTrue(allText(root).any { it.contains("old_1.dat") })
        // Picking still works at scale: the confirm bar appears.
        val pick = findButtonWithText(root, "選ぶ")
        assertNotNull(pick)
        pick!!.performClick()
        layoutRoot(root)
        assertNotNull(findById(root, MainActivity.ID_CONFIRM_BUTTON))
        assertTrue(allText(root).any { it.contains("選んだ 1件を確認へ") })
        // Scrolling advances the window: a short scroll moves the
        // first visible row forward and later items bind in.
        val lm = list.layoutManager as androidx.recyclerview.widget.LinearLayoutManager
        val firstBefore = lm.findFirstVisibleItemPosition()
        list.scrollBy(0, 3000)
        layoutRoot(root)
        assertTrue(
            "scrolling must advance the window (was $firstBefore, " +
                "now ${lm.findFirstVisibleItemPosition()})",
            lm.findFirstVisibleItemPosition() > firstBefore,
        )
        // The END of the data binds and renders through the same
        // production bind path. Note on method: this harness's
        // layout passes do not process the layout manager's
        // pending-scroll anchor for a 62,702-row jump (verified
        // with a small-scale probe: the anchor shifts the window
        // by one row here, while a real device's frame loop
        // applies it fully), and an incremental scroll across
        // 62,702 rows would have to measure every card it passes.
        // So the last row is verified by binding it directly —
        // the same onBindViewHolder a scroll to the end runs.
        @Suppress("UNCHECKED_CAST")
        val adapter = list.adapter as RecycledViewAdapter<Candidate>
        val holder = adapter.onCreateViewHolder(list, 0)
        adapter.onBindViewHolder(holder, FakeHugeDownloadsProvider.ITEM_COUNT - 1)
        assertTrue(
            "the last of 62,702 items must bind and show",
            allText(holder.container).any { it.contains("old_62702.dat") },
        )
    }

    @Test
    fun scanningScreenShowsLiveProgressWhileScanRuns() {
        // v0.16 (the user's request for a wait that feels alive):
        // while the scan works, the screen shows what it is
        // looking at right now, a counts line, and a determinate
        // bar — the progress is the hero, and every number is the
        // scan's own. The provider blocks the scan's thread until
        // the test has looked at the screen, then releases it and
        // the scan must land on Detail as before.
        grantMediaPermissions()
        FakeSlowMediaProvider.gate = CountDownLatch(1)
        Robolectric.buildContentProvider(FakeSlowMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val stage = findById(root, MainActivity.ID_SCAN_STAGE) as TextView?
        assertNotNull("the scanning screen must name the current stage", stage)
        assertEquals("写真を見ています", stage!!.text.toString())
        assertNotNull(
            "the scanning screen must carry the counts line",
            findById(root, MainActivity.ID_SCAN_COUNTS),
        )
        val bar = findById(root, MainActivity.ID_SCAN_PROGRESS)
            as com.google.android.material.progressindicator.LinearProgressIndicator?
        assertNotNull("the scanning screen must carry the progress bar", bar)
        assertFalse("the bar is determinate now, not a spinner", bar!!.isIndeterminate)
        assertNotNull(
            "the companion's glow is part of the scanning screen",
            findById(root, MainActivity.ID_SCAN_GLOW),
        )
        FakeSlowMediaProvider.gate.countDown()
        waitFor("the released scan must land on Detail") {
            findById(root, MainActivity.ID_OMAKASE_BUTTON) != null
        }
    }

    /** The currently shown Snackbar's text, read from the
     *  Material Snackbar view in the activity's hierarchy
     *  (v0.18 failure-injection tests). */
    private fun snackbarText(activity: MainActivity): String? {
        val decor = activity.window?.decorView ?: return null
        return findAll(decor, TextView::class.java)
            .map { it as TextView }
            .firstOrNull { it.id == MaterialR.id.snackbar_text }
            ?.text?.toString()
    }

    @Test
    fun scanFailureIsAnnouncedAndNothingIsMarkedScanned() {
        // v0.18 failure injection: EVERY collection query throws.
        // Before the fix, the scan swallowed that and landed on
        // Detail claiming 「候補はまだありません」 — a total
        // failure wearing an empty result's face. Now: a friendly
        // Snackbar (with the retry a pure read may offer), and
        // the app stays honestly unscanned.
        grantMediaPermissions()
        Robolectric.buildContentProvider(FailingMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan failure to be announced") {
            snackbarText(activity) == ErrorMessages.text(ErrorKind.SCAN_FAILED)
        }
        // The wording is the friendly catalogue text — and it
        // carries the data-safety line, not an exception's words.
        assertTrue(snackbarText(activity)!!.contains("そのままです"))
        // The retry action rides along.
        val action = findAll(activity.window!!.decorView, TextView::class.java)
            .map { it as TextView }
            .firstOrNull { it.id == MaterialR.id.snackbar_action }
        assertNotNull("a failed scan offers its retry", action)
        assertEquals(ErrorMessages.RETRY_LABEL, action!!.text.toString())
        // Nothing was marked scanned: Detail still shows its
        // not-scanned prompt, never the phantom empty list.
        findById(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        assertTrue(allText(root).any { it.contains("まだスキャンしていません") })
        assertFalse(allText(root).any { it.contains("候補はまだありません") })
    }

    @Test
    fun scanPartialFailureShowsWhatWasReadAndAnnouncesTheGap() {
        // v0.18 failure injection: only the downloads collection
        // throws. The ranges that DID read are real and shown;
        // the scan counts as done; the gap is announced, not
        // smoothed over — and nothing pretends downloads were
        // seen.
        grantMediaPermissions()
        Robolectric.buildContentProvider(PartialFailMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("partial scan to land on Detail") {
            allText(root).any { it.contains("スクショ") }
        }
        assertTrue(findById(root, MainActivity.ID_OMAKASE_BUTTON) != null)
        waitFor("partial failure to be announced") {
            snackbarText(activity) == ErrorMessages.text(ErrorKind.SCAN_PARTIAL)
        }
    }

    @Test
    fun freedScreenSaysUnreadableWhenTheTrashCannotBeRead() {
        // v0.18 failure injection: the trash listing fails on
        // every collection. Before the fix this rendered as
        // 「ゴミ箱の中 0件」 — an empty trash that was really an
        // unread one. Now the amount line itself says it could
        // not be read, and the failure is announced with a retry.
        Robolectric.buildContentProvider(FailingMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_NAV_FREED)!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val texts = allText(root)
        assertTrue(texts.any { it == "読み取れませんでした" })
        assertFalse(texts.any { it.contains("（0件）") })
        assertEquals(
            ErrorMessages.text(ErrorKind.TRASH_LIST_FAILED),
            snackbarText(activity),
        )
    }

    @Test
    fun corruptedPrefsValuesDegradeInsteadOfCrashing() {
        // v0.18 failure injection: the persisted values' TYPES
        // are broken (a string where a set / a long belongs —
        // the shape a corrupted file or a format change takes).
        // The typed getters throw ClassCastException on Android;
        // before the fix that exception took the screen down.
        // Now each value degrades to its default and every
        // screen renders.
        val app = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("youryou", android.content.Context.MODE_PRIVATE)
        prefs.edit()
            .putString("kept", "not-a-set")
            .putString("escapedRecords", "not-a-set")
            .putString("trashedTotalBytes", "not-a-long")
            .commit()
        grantMediaPermissions()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        // Now reads the kept set (through the guarded helper).
        assertTrue(findById(root, MainActivity.ID_SCAN_BUTTON) != null)
        // Freed reads the cumulative counter the same way.
        findById(root, MainActivity.ID_NAV_FREED)!!.performClick()
        assertTrue(allText(root).any { it.contains("ゴミ箱へ移した量") })
        assertTrue(allText(root).any { it.contains("0 KB") })
        assertFalse(allText(root).any { it.contains("0 B") })
        findById(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        assertTrue(allText(root).any { it.contains("まだスキャンしていません") })
    }

    @Test
    fun noScreenOffersPermanentDeletion() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        for (id in listOf(MainActivity.ID_NAV_NOW, MainActivity.ID_NAV_DETAIL, MainActivity.ID_NAV_FREED)) {
            findById(root, id)!!.performClick()
            assertFalse(
                "screen $id must not mention 完全削除",
                allText(root).any { it.contains("完全削除") },
            )
        }
    }

    @Test
    fun favoriteExcludedAndRecentScreenshotDemotedToStageB() {
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeFavoriteAndRecentProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("スクショ") }
        }
        // Recent screenshot is stage B, so omakase button is hidden and
        // the specific recent-screenshot guidance line is shown.
        assertNull(findById(root, MainActivity.ID_OMAKASE_BUTTON))
        assertTrue(allText(root).any { it.contains("最近のスクショ") })

        val categoryRow = findByContentDescription(root, "スクショ")
        assertNotNull(categoryRow)
        categoryRow!!.performClick()
        layoutRoot(root)
        val texts = allText(root)
        // Favorited screenshot must never appear.
        assertFalse(texts.any { it.contains("Screenshot_fav.png") })
        // Recent screenshot appears as Stage B with folder/date metadata.
        assertTrue(texts.any { it.contains("Screenshot_recent.png") })
        assertTrue(texts.any { it == Tier.B.chipLabel })
        assertNotNull(findById(root, MainActivity.ID_CARD_META))
    }

    @Test
    @Config(qualifiers = "w1080dp-h2400dp")
    fun freedScreenShowsTrashExpiryCountdownAndSortsSoonestFirst() {
        Robolectric.buildContentProvider(FakeExpiringTrashProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_NAV_FREED)!!.performClick()
        layoutRoot(root)
        val texts = allText(root)
        assertTrue(texts.any { it.contains("あと3日で自動消去") })
        assertTrue(texts.any { it.contains("あと20日で自動消去") })
        val soonIdx = texts.indexOfFirst { it.contains("urgent.jpg") }
        val laterIdx = texts.indexOfFirst { it.contains("later.jpg") }
        assertTrue("soonest-expiring item must appear first", soonIdx in 0 until laterIdx)
    }

    @Test
    @Config(qualifiers = "w1080dp-h2400dp")
    fun duplicateGroupBulkSelectTogglesOnlyCopies() {
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeDupMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("重複（確認済み）") }
        }
        findByContentDescription(root, "重複（確認済み）")!!.performClick()
        layoutRoot(root)

        val bulkToggle = findById(root, MainActivity.ID_DUP_GROUP_SELECT)
        assertNotNull("verified duplicate group must offer bulk copy toggle", bulkToggle)
        bulkToggle!!.performClick()
        layoutRoot(root)
        assertTrue(allText(root).any { it.contains("コピー側の選択を外す") })
        assertNotNull(findById(root, MainActivity.ID_CONFIRM_BUTTON))

        findById(root, MainActivity.ID_DUP_GROUP_SELECT)!!.performClick()
        layoutRoot(root)
        assertTrue(allText(root).any { it.contains("コピー側をまとめて選ぶ") })
        assertNull(findById(root, MainActivity.ID_CONFIRM_BUTTON))
    }

    @Test
    @Config(qualifiers = "w1080dp-h2400dp")
    fun screenRecordingAndMessengerMediaAreStageBAndFilterableByFolder() {
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakePhase2Provider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("画面録画") }
        }
        assertTrue(allText(root).any { it.contains("SNS・トーク保存") })
        assertNull(findById(root, MainActivity.ID_OMAKASE_BUTTON))

        findByContentDescription(root, "SNS・トーク保存")!!.performClick()
        layoutRoot(root)
        val initialTexts = allText(root)
        assertTrue(initialTexts.any { it.contains("line_photo.jpg") })
        assertTrue(initialTexts.any { it.contains("discord_photo.jpg") })
        assertFalse(initialTexts.any { it.contains("tiny_sticker.png") })
        assertNotNull(findById(root, MainActivity.ID_FOLDER_FILTER_ROW))

        findByContentDescription(root, "フォルダ絞り込み：Pictures/LINE")!!.performClick()
        layoutRoot(root)
        val filteredTexts = allText(root)
        assertTrue(filteredTexts.any { it.contains("line_photo.jpg") })
        assertFalse(filteredTexts.any { it.contains("discord_photo.jpg") })
    }

    @Test
    fun confirmSheetShowsCategoryBreakdownSummary() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val items = listOf(
            Candidate(
                "content://x/1", "app.apk", CandidateCategory.INSTALLER,
                50_000_000L, 0L, BackupStatus.CONFIRMED, "インストーラ",
            ),
            Candidate(
                "content://x/2", "shot.png", CandidateCategory.SCREENSHOT,
                4_000_000L, 0L, BackupStatus.CONFIRMED, "スクショ",
            ),
        )
        val sheet = activity.buildConfirmContent(items)
        val summary = findById(sheet, MainActivity.ID_CONFIRM_SUMMARY) as TextView?
        assertNotNull(summary)
        val text = summary!!.text.toString()
        assertTrue(text.contains("選択中：2件（54 MB）"))
        assertTrue(text.contains("インストーラ 1件（50 MB）"))
        assertTrue(text.contains("スクショ 1件（4 MB）"))
    }

    @Test
    fun detailShowsStageSummaryAndConfirmBarAllowsClearingSelection() {
        grantMediaPermissions()
        Robolectric.buildContentProvider(FakeDupMediaProvider::class.java).create("media")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<View>(android.R.id.content)

        findById(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        waitFor("scan to land on Detail") {
            allText(root).any { it.contains("重複（確認済み）") }
        }
        val stageSummary = findById(root, MainActivity.ID_STAGE_SUMMARY) as TextView?
        assertNotNull(stageSummary)
        assertTrue(stageSummary!!.text.toString().contains("1件ずつ確認 2件"))

        findByContentDescription(root, "重複（確認済み）")!!.performClick()
        layoutRoot(root)
        findById(root, MainActivity.ID_DUP_GROUP_SELECT)!!.performClick()
        layoutRoot(root)
        assertNotNull(findById(root, MainActivity.ID_CONFIRM_BUTTON))
        val clearBtn = findById(root, MainActivity.ID_CLEAR_SELECTION_BUTTON)
        assertNotNull(clearBtn)
        clearBtn!!.performClick()
        layoutRoot(root)
        assertNull(findById(root, MainActivity.ID_CONFIRM_BUTTON))
    }
}

/**
 * A minimal stand-in for the media provider (authority "media"):
 * one screenshot in the images collection, nothing anywhere else.
 * Registered by the scan tests so the v0.10 scan flow — background
 * load through the real repository, then the automatic move to
 * Detail — runs end to end on the JVM.
 */
class FakeMediaProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(
            arrayOf("_id", "_display_name", "_size", "date_added", "relative_path"),
        )
        if (uri.toString().contains("/images/")) {
            cursor.addRow(
                arrayOf<Any>(
                    1L, "Screenshot_1.png", 2_000_000L,
                    System.currentTimeMillis() / 1000 - TimeUnit.DAYS.toSeconds(30),
                    "Pictures/Screenshots/",
                ),
            )
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(
        uri: Uri, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

/** Provider with one favorited screenshot (must be excluded) and one
 *  recent 2-day-old screenshot (must be Stage B, never omakase). */
class FakeFavoriteAndRecentProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(
            arrayOf("_id", "_display_name", "_size", "date_added", "relative_path", "is_favorite"),
        )
        if (uri.toString().contains("/images/")) {
            val nowSec = System.currentTimeMillis() / 1000
            cursor.addRow(
                arrayOf<Any>(
                    1L, "Screenshot_fav.png", 2_000_000L,
                    nowSec - TimeUnit.DAYS.toSeconds(60), "Pictures/Screenshots/", 1,
                ),
            )
            cursor.addRow(
                arrayOf<Any>(
                    2L, "Screenshot_recent.png", 2_000_000L,
                    nowSec - TimeUnit.DAYS.toSeconds(2), "Pictures/Screenshots/", 0,
                ),
            )
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

/** Provider serving two trashed images with different DATE_EXPIRES values
 *  so Freed screen sorting and countdown labels can be verified. */
class FakeExpiringTrashProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(
            arrayOf("_id", "_display_name", "_size", "date_added", "relative_path", "date_expires"),
        )
        if (uri.toString().contains("/images/")) {
            val nowSec = System.currentTimeMillis() / 1000
            cursor.addRow(
                arrayOf<Any>(
                    1L, "later.jpg", 5_000_000L,
                    nowSec - TimeUnit.DAYS.toSeconds(40), "DCIM/Camera/",
                    nowSec + TimeUnit.DAYS.toSeconds(20),
                ),
            )
            cursor.addRow(
                arrayOf<Any>(
                    2L, "urgent.jpg", 3_000_000L,
                    nowSec - TimeUnit.DAYS.toSeconds(90), "DCIM/Camera/",
                    nowSec + TimeUnit.DAYS.toSeconds(3),
                ),
            )
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

/** Provider serving a screen recording video and SNS/messenger images
 *  across two folders (plus a tiny <1MB image that must be ignored). */
class FakePhase2Provider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(
            arrayOf("_id", "_display_name", "_size", "date_added", "relative_path"),
        )
        val oldSec = System.currentTimeMillis() / 1000 - TimeUnit.DAYS.toSeconds(30)
        when {
            uri.toString().contains("/video/") -> {
                cursor.addRow(
                    arrayOf<Any>(
                        10L, "Screen_Recording_2025.mp4", 35_000_000L,
                        oldSec, "Movies/Screen recordings/",
                    ),
                )
            }
            uri.toString().contains("/images/") -> {
                cursor.addRow(
                    arrayOf<Any>(
                        11L, "line_photo.jpg", 3_000_000L, oldSec, "Pictures/LINE/",
                    ),
                )
                cursor.addRow(
                    arrayOf<Any>(
                        12L, "discord_photo.jpg", 2_000_000L, oldSec, "Pictures/Discord/",
                    ),
                )
                cursor.addRow(
                    arrayOf<Any>(
                        13L, "tiny_sticker.png", 50_000L, oldSec, "Pictures/LINE/",
                    ),
                )
            }
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

/**
 * A stand-in that serves ONLY the MediaStore Files collection
 * (v0.13's wide scan): a large document, a large archive, a huge
 * unknown file — and three rows that must never become
 * candidates: an archive inside Android/data (untouchable range),
 * a small recent document (unqualified), and a photo (media is
 * the media collections' business). The other collections come
 * back empty. Rows are built from the requested projection, like
 * the real provider would answer.
 */
class FakeFilesProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val columns = projection?.map { it }?.toTypedArray()
            ?: arrayOf("_id", "_display_name", "_size", "date_added", "relative_path", "mime_type")
        val cursor = MatrixCursor(columns)
        if (!uri.toString().contains("/external/file")) return cursor
        val nowSec = System.currentTimeMillis() / 1000
        fun row(
            id: Long, name: String, size: Long, path: String, mime: String,
        ) {
            val values = HashMap<String, Any>()
            values["_id"] = id
            values["_display_name"] = name
            values["_size"] = size
            values["date_added"] = nowSec - 1000
            values["date_modified"] = nowSec - 1000
            values["relative_path"] = path
            values["mime_type"] = mime
            values["duration"] = 0L
            values["is_favorite"] = 0
            values["date_expires"] = 0L
            cursor.addRow(columns.map { values[it] ?: "" }.toTypedArray())
        }
        row(11L, "report.pdf", 30_000_000L, "Documents/", "application/pdf")
        row(12L, "backup.zip", 60_000_000L, "Download/", "application/zip")
        row(13L, "secret.zip", 500_000_000L, "Android/data/com.example/files/", "application/zip")
        row(14L, "note.pdf", 100_000L, "Documents/", "application/pdf")
        row(15L, "big.bin", 300_000_000L, "Misc/", "")
        row(16L, "photo.jpg", 50_000_000L, "Pictures/", "image/jpeg")
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(
        uri: Uri, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

/**
 * A stand-in that serves ONLY the MediaStore Files collection
 * with three small, recent files no wide size/age rule can
 * claim (v0.20, gap M1): one inside a folder named like an
 * uninstalled app's package, one inside a still-installed
 * app's folder, and one in Download/. Only the first may
 * become a candidate, and only as a leftover.
 */
class FakeLeftoverFilesProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val columns = projection?.map { it }?.toTypedArray()
            ?: arrayOf("_id", "_display_name", "_size", "date_added", "relative_path", "mime_type")
        val cursor = MatrixCursor(columns)
        if (!uri.toString().contains("/external/file")) return cursor
        val nowSec = System.currentTimeMillis() / 1000
        fun row(
            id: Long, name: String, size: Long, path: String, mime: String,
        ) {
            val values = HashMap<String, Any>()
            values["_id"] = id
            values["_display_name"] = name
            values["_size"] = size
            values["date_added"] = nowSec - 1000
            values["date_modified"] = nowSec - 1000
            values["relative_path"] = path
            values["mime_type"] = mime
            values["duration"] = 0L
            values["is_favorite"] = 0
            values["date_expires"] = 0L
            cursor.addRow(columns.map { values[it] ?: "" }.toTypedArray())
        }
        row(21L, "cache.dat", 3_000_000L, "com.example.gone/", "")
        row(22L, "alive.dat", 3_000_000L, "com.example.alive/", "")
        row(23L, "stray.bin", 3_000_000L, "Download/", "")
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

/**
 * Two photos with the same display name and size and IDENTICAL
 * bytes, served behind real file descriptors so the v0.12 hash
 * pass can read their contents through the ContentResolver. The
 * older row (id 1) is the set's original; id 2 is its copy.
 */
class FakeDupMediaProvider : ContentProvider() {

    private lateinit var contentFile: File

    override fun onCreate(): Boolean {
        contentFile = File.createTempFile("dup-content", ".bin").apply {
            writeBytes(CONTENT)
        }
        return true
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(
            arrayOf("_id", "_display_name", "_size", "date_added", "relative_path"),
        )
        if (uri.toString().contains("/images/")) {
            val nowSec = System.currentTimeMillis() / 1000
            cursor.addRow(
                arrayOf<Any>(
                    1L, "IMG_dup.jpg", CONTENT.size.toLong(),
                    nowSec - 2000, "Pictures/Camera/",
                ),
            )
            cursor.addRow(
                arrayOf<Any>(
                    2L, "IMG_dup.jpg", CONTENT.size.toLong(),
                    nowSec - 1000, "Pictures/Camera/",
                ),
            )
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(contentFile, ParcelFileDescriptor.MODE_READ_ONLY)

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(
        uri: Uri, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        val CONTENT: ByteArray = "duplicate-content".toByteArray()
    }
}

/** A provider whose queries block until the test releases them
 *  (v0.16): holds the scan mid-flight so the scanning screen can
 *  be inspected while the scan is genuinely still running. */
class FakeSlowMediaProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    @Suppress("UNUSED_PARAMETER")
    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        gate.await(30, TimeUnit.SECONDS)
        val cols = arrayOf(
            "_id", "_display_name", "_size", "date_added", "date_modified",
            "relative_path", "mime_type", "is_trashed",
        )
        val cursor = MatrixCursor(cols)
        val oldSec = System.currentTimeMillis() / 1000 - TimeUnit.DAYS.toSeconds(30)
        if (uri.toString().contains("/images/")) {
            cursor.addRow(arrayOf<Any>(
                1L, "Screenshot_slow.png", 2_000_000L, oldSec, oldSec,
                "Pictures/Screenshots/", "image/png", 0,
            ))
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        @Volatile var gate: CountDownLatch = CountDownLatch(0)
    }
}

/**
 * The user's device, as a provider (v0.16 bug report): 62,702
 * downloads, all older than the 180-day rule, all distinct names
 * (so no duplicate groups form). Sizes strictly decrease with the
 * index, so the default order (size descending) is the index
 * order: old_1.dat first, old_62702.dat last.
 */
class FakeHugeDownloadsProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(
            arrayOf("_id", "_display_name", "_size", "date_added", "relative_path"),
        )
        if (uri.toString().contains("/downloads")) {
            val oldSec = System.currentTimeMillis() / 1000 -
                TimeUnit.DAYS.toSeconds(200)
            for (i in 1..ITEM_COUNT) {
                cursor.addRow(
                    arrayOf<Any>(
                        i.toLong(), "old_$i.dat",
                        500_000L + (ITEM_COUNT - i) * 10L,
                        oldSec, "Download/",
                    ),
                )
            }
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(
        uri: Uri, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        const val ITEM_COUNT = 62_702
    }
}

/**
 * Failure injection (v0.18): every query throws, the way a
 * broken or vanished media provider behaves. Scans and trash
 * listings against this provider read NOTHING — the case that
 * used to be dressed up as an empty result.
 */
class FailingMediaProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor = throw RuntimeException("provider is broken")

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(
        uri: Uri, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

/**
 * Failure injection (v0.18): like [FakeMediaProvider] — one
 * screenshot in images — except the downloads collection
 * throws. The scan must land with what it could read and
 * announce the one range it could not.
 */
class PartialFailMediaProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        if (uri.toString().contains("/downloads")) {
            throw RuntimeException("downloads provider is broken")
        }
        val cursor = MatrixCursor(
            arrayOf("_id", "_display_name", "_size", "date_added", "relative_path"),
        )
        if (uri.toString().contains("/images/")) {
            cursor.addRow(
                arrayOf<Any>(
                    1L, "Screenshot_1.png", 2_000_000L,
                    System.currentTimeMillis() / 1000 - TimeUnit.DAYS.toSeconds(30),
                    "Pictures/Screenshots/",
                ),
            )
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(
        uri: Uri, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

/**
 * Three screenshots whose size order (B > C > A) and age order
 * (A oldest, then C, then B) disagree, so the v0.12 sort orders
 * are observably different on screen.
 */
class FakeSortMediaProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(
            arrayOf("_id", "_display_name", "_size", "date_added", "relative_path"),
        )
        if (uri.toString().contains("/images/")) {
            val nowSec = System.currentTimeMillis() / 1000
            cursor.addRow(
                arrayOf<Any>(
                    1L, "ShotA.png", 3_000_000L, nowSec - 3000, "Pictures/Screenshots/",
                ),
            )
            cursor.addRow(
                arrayOf<Any>(
                    2L, "ShotB.png", 9_000_000L, nowSec - 1000, "Pictures/Screenshots/",
                ),
            )
            cursor.addRow(
                arrayOf<Any>(
                    3L, "ShotC.png", 6_000_000L, nowSec - 2000, "Pictures/Screenshots/",
                ),
            )
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: Bundle?,
        cancellationSignal: CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(
        uri: Uri, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
