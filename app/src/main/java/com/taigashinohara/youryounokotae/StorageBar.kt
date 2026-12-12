package com.taigashinohara.youryounokotae

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import kotlin.math.roundToInt

/**
 * Storage made visible (v0.8, user request 2026-12-02): the Now
 * screen shows the device storage as one figure — how much is used,
 * and which part of that the omakase set could free — and the Detail
 * and Freed screens borrow the same proportion language.
 *
 * The numbers stay subordinate, per concept v3: the figure is the
 * hero on Now and the numbers ride along small in one caption.
 * Since v0.15 (the user's on-device request) the caption states
 * real GB amounts instead of percents — "使用中 ○GB / 全体 ○GB" —
 * because a percent alone never told the user how much room they
 * actually have. The concept's ban was on a candidate TOTAL as an
 * inflated headline; the storage's own measured usage is a fact,
 * and the caption stays small under the bar (the hero hierarchy of
 * v0.14 is unchanged). See docs/FIX_v0.15.md and the note added to
 * docs/CONCEPT_v3.md. All math lives in [StorageLogic] as pure
 * functions so the ratios — including the failure fallbacks — are
 * unit-tested without a device.
 */
object StorageLogic {

    /**
     * The three shares of the device storage that the Now figure
     * draws. Invariants: every ratio is within 0.0–1.0, and
     * usedRatio + freeRatio == 1.0 (the freeable part is a slice OF
     * the used part, never added on top).
     */
    data class Shares(
        val totalBytes: Long,
        val usedBytes: Long,
        val freeableBytes: Long,
        val usedRatio: Double,
        val freeableRatio: Double,
    ) {
        val freeRatio: Double get() = 1.0 - usedRatio
    }

    /**
     * Build the shares from measured bytes (StatFs). Returns null
     * when the total cannot be read (total <= 0): the caller then
     * shows no figure at all rather than a made-up one. The freeable
     * amount is clamped into the used amount — omakase can only free
     * what is actually stored — and the used amount into the total.
     */
    fun shares(totalBytes: Long, usedBytes: Long, freeableBytes: Long): Shares? {
        if (totalBytes <= 0L) return null
        val used = usedBytes.coerceIn(0L, totalBytes)
        val freeable = freeableBytes.coerceIn(0L, used)
        return Shares(
            totalBytes = totalBytes,
            usedBytes = used,
            freeableBytes = freeable,
            usedRatio = used.toDouble() / totalBytes.toDouble(),
            freeableRatio = freeable.toDouble() / totalBytes.toDouble(),
        )
    }

    /** A ratio as a whole percent (0–100). Kept as a ratio utility;
     *  the Now caption no longer speaks in percents (v0.15). */
    fun percentOf(ratio: Double): Int =
        (ratio.coerceIn(0.0, 1.0) * 100).roundToInt()

    /**
     * The Now figure's caption (v0.15): real amounts, in the app's
     * one size format ([CandidateLogic.formatSize], so the caption
     * reads exactly like every card and total in the app) —
     * 「使用中 62.0 GB / 全体 100.0 GB」, plus the freeable amount
     * when omakase actually has something to free. The total is the
     * StatFs data volume's total: the honest measured whole this
     * app can see, which can differ from the capacity printed in
     * the device settings (recorded in docs/FIX_v0.15.md).
     */
    fun storageCaption(shares: Shares): String {
        val base = "使用中 ${CandidateLogic.formatSize(shares.usedBytes)}" +
            " / 全体 ${CandidateLogic.formatSize(shares.totalBytes)}"
        return if (shares.freeableBytes > 0) {
            "$base　おまかせで空けられる分 約${CandidateLogic.formatSize(shares.freeableBytes)}"
        } else {
            base
        }
    }

    /** The bar's spoken form (v0.15): the same GB facts as the
     *  caption — accessibility hears what the eye reads, never a
     *  second, percent-based account of the same bar. */
    fun storageDescription(shares: Shares): String {
        val base = "ストレージ：使用中${CandidateLogic.formatSize(shares.usedBytes)}" +
            "（全体${CandidateLogic.formatSize(shares.totalBytes)}）"
        return if (shares.freeableBytes > 0) {
            "$base、おまかせで空けられる分は約${CandidateLogic.formatSize(shares.freeableBytes)}"
        } else {
            base
        }
    }

    /**
     * part / whole as a 0.0–1.0 share, for the relative bars on the
     * Detail and Freed screens. A non-positive whole (nothing to
     * compare against) reads as 0, never as a crash or a full bar.
     */
    fun shareOf(partBytes: Long, wholeBytes: Long): Double {
        if (wholeBytes <= 0L || partBytes <= 0L) return 0.0
        return (partBytes.toDouble() / wholeBytes.toDouble()).coerceIn(0.0, 1.0)
    }
}

/**
 * The Now screen's storage figure: one rounded horizontal bar over
 * the whole device storage. From the left, the used part (primary);
 * the slice of it that omakase could free sits at the used part's
 * right edge in tertiary, so it reads as "this much of what is stored
 * can become free"; the rest is free space (surfaceVariant track).
 * Colors are M3 roles only — dark theme and Dynamic Color follow.
 */
class StorageBarView(context: Context) : View(context) {

    var shares: StorageLogic.Shares? = null
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clipPath = Path()
    private val clipRect = RectF()
    private var lastW = 0f
    private var lastH = 0f
    private var colorsResolved = false
    private var surfaceVariantColor = 0
    private var primaryColor = 0
    private var tertiaryColor = 0
    private var onTertiaryColor = 0
    private var surfaceColor = 0

    private fun role(attr: Int): Int = MaterialColors.getColor(this, attr, 0)

    private fun ensureColors() {
        if (colorsResolved) return
        surfaceVariantColor = role(MaterialR.attr.colorSurfaceVariant)
        primaryColor = role(MaterialR.attr.colorPrimary)
        tertiaryColor = role(MaterialR.attr.colorTertiary)
        onTertiaryColor = role(MaterialR.attr.colorOnTertiary)
        surfaceColor = role(MaterialR.attr.colorSurface)
        colorsResolved = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        colorsResolved = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = shares ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        ensureColors()
        if (w != lastW || h != lastH) {
            lastW = w
            lastH = h
            val radius = h / 2f
            clipPath.reset()
            clipRect.set(0f, 0f, w, h)
            clipPath.addRoundRect(clipRect, radius, radius, Path.Direction.CW)
        }

        // Clip to the pill shape, then lay plain segment rects down:
        // free space is the base, used paints over it from the left,
        // and the freeable slice caps the used part's right edge.
        canvas.save()
        canvas.clipPath(clipPath)
        paint.style = Paint.Style.FILL
        paint.color = surfaceVariantColor
        canvas.drawRect(0f, 0f, w, h, paint)
        val usedRight = (w * s.usedRatio).toFloat()
        paint.color = primaryColor
        canvas.drawRect(0f, 0f, usedRight, h, paint)
        if (s.freeableRatio > 0.0) {
            val freeableLeft = (w * (s.usedRatio - s.freeableRatio)).toFloat()
            paint.color = tertiaryColor
            canvas.drawRect(freeableLeft, 0f, usedRight, h, paint)
            // Shape cues (v0.14, meaningful audit M1): the freeable
            // slice must not be told apart from the used part by hue
            // alone — in the seed scheme primary and tertiary sit at
            // nearly equal luminance (measured 1.01:1), and under
            // Dynamic Color the hue is the wallpaper's choice anyway.
            // Diagonal stripes in onTertiary pattern the slice, and
            // a surface-colored gap line cuts its left boundary, so
            // the distinction survives any palette and any color
            // vision. The caption and the content description keep
            // naming the same fact in words.
            canvas.save()
            canvas.clipRect(freeableLeft, 0f, usedRight, h)
            paint.color = onTertiaryColor
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = h * 0.14f
            val spacing = h * 0.55f
            var x = freeableLeft - h
            while (x < usedRight + h) {
                canvas.drawLine(x, h + paint.strokeWidth, x + h, -paint.strokeWidth, paint)
                x += spacing
            }
            canvas.restore()
            paint.style = Paint.Style.FILL
            paint.color = surfaceColor
            val gap = maxOf(2f, h * 0.08f)
            canvas.drawRect(freeableLeft - gap / 2f, 0f, freeableLeft + gap / 2f, h, paint)
        }
        canvas.restore()
    }
}

/**
 * A single proportion as a thin rounded bar — the shared visual
 * vocabulary for "how big compared to the biggest sibling" on the
 * Detail rows/cards and the Freed screen's two amounts. The fill is
 * data ink, not an action: since v0.14 (meaningful audit M5) it
 * uses the secondary role, so primary stays the color of things
 * that can be pressed. The track is surfaceVariant.
 */
class ProportionBarView(context: Context) : View(context) {

    var fraction: Double = 0.0
        set(value) {
            field = value.coerceIn(0.0, 1.0)
            // L3: the bar is drawn only, so TalkBack would skip it
            // silently. Name its share; the text beside it says what it is.
            contentDescription = "割合 ${Math.round(field * 100)}%"
            invalidate()
        }

    /** M3 color attribute for the fill; resolved at draw time so the
     *  theme and Dynamic Color apply. */
    var fillAttr: Int = MaterialR.attr.colorSecondary
        set(value) {
            if (field != value) {
                field = value
                colorsResolved = false
                invalidate()
            }
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private var colorsResolved = false
    private var trackColor = 0
    private var fillColor = 0

    private fun role(attr: Int): Int = MaterialColors.getColor(this, attr, 0)

    private fun ensureColors() {
        if (colorsResolved) return
        trackColor = role(MaterialR.attr.colorSurfaceVariant)
        fillColor = role(fillAttr)
        colorsResolved = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        colorsResolved = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        ensureColors()
        val radius = h / 2f
        paint.color = trackColor
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, radius, radius, paint)
        val fillRight = (w * fraction).toFloat()
        if (fillRight > 0f) {
            paint.color = fillColor
            if (fraction >= FULL_FRACTION) {
                // At 100% (v0.14, meaningful audit M5): a full-width,
                // full-height fill is indistinguishable from a
                // decorative divider line — and the biggest sibling
                // ALWAYS renders at 100%, so the bar's meaning died
                // exactly where it mattered most. The fill keeps a
                // bar's body instead: full length, reduced height,
                // the track visible above and below it.
                val fh = h * FULL_HEIGHT_RATIO
                val top = (h - fh) / 2f
                rect.set(0f, top, maxOf(fillRight, fh), top + fh)
                canvas.drawRoundRect(rect, fh / 2f, fh / 2f, paint)
            } else {
                // The fill is its own pill; a short fill still gets
                // a full round cap.
                rect.set(0f, 0f, maxOf(fillRight, h), h)
                canvas.drawRoundRect(rect, radius, radius, paint)
            }
        }
    }

    companion object {
        /** At or above this fraction the fill renders in the
         *  reduced-height "still a bar" form (see onDraw). */
        const val FULL_FRACTION = 0.999
        /** Height ratio of the 100% fill against the track. */
        const val FULL_HEIGHT_RATIO = 0.62f
    }
}
