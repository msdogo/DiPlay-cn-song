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

    /** Status 1 (Good) and 2 (Preferred) are usable/recommended lanes; 0 is NotGood. */
    val recommended: Boolean get() = status == STATUS_GOOD || status == STATUS_PREFERRED

    /** Status 2 is the explicitly preferred lane when multiple lanes are usable. */
    val preferred: Boolean get() = status == STATUS_PREFERRED

    companion object {
        const val STATUS_NOT_GOOD = 0
        const val STATUS_GOOD = 1
        const val STATUS_PREFERRED = 2
    }
}

/** Parser for the lane list in iAP2 `0x5204`. */
object Iap2LaneGuidance {

    private const val LANE_INFORMATION = 0x0002
    private const val FIELD_INDEX = 0x0000
    private const val FIELD_STATUS = 0x0001
    private const val FIELD_ANGLE = 0x0002
    private const val FIELD_ANGLE_HIGHLIGHT = 0x0003

    /**
     * Every lane carried by one `0x5204` payload. A malformed payload yields an empty list rather
     * than an exception: lane guidance is optional and must never break the session.
     */
    fun parse(payload: ByteArray): List<LaneGuidanceLane> {
        val outer = runCatching { Iap2ParameterList.parse(payload) }.getOrNull() ?: return emptyList()
        return outer.all(LANE_INFORMATION).mapNotNull { parameter ->
            val fields = runCatching { Iap2ParameterList.parse(parameter.payload) }.getOrNull()
                ?: return@mapNotNull null
            LaneGuidanceLane(
                index = fields.first(FIELD_INDEX)?.u16() ?: 0,
                status = fields.first(FIELD_STATUS)?.u8() ?: 0,
                angles = fields.all(FIELD_ANGLE).flatMap { it.s16List() },
                highlightAngles = fields.all(FIELD_ANGLE_HIGHLIGHT).flatMap { it.s16List() },
            )
        }.sortedBy { it.index }
    }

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
