package com.hinnka.mycamera.processor

/** A deliberately bounded first experiment. Alignment and CFA sampling stay in sensor coordinates. */
internal object SabreReconstructionGrid {
    const val SCALE = 1.25f

    fun dimensions(width: Int, height: Int, maxTextureSize: Int): Pair<Int, Int>? {
        if (width != 4624 || height != 3472) return null
        val w = width * 5 / 4
        val h = height * 5 / 4
        return if (w <= maxTextureSize && h <= maxTextureSize) w to h else null
    }

    fun residualScale(requestedScale: Float, sensorWidth: Int, reconstructionWidth: Int): Float {
        if (sensorWidth <= 0 || reconstructionWidth <= sensorWidth) return requestedScale
        return (requestedScale * sensorWidth / reconstructionWidth).coerceAtLeast(1f)
    }
}
