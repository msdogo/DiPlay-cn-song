package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.view.View
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.airplay.ClusterTurnCardOverlay
import com.shilapi.xcertplay.hud.ClusterLane
import com.shilapi.xcertplay.hud.ClusterTurnGuidance

/**
 * Instruction card drawn by DiPlay on top of the dashboard map.
 *
 * Visual language follows Apple's turn banners: a dark glass capsule with a hairline stroke,
 * a unified Apple CarPlay–style vector maneuver glyph on the left, distance and turn prompt
 * stacked on the right, and a compact lane strip below when approaching a multi-lane junction.
 */
internal class ClusterTurnCardView(context: Context) : View(context), ClusterOverlayBounds {
    override fun occupiedBounds(): RectF? {
        if (guidance == null || width <= 0 || height <= 0) return null
        val area = ClusterTurnCardOverlay.card(width, height, xPercent, yPercent, sizePercent)
        return RectF(area.left.toFloat(), area.top.toFloat(), (area.left + area.width).toFloat(), (area.top + area.height).toFloat())
    }

    private fun invalidateMusic() {
        val siblings = parent as? android.view.ViewGroup ?: return
        for (index in 0 until siblings.childCount) (siblings.getChildAt(index) as? ClusterMusicView)?.invalidate()
    }
    private var guidance: ClusterTurnGuidance? = null
    private var night = false
    private var xPercent = ClusterTurnCardOverlay.DEFAULT_X_PERCENT
    private var yPercent = ClusterTurnCardOverlay.DEFAULT_Y_PERCENT
    private var sizePercent = ClusterTurnCardOverlay.DEFAULT_SIZE_PERCENT
    private var showArrival = true
    private var showLanes = true

    /** Card opacity as percent; 100 keeps the historical fully-opaque look available. */
    private var opacityPercent = 85
    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f
    }

    private val distancePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(218, 235, 238, 245); typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val infoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(224, 235, 235, 240); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val thenTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(196, 220, 224, 232); textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val rect = RectF()
    private val textBounds = Rect()
    private val turnGlyph = ClusterTurnGlyph()
    private val laneGlyph = ClusterLaneGlyph()
    private val laneDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        strokeCap = Paint.Cap.ROUND
    }
    init { applyPalette() }

    fun setLayout(xPercent: Int, yPercent: Int, sizePercent: Int) {
        this.xPercent = xPercent
        this.yPercent = yPercent
        this.sizePercent = sizePercent
        invalidateMusic()
        invalidate()
    }

    /** Percent 20..100 of the card's background alpha; text stays readable at any value. */
    fun setOpacity(percent: Int) {
        val next = percent.coerceIn(20, 100)
        if (next == opacityPercent) return
        opacityPercent = next
        applyPalette()
        invalidate()
    }

    /** Day: light frosted glass matching the bright daytime map; night: dark glass for the night map. */
    fun setNightMode(night: Boolean) {
        if (night == this.night) return
        this.night = night
        applyPalette()
        invalidate()
    }

    private fun applyPalette() {
        val alpha = (opacityPercent * 255 / 100).coerceIn(51, 255)
        if (night) {
            glassPaint.color = Color.argb(alpha, 12, 14, 18)
            chipPaint.color = Color.argb((alpha * 0.11f).toInt().coerceAtLeast(10), 255, 255, 255)
            strokePaint.color = Color.argb((alpha * 0.16f).toInt().coerceAtLeast(10), 255, 255, 255)
            distancePaint.color = Color.WHITE
            roadPaint.color = Color.argb(218, 235, 238, 245)
            infoPaint.color = Color.WHITE
            thenTextPaint.color = Color.argb(196, 220, 224, 232)
            laneDividerPaint.color = Color.argb((alpha * 0.17f).toInt().coerceIn(22, 46), 255, 255, 255)
        } else {
            // CarPlay Day frosted white glass so all three cards (turn, lanes, ETA) harmonize with
            // the bright daytime map while maintaining crisp contrast over bright sky/terrain.
            val dayAlpha = (alpha + 18).coerceAtMost(245)
            glassPaint.color = Color.argb(dayAlpha, 246, 248, 252)
            chipPaint.color = Color.argb((dayAlpha * 0.075f).toInt().coerceAtLeast(10), 15, 23, 42)
            strokePaint.color = Color.argb((dayAlpha * 0.16f).toInt().coerceAtLeast(18), 15, 23, 42)
            distancePaint.color = Color.rgb(20, 24, 31)
            roadPaint.color = Color.argb(204, 36, 44, 58)
            infoPaint.color = Color.rgb(24, 30, 40)
            thenTextPaint.color = Color.argb(188, 36, 44, 58)
            laneDividerPaint.color = Color.argb((dayAlpha * 0.16f).toInt().coerceIn(22, 46), 15, 23, 42)
        }
        turnGlyph.setNightMode(night)
        laneGlyph.setNightMode(night)
    }

    fun setShowLanes(enabled: Boolean) {
        if (enabled == showLanes) return
        showLanes = enabled
        invalidate()
    }

    fun setShowArrival(enabled: Boolean) {
        if (enabled == showArrival) return
        showArrival = enabled
        invalidate()
    }

    fun setGuidance(next: ClusterTurnGuidance?) {
        invalidateMusic()
        if (guidance == next) {
            visibility = if (next == null) GONE else VISIBLE
            return
        }
        guidance = next
        visibility = if (next == null) GONE else VISIBLE
        bringToFront()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast(1),
            MeasureSpec.getSize(heightMeasureSpec).coerceAtLeast(1),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val next = guidance ?: return
        val card = ClusterTurnCardOverlay.card(width, height, xPercent, yPercent, sizePercent)
        val h = card.height.toFloat()
        val w = card.width.toFloat()

        val radius = h * 0.30f
        rect.set(card.left.toFloat(), card.top.toFloat(), card.left + w, card.top + h)
        canvas.drawRoundRect(rect, radius, radius, glassPaint)
        canvas.drawRoundRect(rect, radius, radius, strokePaint)

        val chip = h * 0.72f
        val chipLeft = card.left + h * 0.14f
        val chipTop = card.top + (h - chip) / 2f
        rect.set(chipLeft, chipTop, chipLeft + chip, chipTop + chip)
        canvas.drawRoundRect(rect, chip * 0.28f, chip * 0.28f, chipPaint)

        val exit = next.roundaboutExit.takeIf { it in 1..9 }
        turnGlyph.draw(canvas, next.icon, exit, chipLeft + chip / 2f, chipTop + chip / 2f, chip * 0.78f)

        val textLeft = chipLeft + chip + h * 0.14f
        var textWidth = card.left + w - h * 0.12f - textLeft
        // The following-turn preview takes the card's right edge, Apple-banner style, once there
        // is room for it beside the distance and road; on a cramped card it yields.
        val showThen = next.secondIcon != 0 && textWidth > h * 1.6f
        if (showThen) textWidth -= h * 0.64f
        if (textWidth <= 0f) return
        distancePaint.textSize = h * 0.30f
        roadPaint.textSize = h * 0.185f
        val road = roadLabel(next)
        if (road.isNotEmpty()) {
            drawOpticallyLeftAligned(
                canvas,
                ellipsize(distanceLabel(next.distanceMeters), textWidth, distancePaint),
                textLeft, card.top + h * 0.46f, distancePaint,
            )
            drawOpticallyLeftAligned(
                canvas,
                ellipsize(road, textWidth, roadPaint),
                textLeft, card.top + h * 0.75f, roadPaint,
            )
        } else {
            val distBaseline = card.top + h / 2f - (distancePaint.descent() + distancePaint.ascent()) / 2f
            drawOpticallyLeftAligned(
                canvas,
                ellipsize(distanceLabel(next.distanceMeters), textWidth, distancePaint),
                textLeft, distBaseline, distancePaint,
            )
        }
        if (showThen) drawThen(canvas, next, card.left + w, card.top.toFloat(), h)
        val laneList = if (showLanes) ClusterLaneGlyph.lanesFrom(next) else emptyList()
        val laneGap = h * 0.055f
        val laneBlock = if (laneList.isNotEmpty()) (h * 0.44f).coerceAtLeast(38f) else 0f
        if (laneBlock > 0f) {
            drawLaneCard(canvas, laneList, card.left.toFloat(), card.top + h + laneGap, w, laneBlock)
        }
        val infoTop = (card.top + h + (if (laneBlock > 0f) laneGap + laneBlock else 0f)).toInt()
        drawInfoStrip(canvas, next, card.left, infoTop, w.toInt(), h.toInt())
    }

    /**
     * Compact Apple CarPlay–style lane strip under the turn banner. Lanes sit together as a
     * centered road group with subtle lane dividers; compound lanes draw dimmed non-recommended
     * branches underneath pure-white highlighted branches on a shared stem.
     */
    private fun drawLaneCard(
        canvas: Canvas,
        lanes: List<ClusterLane>,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
    ) {
        if (lanes.isEmpty()) return
        rect.set(left, top, left + width, top + height)
        val radius = height * 0.36f
        canvas.drawRoundRect(rect, radius, radius, glassPaint)
        canvas.drawRoundRect(rect, radius, radius, strokePaint)

        val padX = height * 0.30f
        val innerWidth = (width - padX * 2f).coerceAtLeast(1f)
        val slot = minOf(innerWidth / lanes.size, height * 1.04f)
        val groupWidth = slot * lanes.size
        val groupLeft = left + (width - groupWidth) / 2f
        val scale = minOf(height * 0.62f, slot * 0.74f)
        val cy = top + height / 2f
        val forceBright = lanes.none { it.recommended || it.highlightedAngles.isNotEmpty() }
        val dividerTop = top + height * 0.27f
        val dividerBottom = top + height * 0.73f

        lanes.forEachIndexed { index, lane ->
            if (index > 0) {
                val divX = groupLeft + slot * index
                canvas.drawLine(divX, dividerTop, divX, dividerBottom, laneDividerPaint)
            }
            val cx = groupLeft + slot * index + slot / 2f
            laneGlyph.drawLane(canvas, lane, cx, cy, scale, forceBright)
        }
    }

    /**
     * The following-turn preview on the card's right edge: a hairline divider, the small maneuver
     * glyph (roundabout exit badge included) and the word "then". The iPhone sends no distance for
     * the second turn, so — like the stock CarPlay banner — the block shows the glyph alone.
     */
    private fun drawThen(canvas: Canvas, next: ClusterTurnGuidance, cardRight: Float, cardTop: Float, h: Float) {
        val blockWidth = h * 0.52f
        val blockRight = cardRight - h * 0.04f
        val blockLeft = blockRight - blockWidth
        val dividerX = blockLeft - h * 0.06f
        canvas.drawLine(dividerX, cardTop + h * 0.24f, dividerX, cardTop + h * 0.76f, strokePaint)
        val glyphSide = h * 0.42f
        val centreX = blockLeft + blockWidth / 2f
        val glyphCy = cardTop + h * 0.36f
        val exit = next.secondExit.takeIf { it in 1..9 }
        turnGlyph.draw(canvas, next.secondIcon, exit, centreX, glyphCy, glyphSide)
        val label = context.getString(R.string.turn_card_then)
        thenTextPaint.textSize = h * 0.14f
        canvas.drawText(label, centreX, cardTop + h * 0.86f, thenTextPaint)
    }

    /** The arrival/duration/distance pill that hangs under the card, like the stock nav bar. */
    private fun drawInfoStrip(canvas: Canvas, next: ClusterTurnGuidance, left: Int, belowTop: Int, width: Int, cardHeight: Int) {
        val parts = infoParts(next)
        if (parts.isEmpty()) return
        val h = (cardHeight * 0.40f).coerceAtLeast(34f)
        val gap = cardHeight * 0.05f
        val top = (belowTop + gap).coerceAtMost(height - h)
        infoPaint.textSize = h * 0.42f
        val separator = "   ·   "
        val text = parts.joinToString(separator)
        val textWidth = paintMeasure(text)
        // Wider than the card is fine: the strip centers on the card and may reach the panel edges.
        // left is an absolute panel coordinate, so every clamp below uses the panel width, never
        // the card width — clamping against the card width is what threw the strip to panel-left.
        val maxStrip = this.width - (dp(8f) * 2).toInt()
        val stripWidth = maxOf(width, (textWidth + h * 0.9f).toInt()).coerceAtMost(maxStrip)
        val stripLeft = (left + width / 2f - stripWidth / 2f).toInt()
            .coerceIn(4, (this.width - stripWidth - 4).coerceAtLeast(4))
        rect.set(stripLeft.toFloat(), top.toFloat(), (stripLeft + stripWidth).toFloat(), top + h)
        canvas.drawRoundRect(rect, h / 2f, h / 2f, glassPaint)
        canvas.drawRoundRect(rect, h / 2f, h / 2f, strokePaint)
        val draw = if (textWidth <= stripWidth - h * 0.6f) text else ellipsize(text, stripWidth - h * 0.6f, infoPaint)
        val drawWidth = paintMeasure(draw)
        val centerX = stripLeft + stripWidth / 2f
        canvas.drawText(draw, centerX - drawWidth / 2f, top + h * 0.69f, infoPaint)
    }

    private fun paintMeasure(text: String): Float = infoPaint.measureText(text)

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private fun infoParts(next: ClusterTurnGuidance): List<String> {
        if (!showArrival) return emptyList()
        val parts = mutableListOf<String>()
        next.arrivalEpochSeconds?.takeIf { it > 0 }?.let { epoch ->
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epoch * 1000L))
            parts += context.getString(R.string.turn_card_info_arrival, time)
        }
        next.remainingSeconds?.takeIf { it > 0 }?.let { total ->
            val hours = total / 3600
            val minutes = (total % 3600) / 60
            parts += if (hours > 0) {
                context.getString(R.string.turn_card_info_duration_hm, hours.toInt(), minutes.toInt())
            } else {
                context.getString(R.string.turn_card_info_duration_m, minutes.toInt())
            }
        }
        next.remainingMeters?.takeIf { it > 0 }?.let { meters ->
            parts += context.getString(R.string.turn_card_info_km, meters / 1000.0)
        }
        return parts
    }

    private fun distanceLabel(meters: Int): String = when {
        meters <= 20 -> context.getString(R.string.turn_card_now)
        meters < 1000 -> context.getString(R.string.turn_card_distance_m, meters)
        else -> context.getString(
            R.string.turn_card_distance_km, meters / 100 / 10f,
        )
    }

    private fun roadLabel(next: ClusterTurnGuidance): String = when {
        next.road.isNotEmpty() -> next.road
        next.roundaboutExit in 1..9 -> context.getString(R.string.turn_card_exit, next.roundaboutExit)
        else -> ""
    }

    private fun drawOpticallyLeftAligned(
        canvas: Canvas,
        text: String,
        left: Float,
        baseline: Float,
        paint: Paint,
    ) {
        if (text.isEmpty()) return
        paint.getTextBounds(text, 0, text.length, textBounds)
        canvas.drawText(text, left - textBounds.left.coerceAtLeast(0), baseline, paint)
    }

    private fun ellipsize(text: String, maxWidth: Float, paint: Paint): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.take(end) + ellipsis) > maxWidth) end--
        return if (end == 0) ellipsis else text.take(end) + ellipsis
    }
}
