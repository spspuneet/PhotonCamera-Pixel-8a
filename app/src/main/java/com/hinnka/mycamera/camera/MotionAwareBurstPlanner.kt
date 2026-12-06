package com.hinnka.mycamera.camera

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Diagnostic estimate for future adaptive capture; never a sensor request by itself. */
internal object MotionAwareBurstPlanner {
    data class Candidate(
        val exposureNs: Long,
        val iso: Int,
        val estimatedBlurPx: Double,
        val exposureProductRatio: Double,
        val equalIntegrationFrames: Int,
    )

    fun estimate(
        baseIso: Int,
        baseExposureNs: Long,
        minExposureNs: Long,
        maxIso: Int,
        normalFrames: Int,
        focalPixels: Double,
        cameraAngularRateRadPerSec: Double,
        outputScale: Double,
        blurBudgetPx: Double = 1.0,
    ): Candidate? {
        if (baseIso <= 0 || baseIso > maxIso || minExposureNs <= 0 ||
            baseExposureNs < minExposureNs || normalFrames <= 0 ||
            !focalPixels.isFinite() || focalPixels <= 0 ||
            !cameraAngularRateRadPerSec.isFinite() || cameraAngularRateRadPerSec < 0 ||
            !outputScale.isFinite() || outputScale < 1 ||
            !blurBudgetPx.isFinite() || blurBudgetPx <= 0
        ) return null
        val pxPerSecond = focalPixels * cameraAngularRateRadPerSec * outputScale
        if (!pxPerSecond.isFinite()) return null
        val estimatedBlur = pxPerSecond * (baseExposureNs / 1e9)
        val boundNs = if (pxPerSecond == 0.0) baseExposureNs.toDouble()
            else floor(blurBudgetPx / pxPerSecond * 1e9)
        val shutter = boundNs.coerceIn(minExposureNs.toDouble(), baseExposureNs.toDouble()).toLong()
        val product = baseIso.toDouble() * baseExposureNs
        val requestedIso = product / shutter
        val plannedIso = requestedIso.coerceIn(baseIso.toDouble(), maxIso.toDouble()).roundToInt()
        // Nominal photon integration, not wall time and not equal SNR across different gain.
        val requiredFrames = ceil(normalFrames.toDouble() * baseExposureNs / shutter)
            .coerceIn(1.0, Int.MAX_VALUE.toDouble()).toInt()
        return Candidate(shutter, plannedIso, estimatedBlur,
            plannedIso.toDouble() * shutter / product, requiredFrames)
    }
}
