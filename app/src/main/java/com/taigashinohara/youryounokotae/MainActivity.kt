package com.taigashinohara.youryounokotae

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.Manifest
import android.app.DownloadManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.TextAppearanceSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.R as MaterialR
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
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
 * v0.22 (the user's choice of 「荷ほどき」, 2026-12-23; fix record
 * docs/FIX_v0.22.md, policy design/DESIGN_A_M3.md): one look for
 * every screen. Yellow is what can be freed, green is what can be
 * pressed; a filled tile can be left to omakase, an outlined one is
 * looked at one by one. This replaces the wallpaper colors, the
 * per-category hues, the chips and the raised cards described above.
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
        const val ID_CATEGORY_TILE = 1019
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
        const val ID_CHECK_SECTION = 1040
        const val ID_ALL_APPS_ROW = 1041
        const val ID_INTRO_NEXT = 1042
        const val ID_PERMISSION_GRANT = 1043
        const val ID_INTRO_LATER = 1044
        const val ID_CARD_PICK = 1045
        const val ID_INTRO_SKIP = 1046
        const val ID_INTRO_BACK = 1047
        const val ID_INTRO_TRY = 1048
        const val ID_INTRO_TRY_LATER = 1049
        const val ID_INTRO_PRAISE = 1050
        const val ID_INTRO_CHOICE_FEAR = 1051
        const val ID_INTRO_CHOICE_EFFORT = 1052
        const val ID_INTRO_CHOICE_UNSURE = 1053
        const val ID_OPEN_FILES_BUTTON = 1054
        const val ID_LAST_MOVE = 1055
        const val ID_UNDO_MOVE = 1056
        const val ID_SEE_TRASH = 1057
        const val ID_RESTORE_ALL_BUTTON = 1058
        const val ID_OPEN_STORAGE_SETTINGS = 1059
        const val ID_OPEN_ITEM = 1060
        const val ID_PICK_MEDIA = 1061
        /** The most items one restore asks for: the whole list of URIs
         *  travels to the OS in one call, and that has a size limit. */
        const val RESTORE_MAX = 2000
        private const val REQ_PERMISSIONS = 2001
        /** Set once the media permission has been requested; with the
         *  OS's rationale flag it tells 「永久拒否」 from 「まだ一度も」 (F1). */
        private const val PREF_MEDIA_ASKED = "mediaPermissionAsked"
        /** The calm first-run explanation has been finished (allowed
         *  or postponed). Until then the app does not ask for the
         *  photo permission. */
        private const val PREF_INTRO_DONE = "introDone"
        /** The trouble picked in the introduction ([Worry] name). It
         *  stays on the device and only sets the first list order. */
        private const val PREF_INTRO_WORRY = "introWorry"
        private const val STATE_INTRO = "intro"
        private const val REQ_TRASH = 2002
        private const val REQ_UNTRASH = 2004
        private const val REQ_OMAKASE = 2005
        private const val REQ_ESCAPE_TREE = 2006
    }

    private lateinit var contentBox: FrameLayout
    private lateinit var navBar: NavigationBarView
    private lateinit var topBox: FrameLayout
    private lateinit var toolbar: MaterialToolbar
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
    /** The first-run pages, while they are up. */
    private var onboarding: OnboardingView? = null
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
    private var renderedScope: String? = null
    /** The person is changing which photos the app may see. */
    private var repickingMedia = false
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
    /** The items of that same move, and of the last approved one. The
     *  last move can be taken back in one step, as it was made in one. */
    private var pendingMove: List<Candidate> = emptyList()
    private var lastMove: List<Candidate> = emptyList()
    private var pendingRestore: List<Candidate> = emptyList()
    /** The trash may have been emptied while the settings were open. */
    private var trashMayHaveChanged = false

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

    // ---- lifecycle -------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, backToParent)

        // A column, not a stack: the bar, the page, and the tabs each
        // take their own height. A fixed 64dp bar clipped a large
        // title, and a page drawn underneath the tabs hid the last
        // button when text grew (font scale 1.3 and up).
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(colorOf(MaterialR.attr.colorSurface))
        }

        // The bar and the status-bar strip above it are one surface, so
        // the tinted front screens run up to the top edge.
        toolbar = MaterialToolbar(this).apply {
            minimumHeight = dp(56)
            background = null
            setContentInsetsRelative(dp(20), dp(20))
            contentInsetStartWithNavigation = dp(56)
        }
        topBox = FrameLayout(this).apply { addView(toolbar) }
        root.addView(
            topBox,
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
            background = LayerDrawable(
                arrayOf(
                    ColorDrawable(colorOf(MaterialR.attr.colorOutlineVariant)),
                    ColorDrawable(colorOf(MaterialR.attr.colorSurface)),
                )
            ).apply { setLayerInsetTop(1, dp(1)) }
            elevation = 0f
            val ink = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(
                    colorOf(MaterialR.attr.colorPrimary),
                    colorOf(MaterialR.attr.colorOnSurfaceVariant),
                ),
            )
            itemIconTintList = ink
            itemTextColor = ink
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
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            topBox.setPadding(0, bars.top, 0, 0)
            navBar.setPadding(0, 0, 0, bars.bottom)
            insets
        }
        setContentView(root)

        // v0.10: opening the app does not scan. With permission, Now
        // is the front (character + line + the big scan button).
        // Without it, a short explanation comes first (v0.21) — the
        // permission is asked only after the person has read why,
        // and they can postpone.
        detailSort = OnboardingLogic.firstSort(Worry.from(prefsString(PREF_INTRO_WORRY)))
        val halfway = savedInstanceState?.getBundle(STATE_INTRO)
        when {
            // Rotated or restored partway: carry on from the same page,
            // even when the permission has just been given.
            halfway != null -> showIntro(OnboardingState.from(halfway))
            hasMediaPermission() -> showNow()
            prefsBoolean(PREF_INTRO_DONE) -> showNeedsPermission()
            else -> showIntro()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (front == Front.INTRO) {
            onboarding?.let { outState.putBundle(STATE_INTRO, it.state.toBundle()) }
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
                pendingMove = emptyList()
                pendingRestore = emptyList()
                showSnack("やめておいたよ")
            }
            return
        }
        when (requestCode) {
            REQ_OMAKASE -> {
                addTrashedByApp(pendingTrashBytes)
                pendingTrashBytes = 0L
                keepLastMove()
                selected.clear()
                reloadCandidates()
                // The result stays on Now (lastMoveCard) instead of
                // passing by in a Snackbar.
                showNow()
            }
            REQ_TRASH -> {
                addTrashedByApp(pendingTrashBytes)
                pendingTrashBytes = 0L
                keepLastMove()
                selected.clear()
                reloadCandidates()
                if (CandidateLogic.undecided(allCandidates, keptUris()).isEmpty()) {
                    // The last one was decided: end where omakase ends,
                    // with the character and the result on Now.
                    showNow()
                } else {
                    showDetail()
                    showSnack("ゴミ箱へ入れました", long = true, undo = lastMove.isNotEmpty())
                }
            }
            REQ_UNTRASH -> {
                val restored = pendingRestore.map { it.uriString }.toSet()
                pendingRestore = emptyList()
                lastMove = lastMove.filter { it.uriString !in restored }
                reloadCandidates()
                // Back where the restore was asked for.
                when (navBar.selectedItemId) {
                    ID_NAV_NOW -> showNow()
                    ID_NAV_DETAIL -> showDetail()
                    else -> showFreed()
                }
                showSnack("復元しました")
            }
        }
    }

    private fun keepLastMove() {
        lastMove = pendingMove
        pendingMove = emptyList()
    }

    /** Take the last move back in one step. Only what is still in the
     *  trash is asked for: it may have been emptied or restored since. */
    private fun undoLastMove() {
        val moved = lastMove.map { it.uriString }.toSet()
        val load = try {
            MediaStoreRepository(contentResolver).loadTrashedLoad()
        } catch (e: Exception) { null }
        val still = load?.candidates.orEmpty().filter { it.trashable && it.uriString in moved }
        if (still.isNotEmpty()) {
            launchUntrash(still)
        } else if (load == null || load.failedRanges.isNotEmpty()) {
            showErrorSnack(ErrorKind.TRASH_LIST_FAILED) { undoLastMove() }
        } else {
            lastMove = emptyList()
            if (navBar.selectedItemId == ID_NAV_NOW) showNow()
            showSnack(getString(R.string.undo_gone))
        }
    }

    /** What the last move did, on Now until the next scan: what happened,
     *  what it did not do yet, the way back and the way on. */
    private fun lastMoveCard(): View {
        val box = LinearLayout(this).apply {
            id = ID_LAST_MOVE
            orientation = LinearLayout.VERTICAL
        }
        box.addView(bodyText(getString(R.string.last_move, lastMove.size)))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(linkButton(getString(R.string.undo_move)).apply {
            id = ID_UNDO_MOVE
            setOnClickListener { undoLastMove() }
        }, wrapWrap().apply { marginEnd = dp(16) })
        actions.addView(linkButton(getString(R.string.see_trash)).apply {
            id = ID_SEE_TRASH
            setOnClickListener { showFreed() }
        }, wrapWrap())
        box.addView(actions, matchWrap())
        return box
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
            if (front == Front.INTRO) {
                if (hasMediaPermission()) {
                    onboarding?.onPermissionGranted()
                } else {
                    finishIntro()
                    showNeedsPermission()
                }
                return
            }
            if (repickingMedia) {
                repickingMedia = false
                // The old result was about other photos: say "not
                // looked yet" rather than show it as this one's.
                if (grantResults.isNotEmpty() && hasMediaPermission()) {
                    hasScanned = false
                    allCandidates = emptyList()
                    selected.clear()
                }
            }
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

    private fun showSnack(text: String, long: Boolean = false, undo: Boolean = false) {
        // H3: anchor above the bottom navigation so the message is
        // not hidden behind it.
        Snackbar.make(
            contentBox, text,
            if (long) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT,
        ).setAnchorView(navBar).apply {
            if (undo) setAction(R.string.undo_move) { undoLastMove() }
        }.show()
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
        when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= 33 ->
                arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    private fun hasMediaPermission(): Boolean =
        neededPermissions().any {
            checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }

    /** Android 14+: only the photos the person picked are visible. The
     *  all-files grant sees everything, whatever was picked. */
    private fun seesOnlyPickedMedia(): Boolean {
        fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        return Build.VERSION.SDK_INT >= 34 && !hasWideAccess() &&
            granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) &&
            !granted(Manifest.permission.READ_MEDIA_IMAGES) &&
            !granted(Manifest.permission.READ_MEDIA_VIDEO)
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
                canSeeImages = wide || granted(Manifest.permission.READ_MEDIA_IMAGES),
                canSeeVideos = wide || granted(Manifest.permission.READ_MEDIA_VIDEO),
                canSeeDownloads = wide,
                canSeeFiles = wide,
                onlyPicked = seesOnlyPickedMedia(),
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

    /** First launch: the paged introduction (docs/ONBOARDING_v1.md).
     *  It ends in the first real scan, or — skipped, postponed or
     *  denied — on the screen that offers the permission. */
    private fun showIntro(state: OnboardingState = OnboardingState()) {
        val view = OnboardingView(this, state, object : OnboardingView.Listener {
            override fun hasPermission() = hasMediaPermission()
            override fun onAskPermission() = requestMediaPermission()
            override fun onWorry(worry: Worry) {
                detailSort = OnboardingLogic.firstSort(worry)
                prefsEdit { putString(PREF_INTRO_WORRY, worry.name) }
            }
            override fun onLeave(tryLater: Boolean) {
                finishIntro()
                showNow()
                if (tryLater) showSnack(getString(R.string.intro_try_later_line))
            }
            override fun onStartScan() {
                finishIntro()
                startScan()
            }
        })
        setTopBar(getString(R.string.app_name), tinted = true, onBack = { view.goBack() })
        toolbar.visibility = View.GONE
        backToParent.isEnabled = view.canGoBack
        view.onPageChanged = { backToParent.isEnabled = view.canGoBack }
        setContentFull(view)
        onboarding = view
        front = Front.INTRO
        navBar.visibility = View.GONE
        view.requestApplyInsets()
    }

    private fun finishIntro() {
        onboarding = null
        navBar.visibility = View.VISIBLE
        prefsEdit { putBoolean(PREF_INTRO_DONE, true) }
    }

    /** Permission is missing and the explanation is over. One
     *  primary action: grant, or open settings when the OS will
     *  not ask again. No scan button beside a "not allowed" line. */
    private fun showNeedsPermission() {
        navBar.visibility = View.VISIBLE
        syncNav(ID_NAV_NOW)
        setTopBar(getString(R.string.app_name), tinted = true)
        val permanent = isPermanentlyDenied()
        val line = getString(R.string.needs_permission_line)
        val character = characterView(CharacterMood.NORMAL, line).apply {
            contentDescription = getString(R.string.needs_permission_character)
        }
        val col = column()
        col.addView(bodyText(getString(
            if (permanent) R.string.needs_permission_settings_body else R.string.needs_permission_body,
        )))
        col.addView(permissionPrimaryButton(), matchWrap().apply { topMargin = dp(16) })
        setContent(page(frontPanel(line, character), col))
        front = Front.NEEDS_PERMISSION
    }

    /** Detail before the photo permission exists: the same one
     *  action as the home permission screen, not a scan button. */
    private fun showDetailNeedsPermission() {
        navBar.visibility = View.VISIBLE
        syncNav(ID_NAV_DETAIL)
        setTopBar(getString(R.string.nav_candidates))
        val col = column()
        val permanent = isPermanentlyDenied()
        col.addView(bodyText(getString(
            if (permanent) R.string.detail_needs_settings else R.string.detail_needs_permission,
        )))
        col.addView(permissionPrimaryButton(), matchWrap().apply { topMargin = dp(16) })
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

    /** The one large line of a front screen. */
    private fun frontLine(text: String): TextView =
        styledText(text, R.style.TextAppearance_Youryou_HeadlineLarge).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(4))
        }

    /** The tinted face shared by home, the introduction and scanning:
     *  one line, and the companion standing under it. */
    private fun frontPanel(line: String, character: CharacterView): LinearLayout {
        val panel = tintPanel()
        panel.addView(frontLine(line), matchWrap())
        panel.addView(
            character,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, characterHeight()),
        )
        return panel
    }

    /** Smaller on a short screen, so the button below stays in reach. */
    private fun characterHeight(): Int =
        dp(if (resources.configuration.screenHeightDp >= 700) 200 else 140)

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
                // The pages keep their place; a grant made in the OS
                // settings simply opens the last one.
                if (hasMediaPermission()) onboarding?.onPermissionGranted()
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
        if (trashMayHaveChanged) {
            trashMayHaveChanged = false
            if (navBar.selectedItemId == ID_NAV_FREED) showFreed()
        }
        val wideNow = hasWideAccess()
        if (renderedWideAccess != null &&
            (renderedWideAccess != wideNow || renderedScope != scopeText()) &&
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
                lastMove = emptyList()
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
    internal fun motionEnabled(): Boolean = ScanProgressLogic.animationsEnabled(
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
        setTopBar(getString(R.string.app_name), tinted = true)
        // Same face as home, so the scan reads as the same place at
        // work: the line names what is being looked at right now.
        val panel = tintPanel()
        val stageLabel = frontLine(ScanProgressLogic.stageLabel(ScanStage.IMAGES)).apply {
            id = ID_SCAN_STAGE
        }
        scanStageView = stageLabel
        panel.addView(stageLabel, matchWrap())
        val stage = FrameLayout(this)
        val height = characterHeight()
        val glow = View(this).apply {
            id = ID_SCAN_GLOW
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(resColor(R.color.scan_glow))
            }
            alpha = 0.4f
        }
        stage.addView(
            glow,
            FrameLayout.LayoutParams(height, height).apply { gravity = Gravity.CENTER },
        )
        val character = characterView(CharacterMood.NORMAL, "探しています").apply {
            contentDescription = "スキャン中：探しています"
        }
        scanCharacter = character
        stage.addView(
            character,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height),
        )
        panel.addView(
            stage,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height),
        )
        val col = column()
        val bar = LinearProgressIndicator(this).apply {
            id = ID_SCAN_PROGRESS
            isIndeterminate = false
            max = 100
            progress = 0
            trackThickness = dp(8)
            trackCornerRadius = dp(4)
        }
        scanProgressBar = bar
        col.addView(bar, matchWrap())
        val counts = styledText(
            ScanProgressLogic.countsLine(ScanProgress(ScanStage.IMAGES)),
            R.style.TextAppearance_Youryou_BodyMediumVariant,
        ).apply { id = ID_SCAN_COUNTS }
        scanCountsView = counts
        col.addView(counts, matchWrap())
        val cancel = outlinedButton(getString(R.string.cancel)).apply {
            id = ID_SCAN_CANCEL_BUTTON
            setOnClickListener { cancelScan() }
        }
        col.addView(cancel, matchWrap().apply { topMargin = dp(16) })
        setContent(page(panel, col))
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
        val dialog = bottomSheet()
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
                box.addView(pick, matchWrap().apply { topMargin = dp(12) })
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
        // The luggage is what is left to decide: keeping something is a
        // decision too, and it lightens the character like letting go.
        val undecided = CandidateLogic.undecided(allCandidates, keptUris())
        val totalBytes = undecided.sumOf { it.sizeBytes }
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
            CharacterLogic.lineFor(
                mood, allCandidates.isNotEmpty(), undecided.isNotEmpty(), seesOnlyPickedMedia(),
            )
        } else {
            "まだ見ていないよ"
        }
        setTopBar(getString(R.string.app_name), tinted = true)
        val col = column()
        if (lastMove.isNotEmpty()) {
            col.addView(lastMoveCard(), matchWrap().apply { bottomMargin = dp(16) })
        }
        val scan = filledButton(getString(R.string.scan_action), hero = true).apply {
            id = ID_SCAN_BUTTON
            setOnClickListener { startScan() }
        }
        col.addView(scan, matchWrap().apply { bottomMargin = dp(20) })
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
        renderedScope = scopeText()
        if (seesOnlyPickedMedia()) {
            col.addView(linkButton(getString(R.string.pick_media)).apply {
                id = ID_PICK_MEDIA
                setOnClickListener {
                    repickingMedia = true
                    requestMediaPermission()
                }
            }, wrapWrap())
        }
        // The wide-scan grant path (v0.13): present only while the
        // grant is missing — the one moment it is needed. Once
        // granted, this block is gone and the range line above
        // names the wider range instead.
        val wide = hasWideAccess()
        renderedWideAccess = wide
        if (!wide) {
            col.addView(wideGrantBlock())
        }
        setContent(page(frontPanel(line, characterView(mood, line)), col))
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
        box.addView(noteText("書類や圧縮ファイルなど、写真・動画以外のファイルはまだ見えていません"))
        val grant = linkButton("もっと広く見る").apply {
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
        }
        val bar = StorageBarView(this).apply {
            id = ID_STORAGE_BAR
            this.shares = shares
            contentDescription = StorageLogic.storageDescription(shares)
        }
        box.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(16)
        ))
        // Used / total, then the freeable amount beside the same yellow
        // the bar uses for it.
        StorageLogic.storageCaption(shares).split("　").forEachIndexed { index, line ->
            box.addView(
                styledText(line, R.style.TextAppearance_Youryou_BodyMediumVariant).apply {
                    if (index > 0) {
                        val key = GradientDrawable().apply {
                            cornerRadius = dp(4).toFloat()
                            setColor(resColor(R.color.luggage))
                            setStroke(dp(1), resColor(R.color.luggage_outline))
                            setSize(dp(12), dp(12))
                        }
                        setCompoundDrawablesRelativeWithIntrinsicBounds(key, null, null, null)
                        compoundDrawablePadding = dp(8)
                    }
                },
                matchWrap().apply { topMargin = dp(if (index == 0) 10 else 2) },
            )
        }
        return box
    }

    /** Detail before the first scan (v0.10): not an empty list —
     *  one line saying nothing has been scanned yet, plus the scan
     *  itself, so the user never has to go back to Now for it. */
    private fun showDetailNotScanned() {
        syncNav(ID_NAV_DETAIL)
        setTopBar(getString(R.string.nav_candidates))
        val col = column()
        col.addView(styledText(getString(R.string.detail_not_scanned), R.style.TextAppearance_Youryou_TitleMedium))
        col.addView(noteText(getString(R.string.detail_not_scanned_hint)))
        val scan = filledButton(getString(R.string.scan_action), hero = true).apply {
            id = ID_SCAN_BUTTON
            setOnClickListener { startScan() }
        }
        col.addView(scan, matchWrap().apply { topMargin = dp(16) })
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
        val kept = keptUris()
        // Two groups, by what the person has to do: the filled tiles can
        // be left to omakase, the outlined ones are looked at one by one.
        val (packed, toCheck) = allCandidates
            .filter { it.uriString !in kept }
            .partition { it.isOmakaseSafe }
        val panel = tintPanel()
        if (packed.isNotEmpty()) {
            setTopBar("おまかせできるもの", tinted = true)
            addCategoryRows(panel, packed, safe = true)
            val omakase = filledButton("おまかせでゴミ箱へ").apply {
                id = ID_OMAKASE_BUTTON
                setOnClickListener { showOmakaseSheet() }
            }
            panel.addView(omakase, matchWrap().apply { topMargin = dp(12) })
        } else {
            setTopBar(getString(R.string.nav_candidates), tinted = true)
            val nothing = allCandidates.isEmpty()
            panel.addView(styledText(
                if (nothing) getString(R.string.detail_empty)
                else CandidateLogic.omakaseEmptyLine(allCandidates, kept),
                R.style.TextAppearance_Youryou_TitleMedium,
            ))
            if (nothing) panel.addView(noteText(getString(R.string.detail_empty_hint)))
        }
        val col = column()
        if (toCheck.isNotEmpty()) {
            col.addView(
                styledText("1件ずつ確かめるもの", R.style.TextAppearance_Youryou_TitleMedium)
                    .apply { id = ID_CHECK_SECTION },
                matchWrap(),
            )
            addCategoryRows(col, toCheck, safe = false)
            col.addView(divider())
        }
        val keptCount = if (kept.isEmpty()) 0 else allCandidates.count { it.uriString in kept }
        if (keptCount > 0) {
            col.addView(listRow(
                R.drawable.ic_kept, Tile.PLAIN, "残したもの", "${keptCount}件", "",
            ) { showKeptList() })
        }
        // Apps are not candidates: they never enter the trash or omakase.
        val hasUsageAccess = UnusedAppRepository(this).hasAccess()
        col.addView(unusedAppsSection(hasUsageAccess))
        if (hasUsageAccess && allApps.isNotEmpty()) {
            col.addView(appsRow(ID_ALL_APPS_ROW, "すべてのアプリ", allApps) { showAllApps() })
        }
        val rescan = linkButton("もう一度スキャンする").apply {
            id = ID_RESCAN_BUTTON
            setOnClickListener { startScan() }
        }
        col.addView(rescan, wrapWrap().apply { topMargin = dp(8) })
        // The confirm bar stays outside the scroll, in reach at any depth.
        val confirmSlot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val root = listScreenRoot()
        root.addView(
            ScrollView(this).apply { addView(page(panel, col)) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        root.addView(confirmSlot, screenInset())
        setContentFull(root)
        refreshConfirmBar(confirmSlot) { showDetail() }
    }

    private fun addCategoryRows(box: LinearLayout, items: List<Candidate>, safe: Boolean) {
        val grouped = CandidateLogic.activeByCategoryUnsorted(items, emptySet())
        for (cat in CandidateCategory.entries) {
            val group = grouped[cat] ?: continue
            box.addView(categoryRow(cat, group, safe))
        }
    }

    /** One tappable line of the candidates screen: a tile, what it is
     *  and how many, how much, and the way in. */
    private fun listRow(
        iconRes: Int, tile: Tile, label: String, count: String, size: String,
        onClick: () -> Unit,
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(60)
            setPadding(0, dp(8), 0, dp(8))
            setBackgroundResource(selectableItemBackgroundRes)
            contentDescription = listOf(label, count, size).filter { it.isNotEmpty() }.joinToString("　")
            setOnClickListener { onClick() }
        }
        row.addView(
            tileView(iconRes, tile).apply { id = ID_CATEGORY_TILE },
            LinearLayout.LayoutParams(dp(44), dp(44)),
        )
        val text = SpannableStringBuilder(label).append("  ").append(count)
        text.setSpan(
            TextAppearanceSpan(this, R.style.TextAppearance_Youryou_BodyMediumVariant),
            label.length, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        row.addView(
            styledText("", R.style.TextAppearance_Youryou_TitleMedium).apply { this.text = text },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = dp(14); marginEnd = dp(8) },
        )
        if (size.isNotEmpty()) {
            row.addView(styledText(size, R.style.TextAppearance_Youryou_BodyMediumVariant))
        }
        row.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.ic_next)
                setColorFilter(colorOf(MaterialR.attr.colorOnSurfaceVariant))
            },
            LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginStart = dp(8) },
        )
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
    private fun unusedAppsSection(hasUsageAccess: Boolean): View {
        if (!hasUsageAccess) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            box.addView(noteText("眠ったアプリ：まだ見えていません"))
            val grant = linkButton("使用状況へのアクセスを許可する").apply {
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
            return noteText("眠ったアプリ：今はありません")
        }
        return appsRow(ID_UNUSED_ROW, "眠ったアプリ", unusedApps) { showUnusedApps() }
    }

    private fun appsRow(
        rowId: Int, label: String, apps: List<UnusedApp>, onClick: () -> Unit,
    ): View = listRow(
        R.drawable.ic_kind_app, Tile.PLAIN, label, "${apps.size}件",
        CandidateLogic.formatSize(apps.sumOf { it.sizeBytes }), onClick,
    ).apply { id = rowId }

    /** The all-apps list (v0.20): every installed app, biggest
     *  first — the "where did the space go" view. Same card and
     *  same ways out as the sleeping list; a system app's card
     *  offers app info only, because Android does not uninstall
     *  system apps and this list does not pretend otherwise. */
    private fun showAllApps() {
        setTopBar("すべてのアプリ") { showDetail() }
        val rootLayout = listScreenRoot()
        rootLayout.addView(noteText("容量の大きい順です。アプリは、このアプリからは消しません。ボタンの先は Android の画面です"), screenInset())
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
        setTopBar("眠ったアプリ") { showDetail() }
        val rootLayout = listScreenRoot()
        rootLayout.addView(noteText("アプリは、このアプリからは消しません。ボタンの先は Android の画面です"), screenInset())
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
        // Name over the facts: size when it
        // could be read, and how long the app has slept — the
        // reason it is here.
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(
            styledText(app.label, R.style.TextAppearance_Youryou_TitleMedium).apply {
                maxLines = 2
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
                // Large text has no room for both facts on one line.
                meta.joinToString(if (resources.configuration.fontScale >= 1.2f) "\n" else "　"),
                R.style.TextAppearance_Youryou_BodyMediumVariant,
            ).apply {
                maxLines = 3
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
        return inner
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
        setTopBar("残したもの") { showDetail() }
        val keptItems = CandidateLogic.keptItems(allCandidates, keptUris())
            .sortedWith(CandidateLogic.detailOrder)
        if (keptItems.isEmpty()) {
            val col = column()
            col.addView(styledText(getString(R.string.kept_empty), R.style.TextAppearance_Youryou_TitleMedium))
            col.addView(noteText(getString(R.string.kept_empty_hint)))
            setContent(col)
            return
        }
        val rootLayout = listScreenRoot()
        val confirmSlot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lateinit var adapter: RecycledViewAdapter<Candidate>
        fun refresh() {
            val fresh = CandidateLogic.keptItems(allCandidates, keptUris())
                .sortedWith(CandidateLogic.detailOrder)
            if (fresh.isEmpty()) {
                showKeptList()
                return
            }
            adapter.submit(fresh)
            refreshConfirmBar(confirmSlot)
        }
        adapter = RecycledViewAdapter(keptItems) { c ->
            candidateCard(c, isKept = true, onChanged = { refresh() })
        }
        rootLayout.addView(
            recycledList(adapter),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        rootLayout.addView(confirmSlot, screenInset())
        setContentFull(rootLayout)
        refreshConfirmBar(confirmSlot)
    }

    private fun categoryRow(cat: CandidateCategory, items: List<Candidate>, safe: Boolean): View =
        listRow(
            kindIconRes(cat), if (safe) Tile.PACKED else Tile.CHECK,
            CandidateLogic.categoryLabel(cat, items), "${items.size}件",
            CandidateLogic.formatSize(items.sumOf { it.sizeBytes }),
        ) { showCategory(cat, items, safe) }

    private fun showCategory(cat: CandidateCategory, items: List<Candidate>, safe: Boolean) {
        setTopBar(CandidateLogic.categoryLabel(cat, items)) { showDetail() }
        val rootLayout = listScreenRoot()
        val confirmSlot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var currentItems = items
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
            rootLayout.addView(
                orderRow(folders, { selectedFolder }, { selectedFolder = it; resubmit() }) { resubmit() },
                screenInset(),
            )
            fun refresh() {
                val kept = keptUris()
                val fresh = allCandidates.filter {
                    it.category == cat && it.isOmakaseSafe == safe && it.uriString !in kept
                }
                if (fresh.isEmpty()) {
                    showDetail()
                    return
                }
                currentItems = fresh
                if (selectedFolder != null && CandidateLogic.filterByFolder(fresh, selectedFolder).isEmpty()) {
                    selectedFolder = null
                }
                resubmit()
                refreshConfirmBar(confirmSlot) { refreshSelectionOnly() }
            }
            groupAdapter = RecycledViewAdapter(
                DuplicateLogic.groupedForDisplay(visibleItems(), detailSort)
            ) { group ->
                duplicateGroupCard(group, onChanged = { refresh() }, onSelectionChanged = { refreshSelectionOnly() })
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
            rootLayout.addView(
                orderRow(folders, { selectedFolder }, { selectedFolder = it; resubmit() }) { resubmit() },
                screenInset(),
            )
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
                val fresh = allCandidates.filter {
                    it.category == cat && it.isOmakaseSafe == safe && it.uriString !in kept
                }
                if (fresh.isEmpty()) {
                    showDetail()
                    return
                }
                currentItems = fresh
                if (selectedFolder != null && CandidateLogic.filterByFolder(fresh, selectedFolder).isEmpty()) {
                    selectedFolder = null
                }
                resubmit()
                refreshConfirmBar(confirmSlot) { refreshSelectionOnly() }
            }
            adapter = RecycledViewAdapter(CandidateLogic.sortedFor(detailSort, visibleItems())) { c ->
                candidateCard(c, isKept = false, onChanged = { refresh() }, onSelectionChanged = { refreshSelectionOnly() })
            }
            rootLayout.addView(
                recycledList(adapter),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
            )
        }
        rootLayout.addView(confirmSlot, screenInset())
        setContentFull(rootLayout)
        refreshConfirmBar(confirmSlot, onClearSelection)
    }

    /** One duplicate set: what it is, the shortcut for its copies, and
     *  its members as ordinary rows. No box around rows. */
    private fun duplicateGroupCard(
        group: DuplicateLogic.DuplicateGroup,
        onChanged: () -> Unit,
        onSelectionChanged: () -> Unit = onChanged,
    ): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }
        val headerText = if (group.verified) {
            "重複グループ（確認済み・${group.members.size}件）"
        } else {
            "重複の可能性（${group.members.size}件）"
        }
        fun inset() = wrapWrap().apply { marginStart = dp(12); marginEnd = dp(12) }
        box.addView(styledText(headerText, R.style.TextAppearance_Youryou_TitleMedium), inset())
        val copies = group.copies.filter { it.trashable }
        if (group.verified && copies.isNotEmpty()) {
            val allCopiesSelected = copies.all { selected.containsKey(it.uriString) }
            val toggle = linkButton(
                if (allCopiesSelected) "コピー側の選択を外す" else "コピー側をまとめて選ぶ"
            ).apply {
                id = ID_DUP_GROUP_SELECT
                setOnClickListener {
                    if (allCopiesSelected) {
                        for (copy in copies) selected.remove(copy.uriString)
                    } else {
                        for (copy in copies) selected[copy.uriString] = copy
                    }
                    onSelectionChanged()
                }
            }
            box.addView(toggle, inset())
        }
        for (member in group.members) {
            box.addView(
                candidateCard(
                    member, isKept = false,
                    onChanged = onChanged, onSelectionChanged = onSelectionChanged,
                )
            )
        }
        return box
    }

    /** The list's order and folder, one quiet button each: the current
     *  choice is the label, the others open on tap. */
    private fun orderRow(
        folders: List<String>,
        currentFolder: () -> String?,
        onFolder: (String?) -> Unit,
        onSort: () -> Unit,
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val sort = menuButton(R.drawable.ic_sort).apply { id = ID_SORT_ROW }
        fun showSort() {
            sort.text = detailSort.label
            sort.contentDescription = "並び替え：${detailSort.label}"
        }
        showSort()
        sort.setOnClickListener {
            choose(sort, DetailSort.entries.map { it.label }, detailSort.ordinal) { index ->
                detailSort = DetailSort.entries[index]
                showSort()
                onSort()
            }
        }
        row.addView(sort, wrapWrap())
        if (folders.isNotEmpty()) {
            val options: List<String?> = listOf<String?>(null) + folders
            val folder = menuButton(R.drawable.ic_folder).apply { id = ID_FOLDER_FILTER_ROW }
            fun showFolder() {
                folder.text = currentFolder() ?: "すべてのフォルダ"
                folder.contentDescription = "フォルダ絞り込み：${currentFolder() ?: "すべて"}"
            }
            showFolder()
            folder.setOnClickListener {
                choose(
                    folder, options.map { it ?: "すべてのフォルダ" }, options.indexOf(currentFolder()),
                ) { index ->
                    onFolder(options[index])
                    showFolder()
                }
            }
            row.addView(
                folder,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = dp(20) },
            )
        }
        return row
    }

    private fun menuButton(iconRes: Int): MaterialButton = linkButton("").apply {
        val ink = ColorStateList.valueOf(colorOf(MaterialR.attr.colorOnSurfaceVariant))
        setIconResource(iconRes)
        iconSize = dp(20)
        iconPadding = dp(6)
        iconTint = ink
        setTextColor(ink)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    /** A single-choice menu; picking the current one changes nothing. */
    private fun choose(anchor: View, labels: List<String>, current: Int, onPick: (Int) -> Unit) {
        val popup = PopupMenu(this, anchor)
        labels.forEachIndexed { index, label ->
            popup.menu.add(1, index, index, label).isChecked = index == current
        }
        popup.menu.setGroupCheckable(1, true, true)
        popup.setOnMenuItemClickListener { item ->
            if (item.itemId != current) onPick(item.itemId)
            true
        }
        popup.show()
    }

    private fun showFreed() {
        syncNav(ID_NAV_FREED)
        setTopBar(getString(R.string.nav_trash), tinted = true)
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
        // What sits in the trash now comes first: it is what can still be
        // restored. The app's running total is the smaller fact below.
        val panel = tintPanel()
        val amountScale = maxOf(trashedTotalBytes, trashBytes)
        panel.addView(
            if (trashUnreadable) bigNumber("ゴミ箱の中", "読み取れませんでした")
            else bigNumber("ゴミ箱の中", "${CandidateLogic.formatSize(trashBytes)}（${trashed.size}件）")
        )
        panel.addView(amountBar(trashBytes, amountScale, MaterialR.attr.colorTertiary))
        panel.addView(
            noteText(keepUnits("このアプリでゴミ箱へ移した量　${CandidateLogic.formatSize(trashedTotalBytes)}"))
        )
        panel.addView(amountBar(trashedTotalBytes, amountScale))
        val nothingYet = !trashUnreadable && trashed.isEmpty() && trashedTotalBytes == 0L
        if (nothingYet) {
            panel.addView(noteText(getString(R.string.freed_empty_hint)))
        } else if (!trashUnreadable && trashed.isNotEmpty()) {
            panel.addView(noteText(getString(R.string.freed_auto_delete)))
            // The last step to more free space. The app never empties
            // the trash itself; it says where, and opens that place.
            panel.addView(noteText(getString(R.string.empty_trash_how)))
            panel.addView(linkButton(getString(R.string.open_storage_settings)).apply {
                id = ID_OPEN_STORAGE_SETTINGS
                setOnClickListener { openStorageSettings() }
            }, wrapWrap())
        }
        rootLayout.addView(panel)
        val nowSec = System.currentTimeMillis() / 1000
        val restorable = trashed.filter { it.trashable }.take(RESTORE_MAX)
        val urgentTrashed = restorable.filter {
            CandidateLogic.isTrashExpiringSoon(it.dateExpiresSec, nowSec)
        }
        if (urgentTrashed.size >= 2 && urgentTrashed.size < restorable.size) {
            val restoreUrgent = outlinedButton("期限が近い${urgentTrashed.size}件をまとめて復元").apply {
                id = ID_RESTORE_URGENT_BUTTON
                setOnClickListener { launchUntrash(urgentTrashed) }
            }
            rootLayout.addView(
                restoreUrgent,
                screenInset().apply { topMargin = dp(12) },
            )
        }
        // Moved together, restored together.
        if (restorable.size >= 2) {
            rootLayout.addView(
                outlinedButton(getString(R.string.restore_all, restorable.size)).apply {
                    id = ID_RESTORE_ALL_BUTTON
                    setOnClickListener { launchUntrash(restorable) }
                },
                screenInset().apply { topMargin = dp(12) },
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

    private fun openStorageSettings() {
        try {
            startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
            trashMayHaveChanged = true
        } catch (e: Exception) {
            showSnack("設定画面を開けませんでした")
        }
    }

    /** A trashed item keeps the candidate row's face: restoring is
     *  re-deciding the decision that put it here. */
    private fun trashCard(c: Candidate): View {
        val nowSec = System.currentTimeMillis() / 1000
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(rowName(c))
        texts.addView(noteText(
            "${CandidateLogic.kindChipLabel(c)}　${CandidateLogic.formatSize(c.sizeBytes)}"
        ))
        metaLine(c)?.let { texts.addView(it) }
        val expiryLabel = CandidateLogic.trashExpiryLabel(c.dateExpiresSec, nowSec)
        if (expiryLabel.isNotEmpty()) {
            texts.addView(noteText(expiryLabel).apply {
                id = ID_TRASH_EXPIRY
                if (CandidateLogic.isTrashExpiringSoon(c.dateExpiresSec, nowSec)) {
                    setTextColor(colorOf(MaterialR.attr.colorError))
                }
            })
        }
        if (c.trashable) {
            texts.addView(
                linkButton("復元").apply { setOnClickListener { launchUntrash(listOf(c)) } },
                wrapWrap(),
            )
        } else {
            texts.addView(noteText(getString(R.string.not_restorable)))
        }
        val thumb = thumbView(c, 88).apply {
            id = ID_TRASH_THUMB
            contentDescription = "ゴミ箱の中：${c.name}"
        }
        return itemRow(thumb, texts)
    }

    // ---- item rows: one shape for candidates, kept and trashed items ----

    private fun itemRow(thumb: ImageView, texts: View): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(12), dp(4), dp(4))
            addView(thumb, LinearLayout.LayoutParams(dp(88), dp(88)))
            addView(
                texts,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = dp(14) },
            )
        }

    /** The file name, the largest text of its row. The preview shows a
     *  long one in full. */
    private fun rowName(c: Candidate): TextView = nameText(c.name).apply {
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }

    /** Where it is and how old, or null when neither is known. */
    private fun metaLine(c: Candidate): TextView? {
        val meta = CandidateLogic.formatMetaLine(
            c.relativePath, c.dateAddedSec, System.currentTimeMillis() / 1000,
        )
        if (meta.isEmpty()) return null
        // Word joiners let the line break only before the date or before
        // its 「（10か月前）」, never inside either.
        val date = meta.substringAfterLast(" · ")
        val unbroken = meta.removeSuffix(date).replace(" · ", "\u00A0· ") + date.split(Regex("(?=（)"))
            .joinToString("") { it.toList().joinToString("\u2060") }
        return noteText(unbroken).apply {
            id = ID_CARD_META
            contentDescription = meta
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
        }
    }

    /** The item's picture. Until one arrives — or for files that have
     *  none — its kind icon on the same tile the candidates screen uses. */
    private fun thumbView(c: Candidate, sizeDp: Int): ImageView {
        val thumb = tileView(
            kindIconRes(c.category), if (c.isOmakaseSafe) Tile.PACKED else Tile.CHECK,
        )
        thumb.clipToOutline = true
        thumb.scaleType = ImageView.ScaleType.FIT_CENTER
        dp(sizeDp * 3 / 10).let { thumb.setPadding(it, it, it, it) }
        thumb.tag = c.uriString
        thumbnailLoader.load(c.uriString, dp(sizeDp)) { bmp ->
            if (bmp != null && thumb.tag == c.uriString) {
                thumb.clearColorFilter()
                thumb.setPadding(0, 0, 0, 0)
                thumb.scaleType = ImageView.ScaleType.CENTER_CROP
                thumb.background = tileBackground(Tile.PLAIN)
                thumb.setImageBitmap(bmp)
            }
        }
        return thumb
    }

    // ---- cards ------------------------------------------------------------

    /**
     * The facts of one item, each as its own plain line: what has to be
     * done with it (the tile says the same by shape), kind and size,
     * then the backup and the SSD copy when there is something to say.
     */
    fun buildFacts(c: Candidate, isKept: Boolean): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val status = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            contentDescription = CandidateLogic.statusChipDescription(c, isKept)
        }
        val tile = when {
            isKept || c.isDupOriginal -> Tile.PLAIN
            c.isOmakaseSafe -> Tile.PACKED
            else -> Tile.CHECK
        }
        status.addView(
            tileView(kindIconRes(c.category), tile).apply { id = ID_CATEGORY_TILE },
            LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(10) },
        )
        status.addView(styledText(
            CandidateLogic.stageChipText(c, isKept), R.style.TextAppearance_Youryou_LabelLarge,
        ))
        box.addView(status, matchWrap())
        box.addView(noteText(
            "${CandidateLogic.kindChipLabel(c)}　${CandidateLogic.formatSize(c.sizeBytes)}"
        ))
        backupText(c)?.let { box.addView(noteText(it)) }
        if (c.escapedVerified) box.addView(noteText("✓ SSDにコピー済み"))
        return box
    }

    private fun backupText(c: Candidate): String? = when {
        !CandidateLogic.showsBackupChip(c) -> null
        c.backup == BackupStatus.CONFIRMED -> "✓ ${c.backup.label}"
        else -> c.backup.label
    }

    private fun candidateCard(
        c: Candidate,
        isKept: Boolean,
        onChanged: () -> Unit,
        onSelectionChanged: () -> Unit = onChanged,
    ): View {
        val isSelected = selected.containsKey(c.uriString)
        val thumb = thumbView(c, 88).apply {
            id = ID_CARD_THUMB
            contentDescription = "プレビューを開く：${c.name}"
            foreground = ContextCompat.getDrawable(this@MainActivity, selectableItemBackgroundRes)
            setOnClickListener { showPreview(c, isKept, onChanged) }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(rowName(c))
        // The original of a verified set is the side that stays.
        if (c.isDupOriginal && !isKept) {
            texts.addView(
                styledText(
                    CandidateLogic.stageChipText(c, isKept), R.style.TextAppearance_Youryou_LabelLarge,
                ).apply { contentDescription = CandidateLogic.statusChipDescription(c, isKept) }
            )
        }
        texts.addView(noteText(CandidateLogic.formatSize(c.sizeBytes)))
        backupText(c)?.let { texts.addView(noteText(it)) }
        if (c.escapedVerified) texts.addView(noteText("✓ SSDにコピー済み"))
        metaLine(c)?.let { texts.addView(it) }
        texts.addView(noteText(c.reason))
        if (!c.trashable) texts.addView(noteText(getString(R.string.not_movable)))
        val keep = linkButton(if (isKept) "もどす" else "残す").apply {
            setOnClickListener {
                if (isKept) unmarkKept(c.uriString) else markKept(c.uriString)
                selected.remove(c.uriString)
                onChanged()
            }
        }
        texts.addView(keep, wrapWrap())
        val row = itemRow(thumb, texts)
        if (isSelected) {
            row.background = GradientDrawable().apply {
                cornerRadius = resources.getDimension(R.dimen.radius_medium)
                setColor(resColor(R.color.selected_row))
            }
        }
        // The original is not offered for the trash, nor is a file that
        // Android would refuse to move.
        if (!c.isDupOriginal && c.trashable) {
            val pick = AppCompatCheckBox(this).apply {
                id = ID_CARD_PICK
                background = null
                buttonDrawable = ContextCompat.getDrawable(this@MainActivity, R.drawable.pick_toggle)
                // The theme's tint would paint over the check mark.
                buttonTintList = null
                contentDescription = "${getString(R.string.pick_select)}：${c.name}"
                isChecked = isSelected
                setOnClickListener {
                    if (selected.containsKey(c.uriString)) selected.remove(c.uriString)
                    else selected[c.uriString] = c
                    onSelectionChanged()
                }
            }
            row.addView(pick, LinearLayout.LayoutParams(dp(48), dp(48)))
        }
        row.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(4), 0, dp(4)) }
        return row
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
            setPadding(dp(24), dp(8), dp(24), 0)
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
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            line.addView(
                tileView(kindIconRes(b.category), Tile.PACKED),
                LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(12) },
            )
            line.addView(bodyText("${b.label}　${b.count}件（${CandidateLogic.formatSize(b.totalBytes)}）"))
            col.addView(line, matchWrap())
        }
        // The reassurance names the deadline, like the manual sheet
        // (UX-07): 30 days in the OS trash, restorable until then.
        col.addView(noteText("ゴミ箱へ移すだけです。30日は戻せます"))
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
        val toggle = linkButton("中身を見る")
        toggle.setOnClickListener {
            val opening = namesBox.visibility != View.VISIBLE
            namesBox.visibility = if (opening) View.VISIBLE else View.GONE
            toggle.text = if (opening) "中身を閉じる" else "中身を見る"
        }
        col.addView(toggle, wrapWrap())
        col.addView(namesBox, matchWrap())
        // The actions stay in view below the list, however large the text.
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), 0, dp(24), dp(24))
        }
        // One short line so the OS dialog never feels sudden (v0.7):
        // after the button, Android's own confirmation screen appears.
        actions.addView(noteText("このあと Android の確認画面が出ます"), matchWrap().apply { bottomMargin = dp(8) })
        val go = filledButton("ゴミ箱へ移す")
        go.setOnClickListener {
            omakaseDialog?.dismiss()
            launchOmakase(targets)
        }
        actions.addView(go, matchWrap())
        val cancel = textButton("やめておく").apply {
            setOnClickListener { omakaseDialog?.dismiss() }
        }
        actions.addView(cancel, wrapWrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
        val scroll = ScrollView(this).apply { addView(col) }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(actions, matchWrap())
        }
    }

    private fun showOmakaseSheet() {
        val targets = CandidateLogic.omakaseTargets(allCandidates, keptUris())
        if (targets.isEmpty()) return
        val dialog = bottomSheet()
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
        val totalLine = "${items.size}件　${CandidateLogic.formatSize(items.sumOf { it.sizeBytes })}"
        if (items.size == 1) {
            // One item: show the thing itself, not a list of one.
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(nameText(items[0].name))
            texts.addView(noteText(totalLine).apply { id = ID_CONFIRM_SUMMARY })
            val head = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            head.addView(thumbView(items[0], 96), LinearLayout.LayoutParams(dp(96), dp(96)))
            head.addView(
                texts,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = dp(16) },
            )
            col.addView(head, matchWrap())
        } else {
            col.addView(titleText(totalLine))
            col.addView(noteText(CandidateLogic.formatBreakdownLine(items)).apply {
                id = ID_CONFIRM_SUMMARY
            })
        }
        // No 「ゴミ箱へ入れるもの」 heading: it only restated the
        // ［ゴミ箱へ入れる］ action below (the omakase sheet has no
        // heading either — its total is the headline). Duplicate
        // display, removed in MINIMAL_AUDIT_v2 (noise #2).
        val safe = CandidateLogic.safe(items)
        val risky = CandidateLogic.risky(items)
        // Names like IMG_1234.jpg say nothing: every item has its picture.
        if (items.size > 1 && safe.isNotEmpty()) col.addView(itemList(safe))

        var warningCheck: MaterialCheckBox? = null
        var excludeRisky = false
        lateinit var refreshActions: () -> Unit

        if (risky.isNotEmpty()) {
            // A pale luggage-yellow face: stop and look, not an alarm.
            val ink = colorOf(MaterialR.attr.colorOnTertiaryContainer)
            val frame = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(4))
                background = GradientDrawable().apply {
                    cornerRadius = resources.getDimension(R.dimen.radius_medium)
                    setColor(colorOf(MaterialR.attr.colorTertiaryContainer))
                }
            }
            frame.addView(
                styledText("バックアップなし／不明", R.style.TextAppearance_Youryou_TitleMedium)
                    .apply { setTextColor(ink) }
            )
            if (items.size > 1) frame.addView(itemList(risky))
            warningCheck = MaterialCheckBox(this).apply {
                text = "30日を過ぎると戻せません。それでも入れます"
                setTextAppearance(R.style.TextAppearance_Youryou_BodyLarge)
                setTextColor(ink)
                minimumHeight = dp(48)
                setOnCheckedChangeListener { _, _ -> refreshActions() }
            }
            frame.addView(warningCheck, matchWrap())
            col.addView(frame, matchWrap())
        }
        col.addView(noteText("30日は復元できます"), matchWrap().apply { topMargin = dp(12) })

        val trashBtn = filledButton("ゴミ箱へ入れる")
        // M4: a disabled button cannot be tapped, so the reason sits
        // right above it, shown only while it is disabled.
        val gateHint = noteText(getString(R.string.trash_disabled_hint))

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
        if (risky.isNotEmpty() && safe.isNotEmpty()) {
            val excludeBtn = textButton("この分だけ外して進む").apply {
                setOnClickListener {
                    risky.forEach { selected.remove(it.uriString) }
                    excludeRisky = true
                    isEnabled = false
                    refreshActions()
                }
            }
            col.addView(excludeBtn, wrapWrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
        }
        refreshActions()
        return ScrollView(this).apply { addView(col) }
    }

    /** Every item as picture, name and size, in a window that scrolls. */
    private fun itemList(items: List<Candidate>): RecyclerView = RecyclerView(this).apply {
        layoutManager = LinearLayoutManager(this@MainActivity)
        adapter = OmakaseAdapter(this@MainActivity, CandidateLogic.omakaseRows(items), thumbnailLoader)
        isNestedScrollingEnabled = true
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(OmakaseAdapter.listHeightDp(items.size)),
        )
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
        val dialog = bottomSheet()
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
            dp(112).let { setPadding(it, it, it, it) }
            contentDescription = "プレビュー：${c.name}"
            background = tileBackground(Tile.PLAIN)
            clipToOutline = true
            setImageResource(kindIconRes(c.category))
            setColorFilter(colorOf(MaterialR.attr.colorOnSurfaceVariant))
            tag = c.uriString
        }
        col.addView(big, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(280)
        ))
        thumbnailLoader.load(c.uriString, dp(640)) { bmp ->
            if (bmp != null && big.tag == c.uriString) {
                big.clearColorFilter()
                big.setPadding(0, 0, 0, 0)
                big.setImageBitmap(bmp)
            }
        }
        col.addView(nameText(c.name), matchWrap().apply { topMargin = dp(16) })
        col.addView(buildFacts(c, isKept), matchWrap())
        metaLine(c)?.let { col.addView(it) }
        val duration = CandidateLogic.formatDuration(c.durationMs)
        if (duration.isNotEmpty()) {
            col.addView(noteText("長さ $duration"))
        }
        col.addView(noteText(c.reason))
        openItemButton(c)?.let { col.addView(it, wrapWrap()) }
        // One filled action, the others step down. The original of a
        // verified set is not offered for the trash.
        if (!c.trashable) {
            col.addView(noteText(getString(R.string.not_movable_why)))
            val files = filledButton(getString(R.string.open_files_app)).apply {
                id = ID_OPEN_FILES_BUTTON
                setOnClickListener { openFilesApp(c.relativePath) }
            }
            col.addView(files, matchWrap().apply { topMargin = dp(16) })
        } else if (!c.isDupOriginal) {
            val trash = filledButton(getString(R.string.trash_candidate)).apply {
                setOnClickListener {
                    previewDialog?.dismiss()
                    showConfirmSheetFor(c)
                }
            }
            col.addView(trash, matchWrap().apply { topMargin = dp(16) })
        }
        val escape = outlinedButton(getString(R.string.escape_action)).apply {
            id = ID_ESCAPE_BUTTON
            setOnClickListener {
                previewDialog?.dismiss()
                startEscapeFlow(listOf(c), onChanged)
            }
        }
        col.addView(escape, matchWrap())
        val keep = textButton(if (isKept) "もどす" else "残す").apply {
            setOnClickListener {
                if (isKept) unmarkKept(c.uriString) else markKept(c.uriString)
                selected.remove(c.uriString)
                previewDialog?.dismiss()
                onChanged()
            }
        }
        col.addView(keep, matchWrap())
        return ScrollView(this).apply { addView(col) }
    }

    /** A still or a file name is not enough to decide on: open the item
     *  in the device's own app. Photos are already shown whole above,
     *  and opening an installer would start an installation. */
    private fun openItemButton(c: Candidate): View? {
        val uri = Uri.parse(c.uriString)
        val type = try { contentResolver.getType(uri) } catch (e: Exception) { null }
        val video = type?.startsWith("video/") ?: (c.durationMs > 0L)
        if (!video && (type == null || type.startsWith("image/") ||
                type == "application/vnd.android.package-archive" ||
                c.name.endsWith(".apk", ignoreCase = true))
        ) return null
        val button = linkButton(getString(if (video) R.string.play_video else R.string.open_item))
        button.id = ID_OPEN_ITEM
        button.setOnClickListener {
            try {
                startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, type ?: "video/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            } catch (e: Exception) {
                // Said on the button: a Snackbar would sit behind the sheet.
                button.text = getString(R.string.open_item_failed)
                button.isEnabled = false
            }
        }
        return button
    }

    /** The way on for a file this app cannot move: its folder in the
     *  device's own files app, where it can be opened or deleted. */
    private fun openFilesApp(relativePath: String) {
        val folder = DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:" + CandidateLogic.formatFolder(relativePath),
        )
        val open = Intent(Intent.ACTION_VIEW)
            .setDataAndType(folder, DocumentsContract.Document.MIME_TYPE_DIR)
        try {
            startActivity(open)
        } catch (e: Exception) {
            try {
                startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
            } catch (e2: Exception) {
                showSnack(getString(R.string.files_app_failed))
            }
        }
    }

    private fun showPreview(c: Candidate, isKept: Boolean, onChanged: () -> Unit) {
        val dialog = bottomSheet()
        previewDialog = dialog
        dialog.setContentView(buildPreviewContent(c, isKept, onChanged))
        dialog.setOnDismissListener { if (previewDialog === dialog) previewDialog = null }
        dialog.show()
    }

    /** Sheets open at full height: half open, their last button would
     *  sit against the gesture bar. */
    private fun bottomSheet(): BottomSheetDialog = BottomSheetDialog(this).apply {
        behavior.skipCollapsed = true
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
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
        pendingMove = items
        try {
            val pending = MediaStore.createTrashRequest(contentResolver, urisOf(items), true)
            startIntentSenderForResult(pending.intentSender, REQ_TRASH, null, 0, 0, 0)
        } catch (e: Exception) {
            pendingTrashBytes = 0L
            pendingMove = emptyList()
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
        pendingMove = items
        try {
            val pending = MediaStore.createTrashRequest(contentResolver, urisOf(items), true)
            startIntentSenderForResult(pending.intentSender, REQ_OMAKASE, null, 0, 0, 0)
        } catch (e: Exception) {
            pendingTrashBytes = 0L
            pendingMove = emptyList()
            showErrorSnack(ErrorKind.TRASH_FAILED)
        }
    }

    private fun launchUntrash(items: List<Candidate>) {
        if (items.isEmpty()) return
        // Guarded like the trash launchers (v0.18): a failed
        // launch restores nothing and says so — the items stay
        // in the trash, which the notice says too.
        pendingRestore = items
        try {
            val pending = MediaStore.createTrashRequest(contentResolver, urisOf(items), false)
            startIntentSenderForResult(pending.intentSender, REQ_UNTRASH, null, 0, 0, 0)
        } catch (e: Exception) {
            pendingRestore = emptyList()
            showErrorSnack(ErrorKind.UNTRASH_FAILED)
        }
    }

    // ---- view helpers ---------------------------------------------------------

    internal fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    internal fun colorOf(attr: Int): Int = MaterialColors.getColor(this, attr, 0)

    /** A plain color resource: the luggage and selection colors that
     *  have no theme role. */
    internal fun resColor(resId: Int): Int =
        ContextCompat.getColor(this, resId)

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
        val side = resources.getDimensionPixelSize(R.dimen.screen_padding)
        setPadding(side, dp(20), side, dp(24))
    }

    /** The tinted face at the top of a main screen. It continues the top
     *  bar, so only its lower corners are round. */
    private fun tintPanel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val side = resources.getDimensionPixelSize(R.dimen.screen_padding)
        setPadding(side, dp(4), side, dp(20))
        background = GradientDrawable().apply {
            setColor(colorOf(MaterialR.attr.colorPrimaryContainer))
            val r = resources.getDimension(R.dimen.radius_large)
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        }
    }

    private fun page(panel: View, body: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(panel)
        addView(body)
    }

    private var goBack: (() -> Unit)? = null

    /** On an inner list the system back does what its arrow does. */
    private val backToParent = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            goBack?.invoke()
        }
    }

    /** What this screen is called, and — on an inner list — the way back. */
    private fun setTopBar(title: String, tinted: Boolean = false, onBack: (() -> Unit)? = null) {
        val isAppName = title == getString(R.string.app_name)
        toolbar.visibility = View.VISIBLE
        toolbar.title = title
        toolbar.setTitleTextAppearance(
            this,
            if (isAppName) R.style.TextAppearance_Youryou_TitleLarge
            else R.style.TextAppearance_Youryou_HeadlineSmall,
        )
        toolbar.setTitleTextColor(colorOf(MaterialR.attr.colorOnSurface))
        topBox.setBackgroundColor(
            colorOf(if (tinted) MaterialR.attr.colorPrimaryContainer else MaterialR.attr.colorSurface)
        )
        goBack = onBack
        backToParent.isEnabled = onBack != null
        if (onBack == null) {
            toolbar.navigationIcon = null
            return
        }
        toolbar.setNavigationIcon(R.drawable.ic_back)
        toolbar.setNavigationIconTint(colorOf(MaterialR.attr.colorOnSurface))
        toolbar.navigationContentDescription = getString(R.string.back_to_candidates)
        toolbar.setNavigationOnClickListener { onBack() }
    }

    /** What a tile's shape says: filled = can be left to omakase,
     *  outlined = look at it one by one, plain = neither. */
    internal enum class Tile { PACKED, CHECK, PLAIN }

    private fun tileBackground(tile: Tile): GradientDrawable = GradientDrawable().apply {
        cornerRadius = dp(13).toFloat()
        when (tile) {
            Tile.PACKED -> setColor(resColor(R.color.luggage))
            Tile.CHECK -> {
                setColor(colorOf(MaterialR.attr.colorSurface))
                setStroke((1.5f * resources.displayMetrics.density).toInt(), resColor(R.color.luggage_outline))
            }
            Tile.PLAIN -> setColor(colorOf(MaterialR.attr.colorSurfaceContainerHigh))
        }
    }

    internal fun tileView(iconRes: Int, tile: Tile): ImageView = ImageView(this).apply {
        background = tileBackground(tile)
        scaleType = ImageView.ScaleType.CENTER
        setImageResource(iconRes)
        setColorFilter(when (tile) {
            Tile.PACKED -> resColor(R.color.luggage_line)
            Tile.CHECK -> resColor(R.color.luggage_outline_icon)
            Tile.PLAIN -> colorOf(MaterialR.attr.colorOnSurfaceVariant)
        })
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

    /** The list screens' scaffold (v0.16): header views, then the
     *  RecyclerView (weight 1), then — on the picking screens — a confirm
     *  slot at the bottom. It has no side padding: the rows carry their
     *  own, so a selected row's face can run a little wider than its text. */
    private fun listScreenRoot(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
    }

    /** Header and footer views of a list screen, on the screen margin. */
    private fun screenInset() = matchWrap().apply {
        val side = resources.getDimensionPixelSize(R.dimen.screen_padding)
        marginStart = side
        marginEnd = side
    }

    private fun <T> recycledList(adapter: RecycledViewAdapter<T>): RecyclerView =
        RecyclerView(this).apply {
            id = ID_CATEGORY_LIST
            layoutManager = LinearLayoutManager(this@MainActivity)
            setPadding(dp(8), dp(4), dp(8), dp(16))
            clipToPadding = false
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
            .apply { topMargin = dp(8); bottomMargin = dp(8) }
    }

    // Buttons by emphasis (M3 component-selection): filled = primary action,
    // outlined = medium, text = low. All keep a 48dp minimum touch target.
    // Ink is the button's own on-color. Do not apply a heading text
    // appearance here: TitleMedium pins colorOnSurface, which fails
    // contrast on a primary fill (about 2.7:1 light, 1.3:1 dark).
    internal fun filledButton(label: String, hero: Boolean = false): MaterialButton =
        MaterialButton(this, null, MaterialR.attr.materialButtonStyle).apply {
            text = keepUnits(label)
            minimumHeight = dp(if (hero) 64 else 60)
            shape()
            isSingleLine = false
            maxLines = 3
            ellipsize = null
            setTextAppearance(R.style.TextAppearance_Youryou_ButtonFilled)
            setTextColor(buttonInk(colorOf(MaterialR.attr.colorOnPrimary)))
        }

    internal fun outlinedButton(label: String): MaterialButton =
        MaterialButton(this, null, MaterialR.attr.materialButtonOutlinedStyle).apply {
            text = label
            minimumHeight = dp(56)
            shape()
            strokeColor = ColorStateList.valueOf(colorOf(MaterialR.attr.colorPrimary))
            isSingleLine = false
            maxLines = 3
            ellipsize = null
            setTextAppearance(R.style.TextAppearance_Youryou_ButtonQuiet)
            setTextColor(buttonInk(colorOf(MaterialR.attr.colorPrimary)))
        }

    internal fun textButton(label: String): MaterialButton =
        // Material 1.12 has no materialButtonTextStyle defStyleAttr; a text
        // button is the filled button with a transparent container, primary
        // label and a primary ripple (Widget.Material3.Button.TextButton).
        MaterialButton(this, null, MaterialR.attr.materialButtonStyle).apply {
            text = label
            minimumHeight = dp(48)
            shape()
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

    /** A text button whose words sit on the text edge of its column. */
    private fun linkButton(label: String): MaterialButton = textButton(label).apply {
        setPadding(0, paddingTop, 0, paddingBottom)
        minWidth = dp(48)
        minimumWidth = dp(48)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
    }

    /** One button shape. No insets: the height given is the height seen. */
    private fun MaterialButton.shape() {
        cornerRadius = resources.getDimensionPixelSize(R.dimen.radius_medium)
        insetTop = 0
        insetBottom = 0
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

    internal fun styledText(s: String, appearance: Int): TextView = TextView(this).apply {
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

    /** Supporting facts, one step below [bodyText]. */
    /** A size never breaks between its number and its unit. */
    private fun keepUnits(s: String): String =
        s.replace(Regex("(\\d) (KB|MB|GB)"), "$1\u00A0$2")

    private fun noteText(s: String): TextView =
        styledText(s, R.style.TextAppearance_Youryou_BodyMediumVariant).apply {
            setPadding(0, dp(2), 0, dp(2))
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
            ).apply { setMargins(0, 0, 0, dp(8)) }
        }

    private fun bigNumber(label: String, value: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        box.addView(styledText(label, R.style.TextAppearance_Youryou_LabelLarge))
        box.addView(styledText(value, R.style.TextAppearance_Youryou_HeadlineMedium))
        return box
    }

    private fun scopeNote(): TextView = noteText(scopeText())
}
