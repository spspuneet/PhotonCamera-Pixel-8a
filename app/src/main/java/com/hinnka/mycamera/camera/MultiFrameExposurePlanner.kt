package com.hinnka.mycamera.camera

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal data class MultiFrameLongExposurePlan(
    val sensitivityIso: Int,
    val exposureTimeNs: Long,
    val targetExposureProduct: Double,
    val plannedExposureProduct: Double,
    val plannedDeltaEv: Double,
    val exposureTimeUpperLimitNs: Long,
    val isoUpperLimited: Boolean,
    val shutterUpperLimited: Boolean,
    val upperLimitsProduceLowerExposureThanBase: Boolean,
)

internal object MultiFrameExposurePlanner {
    private val LN_2 = ln(2.0)

    /**
     * Prefer lower gain only if the same exposure can be maintained within a modest
     * motion budget: at most 1.5x the AE shutter, and never extend past 1/30 s.
     * Null means preserve the metered exposure unchanged.
     */
    fun planLowerGain(
        baseIso: Int,
        baseExposureTimeNs: Long,
        isoLower: Int,
        isoUpper: Int,
        exposureTimeLowerNs: Long,
        exposureTimeUpperNs: Long,
    ): Pair<Int, Long>? {
        if (baseIso !in isoLower..isoUpper || baseExposureTimeNs !in exposureTimeLowerNs..exposureTimeUpperNs ||
            isoLower <= 0 || exposureTimeLowerNs <= 0L || baseIso <= isoLower) return null
        val limit = min(exposureTimeUpperNs, min(33_333_333L, (baseExposureTimeNs * 1.5).roundToLong()))
        if (limit <= baseExposureTimeNs) return null
        val product = baseIso.toDouble() * baseExposureTimeNs
        val targetIso = kotlin.math.ceil(product / limit).toInt().coerceIn(isoLower, isoUpper)
        if (targetIso >= baseIso) return null
        val targetTime = (product / targetIso).roundToLong().coerceIn(baseExposureTimeNs, limit)
        return targetIso to targetTime
    }

    /**
     * Handheld Ultra Night v1. Trade gain for real photon integration without raising
     * the metered exposure product. Only dim scenes use the longer exposure; never
     * extend past 100 ms or 2x the metered shutter. This is not a gyro/tripod classifier.
     */
    fun planUltraNight(
        baseIso: Int,
        baseExposureTimeNs: Long,
        isoLower: Int,
        isoUpper: Int,
        exposureTimeLowerNs: Long,
        exposureTimeUpperNs: Long,
    ): Pair<Int, Long>? {
        if (isoLower <= 0 || isoUpper < isoLower || exposureTimeLowerNs <= 0L ||
            exposureTimeUpperNs < exposureTimeLowerNs ||
            baseIso !in isoLower..isoUpper ||
            baseExposureTimeNs !in exposureTimeLowerNs..exposureTimeUpperNs ||
            baseIso < max(400, isoLower) || baseIso <= isoLower) return null
        val shutterLimit = min(exposureTimeUpperNs,
            min(100_000_000L, (baseExposureTimeNs.toDouble() * 2.0).roundToLong()))
        if (shutterLimit <= baseExposureTimeNs) return null
        val product = baseIso.toDouble() * baseExposureTimeNs
        val targetIso = kotlin.math.ceil(product / shutterLimit).toInt().coerceIn(isoLower, isoUpper)
        if (targetIso >= baseIso) return null
        val targetTime = (product / targetIso).roundToLong().coerceIn(baseExposureTimeNs, shutterLimit)
        return targetIso to targetTime
    }

    fun planLongExposure(
        baseIso: Int,
        baseExposureTimeNs: Long,
        isoLower: Int,
        isoUpper: Int,
        exposureTimeLowerNs: Long,
        exposureTimeUpperNs: Long,
        targetExposureEv: Float = MultiFrameConfig.LONG_FRAME_EXPOSURE_EV.toFloat(),
    ): MultiFrameLongExposurePlan {
        require(baseIso > 0 && baseExposureTimeNs > 0L) { "Base exposure must be positive" }
        require(isoLower > 0 && isoUpper >= isoLower) { "Invalid ISO range" }
        require(exposureTimeLowerNs > 0L && exposureTimeUpperNs >= exposureTimeLowerNs) {
            "Invalid exposure-time range"
        }

        val maximumLongExposureTimeNs = min(
            exposureTimeUpperNs,
            max(
                MultiFrameConfig.LONG_FRAME_MAX_EXPOSURE_TIME_NS,
                baseExposureTimeNs,
            ),
        )
        require(maximumLongExposureTimeNs >= exposureTimeLowerNs) {
            "Sensor minimum exposure time exceeds the long-frame shutter limit"
        }

        val exposureMultiplier = 2.0.pow(MultiFrameConfig.normalizeLongFrameExposureEv(targetExposureEv).toDouble())
        val baseExposureProduct = baseIso.toDouble() * baseExposureTimeNs.toDouble()
        val targetExposureProduct = baseExposureProduct * exposureMultiplier
        val unboundedExposureTimeNs = baseExposureTimeNs.toDouble() * exposureMultiplier
        val initialExposureTimeNs = unboundedExposureTimeNs
            .roundToLong()
            .coerceIn(exposureTimeLowerNs, maximumLongExposureTimeNs)
        val sensitivityIso = (targetExposureProduct / initialExposureTimeNs.toDouble())
            .roundToInt()
            .coerceIn(isoLower, isoUpper)
        val exposureTimeNs = (targetExposureProduct / sensitivityIso.toDouble())
            .roundToLong()
            .coerceIn(exposureTimeLowerNs, maximumLongExposureTimeNs)
        val plannedExposureProduct = sensitivityIso.toDouble() * exposureTimeNs.toDouble()

        return MultiFrameLongExposurePlan(
            sensitivityIso = sensitivityIso,
            exposureTimeNs = exposureTimeNs,
            targetExposureProduct = targetExposureProduct,
            plannedExposureProduct = plannedExposureProduct,
            plannedDeltaEv = ln(plannedExposureProduct / baseExposureProduct) / LN_2,
            exposureTimeUpperLimitNs = maximumLongExposureTimeNs,
            isoUpperLimited = sensitivityIso == isoUpper &&
                plannedExposureProduct < targetExposureProduct,
            shutterUpperLimited = unboundedExposureTimeNs > maximumLongExposureTimeNs.toDouble(),
            upperLimitsProduceLowerExposureThanBase = sensitivityIso == isoUpper &&
                exposureTimeNs == maximumLongExposureTimeNs &&
                plannedExposureProduct < baseExposureProduct,
        )
    }
}
