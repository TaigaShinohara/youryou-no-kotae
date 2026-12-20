package com.taigashinohara.youryounokotae

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import android.os.storage.StorageManager
import java.util.concurrent.TimeUnit

/**
 * One installed app as a "sleeping app" candidate (v0.12,
 * competitor gap F2 — the user adopted the survey's
 * recommendation on 2026-12-06, with usage access kept opt-in).
 *
 * This is deliberately NOT a [Candidate]: an app cannot go to the
 * MediaStore trash, and this app never deletes another app. A
 * sleeping app is shown in its own frame on Detail and leads out
 * to the OS's own uninstall / app-info screens, where Android
 * itself asks for confirmation.
 */
data class UnusedApp(
    val packageName: String,
    val label: String,
    /** App + data + cache bytes from StorageStats; 0 when the
     *  stats could not be read (the card then shows no size). */
    val sizeBytes: Long,
    /** Last use as wall-clock millis (UsageStats lastTimeUsed, or
     *  the install time when the app has no usage record at all);
     *  0 when neither is known — and 0 never counts as unused. */
    val lastUsedMs: Long,
    val isSystem: Boolean,
)

object UnusedAppLogic {

    /**
     * Days without use before an app counts as sleeping. This
     * threshold is a value the implementation set (90 days, in
     * line with the genre's usual "a few months"), NOT a user
     * decision — recorded as such in docs/FIX_v0.12.md.
     */
    const val UNUSED_DAYS = 90L

    fun isUnused(lastUsedMs: Long, nowMs: Long): Boolean =
        lastUsedMs > 0L &&
            nowMs - lastUsedMs >= TimeUnit.DAYS.toMillis(UNUSED_DAYS)

    /**
     * The sleeping apps among [apps]: unused by the threshold,
     * never this app itself, never system apps (they cannot be
     * uninstalled, only disabled — a different conversation).
     * Biggest first, like every other list in this app.
     */
    fun candidates(
        apps: List<UnusedApp>, nowMs: Long, ownPackage: String,
    ): List<UnusedApp> =
        apps.filter {
            it.packageName != ownPackage && !it.isSystem &&
                isUnused(it.lastUsedMs, nowMs)
        }.sortedWith(
            compareByDescending<UnusedApp> { it.sizeBytes }.thenBy { it.label }
        )

    /**
     * The opt-in gate, as one pure decision the UI always goes
     * through: without usage access the answer is empty — nothing
     * about apps is shown, whatever was (or could be) gathered.
     */
    fun visibleApps(
        granted: Boolean, apps: List<UnusedApp>, nowMs: Long, ownPackage: String,
    ): List<UnusedApp> =
        if (!granted) emptyList() else candidates(apps, nowMs, ownPackage)

    /**
     * Every installed app except this one, biggest first (v0.20,
     * Mix Cleaner gaps M2/M4: an App Manager / Usage Insights
     * equivalent). Unlike [candidates] there is no unused filter
     * and no system-app exclusion: this list's job is to SHOW
     * where the space went, not to nominate anything. System apps
     * are shown with their size — they occupy real space — and
     * the UI offers them the app-info way out only (they cannot
     * be uninstalled, and pretending otherwise would be a claim
     * this app cannot keep). Nothing here is a [Candidate]:
     * no trash, no omakase, only the OS's own screens.
     */
    fun allApps(apps: List<UnusedApp>, ownPackage: String): List<UnusedApp> =
        apps.filter { it.packageName != ownPackage }
            .sortedWith(
                compareByDescending<UnusedApp> { it.sizeBytes }.thenBy { it.label }
            )

    /** The same opt-in gate as [visibleApps], for [allApps]:
     *  without usage access, nothing about apps is shown. */
    fun visibleAllApps(
        granted: Boolean, apps: List<UnusedApp>, ownPackage: String,
    ): List<UnusedApp> =
        if (!granted) emptyList() else allApps(apps, ownPackage)

    /** How long since the last use, in the card's plain words. */
    fun lastUsedText(lastUsedMs: Long, nowMs: Long): String {
        val days = (nowMs - lastUsedMs) / TimeUnit.DAYS.toMillis(1)
        return when {
            days >= 365 -> "1年以上使っていません"
            days >= 30 -> "約${days / 30}か月使っていません"
            days >= 1 -> "${days}日間使っていません"
            else -> "最近使われました"
        }
    }
}

/**
 * Reads the raw material for [UnusedAppLogic]: which apps are
 * installed, when each was last used, and how big each is.
 * Everything here needs the usage-access grant (PACKAGE_USAGE_STATS,
 * granted by the user in the OS settings — it is not a runtime
 * permission), and listing the installed apps at all needs
 * QUERY_ALL_PACKAGES (Android 11+ package visibility); both are
 * declared in the manifest and recorded in docs/FIX_v0.12.md.
 * Every read fails soft: a piece that cannot be read comes back
 * empty or 0 rather than guessed.
 */
class UnusedAppRepository(private val context: Context) {

    /** True only when the user has actually granted usage access
     *  (AppOps mode ALLOWED for GET_USAGE_STATS). */
    fun hasAccess(): Boolean = try {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        appOps?.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        ) == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) {
        false
    }

    /** The installed package names only (v0.20): the leftover
     *  scan's ground truth for "this app is gone" (LeftoverLogic).
     *  Names only — no sizes, no usage — and read only when the
     *  caller is running the wide scan. Fails soft to the empty
     *  set, which simply means no leftover is claimed. */
    fun installedPackageNames(): Set<String> = try {
        context.packageManager.getInstalledPackages(0)
            .mapTo(HashSet()) { it.packageName }
    } catch (e: Exception) {
        emptySet()
    }

    /** Every installed package with its last use and size,
     *  unfiltered — [UnusedAppLogic] does the deciding. Callers
     *  must gate on [hasAccess] first (MainActivity does, through
     *  [UnusedAppLogic.visibleApps]). */
    fun loadRaw(): List<UnusedApp> {
        val pm = context.packageManager
        val now = System.currentTimeMillis()
        val lastUsedByPackage = HashMap<String, Long>()
        try {
            val usm = context.getSystemService(UsageStatsManager::class.java)
            val stats = usm?.queryUsageStats(
                UsageStatsManager.INTERVAL_BEST,
                now - TimeUnit.DAYS.toMillis(400),
                now,
            )
            stats?.forEach { s ->
                val prev = lastUsedByPackage[s.packageName] ?: 0L
                if (s.lastTimeUsed > prev) lastUsedByPackage[s.packageName] = s.lastTimeUsed
            }
        } catch (e: Exception) {
            // No stats: every app falls back to its install time.
        }
        val storage = try {
            context.getSystemService(StorageStatsManager::class.java)
        } catch (e: Exception) {
            null
        }
        val packages = try {
            pm.getInstalledPackages(0)
        } catch (e: Exception) {
            emptyList()
        }
        val out = ArrayList<UnusedApp>(packages.size)
        for (info in packages) {
            val appInfo = info.applicationInfo ?: continue
            val size = try {
                val s = storage?.queryStatsForUid(StorageManager.UUID_DEFAULT, appInfo.uid)
                if (s != null) s.appBytes + s.dataBytes + s.cacheBytes else 0L
            } catch (e: Exception) {
                0L
            }
            // No usage record at all means "never used since it was
            // installed" — the honest last-activity time is then the
            // install time itself.
            val statLast = lastUsedByPackage[info.packageName] ?: 0L
            val lastUsed = if (statLast > 0L) statLast else info.firstInstallTime
            out += UnusedApp(
                packageName = info.packageName,
                label = try {
                    appInfo.loadLabel(pm).toString()
                } catch (e: Exception) {
                    info.packageName
                },
                sizeBytes = size,
                lastUsedMs = lastUsed,
                isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            )
        }
        return out
    }

    /**
     * Fast path for sleeping-app candidates: filters out this app,
     * system apps, and recently-used apps BEFORE issuing expensive
     * StorageStatsManager Binder IPC and PackageManager label loads.
     * Results match [UnusedAppLogic.candidates] exactly.
     */
    fun loadUnusedCandidates(
        nowMs: Long = System.currentTimeMillis(),
        ownPackage: String = context.packageName,
    ): List<UnusedApp> {
        val pm = context.packageManager
        val lastUsedByPackage = HashMap<String, Long>()
        try {
            val usm = context.getSystemService(UsageStatsManager::class.java)
            val stats = usm?.queryUsageStats(
                UsageStatsManager.INTERVAL_BEST,
                nowMs - TimeUnit.DAYS.toMillis(400),
                nowMs,
            )
            stats?.forEach { s ->
                val prev = lastUsedByPackage[s.packageName] ?: 0L
                if (s.lastTimeUsed > prev) lastUsedByPackage[s.packageName] = s.lastTimeUsed
            }
        } catch (e: Exception) {
            // No stats: every app falls back to its install time.
        }
        val storage = try {
            context.getSystemService(StorageStatsManager::class.java)
        } catch (e: Exception) {
            null
        }
        val packages = try {
            pm.getInstalledPackages(0)
        } catch (e: Exception) {
            emptyList()
        }
        val out = ArrayList<UnusedApp>()
        for (info in packages) {
            if (info.packageName == ownPackage) continue
            val appInfo = info.applicationInfo ?: continue
            if ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
            val statLast = lastUsedByPackage[info.packageName] ?: 0L
            val lastUsed = if (statLast > 0L) statLast else info.firstInstallTime
            if (!UnusedAppLogic.isUnused(lastUsed, nowMs)) continue
            val size = try {
                val s = storage?.queryStatsForUid(StorageManager.UUID_DEFAULT, appInfo.uid)
                if (s != null) s.appBytes + s.dataBytes + s.cacheBytes else 0L
            } catch (e: Exception) {
                0L
            }
            out += UnusedApp(
                packageName = info.packageName,
                label = try {
                    appInfo.loadLabel(pm).toString()
                } catch (e: Exception) {
                    info.packageName
                },
                sizeBytes = size,
                lastUsedMs = lastUsed,
                isSystem = false,
            )
        }
        out.sortWith(compareByDescending<UnusedApp> { it.sizeBytes }.thenBy { it.label })
        return out
    }

    /**
     * Loads both the sleeping-app candidates and the full installed-app
     * list in a single PackageManager / UsageStatsManager / StorageStatsManager
     * pass, avoiding duplicate Binder IPC when both lists are needed.
     */
    fun loadAppsPair(
        nowMs: Long = System.currentTimeMillis(),
        ownPackage: String = context.packageName,
    ): Pair<List<UnusedApp>, List<UnusedApp>> {
        if (!hasAccess()) return emptyList<UnusedApp>() to emptyList()
        val raw = loadRaw()
        val unused = UnusedAppLogic.visibleApps(true, raw, nowMs, ownPackage)
        val all = UnusedAppLogic.visibleAllApps(true, raw, ownPackage)
        return unused to all
    }
}
