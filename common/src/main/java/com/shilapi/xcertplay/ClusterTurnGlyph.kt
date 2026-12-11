package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws Apple CarPlay–style automotive turn maneuver glyphs for the cluster turn card and its
 * "then" preview, matching the bold stem weight, smooth bend radii, and solid subtly-rounded
 * arrowheads of [ClusterLaneGlyph].
 */
internal class ClusterTurnGlyph {
    private val path = Path()
    private val headPath = Path()
    private val arcRect = RectF()

    private var primaryColor = Color.WHITE
    private var pinHoleColor = Color.rgb(24, 28, 36)

    private val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
        strokeJoin = Paint.Join.ROUND
        color = primaryColor
    }

    private val roundStemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = primaryColor
    }

    private val dimRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(86, 255, 255, 255)
    }

    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = primaryColor
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = primaryColor
    }

    private val exitTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    /** Switches glyph strokes, arrowheads, roundabout ring, and pin hole between day and night palettes. */
    fun setNightMode(night: Boolean) {
        if (night) {
            primaryColor = Color.WHITE
            dimRingPaint.color = Color.argb(86, 255, 255, 255)
            pinHoleColor = Color.rgb(24, 28, 36)
        } else {
            primaryColor = DAY_INK
            dimRingPaint.color = Color.argb(84, 20, 24, 31)
            pinHoleColor = Color.rgb(228, 232, 238)
        }
        stemPaint.color = primaryColor
        roundStemPaint.color = primaryColor
        headPaint.color = primaryColor
        fillPaint.color = primaryColor
        exitTextPaint.color = primaryColor
    }

    /**
     * Draws one maneuver icon (AMap NEW_ICON vocabulary) optically centered at ([cx], [cy])
     * within a nominal square of size [size].
     */
    fun draw(canvas: Canvas, icon: Int, exit: Int?, cx: Float, cy: Float, size: Float) {
        stemPaint.strokeWidth = size * 0.145f
        headPaint.strokeWidth = size * 0.032f
        when (icon) {
            2 -> drawTurn90(canvas, cx, cy, size, sign = -1f)
            3 -> drawTurn90(canvas, cx, cy, size, sign = 1f)
            4 -> drawSlight(canvas, cx, cy, size, sign = -1f)
            5 -> drawSlight(canvas, cx, cy, size, sign = 1f)
            6 -> drawSharp(canvas, cx, cy, size, sign = -1f)
            7 -> drawSharp(canvas, cx, cy, size, sign = 1f)
            8 -> drawUTurn(canvas, cx, cy, size, sign = -1f)
            19 -> drawUTurn(canvas, cx, cy, size, sign = 1f)
            11, 12 -> drawRoundabout(canvas, cx, cy, size, clockwise = false, exit = exit)
            17, 18 -> drawRoundabout(canvas, cx, cy, size, clockwise = true, exit = exit)
            15 -> drawDestination(canvas, cx, cy, size)
            else -> drawStraight(canvas, cx, cy, size)
        }
    }

    private fun drawStraight(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        path.rewind()
        path.moveTo(cx, cy + 0.39f * s)
        path.lineTo(cx, cy - 0.14f * s)
        canvas.drawPath(path, stemPaint)
        drawHead(canvas, cx, cy - 0.41f * s, 0f, -1f, s, 1.0f)
    }

    private fun drawTurn90(canvas: Canvas, cx: Float, cy: Float, s: Float, sign: Float) {
        // Optically centered: stem shifts slightly opposite the turn direction.
        val sx = cx - sign * 0.17f * s
        val botY = cy + 0.39f * s
        val armY = cy - 0.15f * s
        val bend = 0.21f * s
        val armEndX = sx + sign * 0.34f * s
        val tipX = sx + sign * 0.56f * s

        path.rewind()
        path.moveTo(sx, botY)
        path.lineTo(sx, armY + bend)
        path.quadTo(sx, armY, sx + sign * bend, armY)
        path.lineTo(armEndX, armY)
        canvas.drawPath(path, stemPaint)
        drawHead(canvas, tipX, armY, sign, 0f, s, 0.98f)
    }

    private fun drawSlight(canvas: Canvas, cx: Float, cy: Float, s: Float, sign: Float) {
        val sx = cx - sign * 0.12f * s
        val botY = cy + 0.39f * s
        path.rewind()
        path.moveTo(sx, botY)
        path.lineTo(sx, cy + 0.08f * s)
        path.quadTo(sx, cy - 0.06f * s, sx + sign * 0.10f * s, cy - 0.16f * s)
        path.lineTo(sx + sign * 0.23f * s, cy - 0.29f * s)
        canvas.drawPath(path, stemPaint)
        drawHead(canvas, sx + sign * 0.38f * s, cy - 0.41f * s, sign * INV_SQRT2, -INV_SQRT2, s, 0.96f)
    }

    private fun drawSharp(canvas: Canvas, cx: Float, cy: Float, s: Float, sign: Float) {
        val sx = cx - sign * 0.16f * s
        val botY = cy + 0.39f * s
        path.rewind()
        path.moveTo(sx, botY)
        path.lineTo(sx, cy - 0.12f * s)
        path.quadTo(sx, cy - 0.35f * s, sx + sign * 0.16f * s, cy - 0.18f * s)
        path.lineTo(sx + sign * 0.31f * s, cy - 0.01f * s)
        canvas.drawPath(path, stemPaint)
        drawHead(canvas, sx + sign * 0.45f * s, cy + 0.15f * s, sign * INV_SQRT2, INV_SQRT2, s, 0.94f)
    }

    private fun drawUTurn(canvas: Canvas, cx: Float, cy: Float, s: Float, sign: Float) {
        val sx = cx - sign * 0.19f * s
        val legX = cx + sign * 0.19f * s
        val botY = cy + 0.39f * s
        val archStartY = cy - 0.10f * s
        val archCtrlY = cy - 0.40f * s

        path.rewind()
        path.moveTo(sx, botY)
        path.lineTo(sx, archStartY)
        path.cubicTo(sx, archCtrlY, legX, archCtrlY, legX, archStartY)
        path.lineTo(legX, cy + 0.10f * s)
        canvas.drawPath(path, stemPaint)
        drawHead(canvas, legX, cy + 0.35f * s, 0f, 1f, s, 0.94f)
    }

    /**
     * Apple CarPlay–style roundabout glyph: dimmed full ring + bright entry stem, active sweep
     * arc to the exit bearing, outward exit arrowhead, and clean centered exit numeral inside the ring.
     */
    private fun drawRoundabout(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float,
        clockwise: Boolean,
        exit: Int?,
    ) {
        val r = 0.21f * s
        val sweepMag = when (exit) {
            1 -> 90f
            2 -> 180f
            3, 4 -> 270f
            else -> 180f
        }
        val sweepDeg = if (clockwise) sweepMag else -sweepMag
        val startDeg = 90f
        val endDeg = startDeg + sweepDeg
        val endRad = Math.toRadians(endDeg.toDouble())
        val ux = cos(endRad).toFloat()
        val uy = sin(endRad).toFloat()

        // Optically center the ring + exit arm within the icon box.
        val ringCx = cx - ux * 0.07f * s
        val ringCy = cy + (if (uy < -0.5f) 0.04f else -0.04f) * s
        val ringStroke = s * 0.092f
        val activeStroke = s * 0.110f

        dimRingPaint.strokeWidth = ringStroke
        canvas.drawCircle(ringCx, ringCy, r, dimRingPaint)

        // Entry stem from bottom into ring.
        roundStemPaint.strokeWidth = activeStroke
        stemPaint.strokeWidth = activeStroke
        path.rewind()
        path.moveTo(ringCx, cy + 0.43f * s)
        path.lineTo(ringCx, ringCy + r)
        canvas.drawPath(path, stemPaint)

        // Active arc around the roundabout ring.
        arcRect.set(ringCx - r, ringCy - r, ringCx + r, ringCy + r)
        canvas.drawArc(arcRect, startDeg, sweepDeg, false, roundStemPaint)

        // Outward exit neck + solid arrowhead.
        val startX = ringCx + ux * r
        val startY = ringCy + uy * r
        val armEndX = ringCx + ux * (r + 0.16f * s)
        val armEndY = ringCy + uy * (r + 0.16f * s)
        val tipX = ringCx + ux * (r + 0.29f * s)
        val tipY = ringCy + uy * (r + 0.29f * s)

        path.rewind()
        path.moveTo(startX, startY)
        path.lineTo(armEndX, armEndY)
        canvas.drawPath(path, roundStemPaint)
        drawHead(canvas, tipX, tipY, ux, uy, s, 0.72f)

        // Clean exit numeral centered inside the ring (no corner sticker).
        if (exit != null && exit in 1..9) {
            exitTextPaint.textSize = r * 1.18f
            val baseline = ringCy - (exitTextPaint.descent() + exitTextPaint.ascent()) / 2f
            canvas.drawText(exit.toString(), ringCx, baseline, exitTextPaint)
        }
    }

    private fun drawDestination(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        // Apple Maps–style rounded location pin.
        val pinR = 0.24f * s
        val pinCy = cy - 0.10f * s
        val tipY = cy + 0.38f * s

        path.rewind()
        path.moveTo(cx, tipY)
        path.cubicTo(
            cx - 0.08f * s, cy + 0.16f * s,
            cx - pinR, pinCy + 0.12f * s,
            cx - pinR, pinCy,
        )
        arcRect.set(cx - pinR, pinCy - pinR, cx + pinR, pinCy + pinR)
        path.arcTo(arcRect, 180f, 180f, false)
        path.cubicTo(
            cx + pinR, pinCy + 0.12f * s,
            cx + 0.08f * s, cy + 0.16f * s,
            cx, tipY,
        )
        path.close()
        fillPaint.color = primaryColor
        canvas.drawPath(path, fillPaint)

        // Subtle cutout dot at pin center matching the surrounding chip tone.
        fillPaint.color = pinHoleColor
        canvas.drawCircle(cx, pinCy, pinR * 0.40f, fillPaint)
    }

    private fun drawHead(
        canvas: Canvas,
        tipX: Float,
        tipY: Float,
        ux: Float,
        uy: Float,
        s: Float,
        headScale: Float,
    ) {
        val len = 0.28f * s * headScale
        val halfW = 0.21f * s * headScale
        val baseX = tipX - ux * len
        val baseY = tipY - uy * len
        val px = -uy * halfW
        val py = ux * halfW

        headPath.rewind()
        headPath.moveTo(tipX, tipY)
        headPath.lineTo(baseX + px, baseY + py)
        headPath.lineTo(baseX - px, baseY - py)
        headPath.close()
        canvas.drawPath(headPath, headPaint)
    }

    private companion object {
        const val INV_SQRT2 = 0.70710677f
        val DAY_INK = Color.rgb(20, 24, 31)
    }
}
