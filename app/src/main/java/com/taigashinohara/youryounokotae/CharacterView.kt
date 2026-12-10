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
 * A round body and head; the luggage piled beside it is the candidate
 * total made visible (heavy = three boxes and a sweat drop, normal =
 * one box, light = no luggage, sitting on a cushion, eyes closed).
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

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun role(attr: Int): Int = MaterialColors.getColor(this, attr, 0)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        val cx = w / 2f
        val groundY = h * 0.88f

        val bodyColor = androidx.core.content.ContextCompat.getColor(context, R.color.character_body)
        val bodyPaint = paint.apply { color = bodyColor; style = Paint.Style.FILL }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = role(MaterialR.attr.colorOnPrimaryContainer)
            style = Paint.Style.STROKE
            strokeWidth = h * 0.012f
            strokeCap = Paint.Cap.ROUND
        }
        val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = role(MaterialR.attr.colorOnPrimaryContainer)
            style = Paint.Style.FILL
        }

        // Cushion (light mood only): the character sits and meditates.
        if (mood == CharacterMood.LIGHT) {
            paint.color = role(MaterialR.attr.colorTertiaryContainer)
            paint.style = Paint.Style.FILL
            canvas.drawOval(RectF(cx - w * 0.20f, groundY - h * 0.05f, cx + w * 0.20f, groundY + h * 0.05f), paint)
        }

        // Body: a big calm circle; heavy squashes it a little wider.
        val bodyR = h * 0.26f
        val bodyCy = groundY - bodyR - h * 0.02f
        if (mood == CharacterMood.HEAVY) {
            canvas.drawOval(
                RectF(cx - bodyR * 1.15f, bodyCy - bodyR * 0.9f, cx + bodyR * 1.15f, bodyCy + bodyR * 0.9f),
                bodyPaint,
            )
        } else {
            canvas.drawCircle(cx, bodyCy, bodyR, bodyPaint)
        }

        // Head.
        val headR = h * 0.13f
        val headCy = bodyCy - bodyR - headR * 0.55f
        canvas.drawCircle(cx, headCy, headR, bodyPaint)

        // Eyes: closed arcs when light (calm), dots otherwise.
        // While searching (v0.16) both eyes drift with [lookPhase].
        val eyeY = headCy - headR * 0.1f
        val eyeDx = headR * 0.42f
        val lookShift = lookPhase * headR * 0.30f
        if (mood == CharacterMood.LIGHT) {
            val r = headR * 0.22f
            canvas.drawArc(RectF(cx - eyeDx - r + lookShift, eyeY - r, cx - eyeDx + r + lookShift, eyeY + r), 20f, 140f, false, linePaint)
            canvas.drawArc(RectF(cx + eyeDx - r + lookShift, eyeY - r, cx + eyeDx + r + lookShift, eyeY + r), 20f, 140f, false, linePaint)
        } else {
            val r = headR * 0.10f
            canvas.drawCircle(cx - eyeDx + lookShift, eyeY, r, facePaint)
            canvas.drawCircle(cx + eyeDx + lookShift, eyeY, r, facePaint)
        }
        // Mouth: a small quiet line.
        canvas.drawLine(cx - headR * 0.25f, headCy + headR * 0.38f, cx + headR * 0.25f, headCy + headR * 0.38f, linePaint)

        // Luggage beside the body: its amount IS the state.
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = role(MaterialR.attr.colorSecondaryContainer)
            style = Paint.Style.FILL
        }
        val boxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = role(MaterialR.attr.colorOnSecondaryContainer)
            style = Paint.Style.STROKE
            strokeWidth = h * 0.008f
        }
        fun box(left: Float, top: Float, size: Float) {
            val rect = RectF(left, top, left + size, top + size)
            canvas.drawRoundRect(rect, size * 0.12f, size * 0.12f, boxPaint)
            canvas.drawRoundRect(rect, size * 0.12f, size * 0.12f, boxStroke)
        }
        val boxSize = h * 0.16f
        val luggageX = cx + bodyR + w * 0.04f
        when (mood) {
            CharacterMood.HEAVY -> {
                box(luggageX, groundY - boxSize, boxSize)
                box(luggageX, groundY - boxSize * 2f, boxSize)
                box(luggageX + boxSize * 0.2f, groundY - boxSize * 3f, boxSize)
                // Sweat drop: this much luggage is an effort.
                paint.color = role(MaterialR.attr.colorPrimary)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx + headR * 1.25f, headCy - headR * 0.4f, headR * 0.16f, paint)
            }
            CharacterMood.NORMAL -> box(luggageX, groundY - boxSize, boxSize)
            CharacterMood.LIGHT -> Unit
        }
    }
}
