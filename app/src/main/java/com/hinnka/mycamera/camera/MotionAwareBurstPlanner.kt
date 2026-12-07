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

    data class BudgetedCandidate(
        val exposureNs: Long,
        val iso: Int,
        val frameCount: Int,
        val nominalIntegrationRatio: Double,
        val estimatedBlurPx: Double,
    )

    /** Shadow mode only; nominal integration does not imply equal SNR or actual motion. */
    fun fitBudget(ideal: Candidate, baseIso: Int, baseExposureNs: Long,
                  normalFrames: Int, maxIso: Int, frameBudget: Int): BudgetedCandidate? {
        if (baseIso <= 0 || maxIso < baseIso || baseExposureNs <= 0 ||
            normalFrames <= 0 || frameBudget < normalFrames ||
            ideal.exposureNs !in 1L..baseExposureNs || !ideal.estimatedBlurPx.isFinite()) return null
        val integration = normalFrames.toDouble() * baseExposureNs
        val product = baseIso.toDouble() * baseExposureNs
        val shutter = maxOf(ideal.exposureNs.toDouble(), ceil(integration / frameBudget),
            ceil(product / maxIso)).coerceAtMost(baseExposureNs.toDouble()).toLong()
        val frames = ceil(integration / shutter).toInt().coerceIn(normalFrames, frameBudget)
        val gain = (product / shutter).roundToInt().coerceIn(baseIso, maxIso)
        return BudgetedCandidate(shutter, gain, frames, frames.toDouble() * shutter / integration,
            ideal.estimatedBlurPx * shutter / baseExposureNs)
    }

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
