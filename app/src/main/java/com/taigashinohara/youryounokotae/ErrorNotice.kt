package com.taigashinohara.youryounokotae

/**
 * Error notices (v0.18, user instruction 2026-12-08): when
 * something fails, the user hears about it — once, briefly, in
 * friendly words — and the app's data is never left pretending
 * the failed thing happened.
 *
 * This file is the pure half: the catalogue of failures the UI
 * can report, the exact wording each one wears, and the small
 * decisions around them (whether a retry action makes sense;
 * whether a load counts as failed, partial, or fine). The
 * Android half is MainActivity's showErrorSnack, which renders
 * a notice as a Material Snackbar. Keeping the words here —
 * not scattered across call sites — is what makes them
 * provable on the JVM: no exception class name, no stack
 * trace, no raw English message ever reaches the screen,
 * because no call site composes its own error text at all.
 *
 * Wording rules (concept v3 holds for failures too: 盛らない・
 * 怖がらせない):
 * - Say what happened, in one short breath.
 * - Say the state of the user's data ("そのままです" /
 *   "前のままです") whenever a failure could be mistaken for
 *   a loss.
 * - Never blame, never alarm: a failure here is a pause, not
 *   a disaster — nothing in this app can destroy data, and
 *   the wording says exactly that much, no more.
 */
enum class ErrorKind {
    /** The scan itself could not read anything at all. */
    SCAN_FAILED,

    /** Some ranges of a scan / reload could not be read; what
     *  WAS read is shown as usual. */
    SCAN_PARTIAL,

    /** A reload after an action failed outright; the previous
     *  list stays on screen, unchanged. */
    RELOAD_FAILED,

    /** The OS trash dialog could not even be launched (the
     *  items are untouched). */
    TRASH_FAILED,

    /** The OS restore dialog could not be launched (the items
     *  stay in the trash). */
    UNTRASH_FAILED,

    /** The trash's contents could not be read at all. */
    TRASH_LIST_FAILED,

    /** Some of the trash's collections could not be read. */
    TRASH_LIST_PARTIAL,

    /** A small piece of app state (kept marks, settings) could
     *  not be saved; the previous value is what stands. */
    RECORD_SAVE_FAILED,

    /** The escape copies verified fine, but remembering them
     *  failed — the copies themselves exist. */
    ESCAPE_RECORD_SAVE_FAILED,

    /** The escape run stopped on something unexpected; the
     *  result sheet still reports what did and did not land. */
    ESCAPE_RUN_FAILED,

    /** The picked escape destination could not be remembered
     *  across restarts. */
    DESTINATION_SAVE_FAILED,
}

object ErrorMessages {

    /** The one text each failure wears. Short, plain, and —
     *  wherever a user could fear for their files — explicit
     *  that the data is untouched. */
    fun text(kind: ErrorKind): String = when (kind) {
        ErrorKind.SCAN_FAILED ->
            "読み取れませんでした。ファイルはそのままです"
        ErrorKind.SCAN_PARTIAL ->
            "一部の場所が読み取れませんでした。見えた分だけ表示しています"
        ErrorKind.RELOAD_FAILED ->
            "読み直しができませんでした。表示は前のままです"
        ErrorKind.TRASH_FAILED ->
            "ゴミ箱へ移せませんでした。ファイルはそのままです"
        ErrorKind.UNTRASH_FAILED ->
            "復元をはじめられませんでした。ゴミ箱の中のままです"
        ErrorKind.TRASH_LIST_FAILED ->
            "ゴミ箱の中身を読み取れませんでした"
        ErrorKind.TRASH_LIST_PARTIAL ->
            "ゴミ箱の一部が読み取れませんでした。見えた分だけ表示しています"
        ErrorKind.RECORD_SAVE_FAILED ->
            "記録を保存できませんでした。前の状態のままです"
        ErrorKind.ESCAPE_RECORD_SAVE_FAILED ->
            "コピーはできましたが、逃がし済みの記録を保存できませんでした"
        ErrorKind.ESCAPE_RUN_FAILED ->
            "逃がしが途中で止まりました。できた分だけ結果に残しています"
        ErrorKind.DESTINATION_SAVE_FAILED ->
            "逃がし先を保存できませんでした。次回また選んでください"
    }

    /**
     * Whether the Snackbar offers 「もう一度」. A retry is
     * offered only where re-running is both meaningful and
     * safe: reads (scan, trash listing) are pure reads, so
     * running them again can never double-apply anything.
     * Actions with side effects (trash moves, record saves,
     * escape runs) get NO retry button — the user re-decides
     * from the screen, where the state is visible, instead of
     * re-firing an action from a transient bar.
     */
    fun offersRetry(kind: ErrorKind): Boolean = when (kind) {
        ErrorKind.SCAN_FAILED,
        ErrorKind.SCAN_PARTIAL,
        ErrorKind.TRASH_LIST_FAILED,
        -> true
        else -> false
    }

    /** The retry action's label — one word, the same everywhere. */
    const val RETRY_LABEL = "もう一度"
}

/** How a multi-range load turned out, as one verdict the UI
 *  branches on. Pure, so the boundary cases are provable. */
enum class LoadVerdict { OK, PARTIAL, FAILED }

object LoadOutcomeLogic {

    /**
     * [attempted] ranges were queried; [failed] of them could
     * not be read. FAILED only when EVERY attempted range
     * failed — a load that read nothing may not dress up as an
     * empty result. PARTIAL when some ranges failed (whatever
     * was read is real, and is shown). OK when nothing failed,
     * including the degenerate no-ranges case.
     */
    fun verdict(attempted: Int, failed: Int): LoadVerdict = when {
        attempted > 0 && failed >= attempted -> LoadVerdict.FAILED
        failed > 0 -> LoadVerdict.PARTIAL
        else -> LoadVerdict.OK
    }
}
