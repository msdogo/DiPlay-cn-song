package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.shilapi.xcertplay.hud.ClusterLane
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClusterLaneGlyphTest {

    @Test
    fun `maps signed iAP2 angles to canonical lane directions`() {
        assertEquals(LaneDirection.UTURN_LEFT, ClusterLaneGlyph.directionForAngle(-180))
        assertEquals(LaneDirection.SHARP_LEFT, ClusterLaneGlyph.directionForAngle(-135))
        assertEquals(LaneDirection.LEFT, ClusterLaneGlyph.directionForAngle(-90))
        assertEquals(LaneDirection.SLIGHT_LEFT, ClusterLaneGlyph.directionForAngle(-45))
        assertEquals(LaneDirection.STRAIGHT, ClusterLaneGlyph.directionForAngle(0))
        assertEquals(LaneDirection.SLIGHT_RIGHT, ClusterLaneGlyph.directionForAngle(45))
        assertEquals(LaneDirection.RIGHT, ClusterLaneGlyph.directionForAngle(90))
        assertEquals(LaneDirection.SHARP_RIGHT, ClusterLaneGlyph.directionForAngle(135))
        assertEquals(LaneDirection.UTURN_RIGHT, ClusterLaneGlyph.directionForAngle(180))
    }

    @Test
    fun `splits compound lane into dimmed and highlighted directions without duplicating highlighted branch`() {
        val leftPlusStraight = ClusterLane(
            angles = listOf(-90, 0),
            highlightedAngles = setOf(0),
            recommended = true,
        )
        val (dim, bright) = ClusterLaneGlyph.splitDirections(leftPlusStraight)
        assertEquals(setOf(LaneDirection.LEFT), dim)
        assertEquals(setOf(LaneDirection.STRAIGHT), bright)
    }

    @Test
    fun `optical stem offset balances asymmetric lanes`() {
        assertTrue(ClusterLaneGlyph.opticalStemOffsetX(setOf(LaneDirection.LEFT)) > 0f)
        assertTrue(ClusterLaneGlyph.opticalStemOffsetX(setOf(LaneDirection.LEFT, LaneDirection.STRAIGHT)) > 0f)
        assertEquals(0f, ClusterLaneGlyph.opticalStemOffsetX(setOf(LaneDirection.STRAIGHT)), 1e-4f)
        assertTrue(ClusterLaneGlyph.opticalStemOffsetX(setOf(LaneDirection.RIGHT)) < 0f)
        assertEquals(
            0f,
            ClusterLaneGlyph.opticalStemOffsetX(setOf(LaneDirection.LEFT, LaneDirection.STRAIGHT, LaneDirection.RIGHT)),
            1e-4f,
        )
    }

    @Test
    fun `renders turn card with compound lanes cleanly`() {
        val context = RuntimeEnvironment.getApplication()
        val view = ClusterTurnCardView(context)
        view.setGuidance(
            ClusterTurnGuidance(
                icon = 9,
                roundaboutExit = 0,
                distanceMeters = 1500,
                road = "锦绣大道",
                arrivalEpochSeconds = 1_765_190_760L,
                remainingSeconds = 300L,
                remainingMeters = 4200L,
                laneDetails = listOf(
                    ClusterLane(angles = listOf(-90), highlightedAngles = emptySet(), recommended = false),
                    ClusterLane(angles = listOf(-90, 0), highlightedAngles = setOf(0), recommended = true),
                    ClusterLane(angles = listOf(0), highlightedAngles = setOf(0), recommended = true),
                ),
            ),
        )
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 1920, 720)
        val bitmap = Bitmap.createBitmap(1920, 720, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        assertEquals(View.VISIBLE, view.visibility)

        // Exercise every redesigned turn glyph variant including roundabout exit and "then" preview.
        for ((icon, exit) in listOf(2 to 0, 3 to 0, 4 to 0, 5 to 0, 6 to 0, 7 to 0, 8 to 0, 19 to 0, 11 to 4, 17 to 2, 15 to 0, 9 to 0)) {
            view.setGuidance(
                ClusterTurnGuidance(
                    icon = icon,
                    roundaboutExit = exit,
                    distanceMeters = 652,
                    road = "进入 梁子湖大道",
                    secondIcon = 3,
                    secondExit = 0,
                ),
            )
            view.draw(canvas)
        }
        bitmap.recycle()
    }

    @Test
    fun `adapts card glass, text, and glyph colors between day and night modes`() {
        val context = RuntimeEnvironment.getApplication()
        val view = ClusterTurnCardView(context)
        val glassField = ClusterTurnCardView::class.java.getDeclaredField("glassPaint").apply { isAccessible = true }
        val distField = ClusterTurnCardView::class.java.getDeclaredField("distancePaint").apply { isAccessible = true }
        val infoField = ClusterTurnCardView::class.java.getDeclaredField("infoPaint").apply { isAccessible = true }

        view.setNightMode(false)
        val dayGlass = (glassField.get(view) as android.graphics.Paint).color
        val dayDist = (distField.get(view) as android.graphics.Paint).color
        val dayInfo = (infoField.get(view) as android.graphics.Paint).color
        // Day mode uses bright frosted white glass with dark ink text.
        assertTrue(android.graphics.Color.red(dayGlass) > 220)
        assertTrue(android.graphics.Color.green(dayGlass) > 220)
        assertTrue(android.graphics.Color.blue(dayGlass) > 220)
        assertTrue(android.graphics.Color.red(dayDist) < 40)
        assertTrue(android.graphics.Color.red(dayInfo) < 50)

        view.setNightMode(true)
        val nightGlass = (glassField.get(view) as android.graphics.Paint).color
        val nightDist = (distField.get(view) as android.graphics.Paint).color
        val nightInfo = (infoField.get(view) as android.graphics.Paint).color
        // Night mode uses dark glass with crisp white text.
        assertTrue(android.graphics.Color.red(nightGlass) < 30)
        assertEquals(android.graphics.Color.WHITE, nightDist)
        assertEquals(android.graphics.Color.WHITE, nightInfo)
    }

    @Test
    fun `dimmed compound lane arrow has uniform opacity with zero alpha double-blending`() {
        val lane = ClusterLane(
            angles = listOf(0, 90),
            highlightedAngles = emptySet(),
            recommended = false,
        )
        for ((night, expectedMaxAlpha) in listOf(true to ClusterLaneGlyph.NIGHT_DIM_ALPHA, false to ClusterLaneGlyph.DAY_DIM_ALPHA)) {
            val glyph = ClusterLaneGlyph().apply { setNightMode(night) }
            val bitmap = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            glyph.drawLane(canvas, lane, cx = 80f, cy = 80f, scale = 80f, forceBright = false)

            var maxAlpha = 0
            for (y in 0 until bitmap.height) {
                for (x in 0 until bitmap.width) {
                    val a = android.graphics.Color.alpha(bitmap.getPixel(x, y))
                    if (a > maxAlpha) maxAlpha = a
                }
            }
            bitmap.recycle()
            // Every pixel of the dimmed silhouette must cap at expectedMaxAlpha (+1 rounding),
            // proving stem/arrowhead and multi-branch overlaps never double-blend.
            assertTrue("Expected drawn pixels for night=$night", maxAlpha > 0)
            assertTrue(
                "Dimmed lane alpha $maxAlpha exceeded single-pass alpha $expectedMaxAlpha (night=$night)",
                maxAlpha <= expectedMaxAlpha + 1,
            )

            // Also verify mixed bright+dim compound lane (e.g. dimmed straight + bright right):
            // the dimmed straight arrowhead region (top quarter) must have uniform alpha <= expectedMaxAlpha + 1,
            // while the bright right branch reaches full opacity 255.
            val mixed = ClusterLane(
                angles = listOf(0, 90),
                highlightedAngles = setOf(90),
                recommended = true,
            )
            val mixedBmp = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
            val mixedCanvas = Canvas(mixedBmp)
            glyph.drawLane(mixedCanvas, mixed, cx = 80f, cy = 80f, scale = 80f, forceBright = false)
            var topHeadMaxAlpha = 0
            var overallMaxAlpha = 0
            for (y in 0 until mixedBmp.height) {
                for (x in 0 until mixedBmp.width) {
                    val a = android.graphics.Color.alpha(mixedBmp.getPixel(x, y))
                    if (a > overallMaxAlpha) overallMaxAlpha = a
                    if (y < 68 && a > topHeadMaxAlpha) topHeadMaxAlpha = a
                }
            }
            mixedBmp.recycle()
            assertEquals(255, overallMaxAlpha)
            assertTrue("Expected dimmed straight head pixels for night=$night", topHeadMaxAlpha > 0)
            assertTrue(
                "Dimmed straight arrowhead alpha $topHeadMaxAlpha exceeded $expectedMaxAlpha (night=$night)",
                topHeadMaxAlpha <= expectedMaxAlpha + 1,
            )
        }
    }
}
