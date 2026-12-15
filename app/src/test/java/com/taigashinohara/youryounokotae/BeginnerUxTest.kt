package com.taigashinohara.youryounokotae

import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.R as MaterialR
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.io.File

/**
 * Beginner-facing screens added in v0.21: readable button ink,
 * a short introduction before the permission, one clear action
 * when permission is missing, plain tab names, empty-state hints,
 * and layouts that still show their words at a larger font.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BeginnerUxTest {

    @Test
    fun firstScreenExplainsBeforeAskingAndPostponeSkipsTheDialog() {
        val activity = launch()
        val root = activity.findViewById<View>(android.R.id.content)
        val texts = allText(root)
        assertTrue(texts.any { it.contains("空けられそうなものを探します") })
        assertTrue(texts.any { it.contains("外には送りません") })
        assertTrue(texts.any { it == "次へ" })
        assertFalse(texts.any { it == "スキャンする" })
        assertFalse(texts.any { it == "許可する" })
        assertEquals(null, shadowOf(activity).lastRequestedPermission)
        shoot(activity, "light-intro")

        findById(root, MainActivity.ID_INTRO_NEXT)!!.performClick()
        val ask = allText(root)
        assertTrue(ask.any { it.contains("写真と動画の許可が必要です") })
        assertTrue(ask.any { it == "許可する" })
        assertTrue(ask.any { it == "あとでにする" })
        assertFalse(ask.any { it == "スキャンする" })
        shoot(activity, "light-intro-permission")

        findById(root, MainActivity.ID_INTRO_LATER)!!.performClick()
        assertEquals("postponing must not open the system dialog", null, shadowOf(activity).lastRequestedPermission)
        assertNeedsPermission(root, settings = false)
        shoot(activity, "light-permission-postponed")
    }

    @Test
    fun deniedPermissionHasOnePrimaryActionNotAScanButton() {
        val activity = launch()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_INTRO_NEXT)!!.performClick()
        findById(root, MainActivity.ID_PERMISSION_GRANT)!!.performClick()
        val request = shadowOf(activity).lastRequestedPermission
        assertNotNull(request)
        activity.onRequestPermissionsResult(
            request.requestCode,
            request.requestedPermissions,
            IntArray(request.requestedPermissions.size) { PackageManager.PERMISSION_DENIED },
        )
        shadowOf(Looper.getMainLooper()).idle()
        // The OS will not show the dialog again in this test runtime
        // (no rationale), so the one action is the settings screen.
        assertNeedsPermission(root, settings = true)
        assertFalse(allText(root).any { it.contains("見えている範囲：まだ許可がありません") })
        shoot(activity, "light-permission-denied")
    }

    @Test
    fun detailWithoutPermissionOffersTheGrantNotAScan() {
        val activity = launch()
        val root = activity.findViewById<View>(android.R.id.content)
        findById(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        val texts = allText(root)
        assertTrue(texts.any { it.contains("先に写真と動画の許可が必要です") })
        assertTrue(texts.any { it == "写真と動画を許可する" })
        assertFalse(texts.any { it == "スキャンする" })
        assertTrue(findById(root, MainActivity.ID_SCAN_BUTTON) == null)
        assertTrue(findById(root, MainActivity.ID_PERMISSION_GRANT) != null)
    }

    @Test
    fun tabsAreSelfExplanatoryAndEmptyStatesSayWhatToDoNext() {
        grantMedia()
        val activity = launch()
        val root = activity.findViewById<View>(android.R.id.content)
        val labels = allText(root)
        assertTrue(labels.any { it == "ホーム" })
        assertTrue(labels.any { it == "候補" })
        assertTrue(labels.any { it == "ゴミ箱" })
        assertFalse(labels.any { it == "いま" })
        assertFalse(labels.any { it == "空いた" })

        findById(root, MainActivity.ID_NAV_DETAIL)!!.performClick()
        val detail = allText(root)
        assertTrue(detail.any { it.contains("まだスキャンしていません") })
        assertTrue(detail.any { it.contains("下のボタンで、空けられそうなものを探します") })

        findById(root, MainActivity.ID_NAV_FREED)!!.performClick()
        val freed = allText(root)
        assertTrue(freed.any { it.contains("0 KB") })
        assertFalse(freed.any { it.contains("0 B") })
        assertTrue(freed.any { it.contains("まだありません") })
        assertTrue(freed.any { it.contains("ホームでスキャン") })
        shoot(activity, "light-trash-empty")

        findById(root, MainActivity.ID_NAV_NOW)!!.performClick()
        shoot(activity, "light-home")
        assertScanContrast(activity, root)
    }

    @Test
    @Config(sdk = [34], qualifiers = "night")
    fun scanButtonMeetsContrastInDarkTheme() {
        grantMedia()
        val activity = launch()
        val root = activity.findViewById<View>(android.R.id.content)
        shoot(activity, "dark-home")
        assertScanContrast(activity, root)
        val quiet = findButton(root, "もっと広く見る")
        assertNotNull(quiet)
        val surface = MaterialColors.getColor(activity, MaterialR.attr.colorSurface, 0)
        assertTrue(
            "quiet button contrast ${contrast(quiet!!.currentTextColor, surface)}",
            contrast(quiet.currentTextColor, surface) >= 4.5,
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "night")
    fun introMeetsContrastInDarkTheme() {
        val activity = launch()
        shoot(activity, "dark-intro")
        val root = activity.findViewById<View>(android.R.id.content)
        val next = findButton(root, "次へ") as MaterialButton
        assertFilledContrast(next)
    }

    @Test
    @Config(sdk = [34], fontScale = 1.3f, qualifiers = "w360dp-h640dp")
    fun largeFontKeepsLabelsWholeAndTheIntroActionReachable() {
        val activity = launch()
        val root = activity.findViewById<View>(android.R.id.content)
        layout(activity)
        assertNoEllipsis(root)
        val next = findButton(root, "次へ")!!
        assertInScroll(next)
        findById(root, MainActivity.ID_INTRO_NEXT)!!.performClick()
        layout(activity)
        assertNoEllipsis(root)
        assertInScroll(findButton(root, "あとでにする")!!)

        grantMedia()
        val home = launch()
        val homeRoot = home.findViewById<View>(android.R.id.content)
        layout(home)
        assertNoEllipsis(homeRoot)
        val scan = findById(homeRoot, MainActivity.ID_SCAN_BUTTON) as TextView
        assertTrue(scan.height >= (48 * home.resources.displayMetrics.density).toInt())
        for (label in listOf("ホーム", "候補", "ゴミ箱")) {
            val tab = allTextViews(homeRoot).first { it.text.toString() == label }
            assertEquals("tab $label", 0, tab.layout.getEllipsisCount(0))
        }
    }

    @Test
    fun characterDrawingIsAFigureNotABlankPlaceholder() {
        val activity = launch()
        val body = ContextCompat.getColor(activity, R.color.character_body)
        for (mood in CharacterMood.entries) {
            val view = CharacterView(activity).apply { this.mood = mood }
            val bmp = Bitmap.createBitmap(480, 360, Bitmap.Config.ARGB_8888)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, 480, 360)
            view.draw(Canvas(bmp))
            var bodyHits = 0
            var other = 0
            var y = 0
            while (y < 360) {
                var x = 0
                while (x < 480) {
                    val pixel = bmp.getPixel(x, y)
                    if (colorClose(pixel, body)) bodyHits++
                    else if (Color.alpha(pixel) > 220 && !colorClose(pixel, body, 40)) other++
                    x += 2
                }
                y += 2
            }
            assertTrue("mood $mood should paint the body, hits=$bodyHits", bodyHits > 20)
            assertTrue("mood $mood should paint a face or luggage, not only a flat fill", other > 20)
        }
    }

    private fun assertNeedsPermission(root: View, settings: Boolean) {
        val texts = allText(root)
        assertFalse(texts.any { it == "スキャンする" })
        assertTrue(findById(root, MainActivity.ID_SCAN_BUTTON) == null)
        assertTrue(texts.any { it.contains("まだ許可がありません") || it.contains("許可がオフ") || it.contains("許可が必要です") })
        if (settings) {
            assertTrue(texts.any { it == "設定を開く" })
            assertFalse(texts.any { it == "写真と動画を許可する" })
            assertFalse(texts.any { it == "スキャンする" })
        } else {
            assertTrue(texts.any { it == "写真と動画を許可する" })
            assertFalse(texts.any { it == "設定を開く" })
        }
        val primary = findAll(root, MaterialButton::class.java)
            .map { it as MaterialButton }
            .filter { it.text.toString() == "設定を開く" || it.text.toString() == "写真と動画を許可する" }
        assertEquals(1, primary.size)
        assertFilledContrast(primary.first())
    }

    private fun assertScanContrast(activity: Activity, root: View) {
        val scan = findById(root, MainActivity.ID_SCAN_BUTTON) as MaterialButton
        assertFilledContrast(scan)
        val onSurface = MaterialColors.getColor(activity, MaterialR.attr.colorOnSurface, 0)
        assertTrue(
            "scan label must not use the heading ink",
            scan.currentTextColor != onSurface,
        )
    }

    private fun assertFilledContrast(button: MaterialButton) {
        val fill = buttonFill(button)
        val ratio = contrast(button.currentTextColor, fill)
        assertTrue(
            "「${button.text}」 contrast $ratio (text=${hex(button.currentTextColor)} fill=${hex(fill)})",
            ratio >= 4.5,
        )
    }

    private fun buttonFill(button: MaterialButton): Int {
        val tint = button.backgroundTintList
        return if (tint != null) {
            tint.getColorForState(button.drawableState, tint.defaultColor)
        } else {
            MaterialColors.getColor(button, MaterialR.attr.colorPrimary, 0)
        }
    }

    private fun contrast(foreground: Int, background: Int): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.04045) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        fun lum(color: Int): Double {
            return 0.2126 * channel(Color.red(color)) +
                0.7152 * channel(Color.green(color)) +
                0.0722 * channel(Color.blue(color))
        }
        val a = lum(foreground)
        val b = lum(background)
        val lighter = maxOf(a, b)
        val darker = minOf(a, b)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun hex(color: Int): String = String.format("#%08X", color)

    private fun colorClose(pixel: Int, color: Int, tol: Int = 18): Boolean =
        kotlin.math.abs(Color.red(pixel) - Color.red(color)) <= tol &&
            kotlin.math.abs(Color.green(pixel) - Color.green(color)) <= tol &&
            kotlin.math.abs(Color.blue(pixel) - Color.blue(color)) <= tol

    private fun assertNoEllipsis(root: View) {
        for (tv in allTextViews(root)) {
            val layout = tv.layout ?: continue
            for (line in 0 until layout.lineCount) {
                assertEquals(
                    "clipped: ${tv.text}",
                    0,
                    layout.getEllipsisCount(line),
                )
            }
        }
    }

    private fun assertInScroll(view: View) {
        var parent = view.parent
        var scroll: ScrollView? = null
        while (parent is View) {
            if (parent is ScrollView) scroll = parent
            parent = parent.parent
        }
        assertNotNull(scroll)
        val content = scroll!!.getChildAt(0)
        assertTrue(view.bottom <= content.height)
        val reachable = view.bottom <= scroll.height || scroll.canScrollVertically(1) || content.height > scroll.height
        assertTrue("action is below a page that cannot scroll", reachable)
    }

    private fun layout(activity: Activity) {
        val root = activity.findViewById<View>(android.R.id.content)
        val w = activity.resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val h = activity.resources.displayMetrics.heightPixels.coerceAtLeast(1)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
    }

    private fun shoot(activity: Activity, name: String) {
        val dir = System.getProperty("youryou.screenshots") ?: return
        val root = activity.findViewById<View>(android.R.id.content)
        val w = 1080
        val h = 2400
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val folder = File(dir)
        folder.mkdirs()
        File(folder, "$name.png").outputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun launch(): MainActivity =
        Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun grantMedia() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(
            android.Manifest.permission.READ_MEDIA_IMAGES,
            android.Manifest.permission.READ_MEDIA_VIDEO,
        )
    }

    private fun allText(root: View): List<String> = allTextViews(root).map { it.text.toString() }

    private fun allTextViews(root: View): List<TextView> {
        val out = mutableListOf<TextView>()
        fun walk(v: View) {
            if (v is TextView) out += v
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

    private fun findButton(root: View, label: String): MaterialButton? =
        findAll(root, MaterialButton::class.java)
            .map { it as MaterialButton }
            .firstOrNull { it.text.toString() == label }
}
