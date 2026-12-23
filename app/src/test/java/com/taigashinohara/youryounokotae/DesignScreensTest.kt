package com.taigashinohara.youryounokotae

import android.app.Activity
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
import java.util.concurrent.TimeUnit

/**
 * The 「荷ほどき」 look, walked end to end: every main screen in the light
 * and dark themes and on a narrow display with larger text. Checks what
 * must hold on all of them — nothing runs off the right edge, buttons
 * keep their words, and words stay readable on their own background.
 * With -Dyouryou.screenshots=DIR it also writes each screen as a PNG.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignScreensTest {

    @Test
    fun light() = walk("light")

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xhdpi")
    fun dark() = walk("dark")

    @Test
    @Config(sdk = [34], fontScale = 1.3f, qualifiers = "w360dp-h640dp-xhdpi")
    fun narrowWithLargeText() = walk("narrow")

    private fun walk(prefix: String) {
        walkIntro(prefix)
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(
            android.Manifest.permission.READ_MEDIA_IMAGES,
            android.Manifest.permission.READ_MEDIA_VIDEO,
        )
        Robolectric.buildContentProvider(DesignMediaProvider::class.java).create("media")
        val activity = launch()
        val root = content(activity)
        check(activity, root, "$prefix-02-home")
        byId(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        check(activity, root, "$prefix-03-not-scanned")

        byId(root, MainActivity.ID_SCAN_BUTTON)!!.performClick()
        // Before the looper runs: afterwards the scan is already over.
        layout(activity, root, idle = false)
        check(activity, root, "$prefix-04-scanning", idle = false)
        assertNotNull(byId(root, MainActivity.ID_SCAN_PROGRESS))
        val deadline = System.currentTimeMillis() + 20_000
        while (byId(root, MainActivity.ID_RESCAN_BUTTON) == null &&
            System.currentTimeMillis() < deadline
        ) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        assertNotNull(byId(root, MainActivity.ID_OMAKASE_BUTTON))
        assertNotNull(byId(root, MainActivity.ID_CHECK_SECTION))
        check(activity, root, "$prefix-05-candidates")

        byDescription(root, "大容量動画")!!.performClick()
        layout(activity, root)
        byId(root, MainActivity.ID_CARD_PICK)!!.performClick()
        check(activity, root, "$prefix-06-list")
        byId(root, MainActivity.ID_CONFIRM_BUTTON)!!.performClick()
        checkSheet(activity, "$prefix-07-confirm")
        byId(root, MainActivity.ID_CARD_THUMB)!!.performClick()
        checkSheet(activity, "$prefix-08-preview")
        ShadowDialog.getLatestDialog().dismiss()

        byId(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        byId(root, MainActivity.ID_NAV_NOW)!!.performClick()
        check(activity, root, "$prefix-09-home-scanned")
        byId(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        byId(root, MainActivity.ID_OMAKASE_BUTTON)!!.performClick()
        checkSheet(activity, "$prefix-10-omakase")
        ShadowDialog.getLatestDialog().dismiss()
        byId(root, MainActivity.ID_NAV_FREED)!!.performClick()
        check(activity, root, "$prefix-11-trash")

        byId(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        byDescription(root, "大容量動画")!!.performClick()
        layout(activity, root)
        byId(root, MainActivity.ID_CARD_THUMB)!!.performClick()
        byId(ShadowDialog.getLatestDialog().window!!.decorView, MainActivity.ID_ESCAPE_BUTTON)!!
            .performClick()
        checkSheet(activity, "$prefix-12-copy")
        ShadowDialog.getLatestDialog().dismiss()
        byText(root, "残す")!!.performClick()
        byId(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        byDescription(root, "残したもの")!!.performClick()
        check(activity, root, "$prefix-13-kept")

        // The system back leaves an inner list for the candidates, not the app.
        (activity as MainActivity).onBackPressedDispatcher.onBackPressed()
        assertNotNull(byId(root, MainActivity.ID_RESCAN_BUTTON))
        assertTrue(!activity.isFinishing)

        // The figure needs real storage numbers, which the JVM has none of.
        val box = android.widget.LinearLayout(activity).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
            setBackgroundColor(androidx.core.content.ContextCompat.getColor(activity, R.color.md_surface))
            addView(activity.buildStorageFigure(
                StorageLogic.shares(128_000_000_000L, 20_000_000_000L, 1_800_000_000L)!!,
            ))
        }
        check(activity, box, "$prefix-14-storage")
    }

    /** Every first-run page, with its motion finished. */
    private fun walkIntro(prefix: String) {
        val activity = launch()
        val root = content(activity)
        fun page(name: String) {
            repeat(3) {
                layout(activity, root)
                shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1500))
            }
            check(activity, root, "$prefix-intro-$name")
        }
        fun next(id: Int = MainActivity.ID_INTRO_NEXT) = byId(root, id)!!.performClick()
        page("01-hook"); next()
        page("02-choice"); next(MainActivity.ID_INTRO_CHOICE_FEAR)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        check(activity, root, "$prefix-intro-02-praise", idle = false)
        for (name in listOf(
            "03-match", "04-identity", "05-restore", "06-omakase",
            "07-scan", "08-look", "09-trash",
        )) {
            page(name); next()
        }
        page("10-try"); next(MainActivity.ID_INTRO_TRY)
        for (name in listOf("11-result", "12-future")) {
            page(name); next()
        }
        page("13-permission")
        assertNotNull(byId(root, MainActivity.ID_PERMISSION_GRANT))
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(
            android.Manifest.permission.READ_MEDIA_IMAGES,
        )
        next(MainActivity.ID_PERMISSION_GRANT)
        page("14-start")
        assertNotNull(byId(root, MainActivity.ID_SCAN_BUTTON))
    }

    private fun checkSheet(activity: Activity, name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        val sheet = ShadowDialog.getLatestDialog()
            .findViewById<ViewGroup>(com.google.android.material.R.id.design_bottom_sheet)
        check(activity, sheet, name)
    }

    private fun check(activity: Activity, root: View, name: String, idle: Boolean = true) {
        layout(activity, root, idle)
        shoot(root, name)
        val density = activity.resources.displayMetrics.density
        for (view in all(root)) {
            if (view !is TextView || !view.isShown && view.visibility != View.VISIBLE) continue
            if (view.width == 0 || view.text.isEmpty()) continue
            if (onAnotherPage(view)) continue
            val at = IntArray(2)
            offset(view, root, at)
            assertTrue(
                "$name: 「${view.text}」 runs off the edge (${at[0]}..${at[0] + view.width} of ${root.width})",
                at[0] >= 0 && at[0] + view.width <= root.width,
            )
            assertTrue(
                "$name: 「${view.text}」 is not in the app's typeface",
                widthOf(view.typeface) in faces(activity),
            )
            if (view is MaterialButton) {
                assertTrue("$name: 「${view.text}」 is under 48dp", view.height >= (48 * density).toInt() - 1)
                val lines = view.layout ?: continue
                if (view.id != MainActivity.ID_FOLDER_FILTER_ROW) {
                    for (i in 0 until lines.lineCount) {
                        assertEquals("$name: 「${view.text}」 is cut", 0, lines.getEllipsisCount(i))
                    }
                }
            }
            if (!view.isEnabled) continue
            val back = backgroundOf(view, root)
            val ratio = contrast(view.currentTextColor, back)
            assertTrue("$name: 「${view.text}」 contrast $ratio", ratio >= 4.5)
        }
    }

    /** The pager may keep the neighbouring page ready beside the screen. */
    private fun onAnotherPage(view: View): Boolean =
        generateSequence(view) { it.parent as? View }
            .any { it.parent?.parent is androidx.viewpager2.widget.ViewPager2 && it.left != 0 }

    /** Typeface objects of one font file need not be equal, but the
     *  width of a Latin line tells this font from the system's. */
    private fun faces(activity: Activity): List<Float> {
        val family = activity.resources.getFont(R.font.zen_maru_gothic)
        val widths = listOf(android.graphics.Typeface.NORMAL, android.graphics.Typeface.BOLD)
            .map { widthOf(android.graphics.Typeface.create(family, it)) }
        assertTrue(widthOf(android.graphics.Typeface.DEFAULT) !in widths)
        assertTrue(widthOf(android.graphics.Typeface.DEFAULT_BOLD) !in widths)
        return widths
    }

    private fun widthOf(face: android.graphics.Typeface?): Float =
        android.graphics.Paint().apply { typeface = face; textSize = 100f }
            .measureText("Wijmg 0123 MB")

    /** The nearest solid color painted behind [view]. */
    private fun backgroundOf(view: View, root: View): Int {
        var v: View? = view
        while (v != null) {
            if (v is MaterialButton) {
                val tint = v.backgroundTintList?.getColorForState(v.drawableState, 0)
                if (tint != null && Color.alpha(tint) == 255) return tint
            } else {
                val bg = v.background
                val color = when (bg) {
                    is android.graphics.drawable.ColorDrawable -> bg.color
                    is android.graphics.drawable.GradientDrawable -> bg.color?.defaultColor
                    else -> null
                }
                if (color != null && Color.alpha(color) == 255) return color
            }
            if (v === root) break
            v = v.parent as? View
        }
        return com.google.android.material.color.MaterialColors.getColor(
            root, com.google.android.material.R.attr.colorSurface, 0,
        )
    }

    private fun contrast(a: Int, b: Int): Double {
        fun lum(c: Int): Double = androidx.core.graphics.ColorUtils.calculateLuminance(c)
        val hi = maxOf(lum(a), lum(b))
        val lo = minOf(lum(a), lum(b))
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun offset(view: View, root: View, out: IntArray) {
        var x = 0
        var v: View = view
        while (v !== root) {
            val parent = v.parent as? View ?: break
            x += v.left - parent.scrollX
            v = parent
        }
        out[0] = x
    }

    private fun layout(activity: Activity, root: View, idle: Boolean = true) {
        val metrics = activity.resources.displayMetrics
        val isSheet = root !== content(activity)
        // A list binds on one pass and shows what it bound on the next.
        repeat(2) {
            if (idle) shadowOf(Looper.getMainLooper()).idle()
            root.forceLayout()
            root.measure(
                View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
                if (isSheet) View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                else View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        }
    }

    private fun shoot(root: View, name: String) {
        val dir = System.getProperty("youryou.screenshots") ?: return
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun launch(): MainActivity =
        Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun content(activity: Activity): View = activity.findViewById(android.R.id.content)

    private fun all(root: View): List<View> =
        listOf(root) + ((root as? ViewGroup)?.let { g ->
            (0 until g.childCount).filter { g.getChildAt(it).visibility == View.VISIBLE }
                .flatMap { all(g.getChildAt(it)) }
        } ?: emptyList())

    private fun byId(root: View, id: Int): View? = all(root).firstOrNull { it.id == id }

    private fun byText(root: View, text: String): View? =
        all(root).firstOrNull { it is TextView && it.text.toString() == text }

    private fun byDescription(root: View, part: String): View? =
        all(root).firstOrNull { it.contentDescription?.contains(part) == true }
}

/** Enough of a phone to fill both halves of the candidates screen. */
class DesignMediaProvider : android.content.ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(
            arrayOf(
                MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.RELATIVE_PATH,
            ),
        )
        val now = System.currentTimeMillis() / 1000
        fun row(id: Long, name: String, mb: Long, days: Long, path: String) = cursor.addRow(
            arrayOf<Any>(id, name, mb * 1_000_000L, now - TimeUnit.DAYS.toSeconds(days), path),
        )
        val address = uri.toString()
        if (address.contains("/images/")) {
            row(1, "Screenshot_20250301-101530.png", 3, 200, "Pictures/Screenshots/")
            row(2, "Screenshot_20250402-081112.png", 2, 180, "Pictures/Screenshots/")
            row(3, "IMG_20250110_panorama.jpg", 48, 300, "DCIM/Camera/")
        } else if (address.contains("/video/")) {
            row(10, "VID_20250815_沖縄旅行_海で撮った長い動画.mp4", 640, 120, "DCIM/Camera/")
            row(11, "VID_1102.mp4", 310, 40, "Movies/")
        } else if (address.contains("/downloads")) {
            row(20, "setup-app-release.apk", 412, 90, "Download/")
        }
        return cursor
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, queryArgs: android.os.Bundle?,
        cancellationSignal: android.os.CancellationSignal?,
    ): Cursor = query(uri, projection, null, null, null)

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0
}
