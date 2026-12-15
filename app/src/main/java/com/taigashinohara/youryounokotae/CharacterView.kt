package com.taigashinohara.youryounokotae

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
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
 * Colors come from M3 roles, so dark theme and Dynamic Color follow
 * automatically — with ONE exception since v0.15: the body's fill is
 * the pinned resource color [R.color.character_body] (the seed
 * scheme's primaryContainer, as a resource). On the user's device
 * the wallpaper palette washed the whole screen into one beige
 * family and the companion lost its color entirely; the character
 * is the app's identity, so its body keeps its own color whatever
 * the wallpaper says. The lines and face keep the
 * onPrimaryContainer role, checked against the pinned body in both
 * themes.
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
    private var primaryColor = 0
    private var shadowColor = 0
    private var highlightColor = 0

    private fun role(attr: Int): Int = MaterialColors.getColor(this, attr, 0)

    private fun ensureColors() {
        if (colorsResolved) return
        bodyPaint.color = androidx.core.content.ContextCompat.getColor(context, R.color.character_body)
        val onPrimaryContainer = role(MaterialR.attr.colorOnPrimaryContainer)
        linePaint.color = onPrimaryContainer
        facePaint.color = onPrimaryContainer
        boxPaint.color = role(MaterialR.attr.colorSecondaryContainer)
        boxStroke.color = role(MaterialR.attr.colorOnSecondaryContainer)
        cushionColor = role(MaterialR.attr.colorTertiaryContainer)
        primaryColor = role(MaterialR.attr.colorPrimary)
        val outline = role(MaterialR.attr.colorOutline)
        shadowColor = Color.argb(
            72,
            Color.red(outline),
            Color.green(outline),
            Color.blue(outline),
        )
        highlightColor = role(MaterialR.attr.colorSurface)
        colorsResolved = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        colorsResolved = false
    }

    /** A small suitcase: rounded body, a handle, and a strap.
     *  The handle is what stops the luggage reading as a bare square. */
    private fun drawSuitcase(canvas: Canvas, left: Float, top: Float, size: Float) {
        val bodyTop = top + size * 0.16f
        val radius = size * 0.18f
        rect.set(left, bodyTop, left + size, top + size)
        canvas.drawRoundRect(rect, radius, radius, boxPaint)
        canvas.drawRoundRect(rect, radius, radius, boxStroke)
        val handleLeft = left + size * 0.32f
        val handleRight = left + size * 0.68f
        rect.set(handleLeft, top, handleRight, top + size * 0.28f)
        canvas.drawRoundRect(rect, size * 0.1f, size * 0.1f, boxStroke)
        val strapY = bodyTop + (top + size - bodyTop) * 0.48f
        canvas.drawLine(left + size * 0.08f, strapY, left + size * 0.92f, strapY, boxStroke)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        ensureColors()
        val cx = w / 2f
        val groundY = h * 0.88f
        linePaint.strokeWidth = (h * 0.016f).coerceAtLeast(2f)
        boxStroke.strokeWidth = (h * 0.012f).coerceAtLeast(1.5f)

        // A soft shadow, so the figure sits on the page.
        auxPaint.color = shadowColor
        rect.set(cx - w * 0.18f, groundY - h * 0.02f, cx + w * 0.18f, groundY + h * 0.045f)
        canvas.drawOval(rect, auxPaint)

        // Cushion (light mood only): the character sits and rests.
        if (mood == CharacterMood.LIGHT) {
            auxPaint.color = cushionColor
            rect.set(cx - w * 0.22f, groundY - h * 0.055f, cx + w * 0.22f, groundY + h * 0.035f)
            canvas.drawOval(rect, auxPaint)
        }

        // Body: a calm oval. Heavy luggage squashes it a little wider.
        val bodyR = h * 0.22f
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
        val headR = h * 0.145f
        val headCy = bodyCy - bodyR * tall - headR * 0.42f
        val earR = headR * 0.32f
        val earY = headCy - headR * 0.05f
        canvas.drawCircle(cx - headR * 0.95f, earY, earR, bodyPaint)
        canvas.drawCircle(cx + headR * 0.95f, earY, earR, bodyPaint)
        canvas.drawCircle(cx - headR * 0.95f, earY, earR, linePaint)
        canvas.drawCircle(cx + headR * 0.95f, earY, earR, linePaint)
        canvas.drawCircle(cx, headCy, headR, bodyPaint)
        canvas.drawCircle(cx, headCy, headR, linePaint)

        // Cheeks: a quiet warm spot, tertiary, never a warning color.
        auxPaint.color = cushionColor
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
            cx - bodyR * wide - w * 0.055f, armY + h * 0.07f,
            linePaint,
        )
        canvas.drawLine(
            cx + bodyR * wide * 0.72f, armY,
            cx + bodyR * wide * 0.72f + w * 0.03f, armY + h * 0.05f,
            linePaint,
        )

        // Luggage beside the body: its amount IS the state.
        val boxSize = h * 0.18f
        val luggageX = cx + bodyR * wide + w * 0.02f
        when (mood) {
            CharacterMood.HEAVY -> {
                drawSuitcase(canvas, luggageX, groundY - boxSize, boxSize)
                drawSuitcase(canvas, luggageX, groundY - boxSize * 1.85f, boxSize)
                drawSuitcase(canvas, luggageX + boxSize * 0.15f, groundY - boxSize * 2.7f, boxSize)
                // Sweat drop: this much luggage is an effort.
                auxPaint.color = primaryColor
                canvas.drawCircle(cx + headR * 1.35f, headCy - headR * 0.55f, headR * 0.14f, auxPaint)
            }
            CharacterMood.NORMAL -> drawSuitcase(canvas, luggageX, groundY - boxSize, boxSize)
            CharacterMood.LIGHT -> Unit
        }
    }
}
