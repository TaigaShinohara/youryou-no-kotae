package com.taigashinohara.youryounokotae

import android.animation.Animator
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.text.LineBreakConfig
import android.graphics.text.LineBreaker
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.button.MaterialButton
import com.google.android.material.R as MaterialR
import java.util.Locale

/**
 * The first-run pages (docs/ONBOARDING_v1.md): one claim a page, a
 * question answered on the next page, three steps, one thing to try,
 * and a last button that starts the real scan.
 *
 * Every picture is laid out in its finished form and motion only leads
 * up to it, so with animations off the page already says everything.
 */
@SuppressLint("ViewConstructor")
class OnboardingView(
    private val host: MainActivity,
    val state: OnboardingState,
    private val listener: Listener,
) : LinearLayout(host) {

    interface Listener {
        fun hasPermission(): Boolean
        fun onAskPermission()
        fun onWorry(worry: Worry)
        fun onLeave(tryLater: Boolean)
        fun onStartScan()
    }

    /** One page's views, and the motion that introduces them. */
    private class Page(val root: View, val heading: TextView) {
        var praise: TextView? = null
        var reset: (() -> Unit)? = null
        val entrance = mutableListOf<Animator>()
        var entered = false
    }

    var onPageChanged: (() -> Unit)? = null
    val canGoBack: Boolean get() = state.page > 0

    private var pages = OnboardingLogic.pages(state.worry)
    private var shown = reachable()
    private val bound = HashMap<Int, Page>()
    private val dots = DotsView(host, pages.size, host.colorOf(MaterialR.attr.colorPrimary),
        host.colorOf(MaterialR.attr.colorOutline))
    private val header = LinearLayout(host)
    private val back = ImageButton(host)
    private val pager = ViewPager2(host)
    private val adapter = PageAdapter()

    /** The move to the next page, held back while praise is read. */
    private var pending: Runnable? = null
    private var swallowTouch = false
    private var lastPraise = -1

    init {
        orientation = VERTICAL
        setBackgroundColor(host.colorOf(MaterialR.attr.colorSurface))
        buildHeader()
        state.page = state.page.coerceIn(0, shown - 1)
        pager.adapter = adapter
        // Pages opening up behind this one are not something to animate.
        (pager.getChildAt(0) as RecyclerView).itemAnimator = null
        pager.setCurrentItem(state.page, false)
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(position: Int, offset: Float, offsetPixels: Int) {
                dots.position = position + offset
            }

            override fun onPageSelected(position: Int) {
                bound[state.page]?.takeIf { state.page != position }?.let(::settle)
                state.page = position
                updateBack()
                onPageChanged?.invoke()
                post { enterCurrent() }
            }

            override fun onPageScrollStateChanged(scrollState: Int) {
                if (scrollState == ViewPager2.SCROLL_STATE_IDLE) enterCurrent()
            }
        })
        addView(pager, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        dots.position = state.page.toFloat()
        updateBack()
        setOnApplyWindowInsetsListener { _, insets ->
            setPadding(0, 0, 0, insets.getInsets(WindowInsets.Type.systemBars()).bottom)
            insets
        }
    }

    // ---- moving between pages -------------------------------------------------

    fun goBack() {
        cancelPending()
        if (canGoBack) moveTo(state.page - 1)
    }

    fun onPermissionGranted() {
        openGates()
        if (pages[state.page] == IntroPage.PERMISSION) moveTo(state.page + 1)
    }

    private fun reachable() =
        OnboardingLogic.reachable(state.worry, state.tried, listener.hasPermission())

    private fun openGates() {
        val now = reachable()
        val before = shown
        if (now <= before) return
        shown = now
        adapter.notifyItemRangeInserted(before, now - before)
    }

    private fun moveTo(page: Int) {
        openGates()
        if (page in 0 until shown) pager.setCurrentItem(page, host.motionEnabled())
    }

    private fun next() {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        moveTo(state.page + 1)
    }

    /** Answer the press here, leave time to read it, then move on.
     *  Nothing of the next page shows before that. */
    private fun praiseThen(lines: Int, move: () -> Unit) {
        if (pending != null) return
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        val words = resources.getStringArray(lines)
        lastPraise = OnboardingLogic.nextPraise(lastPraise, words.size)
        bound[state.page]?.praise?.apply {
            text = words[lastPraise]
            fadeIn(this, 0, 160).start()
        }
        val go = Runnable {
            pending = null
            move()
        }
        pending = go
        postDelayed(go, readingTime())
    }

    private fun readingTime(): Long {
        val manager = accessibility()
        if (manager.isTouchExplorationEnabled) return SPOKEN_MS
        return manager.getRecommendedTimeoutMillis(
            READ_MS.toInt(), AccessibilityManager.FLAG_CONTENT_TEXT,
        ).toLong()
    }

    private fun accessibility() = host.getSystemService(AccessibilityManager::class.java)

    private fun cancelPending() {
        pending?.let(::removeCallbacks)
        pending = null
    }

    /** A touch on the page while praise is up means "go on". The
     *  header keeps working: back and skip are never overridden. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val waiting = pending
            swallowTouch = waiting != null && event.y > header.bottom
            if (swallowTouch) {
                removeCallbacks(waiting)
                waiting?.run()
            }
        }
        return swallowTouch || super.dispatchTouchEvent(event)
    }

    override fun onDetachedFromWindow() {
        cancelPending()
        bound.values.forEach(::settle)
        super.onDetachedFromWindow()
    }

    private fun enterCurrent() {
        if (pager.scrollState != ViewPager2.SCROLL_STATE_IDLE) return
        val page = bound[state.page] ?: return
        if (page.entered) return
        page.entered = true
        page.reset?.invoke()
        page.entrance.forEach { it.start() }
        if (accessibility().isTouchExplorationEnabled) {
            page.heading.performAccessibilityAction(
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null,
            )
        }
    }

    /** Leaving a page finishes its motion where it was heading. */
    private fun settle(page: Page) {
        page.entrance.forEach { it.end() }
        page.entered = false
        page.entrance.clear()
    }

    // ---- header ---------------------------------------------------------------

    private fun buildHeader() {
        header.setBackgroundColor(host.colorOf(MaterialR.attr.colorPrimaryContainer))
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(dp(8), dp(4), dp(8), dp(4))
        back.apply {
            id = MainActivity.ID_INTRO_BACK
            setImageResource(R.drawable.ic_back)
            setColorFilter(host.colorOf(MaterialR.attr.colorOnSurface))
            background = null
            contentDescription = host.getString(R.string.intro_back)
            setOnClickListener { goBack() }
        }
        val skip = host.textButton(host.getString(R.string.intro_skip)).apply {
            id = MainActivity.ID_INTRO_SKIP
            // Narrow sides keep the word on one line at large text.
            setPadding(dp(12), paddingTop, dp(12), paddingBottom)
            maxLines = 1
            setOnClickListener {
                cancelPending()
                listener.onLeave(tryLater = false)
            }
        }
        // Equal sides keep the dots in the middle.
        header.addView(FrameLayout(host).apply { addView(back, FrameLayout.LayoutParams(dp(48), dp(48))) }, side())
        header.addView(dots, LayoutParams(dp(DotsView.WIDTH), dp(24)))
        header.addView(FrameLayout(host).apply {
            addView(skip, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END or Gravity.CENTER_VERTICAL))
        }, side())
        addView(header, LayoutParams(MATCH, WRAP))
    }

    private fun side() = LayoutParams(0, WRAP, 1f)

    private fun updateBack() {
        back.visibility = if (canGoBack) VISIBLE else INVISIBLE
    }

    // ---- pages ----------------------------------------------------------------

    private inner class PageAdapter : RecyclerView.Adapter<PageAdapter.Holder>() {
        inner class Holder(val box: FrameLayout) : RecyclerView.ViewHolder(box)

        override fun getItemCount() = shown
        override fun getItemViewType(position: Int) = position

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
            FrameLayout(host).apply { layoutParams = ViewGroup.LayoutParams(MATCH, MATCH) },
        )

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val page = build(pages[position])
            bound[position] = page
            holder.box.removeAllViews()
            holder.box.addView(page.root, FrameLayout.LayoutParams(MATCH, MATCH))
            if (position == state.page) holder.box.post { enterCurrent() }
        }

        override fun onViewRecycled(holder: Holder) {
            holder.box.removeAllViews()
        }
    }

    private fun build(page: IntroPage): Page = when (page) {
        IntroPage.HOOK -> {
            val character = character(CharacterMood.HEAVY)
            plain(R.string.intro_hook, R.string.intro_hook_sub, character, R.string.intro_hook_art) {
                listOf(animate(character, "pile", 0f, 1f, 1200))
            }
        }
        IntroPage.CHOICE -> choicePage()
        IntroPage.MATCH -> matchPage()
        IntroPage.IDENTITY -> identityPage()
        IntroPage.RESTORE -> {
            val item = tile(R.drawable.ic_kind_screenshot, MainActivity.Tile.PACKED, 80)
            val arrow = icon(R.drawable.ic_put_back)
            val art = row(sized(item, 80), sized(arrow, 40), sized(trash(96), 96))
            plain(R.string.intro_restore, R.string.intro_restore_sub, art, R.string.intro_restore_art) {
                listOf(
                    animate(item, "translationX", pic(128).toFloat(), 0f, 600),
                    fadeIn(item, 0, 300),
                )
            }
        }
        IntroPage.OMAKASE -> {
            val tiles = listOf(
                R.drawable.ic_kind_screenshot, R.drawable.ic_kind_installer, R.drawable.ic_kind_download,
            ).map { tile(it, MainActivity.Tile.PACKED, 56) }
            val done = ImageView(host).apply { setImageResource(R.drawable.ic_pick_on) }
            val bundle = row(*tiles.map { sized(it, 56) }.toTypedArray()).apply {
                background = card()
                setPadding(dp(16), dp(20), dp(16), dp(20))
            }
            val art = LinearLayout(host).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                addView(bundle, LayoutParams(WRAP, WRAP))
                addView(done, LayoutParams(dp(64), dp(64)))
            }
            plain(R.string.intro_omakase, R.string.intro_omakase_sub, art, R.string.intro_omakase_art) {
                tiles.mapIndexed { i, v ->
                    animate(v, "translationX", dp((i - 1) * 48).toFloat(), 0f, 500)
                } + fadeIn(done, 450, 200)
            }
        }
        IntroPage.STEP_SCAN -> stepPage(
            1, R.string.intro_step_scan, R.string.intro_step_scan_spoken,
            R.string.intro_step_scan_sub, R.string.intro_step_scan_art,
        ) { mock ->
            val button = host.styledText(
                host.getString(R.string.scan_action), R.style.TextAppearance_Youryou_ButtonFilled,
            ).apply {
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(18), dp(16), dp(18))
                background = GradientDrawable().apply {
                    setColor(host.colorOf(MaterialR.attr.colorPrimary))
                    cornerRadius = dp(20).toFloat()
                }
            }
            mock.addView(button, LayoutParams(MATCH, WRAP))
            listOf("scaleX", "scaleY").map {
                ObjectAnimator.ofFloat(button, it, 1f, 0.94f, 1f).apply { startDelay = 300; duration = 400 }
            }
        }
        IntroPage.STEP_LOOK -> stepPage(
            2, R.string.intro_step_look, R.string.intro_step_look_spoken,
            R.string.intro_step_look_sub, R.string.intro_step_look_art,
        ) { mock ->
            listOf(
                Triple(R.drawable.ic_kind_screenshot, MainActivity.Tile.PACKED, R.string.intro_mock_screenshot),
                Triple(R.drawable.ic_kind_installer, MainActivity.Tile.PACKED, R.string.intro_mock_installer),
                Triple(R.drawable.ic_kind_video, MainActivity.Tile.CHECK, R.string.intro_mock_video),
            ).mapIndexed { i, (icon, kind, name) ->
                val line = LinearLayout(host).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(tile(icon, kind, 40), LayoutParams(pic(40), pic(40)).apply { marginEnd = dp(12) })
                    addView(host.styledText(host.getString(name), R.style.TextAppearance_Youryou_TitleMedium))
                }
                mock.addView(line, LayoutParams(MATCH, WRAP).apply { topMargin = if (i == 0) 0 else dp(8) })
                fadeIn(line, 150L + i * 180, 220)
            }
        }
        IntroPage.STEP_TRASH -> stepPage(
            3, R.string.intro_step_trash, R.string.intro_step_trash_spoken,
            R.string.intro_step_trash_sub, R.string.intro_step_trash_art,
        ) { mock ->
            val item = tile(R.drawable.ic_kind_screenshot, MainActivity.Tile.PACKED, 48)
            mock.gravity = Gravity.CENTER_HORIZONTAL
            mock.addView(item, LayoutParams(pic(48), pic(48)))
            mock.addView(trash(72), LayoutParams(pic(72), pic(72)).apply { topMargin = dp(4) })
            listOf(animate(item, "translationY", -dp(32).toFloat(), 0f, 500), fadeIn(item, 0, 250))
        }
        IntroPage.TRY -> tryPage()
        IntroPage.RESULT -> {
            val light = character(CharacterMood.LIGHT)
            val before = character(CharacterMood.NORMAL).apply { alpha = 0f }
            val art = FrameLayout(host).apply {
                addView(before, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(light, FrameLayout.LayoutParams(MATCH, MATCH))
            }
            plain(
                R.string.intro_result, R.string.intro_result_sub, art, R.string.intro_result_art,
                staged = true, fixedHeight = true,
            ) { listOf(animate(before, "alpha", 1f, 0f, 500), animate(light, "alpha", 0f, 1f, 500)) }
        }
        IntroPage.FUTURE -> {
            val steps = listOf(
                CharacterMood.HEAVY to 64, CharacterMood.NORMAL to 80, CharacterMood.LIGHT to 120,
            ).map { (mood, size) -> character(mood) to size }
            val art = LinearLayout(host).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                steps.forEach { (view, size) -> 
                    // Wide enough for the shadow under each of them.
                    val wide = if (view.mood == CharacterMood.LIGHT) 1.33f else 1.09f
                    addView(view, LayoutParams((pic(size) * wide).toInt(), pic(size)))
                }
            }
            plain(R.string.intro_future, R.string.intro_future_sub, art, R.string.intro_future_art) {
                steps.mapIndexed { i, (view, _) -> fadeIn(view, i * 250L, 300) }
            }
        }
        IntroPage.PERMISSION -> permissionPage()
        IntroPage.START -> startPage()
    }

    private fun choicePage(): Page {
        val page = scaffold(
            R.string.intro_choice, null, character(CharacterMood.NORMAL), null, artHeight = dp(120),
        ) { actions ->
            val options = listOf(
                Option(Worry.FEAR, MainActivity.ID_INTRO_CHOICE_FEAR, R.string.intro_choice_fear),
                Option(Worry.EFFORT, MainActivity.ID_INTRO_CHOICE_EFFORT, R.string.intro_choice_effort),
                Option(Worry.UNSURE, MainActivity.ID_INTRO_CHOICE_UNSURE, R.string.intro_choice_unsure),
            )
            val buttons = options.map { option ->
                option to host.outlinedButton(host.getString(option.label)).apply {
                    id = option.id
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    minimumHeight = dp(64)
                    iconGravity = MaterialButton.ICON_GRAVITY_START
                    iconPadding = dp(12)
                    iconSize = dp(24)
                    iconTint = ColorStateList.valueOf(host.colorOf(MaterialR.attr.colorPrimary))
                    setIconResource(worryIcon(option.worry))
                }
            }
            fun mark() = buttons.forEach { (option, button) ->
                val on = option.worry == state.worry
                button.isSelected = on
                button.strokeWidth = dp(if (on) 3 else 1)
                button.backgroundTintList = ColorStateList.valueOf(
                    if (on) host.resColor(R.color.selected_row) else host.colorOf(MaterialR.attr.colorSurface),
                )
            }
            buttons.forEach { (option, button) ->
                button.setOnClickListener {
                    if (pending != null) return@setOnClickListener
                    val changed = state.worry != option.worry
                    state.worry = option.worry
                    mark()
                    bounce(button, 1.04f)
                    if (changed) {
                        listener.onWorry(option.worry)
                        pages = OnboardingLogic.pages(option.worry)
                        val after = IntroPage.CHOICE.ordinal + 1
                        if (shown > after) adapter.notifyItemRangeChanged(after, shown - after)
                    }
                    praiseThen(R.array.intro_praise_choice) { moveTo(state.page + 1) }
                }
                actions.addView(button, actionParams())
            }
            mark()
        }
        page.heading.contentDescription = host.getString(R.string.intro_choice_spoken)
        return page
    }

    private class Option(val worry: Worry, val id: Int, val label: Int)

    private fun worryIcon(worry: Worry?): Int = when (worry) {
        Worry.FEAR -> R.drawable.ic_kind_image
        Worry.EFFORT -> R.drawable.ic_kind_duplicate
        else -> R.drawable.ic_unsure
    }

    private fun matchPage(): Page {
        val (line, reason) = when (state.worry) {
            Worry.FEAR -> R.string.intro_match_fear to R.string.intro_match_fear_sub
            Worry.EFFORT -> R.string.intro_match_effort to R.string.intro_match_effort_sub
            else -> R.string.intro_match_unsure to R.string.intro_match_unsure_sub
        }
        val answer = tile(worryIcon(state.worry), MainActivity.Tile.PLAIN, 72)
        val character = character(CharacterMood.LIGHT)
        val art = row(sized(answer, 72), character to LayoutParams(pic(174), pic(132)))
        return plain(line, reason, art, R.string.intro_match_art, staged = true) {
            listOf(
                animate(answer, "translationX", -dp(40).toFloat(), 0f, 500),
                animate(character, "translationX", dp(40).toFloat(), 0f, 500),
            )
        }
    }

    private fun identityPage(): Page {
        val character = character(CharacterMood.NORMAL)
        val found = mutableListOf<View>()
        val tiles = LinearLayout(host).apply { gravity = Gravity.CENTER }
        listOf(
            R.drawable.ic_kind_image to false, R.drawable.ic_kind_screenshot to true,
            R.drawable.ic_kind_video to false, R.drawable.ic_kind_installer to true,
        ).forEach { (icon, free) ->
            val cell = FrameLayout(host)
            cell.addView(tile(icon, MainActivity.Tile.PLAIN, 48), FrameLayout.LayoutParams(MATCH, MATCH))
            if (free) {
                val yellow = tile(icon, MainActivity.Tile.PACKED, 48)
                cell.addView(yellow, FrameLayout.LayoutParams(MATCH, MATCH))
                found += yellow
            }
            tiles.addView(cell, LayoutParams(pic(48), pic(48)).apply { setMargins(dp(6), 0, dp(6), 0) })
        }
        val art = LinearLayout(host).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            addView(character, LayoutParams(MATCH, 0, 1f).apply { bottomMargin = dp(12) })
            addView(tiles, LayoutParams(MATCH, WRAP))
        }
        return plain(R.string.intro_identity, R.string.intro_identity_sub, art, R.string.intro_identity_art, fixedHeight = true) {
            listOf(ObjectAnimator.ofFloat(character, "lookPhase", 0f, -1f, 1f, 0f).apply { duration = 1400 }) +
                found.mapIndexed { i, v -> fadeIn(v, 450L + i * 450, 200) }
        }
    }

    private fun stepPage(
        number: Int, heading: Int, spoken: Int, support: Int, picture: Int,
        fill: (LinearLayout) -> List<Animator>,
    ): Page {
        // The same frame for all three, so only what changes moves.
        val mock = LinearLayout(host).apply {
            orientation = VERTICAL
            background = card()
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        val art = LinearLayout(host).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            addView(host.styledText(number.toString(), R.style.TextAppearance_Youryou_HeadlineLarge).apply {
                textSize = 40f
                gravity = Gravity.CENTER
            }, LayoutParams(MATCH, WRAP))
            addView(mock, LayoutParams(pic(240), WRAP))
        }
        val motion = fill(mock)
        return plain(heading, support, art, picture) { motion }.apply {
            this.heading.contentDescription = host.getString(spoken)
        }
    }

    private fun tryPage(): Page {
        val sample = tile(R.drawable.ic_kind_screenshot, MainActivity.Tile.PACKED, 72)
        val bin = trash(88)
        val art = LinearLayout(host).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            addView(
                host.styledText(host.getString(R.string.intro_try_sample), R.style.TextAppearance_Youryou_TitleMedium)
                    .apply { gravity = Gravity.CENTER },
                LayoutParams(MATCH, WRAP),
            )
            addView(sample, LayoutParams(pic(72), pic(72)).apply { setMargins(0, dp(8), 0, dp(24)) })
            addView(bin, LayoutParams(pic(88), pic(88)))
        }
        val page = scaffold(R.string.intro_try, null, art, R.string.intro_try_sample) { actions ->
            val go = host.filledButton(host.getString(R.string.intro_try_action), hero = true).apply {
                id = MainActivity.ID_INTRO_TRY
                setOnClickListener {
                    if (pending != null) return@setOnClickListener
                    state.tried = true
                    bounce(this, 1.03f)
                    animate(sample, "translationY", 0f, pic(100).toFloat(), 320).start()
                    ObjectAnimator.ofFloat(sample, "alpha", 1f, 0f).apply {
                        startDelay = 220
                        duration = 100
                        start()
                    }
                    praiseThen(R.array.intro_praise_try) { moveTo(state.page + 1) }
                }
            }
            actions.addView(go, actionParams())
            actions.addView(host.textButton(host.getString(R.string.intro_try_later)).apply {
                id = MainActivity.ID_INTRO_TRY_LATER
                setOnClickListener {
                    if (pending == null) listener.onLeave(tryLater = true)
                }
            }, quietParams())
        }
        page.reset = {
            sample.translationY = 0f
            sample.alpha = 1f
            page.praise?.text = ""
        }
        return page
    }

    /** A plain request: no praise, no motion. */
    private fun permissionPage(): Page {
        val art = row(
            sized(tile(R.drawable.ic_kind_image, MainActivity.Tile.PLAIN, 88), 88),
            sized(tile(R.drawable.ic_kind_video, MainActivity.Tile.PLAIN, 88), 88),
        )
        return scaffold(
            R.string.intro_permission_line, R.string.intro_permission_body, art, R.string.intro_permission_art,
        ) { actions ->
            actions.addView(host.filledButton(host.getString(R.string.intro_allow), hero = true).apply {
                id = MainActivity.ID_PERMISSION_GRANT
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    if (listener.hasPermission()) onPermissionGranted() else listener.onAskPermission()
                }
            }, actionParams())
            actions.addView(host.textButton(host.getString(R.string.intro_later)).apply {
                id = MainActivity.ID_INTRO_LATER
                setOnClickListener { listener.onLeave(tryLater = false) }
            }, quietParams())
        }
    }

    private fun startPage(): Page {
        val character = character(CharacterMood.NORMAL)
        val support = when (state.worry) {
            Worry.FEAR -> R.string.intro_start_sub_fear
            Worry.EFFORT -> R.string.intro_start_sub_effort
            else -> R.string.intro_start_sub_unsure
        }
        return scaffold(R.string.intro_start, support, character, R.string.intro_start_art, praises = true) { actions ->
            actions.addView(host.filledButton(host.getString(R.string.scan_action), hero = true).apply {
                id = MainActivity.ID_SCAN_BUTTON
                setOnClickListener {
                    if (pending != null) return@setOnClickListener
                    ObjectAnimator.ofFloat(character, "translationY", 0f, -dp(16).toFloat(), 0f).apply {
                        duration = 600
                        start()
                    }
                    praiseThen(R.array.intro_praise_start) { listener.onStartScan() }
                }
            }, actionParams())
        }
    }

    // ---- the shared page frame --------------------------------------------------

    /** A page that is only read: its one button moves on. [staged]
     *  results arrive in order — line, picture, reason. */
    private fun plain(
        heading: Int, support: Int, art: View, picture: Int, staged: Boolean = false,
        fixedHeight: Boolean = art is CharacterView,
        motion: () -> List<Animator>,
    ): Page {
        lateinit var reason: TextView
        val page = scaffold(
            heading, support, art, picture, fixedHeight = fixedHeight, onSupport = { reason = it },
        ) { actions ->
            actions.addView(host.filledButton(host.getString(R.string.intro_next), hero = true).apply {
                id = MainActivity.ID_INTRO_NEXT
                setOnClickListener {
                    bounce(this, 0.97f)
                    next()
                }
            }, actionParams())
        }
        if (!host.motionEnabled()) return page
        val entrance = motion()
        page.entrance += entrance
        if (staged) {
            entrance.forEach { it.startDelay += STAGGER_MS }
            page.entrance += fadeIn(page.heading, 0, 200)
            page.entrance += fadeIn(art, STAGGER_MS, 200)
            page.entrance += fadeIn(reason, STAGGER_MS * 2, 200)
        }
        // Hold the first frame until the page has arrived.
        // A copy sets it: seeking the animator itself drops its delay.
        page.entrance.forEach { (it.clone() as ObjectAnimator).setCurrentFraction(0f) }
        return page
    }

    /** Picture on the tinted face, then the claim, one supporting
     *  line, and the actions, always in reach under the scroll. */
    private fun scaffold(
        heading: Int, support: Int?, art: View, picture: Int?,
        artHeight: Int = pic(200),
        praises: Boolean = support == null,
        fixedHeight: Boolean = art is CharacterView,
        onSupport: (TextView) -> Unit = {},
        fill: (LinearLayout) -> Unit,
    ): Page {
        val edge = resources.getDimensionPixelSize(R.dimen.screen_padding)
        val panel = FrameLayout(host).apply {
            background = GradientDrawable().apply {
                setColor(host.colorOf(MaterialR.attr.colorPrimaryContainer))
                val r = resources.getDimension(R.dimen.radius_large)
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
            }
            setPadding(edge, dp(8), edge, dp(20))
            addView(art, FrameLayout.LayoutParams(
                MATCH, if (fixedHeight) artHeight else WRAP,
                Gravity.CENTER,
            ))
            minimumHeight = artHeight + dp(28)
        }
        // The words inside a picture are part of the picture.
        art.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        if (picture == null) {
            panel.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else {
            panel.contentDescription = host.getString(picture)
        }

        val title = host.styledText(host.getString(heading), R.style.TextAppearance_Youryou_HeadlineLarge).apply {
            id = View.generateViewId()
            gravity = Gravity.CENTER
            isAccessibilityHeading = true
            breakByPhrase()
            // The lines are broken by hand; with large text, step down
            // just enough that none of them breaks again.
            val room = resources.displayMetrics.widthPixels - edge * 2f
            val widest = text.split("\n").maxOf { paint.measureText(it) }
            if (widest > room) {
                setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize * maxOf(room / widest * 0.99f, 0.7f))
            }
        }
        val column = LinearLayout(host).apply {
            orientation = VERTICAL
            addView(panel, LayoutParams(MATCH, 0, 1f))
            addView(title, LayoutParams(MATCH, WRAP).apply { setMargins(edge, dp(20), edge, 0) })
        }
        var above = title.id
        if (support != null) {
            val line = host.styledText(host.getString(support), R.style.TextAppearance_Youryou_BodyLarge).apply {
                id = View.generateViewId()
                gravity = Gravity.CENTER
                breakByPhrase()
            }
            above = line.id
            onSupport(line)
            column.addView(line, LayoutParams(MATCH, WRAP).apply { setMargins(edge, dp(8), edge, dp(8)) })
        }
        panel.accessibilityTraversalAfter = above
        val actions = LinearLayout(host).apply {
            orientation = VERTICAL
            setPadding(edge, dp(8), edge, dp(16))
        }
        val root = LinearLayout(host).apply {
            orientation = VERTICAL
            addView(ScrollView(host).apply {
                isFillViewport = true
                addView(column, FrameLayout.LayoutParams(MATCH, WRAP))
            }, LayoutParams(MATCH, 0, 1f))
            addView(actions, LayoutParams(MATCH, WRAP))
        }
        val page = Page(root, title)
        if (praises) {
            // Its room is kept from the start, so nothing jumps.
            val praise = host.styledText("", R.style.TextAppearance_Youryou_TitleMedium).apply {
                id = MainActivity.ID_INTRO_PRAISE
                gravity = Gravity.CENTER
                minLines = 1
                accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
                breakByPhrase()
            }
            page.praise = praise
            column.addView(praise, LayoutParams(MATCH, WRAP).apply { setMargins(edge, dp(8), edge, dp(4)) })
        }
        fill(actions)
        return page
    }

    private fun actionParams() = LayoutParams(MATCH, WRAP).apply { setMargins(0, dp(4), 0, dp(4)) }

    private fun quietParams() = LayoutParams(WRAP, WRAP).apply { gravity = Gravity.CENTER_HORIZONTAL }

    /** Japanese lines break between phrases, not inside a word. */
    private fun TextView.breakByPhrase() {
        // Even lines, so no line is left holding a lone word ending.
        breakStrategy = LineBreaker.BREAK_STRATEGY_BALANCED
        if (Build.VERSION.SDK_INT >= 33) {
            // Phrases are only recognised in text marked as Japanese,
            // and the app is Japanese whatever the device language is.
            textLocale = Locale.JAPANESE
            setLineBreakWordStyle(LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE)
        }
    }

    // ---- pictures ---------------------------------------------------------------

    private fun character(mood: CharacterMood) = CharacterView(host).apply {
        id = MainActivity.ID_CHARACTER
        this.mood = mood
    }

    private fun icon(res: Int) = ImageView(host).apply {
        setImageResource(res)
        setColorFilter(host.colorOf(MaterialR.attr.colorOnSurfaceVariant))
        scaleType = ImageView.ScaleType.CENTER_INSIDE
    }

    /** The app's own tile. [size] is the side it is laid out at, so
     *  the icon can grow with it. */
    private fun tile(res: Int, kind: MainActivity.Tile, size: Int) = host.tileView(res, kind).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        val inset = pic(size) / 4
        setPadding(inset, inset, inset, inset)
    }

    private fun trash(size: Int) = tile(R.drawable.ic_nav_freed, MainActivity.Tile.CHECK, size).apply {
        // Not something to free, so not the luggage outline.
        background = card()
        setColorFilter(host.colorOf(MaterialR.attr.colorOnSurface))
    }

    private fun card() = GradientDrawable().apply {
        setColor(host.colorOf(MaterialR.attr.colorSurface))
        cornerRadius = resources.getDimension(R.dimen.radius_medium)
    }

    private fun sized(view: View, size: Int) = view to LayoutParams(pic(size), pic(size))

    private fun row(vararg cells: Pair<View, LayoutParams>) = LinearLayout(host).apply {
        gravity = Gravity.CENTER
        cells.forEach { (view, params) ->
            addView(view, params.apply { setMargins(dp(6), 0, dp(6), 0) })
        }
    }

    // ---- motion -----------------------------------------------------------------

    private fun animate(view: View, property: String, from: Float, to: Float, ms: Long) =
        ObjectAnimator.ofFloat(view, property, from, to).apply {
            duration = ms
            interpolator = DecelerateInterpolator()
        }

    private fun fadeIn(view: View, delay: Long, ms: Long) =
        animate(view, "alpha", 0f, 1f, ms).apply { startDelay = delay }

    private fun bounce(view: View, peak: Float) = listOf("scaleX", "scaleY").forEach {
        ObjectAnimator.ofFloat(view, it, 1f, peak, 1f).apply { duration = 240 }.start()
    }

    private fun dp(v: Int) = host.dp(v)

    /** Picture sizes are drawn for a 360dp-wide screen; a tall and
     *  wider one has room for them to grow. */
    private fun pic(v: Int): Int {
        val screen = resources.configuration
        if (screen.screenHeightDp < 780) return dp(v)
        return dp((v * ((screen.screenWidthDp - 40) / 320f).coerceIn(1f, 1.3f)).toInt())
    }

    /** Five dots at most: where you are, and that there is more —
     *  never how much more. Decorative, so not spoken. */
    @SuppressLint("ViewConstructor")
    private class DotsView(
        context: Context, private val total: Int, private val on: Int, private val off: Int,
    ) : View(context) {
        var position = 0f
            set(value) {
                field = value
                invalidate()
            }

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onDraw(canvas: Canvas) {
            val d = resources.displayMetrics.density
            val start = OnboardingLogic.dotWindowStart(position, total)
            val last = OnboardingLogic.MAX_DOTS - 1
            for (i in 0 until total) {
                val slot = i - start
                if (slot <= -1f || slot >= last + 1f) continue
                val near = (1f - kotlin.math.abs(i - position)).coerceIn(0f, 1f)
                // An edge dot with more behind it is the smallest.
                val more = slot < 0.5f && start > 0.01f ||
                    slot > last - 0.5f && start < total - OnboardingLogic.MAX_DOTS - 0.01f
                val size = d * (if (more) 5f else 8f)
                val width = size + near * 10f * d
                val x = (slot + 0.5f) * STEP * d
                paint.color = androidx.core.graphics.ColorUtils.blendARGB(off, on, near)
                val outside = maxOf(-slot, slot - last, 0f)
                paint.alpha = (255 * (1f - outside)).toInt()
                val y = height / 2f
                canvas.drawRoundRect(
                    x - width / 2, y - size / 2, x + width / 2, y + size / 2, size / 2, size / 2, paint,
                )
            }
        }

        companion object {
            const val STEP = 18
            const val WIDTH = STEP * OnboardingLogic.MAX_DOTS
        }
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        /** Press to page turn: long enough to read one line. */
        const val READ_MS = 1100L
        const val SPOKEN_MS = 3500L
        const val STAGGER_MS = 160L
    }
}
