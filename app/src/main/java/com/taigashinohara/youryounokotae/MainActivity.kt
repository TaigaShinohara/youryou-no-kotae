package com.taigashinohara.youryounokotae

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.R as MaterialR
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.navigation.NavigationBarView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.appbar.MaterialToolbar

/**
 * 容量のこたえ v0.13.0 — concept v3 (MacSouji-style, user-confirmed
 * 2026-12-02, docs/CONCEPT_v3.md + docs/FLOW_v2.md), built on the v0.4
 * minimal-audit result (docs/MINIMAL_AUDIT_v1.md) and the design-A M3
 * language (design/DESIGN_A_M3.md).
 *
 * v0.5 shape (kept): screens are いま / 詳細 / 空いた. Now is the zen
 * front: a shape-drawn character, one line, and — since v0.10 — one
 * big [スキャンする] button; no candidate list, no numbers, no
 * gauges, no warning colors. Candidates carry a concept-v3 stage
 * (A/B; C never becomes a candidate). Omakase moves only
 * omakase-safe items to the OS trash via MediaStore, always as
 * individually identified URIs.
 * Permanent deletion is gone entirely: there is no delete request,
 * no delete button and no delete wording anywhere in this app.
 * Emptying the trash for real is the user's job in the OS.
 *
 * v0.6 fixes all 12 findings of the implementation UX review
 * (docs/UX_REVIEW_v2_IMPL.md; fix record docs/FIX_v0.6.md):
 * - The Freed screen's cumulative number is now 「このアプリで
 *   ゴミ箱へ移した量」, accumulated by the app itself on every
 *   approved trash move (UX-01) — it no longer freezes, and it never
 *   claims to be space actually freed.
 * - The trash listing covers Downloads too, so trashed installers
 *   are visible and restorable (UX-02).
 * - The omakase sheet shows a per-kind breakdown and a 「中身を見る」
 *   peek at the item names, behind a toggle (UX-03); its wording
 *   promises the 30 days (UX-07).
 * - The character also feels free-space pressure (< 10% free never
 *   reads LIGHT, UX-04); kept items leave the category counts and
 *   live in their own marked list (UX-05/UX-12); the visible-range
 *   line names only what the granted permissions cover (UX-06);
 *   the no-omakase line says why (UX-08); cancelling the OS dialog
 *   gets one calm line back (UX-10).
 *
 * v0.7 (user's on-device feedback 2026-12-02; docs/FIX_v0.7.md): the
 * OS trash dialog shows only two thumbnails plus "他N件" and cannot
 * be customized, so the omakase sheet's 「中身を見る」 list now shows
 * the actual items — thumbnail + name + size per row, lazily loaded
 * (OmakaseThumbnails.kt) and scrollable through ALL targets — and
 * one short line announces the Android confirmation screen that
 * follows. Checking stays optional: the 2-tap flow is unchanged.
 *
 * v0.8 (user request 2026-12-02; docs/FIX_v0.8.md): storage becomes
 * visible. The Now screen gains one figure under the character — a
 * single bar over the whole device storage (StatFs): used in
 * primary, the omakase-freeable slice of it in tertiary at its right
 * edge, the rest free. The figure is the hero; numbers stay
 * subordinate (small percent captions only, never a GB headline —
 * concept v3 holds). Detail category rows and candidate cards gain
 * relative proportion bars, and the Freed screen's two amounts get
 * bars against each other, so size differences read at a glance.
 * All ratio math is pure (StorageLogic, StorageBar.kt).
 *
 * v0.9 (minimal audit v2, docs/MINIMAL_AUDIT_v2.md): the app is
 * re-audited against the minimal_information_design skill after the
 * v0.5–v0.8 additions. Two duplicate displays are removed — the Now
 * screen's 「詳細を見る」 button (the bottom navigation's 詳細 item
 * is the canonical path) and the manual confirm sheet's
 * 「ゴミ箱へ入れるもの」 heading (a restatement of its action).
 * Everything the user explicitly asked for in v0.7/v0.8 stays; two
 * borderline items are recorded as 要判断 in the audit, untouched.
 *
 * v0.10 (user instruction 2026-12-02; docs/FIX_v0.10.md): the flow
 * is rebuilt around an explicit scan. Opening the app no longer
 * scans: Now carries the character, one line, the storage figure
 * and one big [スキャンする] button. Pressing it runs the scan
 * (with a progress screen, off the main thread) and lands on
 * Detail, where the candidate list lives and [おまかせで空ける]
 * now sits at its top — its one and only place in the app. Detail
 * before the first scan says so and offers the scan there too, and
 * a [もう一度スキャンする] path stays at the end of Detail. The
 * scan itself — collection, stages, safe judgement — is unchanged;
 * only when it runs and where its results are shown moved. This
 * supersedes the v3 "2 taps from open" shape at the user's own
 * instruction (noted in CONCEPT_v3.md and FLOW_v2.md): the flow is
 * now scan → list → omakase → confirm.
 *
 * v0.11 (user instructions 2026-12-06; docs/FIX_v0.11.md): the scan
 * results become checkable by eye. Candidate cards carry a small
 * preview (the v0.7 thumbnail loader, kind icon for kinds without
 * one); tapping the thumbnail opens one item large — a big image,
 * or a big video thumbnail with its length (no in-app playback) —
 * with the card's facts, and the keep / trash decisions lead on
 * from there. The preview's trash action opens the manual confirm
 * sheet for that item; it never launches a trash move itself.
 * The same change audited every trash-in path in the app: the only
 * two createTrashRequest(trash=true) call sites sit in
 * launchTrash / launchOmakase, each reachable from exactly one
 * confirm sheet, and a structural test (TrashFlowStructureTest)
 * keeps it that way.
 *
 * v0.12 (user adopted the competitor survey's three
 * recommendations, 2026-12-06; docs/COMPETITOR_GAP_v1.md,
 * docs/FIX_v0.12.md): (1) duplicates are verified by content hash
 * (gap F1) and a verified set's original is marked 「原本」 and
 * leaves the deletable side (gap C1) — unverifiable items keep
 * the honest 「未確認」 wording, and verified duplicates stay
 * stage B, never omakase targets; (2) category lists can be
 * reordered (大きい順 / 古い順; the default order is unchanged,
 * gap U1) via one quiet chip row; (3) sleeping apps appear in
 * their own frame on Detail (gap F2) — only when the user has
 * granted usage access (opt-in; without it the frame shows the
 * same "not visible" line as before, plus the grant path), and
 * they lead out to the OS uninstall / app-info screens, never to
 * any deletion by this app.
 *
 * v0.13 (user instructions 2026-12-06; docs/FIX_v0.13.md): the
 * scan can go wide, like a file app — behind an opt-in permission
 * path. Now carries one quiet block under the visible-range line:
 * while all-files access is not granted it says what is not yet
 * visible (documents, archives and other non-media files) and
 * leads to the OS all-files settings; once granted it disappears
 * and the range line itself names the wider range. The wide scan
 * nominates only MediaStore rows WideScanLogic accepts — stage B
 * always, the Android/ ranges still untouchable — so the trash
 * principle is unchanged: nothing becomes a candidate that
 * MediaStore cannot move to the trash. The same change compacts
 * the sleeping-app cards at the user's on-device request: one
 * dense row (small icon, two tight lines, small text buttons)
 * instead of a third of the screen per app.
 *
 * v0.14 (meaningful audit v1, docs/MEANINGFUL_AUDIT_v1.md; the
 * user's H1 decision 2026-12-08; fix record docs/FIX_v0.14.md):
 * all 15 audit findings are answered. The Now screen's first hero
 * is now the [スキャンする] button — the character steps back to
 * the companion who says one line (smaller, quieter), the toolbar
 * gives up its full primary band for a quiet surface bar, and the
 * storage figure moves below the button as subordinate data. The
 * storage figure's freeable slice gains shape cues (stripes plus a
 * boundary gap) instead of hue alone; the manual sheet's warning
 * becomes an outline frame instead of the app's largest filled
 * warning area; the sleeping-app buttons reach the 48dp touch
 * floor with a clear grading (uninstall Outlined, app info Text);
 * the preview and the trash cards speak the candidate card's chip
 * language and show the item's face; proportion bars use the
 * secondary role and stay bars at 100%; and the small language
 * drifts (verified duplicates' names, the original's spoken role,
 * the gate's honest description, non-information backup chips,
 * sort chips' check mark) are aligned. The art direction itself is
 * extended to cover all of this in design/DESIGN_A_M3.md.
 *
 * v0.15 (user instructions from the v0.14 device screenshot,
 * 2026-12-08; fix record docs/FIX_v0.15.md): two changes. (1) The
 * storage caption speaks in real GB amounts — 「使用中 ○GB /
 * 全体 ○GB」 and the freeable amount in GB — instead of percents;
 * the bar itself, its stripes and the caption's small, subordinate
 * place are unchanged. (2) More color, for readability: on the
 * user's device Dynamic Color had washed every role into one
 * beige family, so the new color cues live in FIXED resources the
 * dynamic overlay cannot repaint — one accent hue per category
 * (kind chips + the category rows' dots, always with the words),
 * a quiet fill telling stage A from stage B, the companion's
 * pinned body color, and the Freed screen's two bars in different
 * roles. Nothing gained a new element; the color rides on what
 * was already there.
 *
 * v0.17 (the user's own proposal, adopted 2026-12-08; fix
 * record docs/FIX_v0.17.md): 「SSDにコピーして残す」 — instead of (or
 * before) trashing a candidate, copy it to the folder the user
 * picked on external storage (SAF), verify the copy by size +
 * SHA-256 read back from the destination, and remember it. Only
 * a verified copy counts: the item then wears a 「SSDにコピー
 * 済み」 chip and the confirm sheet stops demanding its
 * no-backup warning, because that warning's premise is no
 * longer true. Entries are the preview (one item) and the
 * manual confirm sheet (the picked set); omakase never offers
 * it. The originals' way onward is the existing confirm sheet —
 * escaping is never a side door into the trash, and nothing
 * here deletes an original, ever.
 *
 * v0.16 (user's device report + instruction, 2026-12-08; fix
 * record docs/FIX_v0.16.md): two changes. (1) THE CRASH: opening
 * the 古いダウンロード category — 62,702 items on the user's
 * device — killed the app. The category screen (and the kept,
 * trash and sleeping-app lists, same construction) inflated one
 * full card per item into a ScrollView; at device scale that is
 * an unbounded number of view hierarchies on the main thread
 * (OutOfMemoryError, reproduced on the JVM with the exact
 * count). All four lists are RecyclerViews now (RecycledList.kt):
 * the data holds every item, the views hold only the visible
 * window, and picking / keeping / restoring work as before.
 * (2) The scan's wait is alive: the repository reports its real
 * progress (ScanProgress.kt) — the stage it is reading, the
 * examined count ticking as rows stream in, the found counts
 * once classified, the hash pass's own progress — and the
 * scanning screen shows it with the companion searching (eyes
 * drifting, a calm breathing glow: light as the language of
 * "working on it"), a small hop when a stage turns, and a
 * determinate bar that stretches toward each reported fraction.
 * Motion obeys the OS animator scale: at 0 everything holds
 * still and only the information updates. The scan itself is
 * untouched — same collection, same speed; when it finishes the
 * user lands on Detail immediately, animations cancelled.
 *
 * v0.18 (user instruction 2026-12-08; fix record
 * docs/FIX_v0.18.md): error handling, audited end to end.
 * Before this version, failures mostly vanished into catch
 * blocks: a scan that read nothing at all landed as 「候補は
 * まだありません」, a trash listing that failed read as an
 * empty trash, a corrupted prefs value could crash a screen,
 * and the trash launchers ran unguarded, so an exception
 * there was a crash with the byte counter already armed. Now
 * every load reports which ranges failed (the repository's
 * CandidateLoad / TrashedLoad), every failure the user can
 * feel is announced once by a Material Snackbar in the shared
 * wording of ErrorNotice.kt (what happened, and that the data
 * is untouched — never a raw exception), partial results are
 * shown as partial, failed actions never mark anything done,
 * and the persisted state (kept marks, escape records, the
 * cumulative counter) is read and written through guarded
 * helpers so a broken value degrades to its default instead
 * of taking a screen down with it.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        const val ID_NAV_NOW = 1001
        const val ID_NAV_DETAIL = 1002
        const val ID_NAV_FREED = 1003
        const val ID_CONTENT = 1004
        const val ID_CONFIRM_BUTTON = 1005
        const val ID_OMAKASE_BUTTON = 1006
        const val ID_OMAKASE_NAMES = 1007
        const val ID_OMAKASE_LIST = 1008
        const val ID_STORAGE_BAR = 1009
        const val ID_SCAN_BUTTON = 1010
        const val ID_RESCAN_BUTTON = 1011
        const val ID_CARD_THUMB = 1012
        const val ID_PREVIEW_IMAGE = 1013
        const val ID_SORT_ROW = 1014
        const val ID_UNUSED_ROW = 1015
        const val ID_WIDE_GRANT_BUTTON = 1016
        const val ID_TRASH_THUMB = 1017
        const val ID_CHARACTER = 1018
        const val ID_CATEGORY_DOT = 1019
        const val ID_CATEGORY_LIST = 1020
        const val ID_SCAN_STAGE = 1021
        const val ID_SCAN_COUNTS = 1022
        const val ID_SCAN_PROGRESS = 1023
        const val ID_SCAN_GLOW = 1024
        const val ID_ESCAPE_BUTTON = 1025
        const val ID_ESCAPE_PICK_BUTTON = 1026
        const val ID_ESCAPE_START_BUTTON = 1027
        const val ID_ESCAPE_DEST_LINE = 1028
        const val ID_ESCAPE_PROGRESS = 1029
        const val ID_ESCAPE_STATUS = 1030
        const val ID_ESCAPE_TOTRASH_BUTTON = 1031
        const val ID_SCAN_CANCEL_BUTTON = 1032
        const val ID_CARD_META = 1033
        const val ID_TRASH_EXPIRY = 1034
        const val ID_DUP_GROUP_SELECT = 1035
        const val ID_FOLDER_FILTER_ROW = 1036
        const val ID_CONFIRM_SUMMARY = 1037
        const val ID_CLEAR_SELECTION_BUTTON = 1038
        const val ID_RESTORE_URGENT_BUTTON = 1039
        const val ID_STAGE_SUMMARY = 1040
        const val ID_ALL_APPS_ROW = 1041
        const val ID_INTRO_NEXT = 1042
        const val ID_PERMISSION_GRANT = 1043
        const val ID_INTRO_LATER = 1044
        private const val REQ_PERMISSIONS = 2001
        /** Set once the media permission has been requested; with the
         *  OS's rationale flag it tells 「永久拒否」 from 「まだ一度も」 (F1). */
        private const val PREF_MEDIA_ASKED = "mediaPermissionAsked"
        /** The calm first-run explanation has been finished (allowed
         *  or postponed). Until then the app does not ask for the
         *  photo permission. */
        private const val PREF_INTRO_DONE = "introDone"
        private const val REQ_TRASH = 2002
        private const val REQ_UNTRASH = 2004
        private const val REQ_OMAKASE = 2005
        private const val REQ_ESCAPE_TREE = 2006
    }

    private lateinit var contentBox: FrameLayout
    private lateinit var navBar: NavigationBarView
    private var allCandidates: List<Candidate> = emptyList()
    /** True once a scan (or a post-action reload) has actually loaded
     *  candidates in this session (v0.10). Before that, Detail shows
     *  its not-scanned state instead of an empty list, and Now does
     *  not pretend to know what could be let go. */
    private var hasScanned = false
    /** A scan is running on its background thread (v0.10). */
    private var scanning = false
    /** Bumped by every scan start and by a cancel (M7): a scan whose
     *  generation no longer matches is stale, and its result is dropped
     *  so an interrupted scan never changes what the user sees. */
    private var scanGeneration = 0
    /** A scan was asked for while permission was missing; run it as
     *  soon as the permission lands (v0.10). */
    private var scanAfterPermission = false
    /** Which full-screen explanation is up, so returning from the
     *  OS settings redraws that screen (and leaves it once the
     *  permission arrives). Cleared by [setContent] and
     *  [setContentFull], then set again by the screen that owns it. */
    private enum class Front { INTRO, NEEDS_PERMISSION, DETAIL_NEEDS_PERMISSION, OTHER }
    private var front = Front.OTHER
    /** 0 = what the app does, 1 = why the permission is needed. */
    private var introPage = 0
    /** Detail category-list ordering (v0.12): session state; the
     *  default is the long-standing safety-first order. */
    private var detailSort = DetailSort.DEFAULT
    /** Sleeping apps from the last load (v0.12): populated only
     *  through the opt-in gate (UnusedAppLogic.visibleApps), so
     *  without usage access this is always empty and Detail shows
     *  the not-visible line instead. */
    private var unusedApps: List<UnusedApp> = emptyList()
    /** Every installed app, biggest first (v0.20, gaps M2/M4):
     *  populated through the same opt-in gate as [unusedApps] —
     *  without usage access it is always empty and Detail shows
     *  no all-apps row at all. */
    private var allApps: List<UnusedApp> = emptyList()
    private var unusedLoaded = false
    /** Test seam for the installed-package set the leftover scan
     *  judges against (v0.20): Robolectric's package manager does
     *  not model a realistic installed set, so tests inject one.
     *  Always null in production. */
    internal var installedPackagesForTest: Set<String>? = null
    /** Test seam for the all-files grant (v0.13): Robolectric
     *  cannot grant MANAGE_EXTERNAL_STORAGE, so tests set this to
     *  drive [hasWideAccess]. Always null in production. */
    internal var wideAccessForTest: Boolean? = null
    /** The wide-access state the Now screen was last rendered
     *  with (v0.13): returning from the OS settings with the grant
     *  changed redraws Now, so the range line and the grant path
     *  never describe a state that is no longer true. */
    private var renderedWideAccess: Boolean? = null
    private val selected = LinkedHashMap<String, Candidate>()
    private var syncingNav = false
    private var confirmDialog: BottomSheetDialog? = null
    private var omakaseDialog: BottomSheetDialog? = null
    private var previewDialog: BottomSheetDialog? = null
    private var escapeDialog: BottomSheetDialog? = null
    /** The escape sheet's content box and the items it works on
     *  (v0.17): the sheet re-renders itself per phase (preflight →
     *  running → result) inside the one dialog. */
    private var escapeSheetBox: LinearLayout? = null
    private var escapeItems: List<Candidate> = emptyList()
    /** Refresh hook for the screen under the escape sheet, run
     *  when the result phase closes (the preview's onChanged for
     *  the preview entry; a Detail redraw for the confirm-sheet
     *  entry). */
    private var escapeOnDone: (() -> Unit)? = null
    /** Set by the escape sheet's cancel button; the copy thread
     *  polls it between chunks and between items. */
    @Volatile private var escapeCancelRequested = false
    private var escapeRunning = false
    private var escapeProgressBar: LinearProgressIndicator? = null
    private var escapeStatusText: TextView? = null
    private var escapeBytesText: TextView? = null
    /** Test seams for the escape destination (v0.17): Robolectric
     *  has no SAF tree to grant, so tests inject an in-memory
     *  [EscapeDest] here. Always null in production, where the
     *  destination is the persisted SAF tree in prefs. */
    internal var escapeDestForTest: EscapeDest? = null
    internal var escapeDestLabelForTest: String? = null
    /** Bytes of the trash move currently waiting on the OS dialog;
     *  added to the cumulative counter only when approved (UX-01). */
    private var pendingTrashBytes: Long = 0L

    // The scanning screen's live parts (v0.16): non-null only while
    // that screen is up. Progress events arrive from the scan's
    // background thread and are applied on the UI thread; when the
    // scan lands, [stopScanPresentation] cancels every animator
    // and drops the references, so nothing keeps moving (or
    // leaking) behind the Detail screen.
    private var scanCharacter: CharacterView? = null
    private var scanStageView: TextView? = null
    private var scanCountsView: TextView? = null
    private var scanProgressBar: LinearProgressIndicator? = null
    private var scanAnimators: List<Animator> = emptyList()
    private var scanCountUp: ValueAnimator? = null
    private var lastScanStage: ScanStage? = null
    private var scanWide: Boolean = false

    private val prefs by lazy { getSharedPreferences("youryou", MODE_PRIVATE) }

    private var thumbnailLoaderInitialized = false
    /** Lazily-loaded thumbnails for the omakase content list (v0.7). */
    private val thumbnailLoader by lazy {
        thumbnailLoaderInitialized = true
        ThumbnailLoader(contentResolver)
    }
    /** Cached app icons for the sleeping-apps list so scrolling avoids repeated PackageManager IPC. */
    private val appIconCache = HashMap<String, android.graphics.drawable.Drawable?>()
    private val selectableItemBackgroundRes by lazy {
        TypedValue().also { theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }.resourceId
    }
    private val selectableItemBackgroundBorderlessRes by lazy {
        TypedValue().also { theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true) }.resourceId
    }

    // ---- lifecycle -------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        // Material You: wallpaper-based dynamic color on API 31+; below that
        // (or when unavailable) the seed-based roles in colors.xml apply.
        try { DynamicColors.applyToActivityIfAvailable(this) } catch (e: Exception) { /* fallback theme */ }
        super.onCreate(savedInstanceState)

        // A column, not a stack: the bar, the page, and the tabs each
        // take their own height. A fixed 64dp bar clipped a large
        // title, and a page drawn underneath the tabs hid the last
        // button when text grew (font scale 1.3 and up).
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(colorOf(MaterialR.attr.colorSurface))
        }

        val toolbar = MaterialToolbar(this).apply {
            title = "容量のこたえ"
            setTitleTextAppearance(this@MainActivity, R.style.TextAppearance_Youryou_TitleLarge)
            // v0.14 (meaningful audit H1/L7): the bar used to be a
            // full primary band — on every screen the strongest
            // constant color in the app, competing with each
            // screen's own hero (on Now, with the scan button the
            // user made the first hero). It is a quiet surface bar
            // now, the M3 standard top-app-bar treatment: surface
            // face, onSurface title, the same 24dp rounded bottom
            // corners kept as the brand's shape signature. All
            // colors via roles, so dark theme and dynamic color
            // follow automatically. Recorded as an art-direction
            // revision in design/DESIGN_A_M3.md.
            setTitleTextColor(colorOf(MaterialR.attr.colorOnSurface))
            background = GradientDrawable().apply {
                setColor(colorOf(MaterialR.attr.colorSurface))
                cornerRadii = floatArrayOf(
                    0f, 0f, 0f, 0f,
                    dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(),
                )
            }
            minimumHeight = dp(64)
        }
        root.addView(
            toolbar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        contentBox = FrameLayout(this).apply { id = ID_CONTENT }
        root.addView(
            contentBox,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f,
            ),
        )

        navBar = com.google.android.material.bottomnavigation.BottomNavigationView(this).apply {
            labelVisibilityMode = NavigationBarView.LABEL_VISIBILITY_LABELED
            isItemActiveIndicatorEnabled = true
            minimumHeight = dp(80)
            // Plain names: where you start, the things you might free,
            // and what is sitting in the trash.
            menu.add(0, ID_NAV_NOW, 0, getString(R.string.nav_home)).setIcon(R.drawable.ic_nav_today)
            menu.add(0, ID_NAV_DETAIL, 1, getString(R.string.nav_candidates)).setIcon(R.drawable.ic_nav_sort)
            menu.add(0, ID_NAV_FREED, 2, getString(R.string.nav_trash)).setIcon(R.drawable.ic_nav_freed)
            selectedItemId = ID_NAV_NOW
            setOnItemSelectedListener { item ->
                if (!syncingNav) {
                    when (item.itemId) {
                        ID_NAV_NOW -> showNow()
                        ID_NAV_DETAIL -> showDetail()
                        ID_NAV_FREED -> showFreed()
                    }
                }
                true
            }
        }
        root.addView(
            navBar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        // Edge-to-edge: keep content clear of the status bar / nav bar.
        root.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(0, bars.top, 0, 0)
            navBar.setPadding(0, 0, 0, bars.bottom)
            insets
        }
        setContentView(root)

        // v0.10: opening the app does not scan. With permission, Now
        // is the front (character + line + the big scan button).
        // Without it, a short explanation comes first (v0.21) — the
        // permission is asked only after the person has read why,
        // and they can postpone.
        when {
            hasMediaPermission() -> showNow()
            prefsBoolean(PREF_INTRO_DONE) -> showNeedsPermission()
            else -> showIntro()
        }
    }

    @Deprecated("startIntentSenderForResult flow")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_ESCAPE_TREE) {
            // The SAF folder picker for the escape destination
            // (v0.17): persist the grant so the picked SSD folder
            // keeps working across restarts, remember the tree,
            // and — when the escape sheet is waiting on it —
            // re-render its preflight with the new destination.
            // Cancelling the picker changes nothing.
            val treeUri = if (resultCode == RESULT_OK) data?.data else null
            if (treeUri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                } catch (e: Exception) {
                    // The grant may still be usable this session;
                    // the destination check before a run is what
                    // decides, honestly, whether it works.
                }
                val saved = prefsEdit { putString("escapeTreeUri", treeUri.toString()) }
                if (!saved) showErrorSnack(ErrorKind.DESTINATION_SAVE_FAILED)
                if (escapeDialog != null) renderEscapePreflight()
            }
            return
        }
        if (resultCode != RESULT_OK) {
            // Cancelling the OS dialog is a decision too: answer it
            // with one calm line instead of silence (UX-10). Nothing
            // was moved, so the cumulative counter is untouched.
            if (requestCode == REQ_OMAKASE || requestCode == REQ_TRASH ||
                requestCode == REQ_UNTRASH
            ) {
                pendingTrashBytes = 0L
                showSnack("やめておいたよ")
            }
            return
        }
        when (requestCode) {
            REQ_OMAKASE -> {
                addTrashedByApp(pendingTrashBytes)
                pendingTrashBytes = 0L
                selected.clear()
                reloadCandidates()
                showNow()
                // The result of omakase is one calm line (FLOW_v2). It says
                // what happened, not what it freed: the items are in the
                // OS trash for about 30 days, so the device's free space
                // only grows once that trash is emptied (H1, SPEC/CONCEPT v3).
                showSnack("ゴミ箱へ移したよ。空き容量は、ゴミ箱を空にすると増えるよ", long = true)
            }
            REQ_TRASH -> {
                addTrashedByApp(pendingTrashBytes)
                pendingTrashBytes = 0L
                selected.clear()
                reloadCandidates()
                showDetail()
                showSnack("ゴミ箱へ入れました")
            }
            REQ_UNTRASH -> {
                reloadCandidates()
                showFreed()
                showSnack("復元しました")
            }
        }
    }

    /** The Freed screen's cumulative counter writer (UX-01): every
     *  approved trash move — manual or omakase — adds what this app
     *  itself moved. The definition is the label on the Freed screen:
     *  「このアプリでゴミ箱へ移した量」. */
    private fun addTrashedByApp(bytes: Long) {
        val current = prefsLong("trashedTotalBytes")
        val saved = prefsEdit {
            putLong("trashedTotalBytes", CandidateLogic.newTrashedTotal(current, bytes))
        }
        if (!saved) showErrorSnack(ErrorKind.RECORD_SAVE_FAILED)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERMISSIONS) {
            if (hasMediaPermission()) {
                // A scan that was waiting on this permission starts
                // now; otherwise just show the front (v0.10: no
                // automatic scan on open).
                if (scanAfterPermission) {
                    scanAfterPermission = false
                    startScan()
                } else {
                    showNow()
                }
            } else {
                scanAfterPermission = false
                showNeedsPermission()
            }
        }
    }

    private fun showSnack(text: String, long: Boolean = false) {
        // H3: anchor above the bottom navigation so the message is
        // not hidden behind it.
        Snackbar.make(
            contentBox, text,
            if (long) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT,
        ).setAnchorView(navBar).show()
    }

    /**
     * The one error channel (v0.18): a Material Snackbar in the
     * shared wording of [ErrorMessages] — what happened, and
     * that the user's data is untouched; never an exception's
     * own words. Longer than the success lines (it must be
     * readable, not just glimpsed), with a 「もう一度」 action
     * only for the kinds [ErrorMessages.offersRetry] approves:
     * pure reads, which a retry can never double-apply.
     */
    private fun showErrorSnack(kind: ErrorKind, retry: (() -> Unit)? = null) {
        val bar = Snackbar.make(
            contentBox, ErrorMessages.text(kind), Snackbar.LENGTH_LONG,
        ).setAnchorView(navBar)
        if (retry != null && ErrorMessages.offersRetry(kind)) {
            bar.setAction(ErrorMessages.RETRY_LABEL) { retry() }
        }
        bar.show()
    }

    // ---- persisted state, guarded (v0.18) -------------------------
    //
    // The app's small records (kept marks, escape records, the
    // cumulative counter, the escape destination) live in
    // SharedPreferences. The framework itself writes them
    // atomically (temp file + rename, with a backup), so a
    // write interrupted mid-way cannot corrupt what was there;
    // the realistic failure is a value whose TYPE no longer
    // matches (a corrupted file, a future format change), which
    // makes the typed getters throw ClassCastException. Every
    // read and write below is guarded: a broken value degrades
    // to its default — the screen renders, the state reads as
    // "nothing recorded" — instead of crashing, and a failed
    // write is reported by its caller, never silently claimed.

    private fun prefsStringSet(key: String): Set<String> = try {
        prefs.getStringSet(key, emptySet()) ?: emptySet()
    } catch (e: Exception) {
        emptySet()
    }

    private fun prefsString(key: String): String? = try {
        prefs.getString(key, null)
    } catch (e: Exception) {
        null
    }

    private fun prefsLong(key: String): Long = try {
        prefs.getLong(key, 0L)
    } catch (e: Exception) {
        0L
    }

    private fun prefsBoolean(key: String): Boolean = try {
        prefs.getBoolean(key, false)
    } catch (e: Exception) {
        false
    }

    /** Applies one prefs edit; false when it could not be
     *  written (the caller decides how to say so). */
    private fun prefsEdit(block: android.content.SharedPreferences.Editor.() -> Unit): Boolean =
        try {
            prefs.edit().apply(block).apply()
            true
        } catch (e: Exception) {
            false
        }

    // ---- permissions / scope --------------------------------------------

    private fun neededPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33)
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun hasMediaPermission(): Boolean =
        neededPermissions().any {
            checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }

    /**
     * The opt-in all-files grant (v0.13): true only when the user
     * has granted "すべてのファイルへのアクセス" in the OS
     * settings. It is never requested at runtime and never
     * required — without it the app is exactly what it was before.
     * Read fresh at every use: the grant can change while the app
     * sits in the background.
     */
    private fun hasWideAccess(): Boolean = wideAccessForTest ?: try {
        Environment.isExternalStorageManager()
    } catch (e: Exception) {
        false
    }

    private fun scopeText(): String {
        // Name only the ranges the granted permissions actually cover
        // (UX-06): on API 33+ the media permissions alone do not
        // promise other apps' downloads, so ダウンロード is claimed
        // only under the legacy storage permission (API 30–32), which
        // does cover it — or under the all-files grant (v0.13), which
        // covers downloads and the non-media files (書類など) alike.
        // Short form only: the sleeping-apps detail lives on the
        // Detail screen (its canonical place); repeating it here was
        // a cross-screen duplicate (MINIMAL_AUDIT_v1).
        fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        val wide = hasWideAccess()
        return if (Build.VERSION.SDK_INT >= 33) {
            ScopeLogic.textFor(
                canSeeImages = granted(Manifest.permission.READ_MEDIA_IMAGES),
                canSeeVideos = granted(Manifest.permission.READ_MEDIA_VIDEO),
                canSeeDownloads = wide,
                canSeeFiles = wide,
            )
        } else {
            val legacy = granted(Manifest.permission.READ_EXTERNAL_STORAGE)
            ScopeLogic.textFor(
                canSeeImages = legacy,
                canSeeVideos = legacy,
                canSeeDownloads = legacy,
                canSeeFiles = wide,
            )
        }
    }

    private fun readDataStatFs(): StatFs? = try {
        StatFs(Environment.getDataDirectory().absolutePath)
    } catch (e: Exception) { null }

    /** Device free-space ratio (0.0–1.0) for the character's
     *  auxiliary pressure rule (UX-04); null when it cannot be read. */
    private fun freeSpaceRatio(fs: StatFs? = readDataStatFs()): Double? = try {
        if (fs != null && fs.totalBytes > 0) fs.availableBytes.toDouble() / fs.totalBytes.toDouble() else null
    } catch (e: Exception) { null }

    /**
     * Measured storage shares for the Now screen's figure (v0.8):
     * total / used from the same StatFs data directory the character
     * rule reads, freeable = the omakase targets' total. Null when
     * the storage cannot be measured — the figure is then simply not
     * shown, never faked.
     */
    private fun storageShares(freeableBytes: Long, fs: StatFs? = readDataStatFs()): StorageLogic.Shares? = try {
        if (fs == null) null else StorageLogic.shares(
            totalBytes = fs.totalBytes,
            usedBytes = fs.totalBytes - fs.availableBytes,
            freeableBytes = freeableBytes,
        )
    } catch (e: Exception) { null }

    /** First launch, before any permission question: what the app
     *  does, then why the permission is needed, with a way to wait. */
    private fun showIntro() {
        navBar.visibility = View.GONE
        if (introPage == 0) showIntroPurpose() else showIntroPermission()
    }

    private fun showIntroPurpose() {
        val col = column()
        val character = characterView(CharacterMood.NORMAL, getString(R.string.intro_line)).apply {
            contentDescription = getString(R.string.intro_character)
        }
        col.addView(character, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(160)))
        col.addView(centeredLine(getString(R.string.intro_line)))
        col.addView(bodyText(getString(R.string.intro_body)))
        val next = filledButton(getString(R.string.intro_next), hero = true).apply {
            id = ID_INTRO_NEXT
            setOnClickListener {
                introPage = 1
                showIntroPermission()
            }
        }
        col.addView(next, matchWrap())
        setContent(col)
        front = Front.INTRO
        navBar.visibility = View.GONE
    }

    private fun showIntroPermission() {
        val col = column()
        val character = characterView(CharacterMood.NORMAL, getString(R.string.intro_permission_line)).apply {
            contentDescription = getString(R.string.intro_permission_character)
        }
        col.addView(character, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(160)))
        col.addView(centeredLine(getString(R.string.intro_permission_line)))
        col.addView(bodyText(getString(R.string.intro_permission_body)))
        val allow = filledButton(getString(R.string.intro_allow), hero = true).apply {
            id = ID_PERMISSION_GRANT
            setOnClickListener {
                finishIntro()
                requestMediaPermission()
            }
        }
        col.addView(allow, matchWrap())
        val later = textButton(getString(R.string.intro_later)).apply {
            id = ID_INTRO_LATER
            setOnClickListener {
                finishIntro()
                showNeedsPermission()
            }
        }
        col.addView(later, wrapWrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
        setContent(col)
        front = Front.INTRO
        navBar.visibility = View.GONE
    }

    private fun finishIntro() {
        introPage = 0
        prefsEdit { putBoolean(PREF_INTRO_DONE, true) }
    }

    /** Permission is missing and the explanation is over. One
     *  primary action: grant, or open settings when the OS will
     *  not ask again. No scan button beside a "not allowed" line. */
    private fun showNeedsPermission() {
        navBar.visibility = View.VISIBLE
        syncNav(ID_NAV_NOW)
        val col = column()
        val permanent = isPermanentlyDenied()
        val line = getString(R.string.needs_permission_line)
        val character = characterView(CharacterMood.NORMAL, line).apply {
            contentDescription = getString(R.string.needs_permission_character)
        }
        col.addView(character, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(120)))
        col.addView(centeredLine(line))
        col.addView(bodyText(getString(
            if (permanent) R.string.needs_permission_settings_body else R.string.needs_permission_body,
        )))
        col.addView(permissionPrimaryButton(), matchWrap())
        setContent(col)
        front = Front.NEEDS_PERMISSION
    }

    /** Detail before the photo permission exists: the same one
     *  action as the home permission screen, not a scan button. */
    private fun showDetailNeedsPermission() {
        navBar.visibility = View.VISIBLE
        syncNav(ID_NAV_DETAIL)
        val col = column()
        val permanent = isPermanentlyDenied()
        col.addView(bodyText(getString(
            if (permanent) R.string.detail_needs_settings else R.string.detail_needs_permission,
        )))
        col.addView(permissionPrimaryButton(), matchWrap())
        setContent(col)
        front = Front.DETAIL_NEEDS_PERMISSION
    }

    private fun permissionPrimaryButton(): MaterialButton =
        if (isPermanentlyDenied()) {
            filledButton(getString(R.string.permission_open_settings), hero = true).apply {
                id = ID_PERMISSION_GRANT
                setOnClickListener { openAppSettings() }
            }
        } else {
            filledButton(getString(R.string.permission_grant), hero = true).apply {
                id = ID_PERMISSION_GRANT
                setOnClickListener { requestMediaPermission() }
            }
        }

    private fun centeredLine(text: String): TextView =
        styledText(text, R.style.TextAppearance_Youryou_TitleMedium).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(8))
        }

    /** Denied, and the OS no longer offers the dialog: asked before,
     *  not granted, and no rationale shown (the user ticked 「今後は確認しない」
     *  or denied twice). A first-ever launch is never 永久拒否 (F1). */
    private fun isPermanentlyDenied(): Boolean {
        if (hasMediaPermission()) return false
        if (!prefsBoolean(PREF_MEDIA_ASKED)) return false
        return neededPermissions().none { shouldShowRequestPermissionRationale(it) }
    }

    private fun requestMediaPermission() {
        // The flag is written before the request so that a denial
        // always finds it set. A failed write only hides the settings
        // route, which the user then reaches by the request button.
        prefsEdit { putBoolean(PREF_MEDIA_ASKED, true) }
        requestPermissions(neededPermissions(), REQ_PERMISSIONS)
    }

    private fun openAppSettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            showSnack("設定画面を開けませんでした")
        }
    }

    // ---- data ------------------------------------------------------------

    private fun reloadCandidates() {
        // v0.18: a failed reload must not dress up as an empty
        // result. If nothing could be read (or the load itself
        // threw), the previous list stays exactly as it was —
        // a keep or a trash result is never re-decided against
        // a phantom empty list — and the user hears about it.
        // A partial reload is used (what was read is real) and
        // also announced.
        val wideNow = hasWideAccess()
        val load = try {
            MediaStoreRepository(contentResolver)
                .loadCandidateLoad(wideNow, null, installedPackagesNow(wideNow))
        } catch (e: Exception) {
            showErrorSnack(ErrorKind.RELOAD_FAILED)
            return
        }
        when (LoadOutcomeLogic.verdict(load.attemptedRanges, load.failedRanges.size)) {
            LoadVerdict.FAILED -> {
                showErrorSnack(ErrorKind.RELOAD_FAILED)
                return
            }
            LoadVerdict.PARTIAL -> showErrorSnack(ErrorKind.SCAN_PARTIAL)
            LoadVerdict.OK -> Unit
        }
        allCandidates = applyEscaped(load.candidates)
        dropOriginalSelections()
        // A reload only ever happens after a scan or an action taken
        // from scanned data, so the candidates on hand are real.
        hasScanned = true
    }

    /** A verified duplicate's original is never a trash target
     *  (v0.12): if a rescan re-decides which copy is the original
     *  (the older copy was removed elsewhere, say), a selection made
     *  against the old scan must not survive onto the new original. */
    private fun dropOriginalSelections() {
        if (selected.isEmpty()) return
        for (c in allCandidates) {
            if (c.isDupOriginal) selected.remove(c.uriString)
        }
    }

    /**
     * Loads sleeping apps (v0.12) and all installed apps (v0.20) in a
     * single PackageManager / UsageStatsManager / StorageStatsManager pass
     * on a background thread, avoiding duplicate Binder IPC.
     */
    private fun loadAppsPair(): Pair<List<UnusedApp>, List<UnusedApp>> {
        return try {
            UnusedAppRepository(this).loadAppsPair(System.currentTimeMillis(), packageName)
        } catch (e: Exception) {
            emptyList<UnusedApp>() to emptyList()
        }
    }

    /** The installed-package set the leftover scan judges
     *  against (v0.20): only read when the wide scan is on — the
     *  leftover claim does not exist without the grant — and the
     *  test seam wins when set. Fails soft to the empty set,
     *  which claims no leftovers. */
    private fun installedPackagesNow(wide: Boolean): Set<String> {
        installedPackagesForTest?.let { return it }
        if (!wide) return emptySet()
        return try {
            UnusedAppRepository(this).installedPackageNames()
        } catch (e: Exception) {
            emptySet()
        }
    }

    override fun onResume() {
        super.onResume()
        // Returning from the all-files settings with the grant
        // changed (v0.13): Now's range line and grant path describe
        // the grant, so redraw Now rather than leave a stale claim
        // on screen. The scan itself re-reads the grant every time.
        // Back from the app settings: a permission screen redraws,
        // and a grant replaces it with the real front.
        when (front) {
            Front.INTRO -> {
                if (hasMediaPermission()) showNow() else showIntro()
                return
            }
            Front.NEEDS_PERMISSION -> {
                if (hasMediaPermission()) showNow() else showNeedsPermission()
                return
            }
            Front.DETAIL_NEEDS_PERMISSION -> {
                if (hasMediaPermission()) showDetail() else showDetailNeedsPermission()
                return
            }
            Front.OTHER -> Unit
        }
        val wideNow = hasWideAccess()
        if (renderedWideAccess != null && renderedWideAccess != wideNow &&
            ::navBar.isInitialized && navBar.selectedItemId == ID_NAV_NOW && !scanning
        ) {
            showNow()
        }
        // Returning from the usage-access settings with the grant in
        // hand (v0.12): pick the sleeping apps up in the background,
        // no rescan needed, and redraw Detail if it is showing.
        if (!unusedLoaded && UnusedAppRepository(this).hasAccess()) {
            unusedLoaded = true
            Thread {
                val (loaded, loadedAll) = loadAppsPair()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    unusedApps = loaded
                    allApps = loadedAll
                    if (::navBar.isInitialized &&
                        navBar.selectedItemId == ID_NAV_DETAIL && !scanning
                    ) {
                        showDetail()
                    }
                }
            }.start()
        }
    }

    /**
     * The scan (v0.10): the one explicit trigger — Now's big button,
     * Detail's not-scanned prompt, or Detail's rescan path. The
     * collection itself is the unchanged repository load; it runs on
     * a background thread behind a progress screen so the UI never
     * looks frozen, and when it finishes the user lands on Detail,
     * where the candidate list (and omakase) lives. Without the
     * media permission the scan first goes through the existing
     * permission flow and starts when the permission lands.
     */
    private fun startScan() {
        if (scanning) return
        if (!hasMediaPermission()) {
            scanAfterPermission = true
            requestMediaPermission()
            return
        }
        scanning = true
        val generation = ++scanGeneration
        showScanning()
        // The wide grant is read as the scan starts: a grant given
        // in the OS settings applies from the next scan on (v0.13).
        val wide = hasWideAccess()
        scanWide = wide
        Thread {
            // v0.18: the load reports which ranges failed, and a
            // load that threw is a null here — never an empty list
            // wearing a successful scan's face.
            val load = try {
                MediaStoreRepository(contentResolver).loadCandidateLoad(
                    wide,
                    { progress ->
                        // The scan's real progress (v0.16), posted to
                        // the UI thread. The callback never touches the
                        // collection itself — the scan's speed is the
                        // scan's own, exactly as before.
                        runOnUiThread {
                            if (scanning && generation == scanGeneration) {
                                updateScanProgress(progress)
                            }
                        }
                    },
                    installedPackagesNow(wide),
                )
            } catch (e: Exception) { null }
            // Sleeping apps ride along on the scan's thread (v0.12);
            // without usage access this is the empty list. The
            // all-apps list (v0.20) rides the same thread and gate.
            val (loadedUnused, loadedAll) = loadAppsPair()
            runOnUiThread {
                // M7: a scan the user cancelled lands here too; its result
                // is dropped and the screen it left stays as it was.
                if (generation != scanGeneration) return@runOnUiThread
                scanning = false
                stopScanPresentation()
                if (isFinishing || isDestroyed) return@runOnUiThread
                val verdict = load?.let {
                    LoadOutcomeLogic.verdict(it.attemptedRanges, it.failedRanges.size)
                }
                if (load == null || verdict == LoadVerdict.FAILED) {
                    // Nothing could be read: the previous state —
                    // an earlier scan's candidates, or the honest
                    // not-scanned state — stands exactly as it was,
                    // and the failure is announced with a retry
                    // (a scan is a pure read; retrying is safe).
                    if (hasScanned) showDetail() else showNow()
                    showErrorSnack(ErrorKind.SCAN_FAILED) { startScan() }
                    return@runOnUiThread
                }
                allCandidates = applyEscaped(load.candidates)
                unusedApps = loadedUnused
                allApps = loadedAll
                unusedLoaded = true
                dropOriginalSelections()
                hasScanned = true
                showDetail()
                if (verdict == LoadVerdict.PARTIAL) {
                    // What was read is real and shown; what could
                    // not be read is said, not smoothed over.
                    showErrorSnack(ErrorKind.SCAN_PARTIAL) { startScan() }
                }
            }
        }.start()
    }

    /** Stop the scan from the user's side (M7). The background read
     *  cannot be interrupted, so its late result is discarded by
     *  generation; the screen goes back to what it showed before. */
    private fun cancelScan() {
        if (!scanning) return
        scanGeneration++
        scanning = false
        stopScanPresentation()
        if (hasScanned) showDetail() else showNow()
        showSnack(getString(R.string.scan_stopped))
    }

    /** Whether motion is allowed right now (v0.16): the OS
     *  animator duration scale is 0 when animations are off. The
     *  scanning screen then holds everything still and updates
     *  only the information. */
    private fun motionEnabled(): Boolean = ScanProgressLogic.animationsEnabled(
        try {
            Settings.Global.getFloat(
                contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
            )
        } catch (e: Exception) {
            1f
        }
    )

    /**
     * The scanning screen (v0.16, rebuilt at the user's request
     * for a wait that feels alive). The progress itself is the
     * hero: the companion, searching — eyes drifting side to side
     * over a calm breathing glow (flowing light, stage 1: light
     * only while the system is actually working, and only as a
     * signal — the words below always say the same thing in
     * text). Under it, what the scan is looking at right now, one
     * counts line (examined files while reading; the found
     * candidates once classified), and a determinate bar that
     * stretches toward each reported fraction. A small hop greets
     * each new stage. Nothing here delays the scan: when it
     * finishes, Detail replaces this screen immediately and every
     * animator is cancelled (see [stopScanPresentation]).
     */
    private fun showScanning() {
        lastScanStage = null
        val col = column()
        // The companion on its glow: the glow is a soft oval of
        // primaryContainer behind the character, pulsing slowly
        // (1.6s — the flowing-light "listening" rhythm) while the
        // scan works. It is a signal, not wallpaper: it exists
        // only on this screen, only while scanning.
        val stage = FrameLayout(this)
        val glow = View(this).apply {
            id = ID_SCAN_GLOW
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(colorOf(MaterialR.attr.colorPrimaryContainer))
            }
            alpha = 0.4f
        }
        stage.addView(
            glow,
            FrameLayout.LayoutParams(dp(168), dp(168)).apply {
                gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
                topMargin = dp(28)
            },
        )
        val character = characterView(CharacterMood.NORMAL, "探しています").apply {
            contentDescription = "スキャン中：探しています"
        }
        scanCharacter = character
        stage.addView(
            character,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(168),
            ).apply { topMargin = dp(12) },
        )
        col.addView(stage, matchWrap())
        val stageLabel = styledText(
            ScanProgressLogic.stageLabel(ScanStage.IMAGES),
            R.style.TextAppearance_Youryou_TitleMedium,
        ).apply {
            id = ID_SCAN_STAGE
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        scanStageView = stageLabel
        col.addView(stageLabel, matchWrap())
        val counts = styledText(
            ScanProgressLogic.countsLine(ScanProgress(ScanStage.IMAGES)),
            R.style.TextAppearance_Youryou_BodyMediumVariant,
        ).apply {
            id = ID_SCAN_COUNTS
            gravity = Gravity.CENTER
        }
        scanCountsView = counts
        col.addView(counts, matchWrap())
        val bar = LinearProgressIndicator(this).apply {
            id = ID_SCAN_PROGRESS
            isIndeterminate = false
            max = 100
            progress = 0
            setPadding(0, dp(12), 0, 0)
        }
        scanProgressBar = bar
        col.addView(bar, matchWrap())
        // M7: the scan can be stopped here, like the escape copy's
        // 「キャンセル」. Stopping keeps the screen and results as they were.
        val cancel = outlinedButton(getString(R.string.cancel)).apply {
            id = ID_SCAN_CANCEL_BUTTON
            setOnClickListener { cancelScan() }
        }
        col.addView(cancel, matchWrap().apply { topMargin = dp(16) })
        setContent(col)
        startScanAnimations(glow, character)
    }

    /** The scanning screen's motion, started only when the OS
     *  allows motion: the companion's gentle bob, its eyes
     *  drifting as it searches, and the glow's calm pulse. All
     *  three carry the one meaning "looking" (pleasant-motion:
     *  one meaning at a time), loop only while the live scan
     *  justifies them, and are cancelled the moment the scan
     *  lands or the activity goes away. */
    private fun startScanAnimations(glow: View, character: CharacterView) {
        if (!motionEnabled()) return
        val bob = ObjectAnimator.ofFloat(character, "translationY", 0f, -dp(6).toFloat()).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val look = ObjectAnimator.ofFloat(character, "lookPhase", -1f, 1f).apply {
            duration = 1800
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val pulse = ObjectAnimator.ofFloat(glow, "alpha", 0.3f, 0.65f).apply {
            duration = 1600
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        scanAnimators = listOf(bob, look, pulse)
        scanAnimators.forEach { it.start() }
    }

    /** Apply one progress report to the scanning screen. Runs on
     *  the UI thread; a no-op once the screen is gone. */
    private fun updateScanProgress(progress: ScanProgress) {
        val stageView = scanStageView ?: return
        val countsView = scanCountsView ?: return
        val bar = scanProgressBar ?: return
        val animate = motionEnabled()
        if (progress.stage != lastScanStage) {
            val stageChanged = lastScanStage != null
            lastScanStage = progress.stage
            stageView.text = ScanProgressLogic.stageLabel(progress.stage)
            if (animate && stageChanged) {
                // A new stage is a small arrival: the companion
                // hops once (scale, so it never fights the bob's
                // translation) and the label crossfades.
                scanCharacter?.let { character ->
                    ObjectAnimator.ofFloat(character, "scaleX", 1f, 1.07f, 1f).apply {
                        duration = 350
                        start()
                    }
                    ObjectAnimator.ofFloat(character, "scaleY", 1f, 1.07f, 1f).apply {
                        duration = 350
                        start()
                    }
                }
                stageView.alpha = 0f
                stageView.animate().alpha(1f).setDuration(150).start()
            }
        }
        val found = progress.foundCount
        if (found != null && scanCountUp == null &&
            countsView.text.toString() != ScanProgressLogic.countsLine(progress)
        ) {
            // The found counts just became real: count up to them
            // while the remaining work (the hash pass) continues.
            // The tween never gates the transition — if the scan
            // finishes first, Detail replaces this screen and the
            // animator is cancelled with everything else.
            if (animate && found > 0) {
                val totalBytes = progress.foundBytes
                scanCountUp = ValueAnimator.ofInt(0, found).apply {
                    duration = 600
                    interpolator = AccelerateDecelerateInterpolator()
                    addUpdateListener { anim ->
                        val n = anim.animatedValue as Int
                        val bytes = if (found == 0) 0L else totalBytes * n / found
                        countsView.text = ScanProgressLogic.countsLine(
                            ScanProgress(
                                progress.stage, progress.examinedCount,
                                foundCount = n, foundBytes = bytes,
                            )
                        )
                    }
                    start()
                }
            } else {
                countsView.text = ScanProgressLogic.countsLine(progress)
            }
        } else if (found == null) {
            countsView.text = ScanProgressLogic.countsLine(progress)
        }
        bar.setProgressCompat(
            (ScanProgressLogic.fraction(progress, scanWide) * 100).toInt(),
            animate,
        )
    }

    /** Cancel every scanning-screen animator and drop the view
     *  references. Called when the scan lands (before Detail is
     *  shown) and from onDestroy. */
    private fun stopScanPresentation() {
        scanAnimators.forEach { it.cancel() }
        scanAnimators = emptyList()
        scanCountUp?.cancel()
        scanCountUp = null
        scanCharacter?.animate()?.cancel()
        scanStageView?.animate()?.cancel()
        scanCharacter?.lookPhase = 0f
        scanCharacter = null
        scanStageView = null
        scanCountsView = null
        scanProgressBar = null
        lastScanStage = null
    }

    override fun onDestroy() {
        stopScanPresentation()
        if (thumbnailLoaderInitialized) thumbnailLoader.shutdown()
        appIconCache.clear()
        super.onDestroy()
    }

    private fun keptUris(): Set<String> = prefsStringSet("kept")

    private fun markKept(uriString: String) {
        val saved = prefsEdit { putStringSet("kept", keptUris() + uriString) }
        if (!saved) showErrorSnack(ErrorKind.RECORD_SAVE_FAILED)
    }

    private fun unmarkKept(uriString: String) {
        val saved = prefsEdit { putStringSet("kept", keptUris() - uriString) }
        if (!saved) showErrorSnack(ErrorKind.RECORD_SAVE_FAILED)
    }

    // ---- escape records (v0.17) ------------------------------------------

    /** The verified escapes this app remembers, keyed by the
     *  candidate's URI. Stored beside the kept set, in the same
     *  prefs, encoded by [EscapeRecords]. */
    private fun escapedRecords(): Map<String, EscapeRecord> =
        EscapeRecords.decode(prefsStringSet("escapedRecords"))

    /** False when the record could not be saved (v0.18): the
     *  copy on the SSD is real either way, but the caller must
     *  not let the user believe it is remembered when it is
     *  not — finishEscape says so in that case. */
    private fun saveEscapeRecords(records: List<EscapeRecord>): Boolean {
        if (records.isEmpty()) return true
        val merged = LinkedHashMap(escapedRecords())
        for (record in records) merged[record.uriString] = record
        return prefsEdit {
            putStringSet("escapedRecords", EscapeRecords.encode(merged.values))
        }
    }

    /** Applies the escape records to a freshly loaded candidate
     *  list: an item whose size still matches its record carries
     *  [Candidate.escapedVerified] — the SSD chip on its card, and
     *  no no-backup warning in the confirm sheet. */
    private fun applyEscaped(items: List<Candidate>): List<Candidate> =
        EscapeRecords.applyTo(items, escapedRecords())

    // ---- escape to SSD (v0.17) -------------------------------------------
    //
    // 「SSDにコピーして残す」: copy picked candidates to the folder the
    // user chose on external storage, verify the copies, and only
    // then offer the (existing, confirm-sheet) trash path for the
    // originals. The feature is the safety policy extended, not a
    // second deletion route: originals are only ever READ here,
    // the engine (EscapeLogic.kt) never counts an unverified copy,
    // and omakase never comes near it — the entries are the
    // preview (one item) and the manual confirm sheet (the picked
    // set), the two places a person is already deciding.

    /** Where the escape would go, resolved fresh at each use:
     *  the grant can change (drive unplugged, permission revoked)
     *  while the app sits in the background. */
    private sealed class EscapeDestState {
        object NotSet : EscapeDestState()
        data class Unavailable(val label: String?) : EscapeDestState()
        data class Ready(val dest: EscapeDest, val label: String) : EscapeDestState()
    }

    private fun escapeDestState(): EscapeDestState {
        escapeDestForTest?.let {
            return EscapeDestState.Ready(it, escapeDestLabelForTest ?: "SSD")
        }
        val uriString = prefsString("escapeTreeUri")
            ?: return EscapeDestState.NotSet
        val dest = SafEscapeDest(contentResolver, Uri.parse(uriString))
        val label = dest.label
        return if (dest.isAvailable()) {
            EscapeDestState.Ready(dest, label ?: "選んだフォルダ")
        } else {
            EscapeDestState.Unavailable(label)
        }
    }

    /** Opens the OS folder picker (SAF). The grant is taken as
     *  persistable in onActivityResult, so the destination keeps
     *  working across restarts until the user changes or removes
     *  it here. */
    private fun launchEscapeTreePicker() {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                )
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_ESCAPE_TREE)
        } catch (e: Exception) {
            showSnack("フォルダを選ぶ画面が開けませんでした")
        }
    }

    /** Removes the destination registration (the [外す] path):
     *  the persisted grant is released and the tree forgotten.
     *  Escape RECORDS stay — the copies they describe still exist
     *  wherever they were written; only the way back is let go. */
    private fun clearEscapeDest() {
        prefsString("escapeTreeUri")?.let { uriString ->
            try {
                contentResolver.releasePersistableUriPermission(
                    Uri.parse(uriString),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            } catch (e: Exception) { /* already gone */ }
        }
        prefsEdit { remove("escapeTreeUri") }
        renderEscapePreflight()
    }

    private fun startEscapeFlow(items: List<Candidate>, onDone: () -> Unit) {
        if (items.isEmpty()) return
        escapeItems = items
        escapeOnDone = onDone
        val dialog = BottomSheetDialog(this)
        escapeDialog = dialog
        dialog.setContentView(buildEscapeContent(items))
        dialog.setOnDismissListener {
            if (escapeDialog === dialog) {
                escapeDialog = null
                escapeSheetBox = null
            }
            // However the sheet closes, the screen under it gets
            // its one refresh (records may have changed what the
            // cards must say). The hook clears itself first, so it
            // can never run twice.
            val done = escapeOnDone
            escapeOnDone = null
            if (!escapeRunning) done?.invoke()
        }
        dialog.show()
    }

    /**
     * The escape sheet (v0.17): one dialog, three phases rendered
     * into the same box — preflight (what goes where, and the
     * destination's state told honestly), running (real progress,
     * cancellable), result (what verified, what did not, and the
     * way onward for the originals). Public like the other sheet
     * builders so the JVM tests can read the preflight.
     */
    fun buildEscapeContent(items: List<Candidate>): View {
        escapeItems = items
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(24))
        }
        escapeSheetBox = box
        renderEscapePreflight()
        return ScrollView(this).apply { addView(box) }
    }

    private fun renderEscapePreflight() {
        val box = escapeSheetBox ?: return
        box.removeAllViews()
        escapeProgressBar = null
        escapeStatusText = null
        escapeBytesText = null
        box.addView(sheetHandle())
        box.addView(
            styledText(getString(R.string.escape_action), R.style.TextAppearance_Youryou_HeadlineSmall)
                .apply { setPadding(0, dp(4), 0, dp(8)) }
        )
        val total = escapeItems.sumOf { it.sizeBytes }
        box.addView(bodyText(
            "${escapeItems.size}件　${CandidateLogic.formatSize(total)} をSSDにコピーします。元のファイルは端末にそのまま残ります"
        ))
        when (val state = escapeDestState()) {
            is EscapeDestState.NotSet -> {
                box.addView(bodyText("コピー先がまだ決まっていません"))
                val pick = filledButton("フォルダを選ぶ").apply {
                    id = ID_ESCAPE_PICK_BUTTON
                    setOnClickListener { launchEscapeTreePicker() }
                }
                box.addView(pick, matchWrap())
            }
            is EscapeDestState.Unavailable -> {
                // The destination was picked once but cannot be
                // reached now — most often the SSD is not plugged
                // in. Say so and stop; never fall back to writing
                // somewhere else.
                box.addView(bodyText(
                    "コピー先のフォルダにアクセスできません。SSDがつながっているか確かめてください"
                ))
                val pick = filledButton("フォルダを選び直す").apply {
                    id = ID_ESCAPE_PICK_BUTTON
                    setOnClickListener { launchEscapeTreePicker() }
                }
                box.addView(pick, matchWrap())
                val clear = textButton("コピー先を外す").apply {
                    setOnClickListener { clearEscapeDest() }
                }
                box.addView(clear, wrapWrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
            }
            is EscapeDestState.Ready -> {
                box.addView(
                    styledText(
                        "コピー先：${state.label}",
                        R.style.TextAppearance_Youryou_BodyMediumVariant,
                    ).apply {
                        id = ID_ESCAPE_DEST_LINE
                        setPadding(0, dp(4), 0, dp(4))
                    },
                    matchWrap(),
                )
                val start = filledButton("コピーをはじめる").apply {
                    id = ID_ESCAPE_START_BUTTON
                    setOnClickListener { runEscape(state) }
                }
                box.addView(start, matchWrap())
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                val change = textButton("コピー先を変える").apply {
                    setOnClickListener { launchEscapeTreePicker() }
                }
                row.addView(change)
                val clear = textButton("コピー先を外す").apply {
                    setOnClickListener { clearEscapeDest() }
                }
                row.addView(clear)
                box.addView(row, matchWrap())
            }
        }
        val cancel = textButton("やめておく").apply {
            setOnClickListener { escapeDialog?.dismiss() }
        }
        box.addView(cancel, wrapWrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
    }

    /** The running phase's fixed parts; the progress values are
     *  updated in place by [updateEscapeProgress]. */
    private fun renderEscapeRunning() {
        val box = escapeSheetBox ?: return
        box.removeAllViews()
        box.addView(sheetHandle())
        box.addView(
            styledText("コピーしています", R.style.TextAppearance_Youryou_HeadlineSmall)
                .apply { setPadding(0, dp(4), 0, dp(8)) }
        )
        val status = styledText("", R.style.TextAppearance_Youryou_BodyMedium).apply {
            id = ID_ESCAPE_STATUS
        }
        escapeStatusText = status
        box.addView(status, matchWrap())
        val bytes = styledText("", R.style.TextAppearance_Youryou_BodyMediumVariant).apply {
            id = ID_ESCAPE_STATUS + 1
        }
        escapeBytesText = bytes
        box.addView(bytes, matchWrap())
        val bar = LinearProgressIndicator(this).apply {
            id = ID_ESCAPE_PROGRESS
            isIndeterminate = false
            max = 1000
            progress = 0
            setPadding(0, dp(12), 0, 0)
        }
        escapeProgressBar = bar
        box.addView(bar, matchWrap())
        val cancel = outlinedButton(getString(R.string.cancel)).apply {
            setOnClickListener { escapeCancelRequested = true }
        }
        box.addView(cancel, matchWrap())
        box.addView(bodyText("コピーが終わるまで、SSDを抜かないでください"))
    }

    private fun updateEscapeProgress(
        index: Int, total: Int, name: String, doneBytes: Long, totalBytes: Long,
    ) {
        escapeStatusText?.text = "「$name」をコピーしています（${index}件目／全${total}件）"
        escapeBytesText?.text =
            "${CandidateLogic.formatSize(doneBytes)} / ${CandidateLogic.formatSize(totalBytes)}"
        if (totalBytes > 0) {
            escapeProgressBar?.setProgressCompat(
                (doneBytes * 1000 / totalBytes).toInt(), true,
            )
        }
    }

    /**
     * The copy itself, on a background thread (the scan's shape):
     * the engine works item by item, progress is posted to the UI
     * thread throttled (a 64KB chunk cadence would flood it), and
     * the cancel flag is polled between chunks and items. The
     * scan's collection is untouched — sources are opened read-only
     * through the ContentResolver.
     */
    private fun runEscape(state: EscapeDestState.Ready) {
        if (escapeRunning) return
        escapeRunning = true
        escapeCancelRequested = false
        escapeDialog?.setCancelable(false)
        escapeDialog?.setCanceledOnTouchOutside(false)
        renderEscapeRunning()
        val items = escapeItems
        val totalBytes = items.sumOf { it.sizeBytes }
        updateEscapeProgress(1, items.size, items.firstOrNull()?.name ?: "", 0L, totalBytes)
        Thread {
            val outcomes = mutableListOf<EscapeOutcome>()
            // v0.18 safety net: the engine answers its own
            // failures per item, but an UNEXPECTED exception on
            // this thread used to kill it silently — the sheet
            // stayed on 「コピーしています」 forever, non-cancelable,
            // with escapeRunning stuck true. The net below lands
            // the run in the result phase with whatever outcomes
            // exist (verified ones are recorded there as usual)
            // and announces the stop.
            var runStopped = false
            try {
            val taken = try {
                state.dest.listByName()
            } catch (e: Exception) {
                null
            }
            if (taken == null) {
                // The destination answered the preflight check and
                // then vanished: every item fails with the same
                // honest reason instead of a half-run.
                for (c in items) {
                    outcomes += EscapeOutcome.Failed(
                        EscapeItem(c.uriString, c.name, c.sizeBytes),
                        "コピー先にアクセスできませんでした",
                    )
                }
            } else {
                val engine = EscapeEngine(state.dest)
                val takenMap = taken.toMutableMap()
                var doneBytes = 0L
                var lastPostedBytes = -1L
                var lastPostedAt = 0L
                for ((index, c) in items.withIndex()) {
                    if (escapeCancelRequested) break
                    val item = EscapeItem(c.uriString, c.name, c.sizeBytes)
                    val base = doneBytes
                    runOnUiThread {
                        if (escapeRunning) {
                            updateEscapeProgress(
                                index + 1, items.size, c.name, base, totalBytes,
                            )
                        }
                    }
                    val outcome = engine.escape(
                        item, takenMap,
                        openSource = {
                            try {
                                contentResolver.openInputStream(Uri.parse(c.uriString))
                            } catch (e: Exception) {
                                null
                            }
                        },
                        isCancelled = { escapeCancelRequested },
                        onBytes = { copied ->
                            val overall = base + copied
                            val now = System.currentTimeMillis()
                            if (overall - lastPostedBytes >= totalBytes / 100 + 1 ||
                                now - lastPostedAt >= 250
                            ) {
                                lastPostedBytes = overall
                                lastPostedAt = now
                                runOnUiThread {
                                    if (escapeRunning) {
                                        updateEscapeProgress(
                                            index + 1, items.size, c.name,
                                            overall, totalBytes,
                                        )
                                    }
                                }
                            }
                        },
                    )
                    outcomes += outcome
                    doneBytes += c.sizeBytes
                    if (outcome is EscapeOutcome.Cancelled) break
                }
            }
            } catch (e: Exception) {
                runStopped = true
            }
            val unstarted = items.size - outcomes.size
            val stoppedUnexpectedly = runStopped
            runOnUiThread {
                escapeRunning = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                finishEscape(outcomes, unstarted)
                if (stoppedUnexpectedly) {
                    showErrorSnack(ErrorKind.ESCAPE_RUN_FAILED)
                }
            }
        }.start()
    }

    /**
     * The result phase: records are written FIRST (a verified copy
     * counts even if the user closes the sheet without reading),
     * the candidates are re-mapped so the SSD chip and the confirm
     * sheet's risk split tell the new truth, and the outcomes are
     * shown split — verified / already there / failed / stopped —
     * never merged into one reassuring blur.
     */
    private fun finishEscape(outcomes: List<EscapeOutcome>, unstarted: Int) {
        escapeDialog?.setCancelable(true)
        escapeDialog?.setCanceledOnTouchOutside(true)
        val now = System.currentTimeMillis()
        val escapedUris = HashSet<String>()
        val newRecords = ArrayList<EscapeRecord>()
        for (outcome in outcomes) {
            val destName: String
            val hash: String
            when (outcome) {
                is EscapeOutcome.Verified -> {
                    destName = outcome.destName
                    hash = outcome.hash
                }
                is EscapeOutcome.AlreadyThere -> {
                    destName = outcome.destName
                    hash = outcome.hash
                }
                else -> continue
            }
            newRecords += EscapeRecord(
                outcome.item.uriString, destName,
                outcome.item.sizeBytes, hash, now,
            )
            escapedUris += outcome.item.uriString
        }
        val recordSaveFailed = !saveEscapeRecords(newRecords)
        // Originals are never modified by escaping; apply the updated
        // escape records in memory instead of re-scanning MediaStore
        // synchronously on the UI thread.
        allCandidates = applyEscaped(allCandidates)
        // The escaped items were decided about: their picks (if
        // any) are spent, so the confirm bar does not resurrect
        // them as still-to-decide.
        selected.keys.removeAll(escapedUris)
        val candidatesByUri = allCandidates.associateBy { it.uriString }
        val verifiedItems = outcomes
            .filter { it.isEscaped }
            .mapNotNull { outcome -> candidatesByUri[outcome.item.uriString] }
        renderEscapeResult(outcomes, unstarted, verifiedItems)
        // v0.18: the copies verified — that much the result
        // above states truly. But if REMEMBERING one failed,
        // the item will not wear its chip next time; say so
        // instead of letting the result imply it is recorded.
        if (recordSaveFailed) {
            showErrorSnack(ErrorKind.ESCAPE_RECORD_SAVE_FAILED)
        }
    }

    private fun renderEscapeResult(
        outcomes: List<EscapeOutcome>, unstarted: Int, verifiedItems: List<Candidate>,
    ) {
        val box = escapeSheetBox ?: return
        box.removeAllViews()
        escapeProgressBar = null
        escapeStatusText = null
        escapeBytesText = null
        box.addView(sheetHandle())
        box.addView(
            styledText("コピーが終わりました", R.style.TextAppearance_Youryou_HeadlineSmall)
                .apply { setPadding(0, dp(4), 0, dp(8)) }
        )
        val byUri = escapeItems.associateBy { it.uriString }
        fun sizeOf(outcome: EscapeOutcome): Long =
            byUri[outcome.item.uriString]?.sizeBytes ?: outcome.item.sizeBytes
        val verified = outcomes.filterIsInstance<EscapeOutcome.Verified>()
        if (verified.isNotEmpty()) {
            box.addView(bodyText(
                "コピーできた（確認済み）：${verified.size}件　" +
                    CandidateLogic.formatSize(verified.sumOf { sizeOf(it) })
            ))
        }
        val already = outcomes.filterIsInstance<EscapeOutcome.AlreadyThere>()
        if (already.isNotEmpty()) {
            box.addView(bodyText("同じものが、もうコピー先にありました：${already.size}件"))
        }
        val failed = outcomes.filterIsInstance<EscapeOutcome.Failed>()
        if (failed.isNotEmpty()) {
            box.addView(bodyText("できなかった：${failed.size}件"))
            for (f in failed) {
                box.addView(
                    styledText(
                        "・${f.item.name}　${f.reason}",
                        R.style.TextAppearance_Youryou_BodyMediumVariant,
                    )
                )
            }
        }
        val stopped = outcomes.count { it is EscapeOutcome.Cancelled } + unstarted
        if (stopped > 0) {
            box.addView(bodyText("やめた：${stopped}件"))
        }
        val partials = outcomes.sumOf {
            when (it) {
                is EscapeOutcome.Failed -> if (it.partialLeft) 1 else 0
                is EscapeOutcome.Cancelled -> if (it.partialLeft) 1 else 0
                else -> 0
            }
        }
        if (partials > 0) {
            // An unfinished copy this run made could not be
            // removed (the drive vanished mid-cleanup). It is NOT
            // counted as escaped anywhere — this line is the whole
            // of its existence in the app.
            box.addView(bodyText("作りかけのコピーが${partials}件、コピー先に残っています"))
        }
        if (verifiedItems.isNotEmpty()) {
            // The way onward for the originals: the EXISTING
            // confirm sheet (its own checks, its own action) —
            // escaping never becomes a side door into the trash.
            val toTrash = filledButton("コピーできた分をゴミ箱へ").apply {
                id = ID_ESCAPE_TOTRASH_BUTTON
                setOnClickListener {
                    escapeDialog?.dismiss()
                    presentConfirmSheet(verifiedItems)
                }
            }
            box.addView(toTrash, matchWrap())
        }
        val close = textButton("このまま閉じる").apply {
            setOnClickListener { escapeDialog?.dismiss() }
        }
        box.addView(close, wrapWrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
    }

    // ---- screens ----------------------------------------------------------

    private fun syncNav(id: Int) {
        if (::navBar.isInitialized && navBar.selectedItemId != id) {
            syncingNav = true
            navBar.selectedItemId = id
            syncingNav = false
        }
    }

    private fun characterView(mood: CharacterMood, line: String): CharacterView =
        CharacterView(this).apply {
            id = ID_CHARACTER
            this.mood = mood
            contentDescription = "いまの状態：$line"
        }

    /** Now (いま): the [スキャンする] button is the screen's first
     *  hero (v0.14, the user's H1 decision in the meaningful audit:
     *  the v0.10 button-first flow is the official shape, formally
     *  superseding concept v3's character-as-hero wording — the
     *  decision record lives in docs/CONCEPT_v3.md). The character
     *  is the companion who says one line: present above the
     *  button, at companion scale (120dp, a quieter line style),
     *  never competing with it. Below the button, subordinate data:
     *  the storage figure (v0.8; its small caption states real GB
     *  amounts since v0.15 — the storage's own measured usage, not
     *  a candidate headline), the visible-range note, and — while
     *  it is missing — the wide-scan grant path. No candidate list
     *  here.
     *  Omakase is NOT here either: it lives at the top of Detail,
     *  the one place the scan results are shown. Before the first
     *  scan the line says so honestly and the figure shows no
     *  freeable slice — nothing has been measured yet. */
    private fun showNow() {
        if (!hasMediaPermission()) {
            if (prefsBoolean(PREF_INTRO_DONE)) showNeedsPermission() else showIntro()
            return
        }
        navBar.visibility = View.VISIBLE
        syncNav(ID_NAV_NOW)
        val fs = readDataStatFs()
        val totalBytes = if (hasScanned) allCandidates.sumOf { it.sizeBytes } else 0L
        // M2: before the first scan nothing has been seen, so the
        // character must not show the 「すっきり」 face that an empty
        // candidate list would give. NORMAL is the neutral face the
        // scanning screen already uses while it looks ("探しています").
        val mood = if (hasScanned) {
            CharacterLogic.moodFor(totalBytes, freeSpaceRatio(fs))
        } else {
            CharacterMood.NORMAL
        }
        val line = if (hasScanned) {
            CharacterLogic.lineFor(mood, allCandidates.isNotEmpty())
        } else {
            "まだ見ていないよ"
        }
        val col = column()
        // The companion (v0.14): smaller than the v0.10-era 200dp —
        // it accompanies the hero, it is not one. Its one line
        // steps down with it (TitleMedium, not TitleLarge).
        col.addView(characterView(mood, line), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(120)
        ))
        col.addView(centeredLine(line), matchWrap())
        // The hero action (v0.10, confirmed as THE hero in v0.14):
        // one big scan button. Its label uses the filled-button ink
        // (onPrimary), not the heading color (onSurface) — that
        // heading color made 「スキャンする」 unreadable on the fill.
        val scan = filledButton("スキャンする", hero = true).apply {
            id = ID_SCAN_BUTTON
            setOnClickListener { startScan() }
        }
        col.addView(scan, matchWrap())
        // The storage figure (v0.8), subordinate since v0.14: data
        // under the hero, not a second hero beside it. Shown only
        // when storage was measurable. Before a scan there is no
        // freeable slice to show.
        val freeableBytes = if (hasScanned) {
            CandidateLogic.omakaseTotalBytes(allCandidates, keptUris())
        } else {
            0L
        }
        storageShares(freeableBytes, fs)?.let { shares ->
            col.addView(buildStorageFigure(shares), matchWrap())
        }
        // No 「詳細を見る」 button here: the bottom navigation's
        // 詳細 item is the one canonical path to Detail (same label,
        // always visible). A second identical path on this screen
        // was a duplicate display (MINIMAL_AUDIT_v2, noise #1).
        col.addView(scopeNote())
        // The wide-scan grant path (v0.13): present only while the
        // grant is missing — the one moment it is needed. Once
        // granted, this block is gone and the range line above
        // names the wider range instead.
        val wide = hasWideAccess()
        renderedWideAccess = wide
        if (!wide) {
            col.addView(wideGrantBlock())
        }
        setContent(col)
    }

    /**
     * The "see more widely" path (v0.13): one honest line about
     * what is not yet visible — non-media files: documents,
     * archives, other large files — and one quiet text button into
     * the OS all-files settings for this app. Granting happens
     * there, in Android's own screen; declining or ignoring this
     * changes nothing. The next scan after a grant goes wide.
     */
    private fun wideGrantBlock(): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(bodyText("書類や圧縮ファイルなど、写真・動画以外のファイルはまだ見えていません"))
        val grant = textButton("もっと広く見る").apply {
            id = ID_WIDE_GRANT_BUTTON
            setOnClickListener {
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:$packageName"),
                        )
                    )
                } catch (e: Exception) {
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    } catch (e2: Exception) {
                        // No all-files settings on this device: the
                        // line above stays the whole story.
                    }
                }
            }
        }
        box.addView(grant, wrapWrap())
        return box
    }

    /**
     * The Now screen's storage figure (v0.8): the bar itself plus
     * one small caption line. The figure carries the meaning; the
     * caption stays subordinate (BodyMediumVariant). Since v0.15
     * (the user's on-device request) the caption states real GB
     * amounts — 「使用中 ○GB / 全体 ○GB」 — instead of percents:
     * a percent never said how much room there actually is. The
     * freeable amount is named only when omakase actually has
     * something to free. Wording lives in [StorageLogic] as pure
     * functions; the bar's spoken description tells the same GB
     * facts.
     */
    fun buildStorageFigure(shares: StorageLogic.Shares): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(4))
        }
        val bar = StorageBarView(this).apply {
            id = ID_STORAGE_BAR
            this.shares = shares
            contentDescription = StorageLogic.storageDescription(shares)
        }
        box.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(20)
        ))
        val caption = StorageLogic.storageCaption(shares)
        box.addView(
            styledText(caption, R.style.TextAppearance_Youryou_BodyMediumVariant).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, 0)
            },
            matchWrap(),
        )
        return box
    }

    /** Detail before the first scan (v0.10): not an empty list —
     *  one line saying nothing has been scanned yet, plus the scan
     *  itself, so the user never has to go back to Now for it. */
    private fun showDetailNotScanned() {
        syncNav(ID_NAV_DETAIL)
        val col = column()
        col.addView(bodyText(getString(R.string.detail_not_scanned)))
        col.addView(bodyText(getString(R.string.detail_not_scanned_hint)))
        val scan = filledButton("スキャンする", hero = true).apply {
            id = ID_SCAN_BUTTON
            setOnClickListener { startScan() }
        }
        col.addView(scan, matchWrap())
        setContent(col)
    }

    /** Detail (詳細): the scan results and the manual home. Since
     *  v0.10 the omakase button sits at the top of this list — its
     *  one and only place — and B-stage decisions happen only here
     *  (FLOW_v2). */
    private fun showDetail() {
        if (!hasMediaPermission()) {
            showDetailNeedsPermission()
            return
        }
        navBar.visibility = View.VISIBLE
        syncNav(ID_NAV_DETAIL)
        if (!hasScanned) {
            showDetailNotScanned()
            return
        }
        val col = column()
        // Omakase at the top of the list (v0.10). When there is
        // nothing omakase may touch, there is no button; one line
        // says why, split by the actual reason (UX-08, wording and
        // logic unchanged from when this lived on Now) — the rest
        // waits below, one by one. A disabled button that does
        // nothing was the alternative; the reason line won because
        // it tells the user where the candidates went instead.
        val kept = keptUris()
        if (CandidateLogic.hasOmakaseTargets(allCandidates, kept)) {
            val omakase = filledButton("おまかせで空ける").apply {
                id = ID_OMAKASE_BUTTON
                setOnClickListener { showOmakaseSheet() }
            }
            col.addView(omakase, matchWrap())
        } else if (allCandidates.isNotEmpty()) {
            col.addView(bodyText(CandidateLogic.omakaseEmptyLine(allCandidates, kept)))
        }
        val stageLine = CandidateLogic.formatStageSummary(
            CandidateLogic.stageSummary(allCandidates, kept),
        )
        if (stageLine.isNotEmpty()) {
            col.addView(
                styledText(stageLine, R.style.TextAppearance_Youryou_BodyMediumVariant).apply {
                    id = ID_STAGE_SUMMARY
                    setPadding(0, dp(4), 0, dp(8))
                },
                matchWrap(),
            )
        }
        // No title (nav label duplicate) and no intro sentence (it only
        // restated the title). Category rows are the content.
        // Category rows and counts cover only items still awaiting a
        // decision: kept items leave the counts and live in their own
        // list at the end, so a decision once made stays visible as
        // made instead of silently reappearing (UX-05).
        val grouped = CandidateLogic.activeByCategoryUnsorted(allCandidates, kept)
        // The category bars are relative to the biggest category, so
        // the sizes compare at a glance (v0.8).
        val maxCategoryBytes = grouped.values.maxOfOrNull { items -> items.sumOf { it.sizeBytes } } ?: 0L
        var first = true
        for (cat in CandidateCategory.entries) {
            val items = grouped[cat] ?: continue
            if (!first) col.addView(divider())
            first = false
            col.addView(categoryRow(cat, items, maxCategoryBytes))
        }
        val keptCount = if (kept.isEmpty()) 0 else allCandidates.count { it.uriString in kept }
        if (grouped.isEmpty() && keptCount == 0) {
            col.addView(bodyText(getString(R.string.detail_empty)))
            col.addView(bodyText(getString(R.string.detail_empty_hint)))
        }
        if (keptCount > 0) {
            if (!first) col.addView(divider())
            col.addView(keptRow(keptCount))
        }
        // Sleeping apps live in their own frame at the end of
        // Detail (v0.12): what shows here reflects the usage-access
        // grant honestly — not granted, the not-visible line (the
        // canonical honesty note, unchanged) plus the grant path;
        // granted, the apps themselves, or that there are none.
        val hasUsageAccess = UnusedAppRepository(this).hasAccess()
        col.addView(unusedAppsSection(maxCategoryBytes, hasUsageAccess))
        // The all-apps frame (v0.20, gaps M2/M4): every installed
        // app by size, under the sleeping-apps frame. It exists
        // only under the same usage-access grant — without the
        // grant the sleeping frame above already carries the
        // not-visible line and the grant path, and a second
        // locked frame would say nothing new.
        if (hasUsageAccess && allApps.isNotEmpty()) {
            col.addView(allAppsSection(maxCategoryBytes))
        }
        // Rescan path (v0.10): the same scan as Now's hero button,
        // reachable from here so re-checking after tidying up in
        // another app never means going back to Now first. It is a
        // re-run utility, not a second hero — hence a quiet text
        // button at the end, under the list it refreshes.
        val rescan = textButton("もう一度スキャンする").apply {
            id = ID_RESCAN_BUTTON
            setOnClickListener { startScan() }
        }
        col.addView(rescan, wrapWrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
        // M3: the confirm bar is pinned under the list, like the
        // category and kept screens, so it stays reachable at any
        // scroll depth instead of at the end of the long list.
        val confirmSlot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val root = listScreenRoot()
        root.addView(
            ScrollView(this).apply { addView(col) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        root.addView(confirmSlot, matchWrap())
        setContentFull(root)
        refreshConfirmBar(confirmSlot) { showDetail() }
    }

    /** The entry to the kept list, at the very end of Detail (UX-05). */
    private fun keptRow(count: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(dp(4), dp(12), dp(4), dp(12))
            setBackgroundResource(selectableItemBackgroundRes)
            contentDescription = "残したもの　${count}件"
            setOnClickListener { showKeptList() }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(styledText("残したもの", R.style.TextAppearance_Youryou_TitleMedium))
        texts.addView(
            styledText("${count}件", R.style.TextAppearance_Youryou_BodyMediumVariant)
        )
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(styledText("›", R.style.TextAppearance_Youryou_TitleLarge).apply {
            setTextColor(colorOf(MaterialR.attr.colorOnSurfaceVariant))
        })
        return row
    }

    /**
     * The sleeping-apps frame at the end of Detail (v0.12, gap F2).
     * Usage access is opt-in and off until the user grants it in
     * the OS settings:
     * - not granted: the honesty line exactly as it has always been
     *   — apps are not visible — plus one quiet text button to the
     *   grant screen. Nothing about apps is gathered or shown.
     * - granted, none sleeping: one line saying so.
     * - granted, some sleeping: a category-style row into their own
     *   list. Apps are a separate frame, never file candidates:
     *   they cannot go to the MediaStore trash, and this app never
     *   deletes another app.
     */
    private fun unusedAppsSection(maxCategoryBytes: Long, hasUsageAccess: Boolean): View {
        if (!hasUsageAccess) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            box.addView(bodyText("眠ったアプリ：まだ見えていません"))
            val grant = textButton("使用状況へのアクセスを許可する").apply {
                setOnClickListener {
                    try {
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    } catch (e: Exception) {
                        // No usage-access settings on this device:
                        // the line above stays the whole story.
                    }
                }
            }
            box.addView(grant, wrapWrap())
            return box
        }
        if (unusedApps.isEmpty()) {
            return bodyText("眠ったアプリ：今はありません")
        }
        val total = unusedApps.sumOf { it.sizeBytes }
        val row = LinearLayout(this).apply {
            id = ID_UNUSED_ROW
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(dp(4), dp(12), dp(4), dp(12))
            setBackgroundResource(selectableItemBackgroundRes)
            contentDescription = "眠ったアプリ　${unusedApps.size}件　${CandidateLogic.formatSize(total)}"
            setOnClickListener { showUnusedApps() }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(styledText("眠ったアプリ", R.style.TextAppearance_Youryou_TitleMedium))
        texts.addView(
            styledText(
                "${unusedApps.size}件　${CandidateLogic.formatSize(total)}",
                R.style.TextAppearance_Youryou_BodyMediumVariant,
            )
        )
        // Same relative-bar language as the category rows (v0.8).
        val bar = ProportionBarView(this).apply {
            fraction = StorageLogic.shareOf(total, maxOf(maxCategoryBytes, total))
        }
        texts.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(6)
        ).apply { setMargins(0, dp(6), 0, 0) })
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(styledText("›", R.style.TextAppearance_Youryou_TitleLarge).apply {
            setTextColor(colorOf(MaterialR.attr.colorOnSurfaceVariant))
        })
        return row
    }

    /**
     * The all-apps frame's row (v0.20): same category-row language
     * as the sleeping-apps row — title, count and total, relative
     * bar, chevron — into the all-apps list. Shown only when the
     * usage-access grant is in hand and the list is non-empty
     * (showDetail gates both).
     */
    private fun allAppsSection(maxCategoryBytes: Long): View {
        val total = allApps.sumOf { it.sizeBytes }
        val row = LinearLayout(this).apply {
            id = ID_ALL_APPS_ROW
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(dp(4), dp(12), dp(4), dp(12))
            setBackgroundResource(selectableItemBackgroundRes)
            contentDescription = "すべてのアプリ　${allApps.size}件　${CandidateLogic.formatSize(total)}"
            setOnClickListener { showAllApps() }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(styledText("すべてのアプリ", R.style.TextAppearance_Youryou_TitleMedium))
        texts.addView(
            styledText(
                "${allApps.size}件　${CandidateLogic.formatSize(total)}",
                R.style.TextAppearance_Youryou_BodyMediumVariant,
            )
        )
        val bar = ProportionBarView(this).apply {
            fraction = StorageLogic.shareOf(total, maxOf(maxCategoryBytes, total))
        }
        texts.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(6)
        ).apply { setMargins(0, dp(6), 0, 0) })
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(styledText("›", R.style.TextAppearance_Youryou_TitleLarge).apply {
            setTextColor(colorOf(MaterialR.attr.colorOnSurfaceVariant))
        })
        return row
    }

    /** The all-apps list (v0.20): every installed app, biggest
     *  first — the "where did the space go" view. Same card and
     *  same ways out as the sleeping list; a system app's card
     *  offers app info only, because Android does not uninstall
     *  system apps and this list does not pretend otherwise. */
    private fun showAllApps() {
        val rootLayout = listScreenRoot()
        val back = textButton("← 候補").apply {
            setOnClickListener { showDetail() }
        }
        rootLayout.addView(back, wrapWrap())
        rootLayout.addView(titleText("すべてのアプリ"))
        rootLayout.addView(bodyText("容量の大きい順です。アプリは、このアプリからは消しません。ボタンの先は Android の画面です"))
        val now = System.currentTimeMillis()
        val adapter = RecycledViewAdapter(allApps) { app ->
            buildAppCard(app, now)
        }
        rootLayout.addView(
            recycledList(adapter),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        setContentFull(rootLayout)
    }

    /** The sleeping-apps list: one card per app — icon, name, size
     *  and how long it has slept — leading out to the OS. The two
     *  actions open Android's own screens (uninstall asks its own
     *  confirmation there; app info is where the user can also
     *  disable or clear). This app deletes nothing itself. */
    private fun showUnusedApps() {
        val rootLayout = listScreenRoot()
        val back = textButton("← 候補").apply {
            setOnClickListener { showDetail() }
        }
        rootLayout.addView(back, wrapWrap())
        rootLayout.addView(titleText("眠ったアプリ"))
        rootLayout.addView(bodyText("アプリは、このアプリからは消しません。ボタンの先は Android の画面です"))
        // A RecyclerView like the other lists (v0.16): bounded by
        // the installed-app count in practice, but the same
        // construction — and the same failure mode — as the lists
        // that did crash, so it gets the same treatment.
        val now = System.currentTimeMillis()
        val adapter = RecycledViewAdapter(unusedApps) { app ->
            buildAppCard(app, now)
        }
        rootLayout.addView(
            recycledList(adapter),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        setContentFull(rootLayout)
    }

    /**
     * One sleeping app, compact (v0.13, the user's on-device
     * request: the v0.12 card — 56dp icon, facts on their own
     * line, two full-size buttons — took nearly a third of the
     * screen per app). It is one dense row: a 40dp icon, the name
     * and the facts (size, how long it has slept) as two tight
     * lines, and the two ways out stacked at the end. Nothing is
     * dropped — name, size, period, both actions.
     *
     * v0.14 (meaningful audit M3, a lower-limit fix): the buttons
     * meet the 48dp touch floor — v0.13's exact 40dp was a
     * button's LOOK height, not a touch target — with a 4dp gap
     * between them, so the mis-tap boundary is real space, not an
     * invisible seam. The two actions are also graded now, because
     * they are not equals: uninstall (the consequential way out,
     * still behind the OS's own confirmation) is Outlined, app
     * info (a harmless look) stays Text. The density the user
     * asked for survives: the card is about 116dp tall, still half
     * the v0.12 card's roughly 230dp. Public, like the sheet
     * builders, so the JVM tests can lay it out and measure it.
     */
    fun buildUnusedAppCard(app: UnusedApp, nowMs: Long): View = buildAppCard(app, nowMs)

    /**
     * One app card, shared by the sleeping list and the all-apps
     * list (v0.20). For a sleeping app the card is exactly what
     * [buildUnusedAppCard] has always built; the all-apps list
     * adds two honest variations: the last-used line appears
     * only when a time is actually known (an all-apps row can
     * carry an unknown one), and a system app gets the app-info
     * way out only — Android does not uninstall system apps, so
     * that button is not offered to it.
     */
    fun buildAppCard(app: UnusedApp, nowMs: Long): View {
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val icon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            contentDescription = null
            val cached = appIconCache.getOrPut(app.packageName) {
                try {
                    packageManager.getApplicationIcon(app.packageName)
                } catch (e: Exception) {
                    null
                }
            }
            if (cached != null) {
                setImageDrawable(cached)
            } else {
                setImageResource(android.R.drawable.sym_def_app_icon)
            }
        }
        inner.addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)))
        // Name (one line) over the facts (one line): size when it
        // could be read, and how long the app has slept — the
        // reason it is here.
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(
            styledText(app.label, R.style.TextAppearance_Youryou_TitleMedium).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
        )
        val meta = mutableListOf<String>()
        if (app.sizeBytes > 0) meta += CandidateLogic.formatSize(app.sizeBytes)
        // The last-used line only when a time is known (v0.20):
        // a sleeping app always has one (an unknown time never
        // counts as unused), but an all-apps row may not — and an
        // unknown time is not dressed up as "recently used".
        if (app.lastUsedMs > 0L) meta += UnusedAppLogic.lastUsedText(app.lastUsedMs, nowMs)
        texts.addView(
            styledText(
                meta.joinToString("　"),
                R.style.TextAppearance_Youryou_BodyMediumVariant,
            ).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
        )
        inner.addView(
            texts,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = dp(10) },
        )
        // The two ways out, graded (v0.14, audit M3): uninstall is
        // the consequential action — Outlined; app info is a
        // harmless look — Text. Both open Android's own screens,
        // as before: this app deletes nothing itself.
        val actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val uninstall = compactOutlinedButton("アンインストール").apply {
            setOnClickListener {
                try {
                    startActivity(
                        Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                    )
                } catch (e: Exception) { /* OS screen unavailable */ }
            }
        }
        val info = compactTextButton("アプリ情報").apply {
            setOnClickListener {
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${app.packageName}"),
                        )
                    )
                } catch (e: Exception) { /* OS screen unavailable */ }
            }
        }
        // Exact 48dp heights: a MaterialButton's measured height
        // adds its style's insets on top of the minimum, which
        // would quietly inflate the row — the layout height here
        // is the promise, and 48dp is the touch floor (Material /
        // WCAG target-size guidance), not a look height. The 4dp
        // gap between the two is the mis-tap boundary (audit M3).
        // Exact 48dp heights: a MaterialButton's measured height
        // adds its style's insets on top of the minimum, which
        // would quietly inflate the row. 48dp is the touch floor.
        // These two labels are short, so a larger font still fits
        // on one line inside that height; longer buttons elsewhere
        // are allowed to grow and wrap.
        val uninstallParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(48),
        ).apply { gravity = Gravity.END }
        val infoParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(48),
        ).apply {
            gravity = Gravity.END
            // The 4dp gap separates the two actions when both are
            // shown; a system app's lone info button needs no gap
            // above it (v0.20).
            topMargin = if (app.isSystem) 0 else dp(4)
        }
        if (!app.isSystem) {
            actions.addView(uninstall, uninstallParams)
        }
        actions.addView(info, infoParams)
        inner.addView(actions)

        val card = MaterialCardView(this).apply {
            radius = dp(12).toFloat()
            strokeWidth = 0
            setCardBackgroundColor(colorOf(MaterialR.attr.colorSurfaceContainerLowest))
            cardElevation = dp(2).toFloat()
            addView(inner)
        }
        card.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(4), 0, dp(4)) }
        return card
    }

    /** A text button at the compact-row form (v0.13, floor raised
     *  in v0.14): the standard text button with its vertical
     *  insets removed and a 48dp minimum height — the dense-row
     *  form used by the sleeping-app cards, at the touch floor. */
    private fun compactTextButton(label: String): MaterialButton =
        textButton(label).apply {
            minimumHeight = dp(48)
            minHeight = dp(48)
            insetTop = 0
            insetBottom = 0
        }

    /** The outlined counterpart of [compactTextButton] (v0.14):
     *  the sleeping-app card's graded primary action (uninstall),
     *  same compact form, same 48dp floor. */
    private fun compactOutlinedButton(label: String): MaterialButton =
        outlinedButton(label).apply {
            minimumHeight = dp(48)
            minHeight = dp(48)
            insetTop = 0
            insetBottom = 0
        }

    /** The kept list: decided items, each card marked 「残した」, with
     *  ［もどす］ to undo the decision (UX-05). A RecyclerView like
     *  the category lists (v0.16) — a kept decision per download
     *  could grow just as large. */
    private fun showKeptList() {
        val keptItems = CandidateLogic.keptItems(allCandidates, keptUris())
            .sortedWith(CandidateLogic.detailOrder)
        if (keptItems.isEmpty()) {
            val col = column()
            val back = textButton("← 候補").apply {
                setOnClickListener { showDetail() }
            }
            col.addView(back, wrapWrap())
            col.addView(titleText("残したもの"))
            col.addView(bodyText(getString(R.string.kept_empty)))
            col.addView(bodyText(getString(R.string.kept_empty_hint)))
            setContent(col)
            return
        }
        val rootLayout = listScreenRoot()
        val back = textButton("← 候補").apply {
            setOnClickListener { showDetail() }
        }
        rootLayout.addView(back, wrapWrap())
        rootLayout.addView(titleText("残したもの"))
        val confirmSlot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var maxSizeBytes = keptItems.maxOfOrNull { it.sizeBytes } ?: 0L
        lateinit var adapter: RecycledViewAdapter<Candidate>
        fun refresh() {
            val fresh = CandidateLogic.keptItems(allCandidates, keptUris())
                .sortedWith(CandidateLogic.detailOrder)
            if (fresh.isEmpty()) {
                showKeptList()
                return
            }
            maxSizeBytes = fresh.maxOfOrNull { it.sizeBytes } ?: 0L
            adapter.submit(fresh)
            refreshConfirmBar(confirmSlot)
        }
        adapter = RecycledViewAdapter(keptItems) { c ->
            candidateCard(c, isKept = true, maxSizeBytes = maxSizeBytes) { refresh() }
        }
        rootLayout.addView(
            recycledList(adapter),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        rootLayout.addView(confirmSlot, matchWrap())
        setContentFull(rootLayout)
        refreshConfirmBar(confirmSlot)
    }

    private fun categoryRow(
        cat: CandidateCategory, items: List<Candidate>, maxCategoryBytes: Long,
    ): View {
        val total = items.sumOf { it.sizeBytes }
        // The display label (v0.14, audit L3): a fully verified
        // duplicate set no longer answers to 「重複の可能性」.
        val label = CandidateLogic.categoryLabel(cat, items)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(dp(4), dp(12), dp(4), dp(12))
            setBackgroundResource(selectableItemBackgroundRes)
            contentDescription = "$label　${items.size}件　${CandidateLogic.formatSize(total)}"
            setOnClickListener { showCategory(cat, items) }
        }
        // The category's fixed accent dot (v0.15): the same hue as
        // the kind chips inside this category, so the row and its
        // cards read as one family at a glance. The name beside it
        // always names the category in words — the dot is the fast
        // channel, never the only one.
        val dot = View(this).apply {
            id = ID_CATEGORY_DOT
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(resColor(CategoryColors.fillRes(cat)))
            }
        }
        row.addView(dot, LinearLayout.LayoutParams(dp(12), dp(12)).apply {
            marginEnd = dp(12)
        })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(styledText(label, R.style.TextAppearance_Youryou_TitleMedium))
        texts.addView(
            styledText(
                "${items.size}件　${CandidateLogic.formatSize(total)}",
                R.style.TextAppearance_Youryou_BodyMediumVariant,
            )
        )
        // Relative size bar (v0.8): this category against the biggest
        // one, so the eye compares before the numbers are read.
        val bar = ProportionBarView(this).apply {
            fraction = StorageLogic.shareOf(total, maxCategoryBytes)
        }
        texts.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(6)
        ).apply { setMargins(0, dp(6), 0, 0) })
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(styledText("›", R.style.TextAppearance_Youryou_TitleLarge).apply {
            setTextColor(colorOf(MaterialR.attr.colorOnSurfaceVariant))
        })
        return row
    }

    private fun showCategory(cat: CandidateCategory, items: List<Candidate>) {
        val rootLayout = listScreenRoot()
        val back = textButton("← 候補").apply {
            setOnClickListener { showDetail() }
        }
        rootLayout.addView(back, wrapWrap())
        rootLayout.addView(titleText(CandidateLogic.categoryLabel(cat, items)))
        val confirmSlot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var currentItems = items
        var maxSizeBytes = items.maxOfOrNull { it.sizeBytes } ?: 0L
        var selectedFolder: String? = null
        val folders = CandidateLogic.topFolders(items)
        fun visibleItems(): List<Candidate> = CandidateLogic.filterByFolder(currentItems, selectedFolder)
        val onClearSelection: () -> Unit
        if (cat == CandidateCategory.DUPLICATE) {
            lateinit var groupAdapter: RecycledViewAdapter<DuplicateLogic.DuplicateGroup>
            fun resubmit() {
                groupAdapter.submit(DuplicateLogic.groupedForDisplay(visibleItems(), detailSort))
            }
            fun refreshSelectionOnly() {
                groupAdapter.notifyDataSetChanged()
                refreshConfirmBar(confirmSlot) { refreshSelectionOnly() }
            }
            onClearSelection = { refreshSelectionOnly() }
            rootLayout.addView(sortRow { resubmit() })
            if (folders.isNotEmpty()) {
                rootLayout.addView(folderFilterRow(folders, { selectedFolder }) { chosen ->
                    selectedFolder = chosen
                    resubmit()
                })
            }
            fun refresh() {
                val kept = keptUris()
                val fresh = allCandidates.filter { it.category == cat && it.uriString !in kept }
                if (fresh.isEmpty()) {
                    showDetail()
                    return
                }
                currentItems = fresh
                if (selectedFolder != null && CandidateLogic.filterByFolder(fresh, selectedFolder).isEmpty()) {
                    selectedFolder = null
                }
                maxSizeBytes = fresh.maxOfOrNull { it.sizeBytes } ?: 0L
                resubmit()
                refreshConfirmBar(confirmSlot) { refreshSelectionOnly() }
            }
            groupAdapter = RecycledViewAdapter(
                DuplicateLogic.groupedForDisplay(visibleItems(), detailSort)
            ) { group ->
                duplicateGroupCard(group, maxSizeBytes, onChanged = { refresh() }, onSelectionChanged = { refreshSelectionOnly() })
            }
            rootLayout.addView(
                recycledList(groupAdapter),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
            )
        } else {
            lateinit var adapter: RecycledViewAdapter<Candidate>
            fun resubmit() {
                adapter.submit(CandidateLogic.sortedFor(detailSort, visibleItems()))
            }
            fun refreshSelectionOnly() {
                adapter.notifyDataSetChanged()
                refreshConfirmBar(confirmSlot) { refreshSelectionOnly() }
            }
            onClearSelection = { refreshSelectionOnly() }
            // Ordering (v0.12, gap U1): one quiet chip row — the order
            // changes, nothing else does. Sorting updates the adapter in
            // place without tearing down the RecyclerView.
            rootLayout.addView(sortRow { resubmit() })
            if (folders.isNotEmpty()) {
                rootLayout.addView(folderFilterRow(folders, { selectedFolder }) { chosen ->
                    selectedFolder = chosen
                    resubmit()
                })
            }
            // The cards live in a RecyclerView (v0.16): this list is
            // where the device-scale categories land — 62,702 old
            // downloads on the user's device — and building every card
            // at once is what killed the app (docs/FIX_v0.16.md). The
            // adapter's data holds every item; only the visible
            // window of cards ever exists. Only undecided items here:
            // keeping one moves it to the kept list at the end of
            // Detail (UX-05), it does not stay in place.
            // After a keep, re-derive only this category's list; after
            // a selection toggle, rebind visible rows in place without
            // re-filtering or re-sorting the whole category.
            fun refresh() {
                val kept = keptUris()
                val fresh = allCandidates.filter { it.category == cat && it.uriString !in kept }
                if (fresh.isEmpty()) {
                    showDetail()
                    return
                }
                currentItems = fresh
                if (selectedFolder != null && CandidateLogic.filterByFolder(fresh, selectedFolder).isEmpty()) {
                    selectedFolder = null
                }
                maxSizeBytes = fresh.maxOfOrNull { it.sizeBytes } ?: 0L
                resubmit()
                refreshConfirmBar(confirmSlot) { refreshSelectionOnly() }
            }
            adapter = RecycledViewAdapter(CandidateLogic.sortedFor(detailSort, visibleItems())) { c ->
                candidateCard(c, isKept = false, maxSizeBytes = maxSizeBytes, onChanged = { refresh() }, onSelectionChanged = { refreshSelectionOnly() })
            }
            rootLayout.addView(
                recycledList(adapter),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
            )
        }
        rootLayout.addView(confirmSlot, matchWrap())
        setContentFull(rootLayout)
        refreshConfirmBar(confirmSlot, onClearSelection)
    }

    /**
     * Visual container grouping a duplicate set's original and copies
     * together (Phase 1) so folder and date differences can be compared
     * at a glance. Verified groups offer a quiet toggle to select or
     * deselect all copies while keeping the original untouched.
     */
    private fun duplicateGroupCard(
        group: DuplicateLogic.DuplicateGroup,
        maxSizeBytes: Long,
        onChanged: () -> Unit,
        onSelectionChanged: () -> Unit = onChanged,
    ): View {
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(8))
        }
        val headerText = if (group.verified) {
            "重複グループ（確認済み・${group.members.size}件）"
        } else {
            "重複の可能性（${group.members.size}件）"
        }
        inner.addView(
            styledText(headerText, R.style.TextAppearance_Youryou_BodyMediumVariant)
                .apply { setPadding(dp(4), 0, dp(4), dp(6)) },
            matchWrap(),
        )
        if (group.verified && group.copies.isNotEmpty()) {
            val allCopiesSelected = group.copies.all { selected.containsKey(it.uriString) }
            val toggle = outlinedButton(
                if (allCopiesSelected) "コピー側の選択を外す" else "コピー側をまとめて選ぶ"
            ).apply {
                id = ID_DUP_GROUP_SELECT
                setOnClickListener {
                    if (allCopiesSelected) {
                        for (copy in group.copies) selected.remove(copy.uriString)
                    } else {
                        for (copy in group.copies) selected[copy.uriString] = copy
                    }
                    onSelectionChanged()
                }
            }
            inner.addView(
                toggle,
                wrapWrap().apply { setMargins(dp(4), 0, dp(4), dp(4)) },
            )
        }
        for (member in group.members) {
            inner.addView(
                candidateCard(
                    member, isKept = false, maxSizeBytes = maxSizeBytes,
                    onChanged = onChanged, onSelectionChanged = onSelectionChanged,
                )
            )
        }
        val card = MaterialCardView(this).apply {
            radius = dp(14).toFloat()
            strokeWidth = dp(1)
            strokeColor = colorOf(MaterialR.attr.colorOutlineVariant)
            setCardBackgroundColor(colorOf(MaterialR.attr.colorSurfaceContainerLow))
            cardElevation = 0f
            addView(inner)
        }
        card.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(8), 0, dp(8)) }
        return card
    }

    /** The category list's ordering control: three M3 choice chips,
     *  exactly one checked — the current [detailSort]. Tapping
     *  another re-orders the list in place. */
    private fun sortRow(onSortChanged: () -> Unit): View {
        val row = LinearLayout(this).apply {
            id = ID_SORT_ROW
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(8))
        }
        val chips = ArrayList<Pair<DetailSort, Chip>>(DetailSort.entries.size)
        for (sort in DetailSort.entries) {
            val chip = Chip(this).apply {
                text = sort.label
                isCheckable = true
                isChecked = detailSort == sort
                // The M3 filter-chip check mark (v0.14, audit L1):
                // the selected order must read at a glance, not only
                // from a faint fill difference.
                isCheckedIconVisible = true
                contentDescription = "並び替え：${sort.label}"
                setOnClickListener {
                    if (detailSort != sort) {
                        detailSort = sort
                        for ((s, c) in chips) c.isChecked = (s == sort)
                        onSortChanged()
                    } else {
                        isChecked = true
                    }
                }
            }
            chips += sort to chip
            row.addView(
                chip,
                wrapWrap().apply { if (sort.ordinal > 0) marginStart = dp(8) },
            )
        }
        // At a large font the three chips no longer fit the width.
        // Scrolling keeps every label whole instead of clipping it.
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ))
        }
    }

    /** Quiet horizontal folder-filter chip row (Phase 2), shown only
     *  when a category spans 2+ folders. */
    private fun folderFilterRow(
        folders: List<String>,
        currentSelection: () -> String?,
        onSelect: (String?) -> Unit,
    ): View {
        val row = LinearLayout(this).apply {
            id = ID_FOLDER_FILTER_ROW
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        val options: List<Pair<String?, String>> = listOf(null to "すべて") + folders.map { it to it }
        val chips = ArrayList<Pair<String?, Chip>>(options.size)
        for ((index, pair) in options.withIndex()) {
            val (folderVal, label) = pair
            val chip = Chip(this).apply {
                text = label
                isCheckable = true
                isChecked = currentSelection() == folderVal
                isCheckedIconVisible = true
                contentDescription = "フォルダ絞り込み：$label"
                setOnClickListener {
                    if (currentSelection() != folderVal) {
                        for ((f, c) in chips) c.isChecked = (f == folderVal)
                        onSelect(folderVal)
                    } else {
                        isChecked = true
                    }
                }
            }
            chips += folderVal to chip
            row.addView(
                chip,
                wrapWrap().apply { if (index > 0) marginStart = dp(8) },
            )
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    private fun showFreed() {
        syncNav(ID_NAV_FREED)
        // v0.18: the trash listing reports its failures like the
        // scan does. A listing that read nothing may not present
        // itself as an empty trash (「0件」 would be a lie about
        // the user's files), so the amount line itself says it
        // could not be read, and a Snackbar announces it — with
        // a retry, this being a pure read.
        val trashLoad = try {
            MediaStoreRepository(contentResolver).loadTrashedLoad()
        } catch (e: Exception) { null }
        val trashVerdict = trashLoad?.let {
            LoadOutcomeLogic.verdict(it.attemptedRanges, it.failedRanges.size)
        }
        val trashUnreadable = trashLoad == null || trashVerdict == LoadVerdict.FAILED
        val trashed = if (trashUnreadable) emptyList()
        else trashLoad.candidates.sortedWith(CandidateLogic.trashOrder)
        val trashedTotalBytes = prefsLong("trashedTotalBytes")
        val trashBytes = trashed.sumOf { it.sizeBytes }
        val rootLayout = listScreenRoot()
        // No title (nav duplicate): the two honest numbers are the heroes.
        // The cumulative number says exactly what it counts (UX-01):
        // what this app itself moved to the trash — accumulated on
        // every approved move, manual and omakase alike. It is NOT
        // space actually freed: items sit in the OS trash until the
        // user empties it there, and that second number says so.
        rootLayout.addView(bigNumber("このアプリでゴミ箱へ移した量", CandidateLogic.formatSize(trashedTotalBytes)))
        // The two amounts as bars against each other (v0.8): the
        // difference between "moved so far" and "still sitting in
        // the trash" reads visually, not just as two numbers.
        val amountScale = maxOf(trashedTotalBytes, trashBytes)
        rootLayout.addView(amountBar(trashedTotalBytes, amountScale))
        rootLayout.addView(
            if (trashUnreadable) {
                bigNumber("ゴミ箱の中", "読み取れませんでした")
            } else {
                bigNumber("ゴミ箱の中", "${CandidateLogic.formatSize(trashBytes)}（${trashed.size}件）")
            }
        )
        // The two bars wear different roles (v0.15): the cumulative
        // amount is the app's own record (secondary, the data color),
        // what still sits in the trash is the "can still come back"
        // amount — tertiary, the same family as the storage figure's
        // freeable slice. The labels above each bar always name the
        // amount in words; the hue is the second channel.
        rootLayout.addView(amountBar(trashBytes, amountScale, MaterialR.attr.colorTertiary))
        val nothingYet = !trashUnreadable && trashed.isEmpty() && trashedTotalBytes == 0L
        if (nothingYet) {
            rootLayout.addView(bodyText(getString(R.string.freed_empty_hint)))
        } else if (!trashUnreadable && trashed.isNotEmpty()) {
            rootLayout.addView(bodyText(getString(R.string.freed_auto_delete)))
        }
        val nowSec = System.currentTimeMillis() / 1000
        val urgentTrashed = trashed.filter {
            CandidateLogic.isTrashExpiringSoon(it.dateExpiresSec, nowSec)
        }
        if (urgentTrashed.size >= 2) {
            val restoreUrgent = outlinedButton("期限が近い${urgentTrashed.size}件をまとめて復元").apply {
                id = ID_RESTORE_URGENT_BUTTON
                setOnClickListener { launchUntrash(urgentTrashed) }
            }
            rootLayout.addView(
                restoreUrgent,
                wrapWrap().apply { setMargins(0, dp(4), 0, dp(4)) },
            )
        }
        // The trashed items themselves in a RecyclerView (v0.16),
        // like the other lists: a full trash is exactly the case
        // this screen exists for, and it must not cost a view per
        // item. The two numbers stay pinned above the list — they
        // are this screen's heroes.
        val adapter = RecycledViewAdapter(trashed) { c -> trashCard(c) }
        rootLayout.addView(
            recycledList(adapter),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        // No "trash is empty" line: the ゴミ箱の中 number already says
        // 0件 when empty (duplicate display).
        setContentFull(rootLayout)
        // The failure announcements come after the screen is up,
        // so the Snackbar has its stage (v0.18).
        if (trashUnreadable) {
            showErrorSnack(ErrorKind.TRASH_LIST_FAILED) { showFreed() }
        } else if (trashVerdict == LoadVerdict.PARTIAL) {
            showErrorSnack(ErrorKind.TRASH_LIST_PARTIAL)
        }
    }

    /**
     * One item in the trash, with the same face as the candidate
     * cards (v0.14, meaningful audit M6): the item in the trash is
     * the SAME item the user decided about as a candidate, and
     * restoring is re-deciding that decision — the moment
     * identification matters most. So the trash card carries the
     * candidate card's face too: the same thumbnail (same loader,
     * kind-icon fallback), the name biggest beside it, and the
     * kind with the size. The thumbnail here is for looking, not
     * a button: the one action on this card is ［復元］.
     */
    private fun trashCard(c: Candidate): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val thumb = ImageView(this).apply {
            id = ID_TRASH_THUMB
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "ゴミ箱の中：${c.name}"
            setImageResource(kindIconRes(c.category))
            setColorFilter(colorOf(MaterialR.attr.colorOnSurfaceVariant))
            tag = c.uriString
        }
        val thumbPx = dp(56)
        header.addView(thumb, LinearLayout.LayoutParams(thumbPx, thumbPx))
        thumbnailLoader.load(c.uriString, thumbPx) { bmp ->
            if (bmp != null && thumb.tag == c.uriString) {
                thumb.clearColorFilter()
                thumb.setImageBitmap(bmp)
            }
        }
        header.addView(
            nameText(c.name),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = dp(12) },
        )
        row.addView(header)
        row.addView(
            styledText(
                "${CandidateLogic.kindChipLabel(c)}　${CandidateLogic.formatSize(c.sizeBytes)}",
                R.style.TextAppearance_Youryou_BodyMediumVariant,
            ).apply { setPadding(0, dp(8), 0, 0) }
        )
        val nowSec = System.currentTimeMillis() / 1000
        val meta = CandidateLogic.formatMetaLine(c.relativePath, c.dateAddedSec, nowSec)
        if (meta.isNotEmpty()) {
            row.addView(
                styledText(meta, R.style.TextAppearance_Youryou_BodyMediumVariant).apply {
                    id = ID_CARD_META
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.MIDDLE
                    setPadding(0, dp(4), 0, 0)
                },
                matchWrap(),
            )
        }
        val expiryLabel = CandidateLogic.trashExpiryLabel(c.dateExpiresSec, nowSec)
        if (expiryLabel.isNotEmpty()) {
            row.addView(
                styledText(expiryLabel, R.style.TextAppearance_Youryou_BodyMediumVariant).apply {
                    id = ID_TRASH_EXPIRY
                    if (CandidateLogic.isTrashExpiringSoon(c.dateExpiresSec, nowSec)) {
                        setTextColor(colorOf(MaterialR.attr.colorError))
                    }
                    setPadding(0, dp(4), 0, 0)
                },
                matchWrap(),
            )
        }
        val restore = outlinedButton("復元").apply {
            setOnClickListener { launchUntrash(listOf(c)) }
        }
        row.addView(restore, wrapWrap())
        val card = MaterialCardView(this).apply {
            radius = dp(12).toFloat()
            strokeWidth = 0
            setCardBackgroundColor(colorOf(MaterialR.attr.colorSurfaceContainerLowest))
            cardElevation = dp(2).toFloat()
            addView(row)
        }
        card.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(6), 0, dp(6)) }
        return card
    }

    // ---- cards ------------------------------------------------------------

    /**
     * The fact chips — one visual language for one item's facts,
     * shared by the candidate card and the large preview (v0.14,
     * meaningful audit M4: the preview used to flatten the same
     * facts into one grey line, where the backup state — the core
     * of a stage-B decision — sank). Kind+size as a solid chip in
     * the kind's own fixed accent color (v0.15, see
     * [CategoryColors] — until v0.14 this chip wore primary, which
     * also diluted primary's "pressable" meaning; the kind chip is
     * never pressable), backup state as an outlined chip (check
     * mark when confirmed), and the status (stage / kept / the
     * original's role) as a second outlined chip. Shape + text
     * label carry the meaning, never color alone.
     *
     * The stage chip's fill (v0.15): stage A — the side omakase
     * may move — wears a quiet secondaryContainer fill, so the two
     * stages differ in fill as well as in words; stage B keeps the
     * plain outline, and the kept / original chips keep their
     * long-standing outline form untouched (the kept chip's
     * treatment is a standing user decision, not this change's
     * business). Neither stage reads as a warning: both fills are
     * container tones, and the words always say the stage outright.
     *
     * Two audit-driven absences: kinds with no backup concept and
     * nothing known about backup get NO backup chip (L2 — a frame
     * of non-information), and a verified duplicate's kind and
     * status speak the verified language (L3/L6, via
     * [CandidateLogic]).
     */
    fun factChipRow(c: Candidate, isKept: Boolean): LinearLayout {
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val kindLabel = CandidateLogic.kindChipLabel(c)
        val kindChip = Chip(this).apply {
            text = "$kindLabel　${CandidateLogic.formatSize(c.sizeBytes)}"
            contentDescription = "種類：$kindLabel、容量：${CandidateLogic.formatSize(c.sizeBytes)}"
            isClickable = false
            isFocusable = false
            chipBackgroundColor = ColorStateList.valueOf(
                resColor(CategoryColors.fillRes(c.category))
            )
            setTextColor(resColor(CategoryColors.onFillRes(c.category)))
        }
        chipRow.addView(kindChip, wrapWrap())
        if (CandidateLogic.showsBackupChip(c)) {
            val backupChip = Chip(this).apply {
                text = if (c.backup == BackupStatus.CONFIRMED) "✓ ${c.backup.label}" else c.backup.label
                contentDescription = "バックアップ：${c.backup.label}"
                isClickable = false
                isFocusable = false
                chipBackgroundColor = ColorStateList.valueOf(colorOf(MaterialR.attr.colorSurfaceContainerLowest))
                chipStrokeColor = ColorStateList.valueOf(colorOf(MaterialR.attr.colorOutline))
                chipStrokeWidth = dp(1).toFloat()
                setTextColor(colorOf(MaterialR.attr.colorOnSurfaceVariant))
            }
            chipRow.addView(backupChip, wrapWrap().apply { marginStart = dp(8) })
        }
        if (c.escapedVerified) {
            // The escape state (v0.17): a verified copy of this
            // item sits in the destination the user picked. It
            // rides in the same outlined-chip language as the
            // backup state it complements — the words carry it,
            // the check mark is the fast channel. Driven by the
            // app's own verified record (EscapeRecords), applied
            // at load; an item whose file changed since its
            // escape does not wear it.
            val ssdChip = Chip(this).apply {
                text = "✓ SSDにコピー済み"
                contentDescription = "SSDにコピー済み（確認済み）"
                isClickable = false
                isFocusable = false
                chipBackgroundColor = ColorStateList.valueOf(colorOf(MaterialR.attr.colorSurfaceContainerLowest))
                chipStrokeColor = ColorStateList.valueOf(colorOf(MaterialR.attr.colorOutline))
                chipStrokeWidth = dp(1).toFloat()
                setTextColor(colorOf(MaterialR.attr.colorOnSurfaceVariant))
            }
            chipRow.addView(ssdChip, wrapWrap().apply { marginStart = dp(8) })
        }
        val statusChip = Chip(this).apply {
            // A kept item is out of omakase and out of the undecided
            // lists; its chip says 「残した」, never 「おまかせ対象」
            // (UX-12, with UX-05). A verified duplicate's original
            // says 「原本」 instead of a stage (v0.12): it is the
            // side that stays, never a trash target. Its spoken name
            // is a role, not a stage (v0.14, audit L6).
            text = CandidateLogic.stageChipText(c, isKept)
            contentDescription = CandidateLogic.statusChipDescription(c, isKept)
            isClickable = false
            isFocusable = false
            if (!isKept && !c.isDupOriginal && c.tier == Tier.A) {
                // Stage A wears a quiet fill (v0.15, see the
                // factChipRow doc): the omakase side is told from
                // the one-by-one side by fill as well as by words.
                chipBackgroundColor = ColorStateList.valueOf(
                    colorOf(MaterialR.attr.colorSecondaryContainer)
                )
                chipStrokeWidth = 0f
                setTextColor(colorOf(MaterialR.attr.colorOnSecondaryContainer))
            } else {
                chipBackgroundColor = ColorStateList.valueOf(colorOf(MaterialR.attr.colorSurfaceContainerLowest))
                chipStrokeColor = ColorStateList.valueOf(colorOf(MaterialR.attr.colorOutline))
                chipStrokeWidth = dp(1).toFloat()
                setTextColor(colorOf(MaterialR.attr.colorOnSurfaceVariant))
            }
        }
        chipRow.addView(statusChip, wrapWrap().apply { marginStart = dp(8) })
        return chipRow
    }

    private fun candidateCard(
        c: Candidate,
        isKept: Boolean,
        maxSizeBytes: Long = 0L,
        onChanged: () -> Unit,
        onSelectionChanged: () -> Unit = onChanged,
    ): View {
        val isSelected = selected.containsKey(c.uriString)
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        // Header row (v0.11): a small preview on the left, the name —
        // still the biggest text (concept: size is not a score) — on
        // its right. The thumbnail reuses the v0.7 loader (standard
        // loadThumbnail, lazy + cached, kind-icon placeholder), so
        // images and videos show the actual item and other kinds
        // show their kind icon, never a blank. Tap regions on a card:
        // the thumbnail ONLY opens the large preview; the two
        // buttons below keep their existing jobs (keep / select for
        // the confirm sheet); the rest of the card does nothing.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val thumb = ImageView(this).apply {
            id = ID_CARD_THUMB
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "プレビューを開く：${c.name}"
            isClickable = true
            isFocusable = true
            setBackgroundResource(selectableItemBackgroundBorderlessRes)
            setImageResource(kindIconRes(c.category))
            setColorFilter(colorOf(MaterialR.attr.colorOnSurfaceVariant))
            tag = c.uriString
            setOnClickListener { showPreview(c, isKept, onChanged) }
        }
        val thumbPx = dp(56)
        header.addView(thumb, LinearLayout.LayoutParams(thumbPx, thumbPx))
        thumbnailLoader.load(c.uriString, thumbPx) { bmp ->
            if (bmp != null && thumb.tag == c.uriString) {
                thumb.clearColorFilter()
                thumb.setImageBitmap(bmp)
            }
        }
        header.addView(
            nameText(c.name),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = dp(12) },
        )
        inner.addView(header)
        // Design A chips row: the shared fact language (factChipRow),
        // spoken by the card and — since v0.14 — by the large
        // preview alike. The reason stays plain body text below: it
        // is a sentence the user must be able to read.
        val chipRow = factChipRow(c, isKept)
        chipRow.setPadding(0, dp(8), 0, 0)
        inner.addView(chipRow)
        val meta = CandidateLogic.formatMetaLine(
            c.relativePath, c.dateAddedSec, System.currentTimeMillis() / 1000,
        )
        if (meta.isNotEmpty()) {
            inner.addView(
                styledText(meta, R.style.TextAppearance_Youryou_BodyMediumVariant).apply {
                    id = ID_CARD_META
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.MIDDLE
                    setPadding(0, dp(6), 0, 0)
                },
                matchWrap(),
            )
        }
        // A thin relative-size bar (v0.8): this item against the
        // biggest in the same list — a visual cue only; the size
        // itself stays in the chip and is never a score.
        if (maxSizeBytes > 0) {
            val sizeBar = ProportionBarView(this).apply {
                fraction = StorageLogic.shareOf(c.sizeBytes, maxSizeBytes)
            }
            inner.addView(sizeBar, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4)
            ).apply { setMargins(0, dp(8), 0, 0) })
        }
        inner.addView(bodyText(c.reason))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        // Design A: ［残す］ is Outlined (teal label), ［ゴミ箱へ］ is Filled.
        // On a kept card the same spot offers ［もどす］, undoing the
        // keep decision (UX-05).
        val keep = outlinedButton(if (isKept) "もどす" else "残す").apply {
            setOnClickListener {
                if (isKept) unmarkKept(c.uriString) else markKept(c.uriString)
                selected.remove(c.uriString)
                onChanged()
            }
        }
        row.addView(keep)
        // A verified duplicate's original has NO trash pick (v0.12):
        // it left the deletable side when the hash proved the set.
        // It can still be marked kept like anything else — that only
        // moves it to the kept list — but no path from this card
        // selects it for the trash.
        if (!c.isDupOriginal) {
            // M3: selecting only marks the item; nothing moves until the
            // confirm bar and its sheet, so the label says 「選ぶ」.
            val pick = filledButton(if (isSelected) getString(R.string.pick_selected) else getString(R.string.pick_select))
            pick.setOnClickListener {
                if (selected.containsKey(c.uriString)) selected.remove(c.uriString)
                else selected[c.uriString] = c
                onSelectionChanged()
            }
            row.addView(pick, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) })
        }
        inner.addView(row)

        val card = MaterialCardView(this).apply {
            radius = dp(12).toFloat()
            // Design A: elevated card — white (surfaceContainerLowest) face
            // with a soft shadow, no outline. Selection is still marked with
            // a primary stroke PLUS the button label change, so state never
            // depends on color alone.
            strokeWidth = if (isSelected) dp(2) else 0
            if (isSelected) strokeColor = colorOf(MaterialR.attr.colorPrimary)
            setCardBackgroundColor(colorOf(MaterialR.attr.colorSurfaceContainerLowest))
            cardElevation = dp(if (isSelected) 4 else 2).toFloat()
            addView(inner)
        }
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(6), 0, dp(6)) }
        card.layoutParams = lp
        return card
    }

    // ---- omakase sheet ------------------------------------------------------

    /**
     * Omakase confirm sheet content (FLOW_v2, revised for UX-03;
     * v0.7 for the on-device feedback): the total (count and size),
     * a per-kind breakdown, and the one reassurance line. Behind the
     * 「中身を見る」 toggle the actual items wait — thumbnail, name
     * and size per row, scrollable through ALL targets — because the
     * OS dialog that follows shows only two thumbnails plus "他N件"
     * and cannot be customized: the real check happens here. The
     * toggle keeps checking optional, so the main 2-tap flow is
     * unchanged. No permanent-delete option anywhere (concept v3).
     */
    fun buildOmakaseContent(targets: List<Candidate>): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(24))
        }
        col.addView(sheetHandle())
        val total = targets.sumOf { it.sizeBytes }
        col.addView(
            styledText(
                "${targets.size}件　${CandidateLogic.formatSize(total)}",
                R.style.TextAppearance_Youryou_HeadlineSmall,
            ).apply { setPadding(0, dp(4), 0, dp(8)) }
        )
        // Per-kind breakdown (UX-03(b) + Phase 2): kind, count and subtotal.
        for (b in CandidateLogic.breakdownByCategory(targets)) {
            col.addView(bodyText("・${b.label}　${b.count}件（${CandidateLogic.formatSize(b.totalBytes)}）"))
        }
        // The reassurance names the deadline, like the manual sheet
        // (UX-07): 30 days in the OS trash, restorable until then.
        col.addView(bodyText("ゴミ箱へ移すだけです。30日は戻せます"))
        // The items themselves, behind a toggle (UX-03(a)): a lazily
        // loaded thumbnail list (v0.7) holding EVERY target as data,
        // scrollable end to end — never a sampled few.
        val namesBox = LinearLayout(this).apply {
            id = ID_OMAKASE_NAMES
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val rows = CandidateLogic.omakaseRows(targets)
        val list = RecyclerView(this).apply {
            id = ID_OMAKASE_LIST
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = OmakaseAdapter(this@MainActivity, rows, thumbnailLoader)
            isNestedScrollingEnabled = true
        }
        namesBox.addView(
            list,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(OmakaseAdapter.listHeightDp(rows.size)),
            ),
        )
        val toggle = textButton("中身を見る")
        toggle.setOnClickListener {
            val opening = namesBox.visibility != View.VISIBLE
            namesBox.visibility = if (opening) View.VISIBLE else View.GONE
            toggle.text = if (opening) "中身を閉じる" else "中身を見る"
        }
        col.addView(toggle, wrapWrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
        col.addView(namesBox, matchWrap())
        // One short line so the OS dialog never feels sudden (v0.7):
        // after [空ける], Android's own confirmation screen appears.
        col.addView(bodyText("このあと Android の確認画面が出ます"))
        val go = filledButton("空ける")
        go.setOnClickListener {
            omakaseDialog?.dismiss()
            launchOmakase(targets)
        }
        col.addView(go, matchWrap())
        val cancel = textButton("やめておく").apply {
            setOnClickListener { omakaseDialog?.dismiss() }
        }
        col.addView(cancel, wrapWrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
        return ScrollView(this).apply { addView(col) }
    }

    private fun showOmakaseSheet() {
        val targets = CandidateLogic.omakaseTargets(allCandidates, keptUris())
        if (targets.isEmpty()) return
        val dialog = BottomSheetDialog(this)
        omakaseDialog = dialog
        dialog.setContentView(buildOmakaseContent(targets))
        dialog.setOnDismissListener { if (omakaseDialog === dialog) omakaseDialog = null }
        dialog.show()
    }

    // ---- manual confirm sheet ------------------------------------------------------

    fun buildConfirmContent(items: List<Candidate>): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(24))
        }
        col.addView(sheetHandle())
        val totalSize = CandidateLogic.formatSize(items.sumOf { it.sizeBytes })
        val breakdown = if (items.size > 1) CandidateLogic.formatBreakdownLine(items) else ""
        val summaryText = if (breakdown.isNotEmpty()) {
            "選択中：${items.size}件（$totalSize）\n$breakdown"
        } else {
            "選択中：${items.size}件（$totalSize）"
        }
        col.addView(
            styledText(summaryText, R.style.TextAppearance_Youryou_BodyMediumVariant).apply {
                id = ID_CONFIRM_SUMMARY
                setPadding(0, dp(4), 0, dp(8))
            },
            matchWrap(),
        )
        // No 「ゴミ箱へ入れるもの」 heading: it only restated the
        // ［ゴミ箱へ入れる］ action below (the omakase sheet has no
        // heading either — its total is the headline). Duplicate
        // display, removed in MINIMAL_AUDIT_v2 (noise #2).
        val safe = CandidateLogic.safe(items)
        val risky = CandidateLogic.risky(items)
        for (c in safe) col.addView(bodyText("・${c.name}　${CandidateLogic.formatSize(c.sizeBytes)}"))

        var warningCheck: MaterialCheckBox? = null
        var excludeRisky = false
        lateinit var refreshActions: () -> Unit

        if (risky.isNotEmpty()) {
            val frame = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    // The warning is a FRAME, not a filled area
                    // (v0.14, meaningful audit M2): the filled
                    // errorContainer was the largest warning-colored
                    // surface in the app, placed at the most careful
                    // moment in it, so the color reached the user's
                    // feelings before the facts did — against the
                    // concept's 「怖がらせない」. The error role now
                    // survives only as the border and the heading;
                    // the facts inside are plain onSurface text. The
                    // safety floor is untouched: the frame, the item
                    // list, the mandatory check and the exclude path
                    // all stay. The rule is recorded in the art
                    // direction (design/DESIGN_A_M3.md): in this app
                    // the error roles are lines and headings, never
                    // areas.
                    setColor(android.graphics.Color.TRANSPARENT)
                    setStroke(dp(1), colorOf(MaterialR.attr.colorError))
                }
            }
            frame.addView(
                styledText("バックアップなし／不明", R.style.TextAppearance_Youryou_TitleMedium)
                    .apply { setTextColor(colorOf(MaterialR.attr.colorError)) }
            )
            for (c in risky) {
                // No per-item backup suffix: the frame heading already
                // says なし／不明, and the card showed the 3-value state.
                frame.addView(
                    styledText(
                        "・${c.name}　${CandidateLogic.formatSize(c.sizeBytes)}",
                        R.style.TextAppearance_Youryou_BodyMedium,
                    )
                )
            }
            warningCheck = MaterialCheckBox(this).apply {
                // H2: the backup state is not readable from other apps, so
                // it is never claimed as 「ない」 here — only "not confirmed".
                text = "バックアップは確認できませんでした。ゴミ箱の30日を過ぎると戻せません"
                buttonTintList = ColorStateList.valueOf(colorOf(MaterialR.attr.colorError))
                setOnCheckedChangeListener { _, _ -> refreshActions() }
            }
            frame.addView(warningCheck)
            val excludeBtn = outlinedButton("この分だけ外して進む").apply {
                setTextColor(colorOf(MaterialR.attr.colorError))
                strokeColor = ColorStateList.valueOf(colorOf(MaterialR.attr.colorError))
                setOnClickListener {
                    risky.forEach { selected.remove(it.uriString) }
                    excludeRisky = true
                    isEnabled = false
                    refreshActions()
                }
            }
            frame.addView(excludeBtn, wrapWrap())
            col.addView(frame, matchWrap())
        }
        col.addView(bodyText("30日は復元できます。"))

        val trashBtn = filledButton("ゴミ箱へ入れる")
        // M4: a disabled button cannot be tapped, so the reason sits
        // right above it, shown only while it is disabled.
        val gateHint = bodyText(getString(R.string.trash_disabled_hint))

        // The single action on this sheet is moving to the trash. There
        // is deliberately no permanent-delete action: concept v3 removed
        // that path from the app entirely (emptying the trash for real
        // is done by the user in the OS).
        // Disabled state must itself communicate "not yet": the action
        // stays visibly disabled until the warning is checked or the
        // risky part is excluded (CandidateLogic.canProceed).
        refreshActions = {
            trashBtn.isEnabled =
                CandidateLogic.canProceed(items, warningCheck?.isChecked ?: true, excludeRisky)
            gateHint.visibility = if (trashBtn.isEnabled) View.GONE else View.VISIBLE
        }
        refreshActions()
        trashBtn.setOnClickListener {
            // The button is disabled until the gate opens, so this check
            // only guards the rule itself; no message is needed (M4).
            val checked = warningCheck?.isChecked ?: true
            if (!CandidateLogic.canProceed(items, checked, excludeRisky)) {
                return@setOnClickListener
            }
            val targets = if (excludeRisky) safe else items
            confirmDialog?.dismiss()
            launchTrash(targets)
        }
        col.addView(gateHint, matchWrap())
        col.addView(trashBtn, matchWrap())
        // The other decision on this sheet (v0.17): escape the
        // picked items to the SSD instead of trashing them. It
        // lives here — the manual decision place — because it IS
        // the alternative the user asked for ("ゴミ箱に入れる
        // 代わりに"). Omakase's sheet does not offer it: escaping
        // is a per-decision act, never a bulk-safe shortcut. The
        // escape sheet takes it from here; this sheet's own
        // warning state does not follow (escaping risks nothing
        // the warning guards).
        val escapeBtn = outlinedButton(getString(R.string.escape_action)).apply {
            id = ID_ESCAPE_BUTTON
            setOnClickListener {
                confirmDialog?.dismiss()
                startEscapeFlow(items) { showDetail() }
            }
        }
        col.addView(escapeBtn, matchWrap())
        col.addView(
            styledText(
                "コピーだけなら、元は残ります",
                R.style.TextAppearance_Youryou_BodyMediumVariant,
            ).apply { setPadding(0, dp(2), 0, 0) },
            matchWrap(),
        )
        refreshActions()
        return ScrollView(this).apply { addView(col) }
    }

    private fun showConfirmSheet() {
        presentConfirmSheet(selected.values.toList())
    }

    /** The confirm sheet for ONE item, reached from the large
     *  preview (v0.11): the same sheet, the same content builder —
     *  the preview never launches a trash move itself. */
    private fun showConfirmSheetFor(c: Candidate) {
        presentConfirmSheet(listOf(c))
    }

    private fun presentConfirmSheet(items: List<Candidate>) {
        val dialog = BottomSheetDialog(this)
        confirmDialog = dialog
        dialog.setContentView(buildConfirmContent(items))
        dialog.setOnDismissListener { if (confirmDialog === dialog) confirmDialog = null }
        dialog.show()
    }

    // ---- large preview (v0.11) --------------------------------------------

    /**
     * One item, large (v0.11, user instruction 2026-12-06): a modal
     * bottom sheet with the item itself big — the real image for a
     * photo, a big thumbnail for a video (no in-app playback; the
     * length rides along in the meta line) — plus the same facts the
     * card already shows (kind, size, backup, reason). Nothing new
     * is claimed and no text element is added beyond those facts.
     * From here the two decisions lead onward: ［残す］/［もどす］
     * toggles the keep decision and closes; ［ゴミ箱へ］ closes the
     * preview and opens the manual confirm sheet for this one item —
     * it NEVER launches a trash move directly (the confirm-flow
     * rule: every trash path passes a confirm sheet).
     */
    fun buildPreviewContent(c: Candidate, isKept: Boolean, onChanged: () -> Unit): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(24))
        }
        col.addView(sheetHandle())
        val big = ImageView(this).apply {
            id = ID_PREVIEW_IMAGE
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "プレビュー：${c.name}"
            setImageResource(kindIconRes(c.category))
            setColorFilter(colorOf(MaterialR.attr.colorOnSurfaceVariant))
            tag = c.uriString
        }
        col.addView(big, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(320)
        ))
        thumbnailLoader.load(c.uriString, dp(640)) { bmp ->
            if (bmp != null && big.tag == c.uriString) {
                big.clearColorFilter()
                big.setImageBitmap(bmp)
            }
        }
        col.addView(
            nameText(c.name).apply { setPadding(0, dp(16), 0, 0) },
            matchWrap(),
        )
        // The facts in the card's own chip language (v0.14, audit
        // M4): the preview is where the user LOOKS and decides, so
        // its facts carry the same structure as the card's — kind
        // and size filled, backup outlined, status outlined —
        // instead of one flat grey line where the backup state sank
        // to a row element. The video's length, the one fact the
        // card does not carry, rides as its own small line.
        val previewChips = factChipRow(c, isKept)
        previewChips.setPadding(0, dp(8), 0, 0)
        col.addView(previewChips, matchWrap())
        val meta = CandidateLogic.formatMetaLine(
            c.relativePath, c.dateAddedSec, System.currentTimeMillis() / 1000,
        )
        if (meta.isNotEmpty()) {
            col.addView(
                styledText(meta, R.style.TextAppearance_Youryou_BodyMediumVariant).apply {
                    id = ID_CARD_META
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.MIDDLE
                    setPadding(0, dp(8), 0, 0)
                },
                matchWrap(),
            )
        }
        val duration = CandidateLogic.formatDuration(c.durationMs)
        if (duration.isNotEmpty()) {
            col.addView(
                styledText("長さ $duration", R.style.TextAppearance_Youryou_BodyMediumVariant)
                    .apply { setPadding(0, dp(8), 0, 0) },
                matchWrap(),
            )
        }
        col.addView(bodyText(c.reason))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        val keep = outlinedButton(if (isKept) "もどす" else "残す").apply {
            setOnClickListener {
                if (isKept) unmarkKept(c.uriString) else markKept(c.uriString)
                selected.remove(c.uriString)
                previewDialog?.dismiss()
                onChanged()
            }
        }
        row.addView(keep)
        // The escape entry (v0.17): one item, copied to the SSD
        // the user picked, verified there — the original stays.
        // It is offered for originals too: escaping is a copy, not
        // a removal, so the "originals are never targets" rule
        // (which is about the trash) does not apply to it.
        val escape = outlinedButton(getString(R.string.escape_action)).apply {
            id = ID_ESCAPE_BUTTON
            setOnClickListener {
                previewDialog?.dismiss()
                startEscapeFlow(listOf(c), onChanged)
            }
        }
        row.addView(escape, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(8) })
        // An original has no trash action here either (v0.12): the
        // preview is for looking and for the keep decision; the
        // trash path exists only for the copies.
        if (!c.isDupOriginal) {
            // M3: this opens the confirm sheet; it does not trash by itself.
            val trash = filledButton(getString(R.string.trash_candidate))
            trash.setOnClickListener {
                previewDialog?.dismiss()
                showConfirmSheetFor(c)
            }
            row.addView(trash, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) })
        }
        col.addView(row)
        return ScrollView(this).apply { addView(col) }
    }

    private fun showPreview(c: Candidate, isKept: Boolean, onChanged: () -> Unit) {
        val dialog = BottomSheetDialog(this)
        previewDialog = dialog
        dialog.setContentView(buildPreviewContent(c, isKept, onChanged))
        dialog.setOnDismissListener { if (previewDialog === dialog) previewDialog = null }
        dialog.show()
    }

    /** Drag handle (M3 modal bottom sheet affordance), shared by sheets. */
    private fun sheetHandle(): View {
        val handle = View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(2).toFloat()
                setColor(colorOf(MaterialR.attr.colorOutline))
            }
        }
        handle.layoutParams = LinearLayout.LayoutParams(dp(32), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setMargins(0, dp(4), 0, dp(16))
        }
        return handle
    }

    // ---- MediaStore actions -------------------------------------------------
    // Trash and untrash only. There is intentionally no delete action:
    // MediaStore.createDeleteRequest is never called in this app.
    // Confirm-flow invariant (user instruction 2026-12-06, audited in
    // docs/FIX_v0.11.md): the two trash-in launchers below are each
    // called from exactly ONE place — a confirm sheet's action
    // (launchTrash from buildConfirmContent, launchOmakase from
    // buildOmakaseContent) — so no screen can reach a trash request
    // without its confirm sheet. TrashFlowStructureTest pins this
    // structure; do not add another caller.

    private fun urisOf(items: List<Candidate>): List<Uri> = items.map { Uri.parse(it.uriString) }

    private fun launchTrash(items: List<Candidate>) {
        if (items.isEmpty()) return
        // v0.18: guarded. Building or launching the OS request
        // can throw (an item vanished, the provider refused) —
        // before, that exception was a crash with the byte
        // counter already armed, so a later unrelated approval
        // could have counted bytes never moved. Now a failed
        // launch disarms the counter, moves nothing, counts
        // nothing, and says so; the picks stay picked, so the
        // user can simply decide again.
        pendingTrashBytes = items.sumOf { it.sizeBytes }
        try {
            val pending = MediaStore.createTrashRequest(contentResolver, urisOf(items), true)
            startIntentSenderForResult(pending.intentSender, REQ_TRASH, null, 0, 0, 0)
        } catch (e: Exception) {
            pendingTrashBytes = 0L
            showErrorSnack(ErrorKind.TRASH_FAILED)
        }
    }

    private fun launchOmakase(items: List<Candidate>) {
        if (items.isEmpty()) return
        // Individually identified URIs only — the omakase set is a list
        // of specific safe items, never a pattern sweep (concept v3).
        // Guarded like launchTrash (v0.18): a failed launch moves
        // nothing, counts nothing, and says so.
        pendingTrashBytes = items.sumOf { it.sizeBytes }
        try {
            val pending = MediaStore.createTrashRequest(contentResolver, urisOf(items), true)
            startIntentSenderForResult(pending.intentSender, REQ_OMAKASE, null, 0, 0, 0)
        } catch (e: Exception) {
            pendingTrashBytes = 0L
            showErrorSnack(ErrorKind.TRASH_FAILED)
        }
    }

    private fun launchUntrash(items: List<Candidate>) {
        if (items.isEmpty()) return
        // Guarded like the trash launchers (v0.18): a failed
        // launch restores nothing and says so — the items stay
        // in the trash, which the notice says too.
        try {
            val pending = MediaStore.createTrashRequest(contentResolver, urisOf(items), false)
            startIntentSenderForResult(pending.intentSender, REQ_UNTRASH, null, 0, 0, 0)
        } catch (e: Exception) {
            showErrorSnack(ErrorKind.UNTRASH_FAILED)
        }
    }

    // ---- view helpers ---------------------------------------------------------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun colorOf(attr: Int): Int = MaterialColors.getColor(this, attr, 0)

    /** A plain color RESOURCE (not a theme role): the fixed accent
     *  colors of v0.15 live outside the theme on purpose, so the
     *  Dynamic Color overlay cannot repaint them (see
     *  [CategoryColors]). */
    private fun resColor(resId: Int): Int =
        androidx.core.content.ContextCompat.getColor(this, resId)

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { setMargins(0, dp(4), 0, dp(4)) }

    private fun wrapWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun column(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        // The navigation bar is a sibling below this page, so the
        // page only needs a little air at the bottom — not a gap
        // tall enough to clear an overlaid bar.
        setPadding(dp(16), dp(16), dp(16), dp(24))
    }

    private fun setContent(col: LinearLayout) {
        front = Front.OTHER
        contentBox.removeAllViews()
        val scroll = ScrollView(this).apply { addView(col) }
        contentBox.addView(
            scroll,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    /** Content that fills the area WITHOUT the ScrollView wrap
     *  (v0.16): the list screens scroll inside their RecyclerView —
     *  wrapping one in a ScrollView would force every row to be
     *  laid out and defeat the recycling entirely. */
    private fun setContentFull(view: View) {
        front = Front.OTHER
        contentBox.removeAllViews()
        contentBox.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    /** The list screens' scaffold (v0.16): a vertical root with
     *  the same side padding and Navigation Bar clearance as
     *  [column]. The caller adds its header views, then the
     *  RecyclerView (weight 1), then — on the picking screens — a
     *  confirm slot at the bottom. */
    private fun listScreenRoot(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(24))
    }

    private fun <T> recycledList(adapter: RecycledViewAdapter<T>): RecyclerView =
        RecyclerView(this).apply {
            id = ID_CATEGORY_LIST
            layoutManager = LinearLayoutManager(this@MainActivity)
            this.adapter = adapter
        }

    /** The confirm slot at the bottom of a list screen (v0.16):
     *  the same 「選んだ ○件を確認へ」 action. Detail uses it too
     *  (M3), so the bar stays reachable at any scroll depth instead
     *  of living at the end of a possibly enormous scroll. */
    private fun refreshConfirmBar(slot: LinearLayout, onCleared: (() -> Unit)? = null) {
        slot.removeAllViews()
        if (selected.isEmpty()) return
        val totalBytes = selected.values.sumOf { it.sizeBytes }
        val bar = filledButton(
            "選んだ ${selected.size}件を確認へ（${CandidateLogic.formatSize(totalBytes)}）"
        ).apply {
            id = ID_CONFIRM_BUTTON
            setOnClickListener { showConfirmSheet() }
        }
        slot.addView(bar, matchWrap())
        val clear = textButton("選択を外す").apply {
            id = ID_CLEAR_SELECTION_BUTTON
            setOnClickListener {
                selected.clear()
                refreshConfirmBar(slot, onCleared)
                onCleared?.invoke()
            }
        }
        slot.addView(clear, wrapWrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(colorOf(MaterialR.attr.colorOutlineVariant))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
    }

    // Buttons by emphasis (M3 component-selection): filled = primary action,
    // outlined = medium, text = low. All keep a 48dp minimum touch target.
    // Ink is the button's own on-color. Do not apply a heading text
    // appearance here: TitleMedium pins colorOnSurface, which fails
    // contrast on a primary fill (about 2.7:1 light, 1.3:1 dark).
    private fun filledButton(label: String, hero: Boolean = false): MaterialButton =
        MaterialButton(this, null, MaterialR.attr.materialButtonStyle).apply {
            text = label
            minimumHeight = dp(if (hero) 64 else 48)
            isSingleLine = false
            maxLines = 3
            ellipsize = null
            setTextAppearance(R.style.TextAppearance_Youryou_ButtonFilled)
            setTextColor(buttonInk(colorOf(MaterialR.attr.colorOnPrimary)))
        }

    private fun outlinedButton(label: String): MaterialButton =
        MaterialButton(this, null, MaterialR.attr.materialButtonOutlinedStyle).apply {
            text = label
            minimumHeight = dp(48)
            isSingleLine = false
            maxLines = 3
            ellipsize = null
            setTextAppearance(R.style.TextAppearance_Youryou_ButtonQuiet)
            setTextColor(buttonInk(colorOf(MaterialR.attr.colorPrimary)))
        }

    private fun textButton(label: String): MaterialButton =
        // Material 1.12 has no materialButtonTextStyle defStyleAttr; a text
        // button is the filled button with a transparent container, primary
        // label and a primary ripple (Widget.Material3.Button.TextButton).
        MaterialButton(this, null, MaterialR.attr.materialButtonStyle).apply {
            text = label
            minimumHeight = dp(48)
            isSingleLine = false
            maxLines = 3
            ellipsize = null
            backgroundTintList = ColorStateList.valueOf(android.graphics.Color.TRANSPARENT)
            setTextAppearance(R.style.TextAppearance_Youryou_ButtonQuiet)
            setTextColor(buttonInk(colorOf(MaterialR.attr.colorPrimary)))
            rippleColor = ColorStateList.valueOf(colorOf(MaterialR.attr.colorPrimary))
            strokeWidth = 0
            elevation = 0f
        }

    /** Enabled ink is the role that belongs on this button. Disabled
     *  ink steps back so a button that cannot be pressed still looks
     *  like it cannot (WCAG does not require 4.5:1 on disabled text). */
    private fun buttonInk(enabledColor: Int): ColorStateList {
        val base = colorOf(MaterialR.attr.colorOnSurface)
        val disabled = android.graphics.Color.argb(
            0x61,
            android.graphics.Color.red(base),
            android.graphics.Color.green(base),
            android.graphics.Color.blue(base),
        )
        return ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(disabled, enabledColor),
        )
    }

    private fun styledText(s: String, appearance: Int): TextView = TextView(this).apply {
        text = s
        setTextAppearance(appearance)
    }

    private fun titleText(s: String): TextView =
        styledText(s, R.style.TextAppearance_Youryou_HeadlineSmall).apply {
            setPadding(0, dp(4), 0, dp(8))
        }

    private fun nameText(s: String): TextView =
        styledText(s, R.style.TextAppearance_Youryou_TitleLarge)

    private fun bodyText(s: String): TextView =
        styledText(s, R.style.TextAppearance_Youryou_BodyLarge).apply {
            setPadding(0, dp(3), 0, dp(3))
        }

    /** A Freed-screen amount as a proportion bar (v0.8), scaled
     *  against the larger of the screen's two amounts. The fill
     *  role defaults to secondary (data ink); the trash-resident
     *  amount passes tertiary (v0.15). */
    private fun amountBar(
        bytes: Long, scaleBytes: Long, fillAttr: Int = MaterialR.attr.colorSecondary,
    ): ProportionBarView =
        ProportionBarView(this).apply {
            this.fillAttr = fillAttr
            fraction = StorageLogic.shareOf(bytes, scaleBytes)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(10)
            ).apply { setMargins(dp(4), 0, dp(4), dp(8)) }
        }

    private fun bigNumber(label: String, value: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        box.addView(styledText(label, R.style.TextAppearance_Youryou_LabelLarge))
        box.addView(styledText(value, R.style.TextAppearance_Youryou_HeadlineMedium))
        return box
    }

    private fun scopeNote(): TextView = bodyText(scopeText())
}
