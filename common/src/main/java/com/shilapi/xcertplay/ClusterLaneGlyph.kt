package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.shilapi.xcertplay.hud.ClusterLane
import com.shilapi.xcertplay.hud.ClusterTurnGuidance

/** Canonical automotive lane arrow directions mapped from iAP2 signed degree bearings. */
internal enum class LaneDirection {
    UTURN_LEFT,
    SHARP_LEFT,
    LEFT,
    SLIGHT_LEFT,
    STRAIGHT,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    UTURN_RIGHT,
}

/**
 * Draws Apple CarPlay / highway-gantry style vector lane arrows on a shared vertical entry stem.
 *
 * Non-highlighted branches render first in dimmed translucent white, and highlighted branch(es)
 * render on top in crisp pure white so the active path has a continuous stem from bottom to tip.
 */
internal class ClusterLaneGlyph {
    private val stemPath = Path()
    private val headPath = Path()

    private val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
        strokeJoin = Paint.Join.ROUND
    }

    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /**
     * Draws one [ClusterLane] centered optically at ([cx], [cy]) with nominal glyph height [scale].
     * When [forceBright] is true (e.g. a strip with no recommended lane at all), every branch draws bright.
     */
    fun drawLane(
        canvas: Canvas,
        lane: ClusterLane,
        cx: Float,
        cy: Float,
        scale: Float,
        forceBright: Boolean = false,
    ) {
        val (dimDirs, brightDirs) = splitDirections(lane, forceBright)
        val allDirs = dimDirs + brightDirs
        if (allDirs.isEmpty()) return

        val stemX = cx + opticalStemOffsetX(allDirs) * scale
        val hasStraight = LaneDirection.STRAIGHT in allDirs
        val hasLeft = LaneDirection.LEFT in allDirs
        val hasRight = LaneDirection.RIGHT in allDirs
        val hasUturnLeft = LaneDirection.UTURN_LEFT in allDirs
        val hasUturnRight = LaneDirection.UTURN_RIGHT in allDirs

        // Pass 1: dimmed non-recommended directions.
        // Render all dimmed branches with opaque ink into a single offscreen layer and composite
        // once at dimAlpha so overlapping stems, compound branches, and FILL_AND_STROKE arrowheads
        // have completely uniform color with zero alpha double-blending ("ghosting").
        if (dimDirs.isNotEmpty()) {
            val pad = scale * 0.90f
            val saveCount = canvas.saveLayerAlpha(
                cx - pad,
                cy - pad,
                cx + pad,
                cy + pad,
                dimAlpha,
            )
            try {
                configurePaints(scale, bright = false)
                for (dir in dimDirs) {
                    drawDirection(canvas, dir, stemX, cy, scale, hasStraight, hasLeft, hasRight, hasUturnLeft, hasUturnRight)
                }
            } finally {
                canvas.restoreToCount(saveCount)
            }
        }
        // Pass 2: bright highlighted directions on top so the shared lower stem stays crisp opaque ink.
        if (brightDirs.isNotEmpty()) {
            configurePaints(scale, bright = true)
            for (dir in brightDirs) {
                drawDirection(canvas, dir, stemX, cy, scale, hasStraight, hasLeft, hasRight, hasUturnLeft, hasUturnRight)
            }
        }
    }

    private var brightColor = NIGHT_BRIGHT_COLOR
    private var dimAlpha = NIGHT_DIM_ALPHA

    /** Switches active and dimmed lane arrow colors between dark (night) and light (day) cards. */
    fun setNightMode(night: Boolean) {
        if (night) {
            brightColor = NIGHT_BRIGHT_COLOR
            dimAlpha = NIGHT_DIM_ALPHA
        } else {
            brightColor = DAY_BRIGHT_COLOR
            dimAlpha = DAY_DIM_ALPHA
        }
    }

    private fun configurePaints(scale: Float, bright: Boolean) {
        stemPaint.color = brightColor
        stemPaint.strokeWidth = scale * if (bright) 0.145f else 0.132f
        headPaint.color = brightColor
        headPaint.strokeWidth = scale * 0.032f
    }

    private fun drawDirection(
        canvas: Canvas,
        dir: LaneDirection,
        sx: Float,
        cy: Float,
        s: Float,
        hasStraight: Boolean,
        hasLeft: Boolean,
        hasRight: Boolean,
        hasUturnLeft: Boolean,
        hasUturnRight: Boolean,
    ) {
        val botY = cy + 0.46f * s
        when (dir) {
            LaneDirection.STRAIGHT -> {
                stemPath.rewind()
                stemPath.moveTo(sx, botY)
                stemPath.lineTo(sx, cy - 0.22f * s)
                canvas.drawPath(stemPath, stemPaint)
                drawHead(canvas, sx, cy - 0.48f * s, 0f, -1f, s, 1.0f)
            }

            LaneDirection.LEFT -> drawTurn90(canvas, sx, cy, botY, s, sign = -1f, hasStraight, hasUturnLeft)
            LaneDirection.RIGHT -> drawTurn90(canvas, sx, cy, botY, s, sign = 1f, hasStraight, hasUturnRight)

            LaneDirection.SLIGHT_LEFT -> drawSlight(canvas, sx, cy, botY, s, sign = -1f, hasStraight)
            LaneDirection.SLIGHT_RIGHT -> drawSlight(canvas, sx, cy, botY, s, sign = 1f, hasStraight)

            LaneDirection.SHARP_LEFT -> drawSharp(canvas, sx, cy, botY, s, sign = -1f)
            LaneDirection.SHARP_RIGHT -> drawSharp(canvas, sx, cy, botY, s, sign = 1f)

            LaneDirection.UTURN_LEFT -> drawUTurn(canvas, sx, cy, botY, s, sign = -1f, compactBelowTurn = hasLeft)
            LaneDirection.UTURN_RIGHT -> drawUTurn(canvas, sx, cy, botY, s, sign = 1f, compactBelowTurn = hasRight)
        }
    }

    private fun drawTurn90(
        canvas: Canvas,
        sx: Float,
        cy: Float,
        botY: Float,
        s: Float,
        sign: Float,
        hasStraight: Boolean,
        hasUturn: Boolean,
    ) {
        // When paired with a straight arrow, branch slightly lower and reach slightly wider so
        // the side arrowhead never crowds the straight arrowhead.
        val armY = when {
            hasStraight -> cy + 0.04f * s
            hasUturn -> cy - 0.26f * s
            else -> cy - 0.22f * s
        }
        val bendRadius = if (hasStraight) 0.16f * s else 0.17f * s
        val armEndX = sx + sign * (if (hasStraight) 0.30f else 0.24f) * s
        val tipX = sx + sign * (if (hasStraight) 0.50f else 0.46f) * s

        stemPath.rewind()
        stemPath.moveTo(sx, botY)
        stemPath.lineTo(sx, armY + bendRadius)
        stemPath.quadTo(sx, armY, sx + sign * bendRadius, armY)
        stemPath.lineTo(armEndX, armY)
        canvas.drawPath(stemPath, stemPaint)
        drawHead(canvas, tipX, armY, sign, 0f, s, if (hasStraight) 0.84f else 0.96f)
    }

    private fun drawSlight(
        canvas: Canvas,
        sx: Float,
        cy: Float,
        botY: Float,
        s: Float,
        sign: Float,
        hasStraight: Boolean,
    ) {
        stemPath.rewind()
        if (hasStraight) {
            stemPath.moveTo(sx, botY)
            stemPath.lineTo(sx, cy + 0.18f * s)
            stemPath.quadTo(sx, cy + 0.04f * s, sx + sign * 0.11f * s, cy - 0.06f * s)
            stemPath.lineTo(sx + sign * 0.29f * s, cy - 0.22f * s)
            canvas.drawPath(stemPath, stemPaint)
            drawHead(canvas, sx + sign * 0.46f * s, cy - 0.37f * s, sign * 0.74f, -0.67f, s, 0.86f)
        } else {
            stemPath.moveTo(sx, botY)
            stemPath.lineTo(sx, cy + 0.10f * s)
            stemPath.quadTo(sx, cy - 0.04f * s, sx + sign * 0.10f * s, cy - 0.14f * s)
            stemPath.lineTo(sx + sign * 0.23f * s, cy - 0.27f * s)
            canvas.drawPath(stemPath, stemPaint)
            drawHead(canvas, sx + sign * 0.42f * s, cy - 0.46f * s, sign * INV_SQRT2, -INV_SQRT2, s, 0.94f)
        }
    }

    private fun drawSharp(canvas: Canvas, sx: Float, cy: Float, botY: Float, s: Float, sign: Float) {
        stemPath.rewind()
        stemPath.moveTo(sx, botY)
        stemPath.lineTo(sx, cy - 0.10f * s)
        stemPath.quadTo(sx, cy - 0.28f * s, sx + sign * 0.14f * s, cy - 0.14f * s)
        stemPath.lineTo(sx + sign * 0.24f * s, cy - 0.04f * s)
        canvas.drawPath(stemPath, stemPaint)
        drawHead(canvas, sx + sign * 0.41f * s, cy + 0.13f * s, sign * INV_SQRT2, INV_SQRT2, s, 0.92f)
    }

    private fun drawUTurn(
        canvas: Canvas,
        sx: Float,
        cy: Float,
        botY: Float,
        s: Float,
        sign: Float,
        compactBelowTurn: Boolean,
    ) {
        val legX = sx + sign * (if (compactBelowTurn) 0.38f else 0.36f) * s
        val archStartY = if (compactBelowTurn) cy + 0.11f * s else cy - 0.12f * s
        val archCtrlY = if (compactBelowTurn) cy - 0.08f * s else cy - 0.42f * s
        val legEndY = if (compactBelowTurn) cy + 0.21f * s else cy + 0.08f * s
        val tipY = if (compactBelowTurn) cy + 0.41f * s else cy + 0.32f * s

        stemPath.rewind()
        stemPath.moveTo(sx, botY)
        stemPath.lineTo(sx, archStartY)
        stemPath.cubicTo(sx, archCtrlY, legX, archCtrlY, legX, archStartY)
        stemPath.lineTo(legX, legEndY)
        canvas.drawPath(stemPath, stemPaint)
        drawHead(canvas, legX, tipY, 0f, 1f, s, if (compactBelowTurn) 0.80f else 0.92f)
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
        val len = 0.29f * s * headScale
        val halfW = 0.205f * s * headScale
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

    companion object {
        private const val INV_SQRT2 = 0.70710677f
        internal const val NIGHT_BRIGHT_COLOR = Color.WHITE
        internal const val NIGHT_DIM_ALPHA = 92
        internal val DAY_BRIGHT_COLOR = Color.rgb(20, 24, 31)
        internal const val DAY_DIM_ALPHA = 88

        /** Classifies a signed iAP2 lane bearing in degrees into one canonical [LaneDirection]. */
        fun directionForAngle(angle: Int): LaneDirection {
            var a = angle % 360
            if (a > 180) a -= 360
            if (a < -180) a += 360
            return when {
                a <= -158 -> LaneDirection.UTURN_LEFT
                a <= -113 -> LaneDirection.SHARP_LEFT
                a <= -68 -> LaneDirection.LEFT
                a <= -23 -> LaneDirection.SLIGHT_LEFT
                a <= 22 -> LaneDirection.STRAIGHT
                a <= 67 -> LaneDirection.SLIGHT_RIGHT
                a <= 112 -> LaneDirection.RIGHT
                a <= 157 -> LaneDirection.SHARP_RIGHT
                else -> LaneDirection.UTURN_RIGHT
            }
        }

        /**
         * Splits a [ClusterLane]'s angles into `(dimDirections, brightDirections)` deduplicated by
         * canonical direction so a highlighted direction never draws twice.
         */
        fun splitDirections(
            lane: ClusterLane,
            forceBright: Boolean = false,
        ): Pair<Set<LaneDirection>, Set<LaneDirection>> {
            val all = lane.angles.map(::directionForAngle).toCollection(LinkedHashSet())
            if (forceBright) return emptySet<LaneDirection>() to all
            val bright = lane.highlightedAngles.map(::directionForAngle).toCollection(LinkedHashSet())
            val dim = all.filterNotTo(LinkedHashSet()) { it in bright }
            return dim to bright
        }

        /**
         * Optical stem X-offset in glyph-scale units so asymmetric lanes (e.g. standalone left or
         * left+straight) appear visually centered within their lane slot.
         */
        fun opticalStemOffsetX(directions: Set<LaneDirection>): Float {
            val hasLeft = directions.any {
                it == LaneDirection.LEFT || it == LaneDirection.SLIGHT_LEFT ||
                    it == LaneDirection.SHARP_LEFT || it == LaneDirection.UTURN_LEFT
            }
            val hasRight = directions.any {
                it == LaneDirection.RIGHT || it == LaneDirection.SLIGHT_RIGHT ||
                    it == LaneDirection.SHARP_RIGHT || it == LaneDirection.UTURN_RIGHT
            }
            val hasStraight = LaneDirection.STRAIGHT in directions
            return when {
                hasLeft && !hasRight -> if (hasStraight) 0.11f else 0.16f
                hasRight && !hasLeft -> if (hasStraight) -0.11f else -0.16f
                else -> 0f
            }
        }

        /** Resolves structured lanes from [ClusterTurnGuidance], falling back to legacy codes if needed. */
        fun lanesFrom(guidance: ClusterTurnGuidance): List<ClusterLane> {
            if (guidance.laneDetails.isNotEmpty()) return guidance.laneDetails.take(8)
            if (guidance.lanes.isEmpty()) return emptyList()
            return guidance.lanes.take(8).mapIndexed { index, code ->
                val angle = when (code) {
                    2 -> -90
                    3 -> 90
                    else -> 0
                }
                val bright = guidance.laneHighlight < 0 || index == guidance.laneHighlight
                ClusterLane(
                    angles = listOf(angle),
                    highlightedAngles = if (bright) setOf(angle) else emptySet(),
                    recommended = bright,
                )
            }
        }
    }
}
