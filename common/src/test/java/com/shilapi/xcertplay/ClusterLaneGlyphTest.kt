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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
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
        bitmap.recycle()
    }
}
