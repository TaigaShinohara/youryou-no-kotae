package com.taigashinohara.youryounokotae

import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.viewpager2.widget.ViewPager2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
import java.time.Duration

/** The first-run pages (docs/ONBOARDING_v1.md). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class OnboardingTest {

    // ---- rules ----

    @Test
    fun theValueThatAnswersTheTroubleComesFirst() {
        for (worry in listOf(null) + Worry.entries) {
            val pages = OnboardingLogic.pages(worry)
            assertEquals(IntroPage.entries.toSet(), pages.toSet())
            val effort = worry == Worry.EFFORT
            assertEquals(effort, pages.indexOf(IntroPage.OMAKASE) < pages.indexOf(IntroPage.RESTORE))
        }
        assertEquals(DetailSort.SIZE_DESC, OnboardingLogic.firstSort(Worry.EFFORT))
        assertEquals(DetailSort.DEFAULT, OnboardingLogic.firstSort(null))
    }

    @Test
    fun aPageThatWaitsForAnAnswerIsTheLastOneReachable() {
        fun last(worry: Worry?, tried: Boolean, permitted: Boolean) =
            OnboardingLogic.pages(worry)[OnboardingLogic.reachable(worry, tried, permitted) - 1]
        assertEquals(IntroPage.CHOICE, last(null, tried = false, permitted = true))
        assertEquals(IntroPage.TRY, last(Worry.EFFORT, tried = false, permitted = true))
        assertEquals(IntroPage.PERMISSION, last(Worry.FEAR, tried = true, permitted = false))
        assertEquals(IntroPage.START, last(Worry.UNSURE, tried = true, permitted = true))
    }

    @Test
    fun theLitDotMovesOnEveryPageAndEndsAtTheRight() {
        val total = IntroPage.entries.size
        val starts = (0 until total).map { OnboardingLogic.dotWindowStart(it.toFloat(), total) }
        assertEquals(0f, starts.first())
        assertEquals((total - 5).toFloat(), starts.last())
        assertEquals(4f, total - 1 - starts.last())
        assertEquals(starts, starts.sorted())
        assertEquals(0f, OnboardingLogic.dotWindowStart(2f, 3))
    }

    @Test
    fun praiseIsNeverRepeatedInARow() {
        val res = RuntimeEnvironment.getApplication().resources
        for (array in listOf(
            R.array.intro_praise_choice, R.array.intro_praise_try, R.array.intro_praise_start,
        )) {
            val count = res.getStringArray(array).size
            assertTrue(count >= 3)
            for (last in -1 until count) assertNotEquals(last, OnboardingLogic.nextPraise(last, count))
        }
    }

    // ---- the walk ----

    @Test
    fun answeringPraisesFirstThenShowsTheResultOnItsOwnPage() {
        val s = Screen()
        s.tap(MainActivity.ID_INTRO_NEXT)
        assertNull("no next button on a question", s.find(MainActivity.ID_INTRO_NEXT))
        s.pager().setCurrentItem(2, false)
        s.settle()
        assertEquals("cannot pass an unanswered question", 1, s.pager().currentItem)

        s.find(MainActivity.ID_INTRO_CHOICE_EFFORT)!!.performClick()
        s.find(MainActivity.ID_INTRO_CHOICE_FEAR)!!.performClick()
        s.pass(300)
        assertEquals(1, s.pager().currentItem)
        assertTrue((s.find(MainActivity.ID_INTRO_PRAISE) as TextView).text.isNotEmpty())
        assertFalse(s.text().contains("ぴったり"))
        s.settle()
        assertEquals("a second press never skips a page", 2, s.pager().currentItem)
        assertTrue(s.text().contains("「選ぶのが面倒」な"))
        assertFalse(s.text().contains("大事なものまで"))
        s.tap(MainActivity.ID_INTRO_NEXT)
        s.tap(MainActivity.ID_INTRO_NEXT)
        assertTrue(s.text().contains("まとめて任せる"))
    }

    @Test
    fun aChangedAnswerChangesTheResult() {
        val s = Screen()
        s.tap(MainActivity.ID_INTRO_NEXT)
        s.tap(MainActivity.ID_INTRO_CHOICE_EFFORT)
        s.tap(MainActivity.ID_INTRO_BACK)
        s.tap(MainActivity.ID_INTRO_CHOICE_UNSURE)
        assertTrue(s.text().contains("まずは一緒に"))
        assertEquals("UNSURE", s.prefs().getString("introWorry", null))
    }

    @Test
    fun theLastButtonStartsTheRealScan() {
        val s = Screen()
        s.toPermission()
        assertNull("nothing asked before its page", shadowOf(s.activity).lastRequestedPermission)
        assertFalse(s.done())
        s.find(MainActivity.ID_PERMISSION_GRANT)!!.performClick()
        val request = shadowOf(s.activity).lastRequestedPermission
        assertNotNull(request)
        grant()
        s.activity.onRequestPermissionsResult(
            request.requestCode, request.requestedPermissions,
            IntArray(request.requestedPermissions.size) { PackageManager.PERMISSION_GRANTED },
        )
        s.settle()
        assertTrue(s.text().contains("最初のスキャンを"))
        s.find(MainActivity.ID_SCAN_BUTTON)!!.performClick()
        s.pass(300)
        assertNull(s.find(MainActivity.ID_SCAN_PROGRESS))
        s.pass(1000)
        assertTrue(s.done())
        assertNull(s.find(MainActivity.ID_INTRO_SKIP))
        assertEquals(View.VISIBLE, s.activity.findViewById<View>(MainActivity.ID_NAV_NOW).visibility)
    }

    @Test
    fun denyingLeavesTheIntroductionWithOneWayOn() {
        val s = Screen()
        s.toPermission()
        s.find(MainActivity.ID_PERMISSION_GRANT)!!.performClick()
        val request = shadowOf(s.activity).lastRequestedPermission
        s.activity.onRequestPermissionsResult(
            request.requestCode, request.requestedPermissions,
            IntArray(request.requestedPermissions.size) { PackageManager.PERMISSION_DENIED },
        )
        s.settle()
        assertTrue(s.done())
        assertNull(s.find(MainActivity.ID_SCAN_BUTTON))
        // The OS will not ask again in this runtime, so: settings.
        assertEquals("設定を開く", (s.find(MainActivity.ID_PERMISSION_GRANT) as TextView).text.toString())
    }

    @Test
    fun skipPostponeAndTryLaterAllLeaveWithoutAskingAndStayGone() {
        val exits = listOf<(Screen) -> Unit>(
            { it.tap(MainActivity.ID_INTRO_SKIP) },
            { it.toTry(); it.tap(MainActivity.ID_INTRO_TRY_LATER) },
            { it.toPermission(); it.tap(MainActivity.ID_INTRO_LATER) },
        )
        for (exit in exits) {
            RuntimeEnvironment.getApplication().getSharedPreferences("youryou", 0).edit().clear().commit()
            val s = Screen()
            exit(s)
            assertTrue(s.done())
            assertNull(shadowOf(s.activity).lastRequestedPermission)
            assertEquals(
                "写真と動画を許可する",
                (s.find(MainActivity.ID_PERMISSION_GRANT) as TextView).text.toString(),
            )
            assertNull(Screen().find(MainActivity.ID_INTRO_SKIP))
        }
    }

    @Test
    fun skippingWhilePraiseIsUpDoesNotTurnThePageLater() {
        val s = Screen()
        s.tap(MainActivity.ID_INTRO_NEXT)
        s.find(MainActivity.ID_INTRO_CHOICE_FEAR)!!.performClick()
        s.find(MainActivity.ID_INTRO_SKIP)!!.performClick()
        s.settle()
        assertNotNull(s.find(MainActivity.ID_PERMISSION_GRANT))
        assertNull(s.find(MainActivity.ID_INTRO_SKIP))
    }

    @Test
    fun systemBackTurnsAPageBackAndLeavesFromTheFirst() {
        val s = Screen()
        s.tap(MainActivity.ID_INTRO_NEXT)
        s.activity.onBackPressedDispatcher.onBackPressed()
        s.settle()
        assertEquals(0, s.pager().currentItem)
        assertFalse(s.activity.isFinishing)
        s.activity.onBackPressedDispatcher.onBackPressed()
        assertTrue(s.activity.isFinishing)
    }

    @Test
    fun rotationKeepsThePageAndTheAnswer() {
        val s = Screen()
        s.toTry()
        val saved = Bundle()
        s.controller.saveInstanceState(saved)
        val again = Screen(saved)
        assertEquals(IntroPage.TRY.ordinal, again.pager().currentItem)
        again.tap(MainActivity.ID_INTRO_BACK)
        assertTrue(again.text().contains("ゴミ箱へ移す"))
    }

    @Test
    fun withAnimationsOffEveryPageStillShowsItsWords() {
        Settings.Global.putFloat(
            RuntimeEnvironment.getApplication().contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE, 0f,
        )
        val s = Screen()
        s.toPermission {
            s.all().filter { it is TextView && it.text.isNotEmpty() }.forEach {
                assertEquals("${(it as TextView).text}", 1f, it.alpha)
            }
        }
    }

    // ---- helpers ----

    private fun grant() = shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(
        android.Manifest.permission.READ_MEDIA_IMAGES,
        android.Manifest.permission.READ_MEDIA_VIDEO,
    )

    private class Screen(saved: Bundle? = null) {
        val controller = Robolectric.buildActivity(MainActivity::class.java).apply {
            if (saved == null) setup() else setup(saved)
        }
        val activity: MainActivity = controller.get()
        private val root: View = activity.findViewById(android.R.id.content)

        init {
            settle()
        }

        fun prefs() = activity.getSharedPreferences("youryou", 0)
        fun done() = prefs().getBoolean("introDone", false)

        fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

        fun settle() = repeat(3) {
            val m = activity.resources.displayMetrics
            root.forceLayout()
            root.measure(
                View.MeasureSpec.makeMeasureSpec(m.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(m.heightPixels, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, m.widthPixels, m.heightPixels)
            pass(1500)
        }

        fun tap(id: Int) {
            find(id)!!.performClick()
            settle()
        }

        fun toTry(each: () -> Unit = {}) {
            each()
            tap(MainActivity.ID_INTRO_NEXT); each()
            tap(MainActivity.ID_INTRO_CHOICE_FEAR); each()
            repeat(IntroPage.TRY.ordinal - IntroPage.MATCH.ordinal) {
                tap(MainActivity.ID_INTRO_NEXT); each()
            }
            assertNotNull(find(MainActivity.ID_INTRO_TRY))
        }

        fun toPermission(each: () -> Unit = {}) {
            toTry(each)
            tap(MainActivity.ID_INTRO_TRY); each()
            tap(MainActivity.ID_INTRO_NEXT); each()
            tap(MainActivity.ID_INTRO_NEXT); each()
            assertNotNull(find(MainActivity.ID_PERMISSION_GRANT))
        }

        fun pager() = all().first { it is ViewPager2 } as ViewPager2
        fun find(id: Int): View? = all().firstOrNull { it.id == id }
        fun text() = all().filterIsInstance<TextView>().joinToString("\n") { it.text }

        fun all(): List<View> {
            fun walk(v: View): List<View> =
                listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { walk(g.getChildAt(it)) } }
                    ?: emptyList())
            return walk(root)
        }
    }
}
