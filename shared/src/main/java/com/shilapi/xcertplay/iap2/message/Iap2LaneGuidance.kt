package com.shilapi.xcertplay.iap2.message

import com.shilapi.xcertplay.iap2.wire.Iap2Parameter
import com.shilapi.xcertplay.iap2.wire.Iap2ParameterList

/**
 * One lane from iAP2 `0x5204 LaneGuidanceInfoUpdate`.
 *
 * <p>Field ids come from the iOS `AccessoryNavigation.framework` and the RGI hook's TLV tables:
 * outer id 2 carries a lane, and inside it 0 = index, 1 = status (0 NotGood, 1 Good, 2 Preferred),
 * 2 = angle (repeatable for compound lanes such as left+straight), 3 = angle-highlight.
 * Angles are signed degrees: 0 straight, positive right, negative left (measured on the car).
 */
data class LaneGuidanceLane(
    val index: Int,
    val status: Int,
    val angles: List<Int>,
    val highlightAngles: List<Int> = emptyList(),
) {
    /** Primary single angle for legacy callers; prefer [allAngles] for compound lanes. */
    val angle: Int get() = angles.firstOrNull() ?: highlightAngles.firstOrNull() ?: 0

    /** First highlighted direction angle from TLV 0x0003, or null when absent. */
    val highlightAngle: Int? get() = highlightAngles.firstOrNull()

    /** Every distinct direction angle in this lane, combining unhighlighted and highlighted angles. */
    val allAngles: List<Int>
        get() = buildList {
            for (a in angles) if (a !in this) add(a)
            for (h in highlightAngles) if (h !in this) add(h)
        }

    /**
     * Whether this lane should be highlighted as usable/recommended.
     *
     * Note: some third-party CarPlay apps (e.g. Baidu Maps) set status=1 (Good) on non-active
     * lanes that carry no TLV 0x0003 highlight angle, while setting TLV 0x0003 (and/or status=2)
     * on the active lane(s). Requiring status==2 or an explicit highlight angle keeps unused
     * lanes dimmed just like the CarPlay main screen.
     */
    val recommended: Boolean get() = status == STATUS_PREFERRED || highlightAngles.isNotEmpty()

    /** Status 2 is the explicitly preferred lane when multiple lanes are usable. */
    val preferred: Boolean get() = status == STATUS_PREFERRED

    companion object {
        const val STATUS_NOT_GOOD = 0
        const val STATUS_GOOD = 1
        const val STATUS_PREFERRED = 2
    }
}

/** One parsed `0x5204 LaneGuidanceInfoUpdate` frame, carrying its cache index and lane list. */
data class LaneGuidanceUpdate(
    val index: Int,
    val lanes: List<LaneGuidanceLane>,
    val hasComponentId: Boolean = true,
)

/** Parser for the lane list in iAP2 `0x5204`. */
object Iap2LaneGuidance {

    private const val FIELD_COMPONENT_ID = 0x0000
    private const val FIELD_LANE_GUIDANCE_INDEX = 0x0001
    private const val LANE_INFORMATION = 0x0002
    private const val FIELD_INDEX = 0x0000
    private const val FIELD_STATUS = 0x0001
    private const val FIELD_ANGLE = 0x0002
    private const val FIELD_ANGLE_HIGHLIGHT = 0x0003

    /**
     * Parses one `0x5204` payload including its outer `LaneGuidanceIndex` (TLV 0x0001) so callers
     * can index cached lane strips via `0x5201`'s `LaneGuidanceCurrentIndex` (0x0010).
     * Returns null if the payload is malformed.
     */
    fun parseFrame(payload: ByteArray): LaneGuidanceUpdate? {
        val outer = runCatching { Iap2ParameterList.parse(payload) }.getOrNull() ?: return null
        val hasComponentId = outer.has(FIELD_COMPONENT_ID)
        val laneGuidanceIndex = outer.first(FIELD_LANE_GUIDANCE_INDEX)?.u16() ?: 0
        val lanes = outer.all(LANE_INFORMATION).mapNotNull { parameter ->
            val fields = runCatching { Iap2ParameterList.parse(parameter.payload) }.getOrNull()
                ?: return@mapNotNull null
            LaneGuidanceLane(
                index = fields.first(FIELD_INDEX)?.u16() ?: 0,
                status = fields.first(FIELD_STATUS)?.u8() ?: 0,
                angles = fields.all(FIELD_ANGLE).flatMap { it.s16List() },
                highlightAngles = fields.all(FIELD_ANGLE_HIGHLIGHT).flatMap { it.s16List() },
            )
        }.sortedBy { it.index }
        return LaneGuidanceUpdate(
            index = laneGuidanceIndex,
            lanes = lanes,
            hasComponentId = hasComponentId,
        )
    }

    /**
     * Every lane carried by one `0x5204` payload. A malformed payload yields an empty list rather
     * than an exception: lane guidance is optional and must never break the session.
     */
    fun parse(payload: ByteArray): List<LaneGuidanceLane> = parseFrame(payload)?.lanes ?: emptyList()

    private fun Iap2Parameter.u16(): Int =
        if (payload.size >= 2) ((payload[0].toInt() and 0xff) shl 8) or (payload[1].toInt() and 0xff) else 0

    private fun Iap2Parameter.u8(): Int = payload.firstOrNull()?.toInt()?.and(0xff) ?: 0

    private fun Iap2Parameter.s16List(): List<Int> {
        val bytes = payload
        if (bytes.size < 2) return emptyList()
        val count = bytes.size / 2
        return List(count) { i ->
            val raw = ((bytes[i * 2].toInt() and 0xff) shl 8) or (bytes[i * 2 + 1].toInt() and 0xff)
            if (raw and 0x8000 != 0) raw - 0x10000 else raw
        }
    }
}
