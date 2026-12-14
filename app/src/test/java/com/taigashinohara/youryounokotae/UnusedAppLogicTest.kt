package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.12 (competitor gap F2): sleeping apps. The opt-in gate and
 * the threshold are pinned here: without usage access there are
 * NO app candidates, ever; with it, only apps past the threshold
 * (and never this app, never system apps) are candidates.
 */
class UnusedAppLogicTest {

    private val now = 1_700_000_000_000L
    private val dayMs = 86_400_000L

    private fun daysAgo(days: Long): Long = now - days * dayMs

    private fun app(
        pkg: String, size: Long = 100_000_000L, lastUsedMs: Long,
        isSystem: Boolean = false,
    ) = UnusedApp(
        packageName = pkg, label = pkg, sizeBytes = size,
        lastUsedMs = lastUsedMs, isSystem = isSystem,
    )

    @Test
    fun allAppsShowsEverythingButOwnSortedBySize() {
        // v0.20 (gaps M2/M4): the all-apps list is a SHOWING list,
        // not a nomination — recently used and system apps are in
        // (they occupy real space), only this app itself is out,
        // and the order is size, biggest first.
        val raw = listOf(
            app("com.example.small", size = 10_000_000L, lastUsedMs = daysAgo(1)),
            app("com.example.big", size = 900_000_000L, lastUsedMs = daysAgo(300)),
            app("com.android.systemui", size = 500_000_000L, lastUsedMs = daysAgo(2), isSystem = true),
            app("com.taigashinohara.youryounokotae", size = 50_000_000L, lastUsedMs = daysAgo(0)),
        )
        val all = UnusedAppLogic.allApps(raw, "com.taigashinohara.youryounokotae")
        assertEquals(
            listOf("com.example.big", "com.android.systemui", "com.example.small"),
            all.map { it.packageName },
        )
    }

    @Test
    fun allAppsGateIsTheSameOptIn() {
        // Without usage access the all-apps list is empty too:
        // one gate for everything this app shows about apps.
        val raw = listOf(app("com.example.big", lastUsedMs = daysAgo(300)))
        assertTrue(
            UnusedAppLogic.visibleAllApps(false, raw, "com.taigashinohara.youryounokotae").isEmpty(),
        )
        assertEquals(
            1,
            UnusedAppLogic.visibleAllApps(true, raw, "com.taigashinohara.youryounokotae").size,
        )
    }

    @Test
    fun thresholdIsNinetyDays() {
        assertFalse(UnusedAppLogic.isUnused(daysAgo(89), now))
        assertTrue(UnusedAppLogic.isUnused(daysAgo(90), now))
        assertTrue(UnusedAppLogic.isUnused(daysAgo(200), now))
        // Recently used, future timestamps (clock skew) and unknown
        // (0) never count as unused.
        assertFalse(UnusedAppLogic.isUnused(daysAgo(1), now))
        assertFalse(UnusedAppLogic.isUnused(now + dayMs, now))
        assertFalse(UnusedAppLogic.isUnused(0L, now))
    }

    @Test
    fun withoutAccessThereAreNoCandidates() {
        // The opt-in gate: even with plainly sleeping apps in the
        // raw list, no access means no candidates — the UI shows
        // the not-visible line and nothing about apps.
        val raw = listOf(
            app("com.example.sleeping", lastUsedMs = daysAgo(300)),
            app("com.example.alsosleeping", lastUsedMs = daysAgo(120)),
        )
        val visible = UnusedAppLogic.visibleApps(
            granted = false, apps = raw, nowMs = now, ownPackage = "com.taigashinohara.youryounokotae",
        )
        assertTrue(visible.isEmpty())
    }

    @Test
    fun candidatesExcludeOwnSystemAndRecentAndSortBySize() {
        val raw = listOf(
            app("com.example.small", size = 10_000_000L, lastUsedMs = daysAgo(100)),
            app("com.example.big", size = 900_000_000L, lastUsedMs = daysAgo(95)),
            app("com.example.recent", size = 5_000_000_000L, lastUsedMs = daysAgo(10)),
            app("com.android.system", size = 5_000_000_000L, lastUsedMs = daysAgo(300), isSystem = true),
            app("com.taigashinohara.youryounokotae", size = 5_000_000_000L, lastUsedMs = daysAgo(300)),
        )
        val out = UnusedAppLogic.visibleApps(
            granted = true, apps = raw, nowMs = now,
            ownPackage = "com.taigashinohara.youryounokotae",
        )
        assertEquals(listOf("com.example.big", "com.example.small"), out.map { it.packageName })
    }

    @Test
    fun neverUsedSinceInstallIsCandidateByInstallTime() {
        // loadRaw falls back to firstInstallTime when an app has no
        // usage record; an old install time is then what makes it
        // a candidate — the "never opened it" case.
        val raw = listOf(app("com.example.neveropened", lastUsedMs = daysAgo(400)))
        val out = UnusedAppLogic.candidates(raw, now, "com.taigashinohara.youryounokotae")
        assertEquals(1, out.size)
    }

    @Test
    fun lastUsedTextRendersPlainly() {
        assertEquals("10日間使っていません", UnusedAppLogic.lastUsedText(daysAgo(10), now))
        assertEquals("約3か月使っていません", UnusedAppLogic.lastUsedText(daysAgo(95), now))
        assertEquals("1年以上使っていません", UnusedAppLogic.lastUsedText(daysAgo(400), now))
        assertEquals("最近使われました", UnusedAppLogic.lastUsedText(now, now))
    }
}
