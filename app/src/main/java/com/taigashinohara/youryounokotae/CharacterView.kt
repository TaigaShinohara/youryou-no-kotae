package com.taigashinohara.youryounokotae

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors

/**
 * The zen character (concept v3): drawn only from Canvas shapes — no
 * image assets, same policy as MacSouji's SwiftUI-shape character.
 * A round body, a head with ears, a face, and — beside it — suitcases
 * whose count is the candidate total (heavy = three suitcases and a
 * sweat drop, normal = one suitcase, light = no luggage, sitting on a
 * cushion, eyes closed). The face and the suitcase handles are what
 * make the figure a companion rather than a pair of placeholder shapes.
 * The character is the app's identity, so its colors are pinned
 * resources (values / values-night): a teal body, and yellow luggage
 * — the same yellow that marks "can be freed" everywhere else.
 */
class CharacterView(context: Context) : View(context) {

    var mood: CharacterMood = CharacterMood.LIGHT
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Where the eyes are looking, -1 (left) to +1 (right) (v0.16).
     * The scanning screen animates this so the companion is visibly
     * SEARCHING while the scan reads — the motion means something
     * (pleasant-motion principle 1), it is not decoration. At the
     * default 0 the drawing is exactly what it has always been;
     * only the scanning screen ever sets it.
     */
    var lookPhase: Float = 0f
        set(value) {
            field = value.coerceIn(-1f, 1f)
            invalidate()
        }

    /**
     * How much of the heavy pile has landed, 0 (none) to 1 (all
     * three). Only the first onboarding page moves it, to show
     * luggage building up; at the default the drawing is unchanged.
     */
    var pile: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val boxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val auxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private var colorsResolved = false
    private var cushionColor = 0
    private var cheekColor = 0
    private var handleColor = 0
    private var beltColor = 0
    private var primaryColor = 0
    private var shadowColor = 0
    private var highlightColor = 0

    private fun role(attr: Int): Int = MaterialColors.getColor(this, attr, 0)

    private fun pinned(res: Int): Int = androidx.core.content.ContextCompat.getColor(context, res)

    private fun ensureColors() {
        if (colorsResolved) return
        bodyPaint.color = pinned(R.color.character_body)
        linePaint.color = pinned(R.color.character_line)
        facePaint.color = linePaint.color
        boxPaint.color = pinned(R.color.luggage)
        beltColor = pinned(R.color.luggage_line)
        handleColor = pinned(R.color.luggage_handle)
        cheekColor = pinned(R.color.character_cheek)
        shadowColor = pinned(R.color.character_ground)
        cushionColor = role(MaterialR.attr.colorSurface)
        primaryColor = role(MaterialR.attr.colorPrimary)
        highlightColor = role(MaterialR.attr.colorSurface)
        colorsResolved = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        colorsResolved = false
    }

    /** A small suitcase: rounded body, a handle, and two belts.
     *  The handle is what stops the luggage reading as a bare square. */
    private fun drawSuitcase(canvas: Canvas, left: Float, top: Float, size: Float) {
        val bodyTop = top + size * 0.2f
        val radius = size * 0.18f
        boxStroke.color = handleColor
        rect.set(left + size * 0.33f, top, left + size * 0.67f, top + size * 0.4f)
        canvas.drawRoundRect(rect, size * 0.1f, size * 0.1f, boxStroke)
        rect.set(left, bodyTop, left + size, top + size)
        canvas.drawRoundRect(rect, radius, radius, boxPaint)
        boxStroke.color = beltColor
        canvas.drawRoundRect(rect, radius, radius, boxStroke)
        for (x in floatArrayOf(0.27f, 0.73f)) {
            canvas.drawLine(left + size * x, bodyTop, left + size * x, top + size, boxStroke)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        ensureColors()
        // Luggage stands on the right; shift the figure left by half of
        // it so the pair sits in the middle.
        val boxSize = h * 0.24f
        val cx = w / 2f - if (mood == CharacterMood.LIGHT) 0f else boxSize * 0.5f
        val groundY = h * 0.88f
        linePaint.strokeWidth = (h * 0.016f).coerceAtLeast(2f)
        boxStroke.strokeWidth = (h * 0.015f).coerceAtLeast(2f)

        // A soft shadow, so the figure sits on the page.
        auxPaint.color = shadowColor
        rect.set(cx - h * 0.46f, groundY - h * 0.03f, cx + h * 0.66f, groundY + h * 0.05f)
        canvas.drawOval(rect, auxPaint)

        // Cushion (light mood only): the character sits and rests.
        if (mood == CharacterMood.LIGHT) {
            auxPaint.color = cushionColor
            rect.set(cx - h * 0.4f, groundY - h * 0.06f, cx + h * 0.4f, groundY + h * 0.03f)
            canvas.drawOval(rect, auxPaint)
        }

        // Body: a calm oval. Heavy luggage squashes it a little wider.
        val bodyR = h * 0.27f
        val bodyCy = groundY - bodyR * 0.85f
        val wide = if (mood == CharacterMood.HEAVY) 1.16f else 1.02f
        val tall = if (mood == CharacterMood.HEAVY) 0.92f else 1f
        rect.set(
            cx - bodyR * wide,
            bodyCy - bodyR * tall,
            cx + bodyR * wide,
            bodyCy + bodyR * tall,
        )
        canvas.drawOval(rect, bodyPaint)
        canvas.drawOval(rect, linePaint)

        // Head, with ears peeking out behind it.
        val headR = h * 0.18f
        val headCy = bodyCy - bodyR * tall - headR * 0.42f
        val earR = headR * 0.32f
        val earY = headCy - headR * 0.05f
        canvas.drawCircle(cx - headR * 0.95f, earY, earR, bodyPaint)
        canvas.drawCircle(cx + headR * 0.95f, earY, earR, bodyPaint)
        canvas.drawCircle(cx - headR * 0.95f, earY, earR, linePaint)
        canvas.drawCircle(cx + headR * 0.95f, earY, earR, linePaint)
        canvas.drawCircle(cx, headCy, headR, bodyPaint)
        canvas.drawCircle(cx, headCy, headR, linePaint)

        // Cheeks: a quiet warm spot, never a warning color.
        auxPaint.color = cheekColor
        canvas.drawCircle(cx - headR * 0.46f, headCy + headR * 0.28f, headR * 0.16f, auxPaint)
        canvas.drawCircle(cx + headR * 0.46f, headCy + headR * 0.28f, headR * 0.16f, auxPaint)

        // Eyes: closed arcs when light (resting), open dots otherwise.
        // While searching (v0.16) both eyes drift with [lookPhase].
        val eyeY = headCy - headR * 0.06f
        val eyeDx = headR * 0.38f
        val lookShift = lookPhase * headR * 0.28f
        if (mood == CharacterMood.LIGHT) {
            val r = headR * 0.24f
            rect.set(cx - eyeDx - r + lookShift, eyeY - r * 0.7f, cx - eyeDx + r + lookShift, eyeY + r * 0.7f)
            canvas.drawArc(rect, 200f, 140f, false, linePaint)
            rect.set(cx + eyeDx - r + lookShift, eyeY - r * 0.7f, cx + eyeDx + r + lookShift, eyeY + r * 0.7f)
            canvas.drawArc(rect, 200f, 140f, false, linePaint)
        } else {
            val r = headR * 0.13f
            canvas.drawCircle(cx - eyeDx + lookShift, eyeY, r, facePaint)
            canvas.drawCircle(cx + eyeDx + lookShift, eyeY, r, facePaint)
            auxPaint.color = highlightColor
            val glint = r * 0.38f
            canvas.drawCircle(cx - eyeDx + lookShift - r * 0.28f, eyeY - r * 0.28f, glint, auxPaint)
            canvas.drawCircle(cx + eyeDx + lookShift - r * 0.28f, eyeY - r * 0.28f, glint, auxPaint)
        }
        // A small smile, so the line reads as a mouth.
        val smile = headR * 0.34f
        rect.set(cx - smile, headCy + headR * 0.18f, cx + smile, headCy + headR * 0.72f)
        canvas.drawArc(rect, 15f, 150f, false, linePaint)

        // Short arms, so the oval is a body.
        val armY = bodyCy + bodyR * 0.05f
        canvas.drawLine(
            cx - bodyR * wide, armY,
            cx - bodyR * wide - h * 0.07f, armY + h * 0.09f,
            linePaint,
        )
        canvas.drawLine(
            cx + bodyR * wide * 0.72f, armY,
            cx + bodyR * wide * 0.72f + h * 0.05f, armY + h * 0.05f,
            linePaint,
        )

        // Luggage beside the body: its amount IS the state.
        val luggageX = cx + bodyR * wide + h * 0.03f
        when (mood) {
            CharacterMood.HEAVY -> {
                for (i in 0 until 3) {
                    val landed = (pile * 3f - i).coerceIn(0f, 1f)
                    if (landed == 0f) continue
                    drawSuitcase(
                        canvas,
                        luggageX + if (i == 2) boxSize * 0.08f else 0f,
                        groundY - boxSize * (1f + 0.96f * i) - (1f - landed) * h * 0.2f,
                        boxSize,
                    )
                }
                // Sweat drop: this much luggage is an effort.
                auxPaint.color = primaryColor
                canvas.drawCircle(cx + headR * 1.35f, headCy - headR * 0.55f, headR * 0.14f, auxPaint)
            }
            CharacterMood.NORMAL -> drawSuitcase(canvas, luggageX, groundY - boxSize, boxSize)
            CharacterMood.LIGHT -> Unit
        }
    }
}
