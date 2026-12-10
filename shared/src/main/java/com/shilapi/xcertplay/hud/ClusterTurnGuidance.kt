package com.shilapi.xcertplay.hud

/**
 * One lane in the cluster lane-guidance strip, preserving compound directions (e.g. left+straight)
 * and which specific direction(s) are highlighted — matching Apple CarPlay's lane guidance bar.
 *
 * Angles use iAP2 signed degrees: 0 straight, negative left (-45/-90/-135/-180),
 * positive right (+45/+90/+135/+180).
 */
data class ClusterLane(
    /** Every allowed direction angle in this lane. */
    val angles: List<Int>,
    /** Subset of [angles] rendered bright white; empty when this lane is not recommended. */
    val highlightedAngles: Set<Int> = emptySet(),
    /** Whether this lane is usable/recommended (iAP2 status Good or Preferred). */
    val recommended: Boolean = highlightedAngles.isNotEmpty(),
)

/** Next-turn instruction for the dashboard overlay. Icons use the AMap NEW_ICON vocabulary. */
data class ClusterTurnGuidance(
    val icon: Int,
    val roundaboutExit: Int,
    val distanceMeters: Int,
    val road: String,
    /** Route-level arrival/duration/distance for the info strip below the card. */
    val arrivalEpochSeconds: Long? = null,
    val remainingSeconds: Long? = null,
    val remainingMeters: Long? = null,
    /** Highlighted lane index 0..n-1, or -1 when Apple did not send a highlight. */
    val laneHighlight: Int = -1,
    /** One entry per visible lane: 0 unused, 1 straight, 2 left, 3 right. */
    val lanes: List<Int> = emptyList(),
    /** Structured per-lane directions and per-direction highlights from 0x5204. */
    val laneDetails: List<ClusterLane> = emptyList(),
    /**
     * The turn after this one ("then" preview): 0 = not available. Same AMap NEW_ICON vocabulary
     * as [icon]; a roundabout additionally carries its exit number. The iPhone sends no distance
     * for it, so the card shows the glyph alone.
     */
    val secondIcon: Int = 0,
    val secondExit: Int = 0,
) {
    companion object {
        internal fun from(frame: BydClusterFrame): ClusterTurnGuidance {
            val icon = if (frame.icon == 0) 9 else frame.icon
            return ClusterTurnGuidance(icon, frame.roundaboutExit, frame.distanceMeters, frame.road)
        }
    }
}
