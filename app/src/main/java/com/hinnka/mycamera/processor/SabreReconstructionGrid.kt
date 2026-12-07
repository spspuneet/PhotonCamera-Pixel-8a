package com.hinnka.mycamera.processor

/** A deliberately bounded first experiment. Alignment and CFA sampling stay in sensor coordinates. */
internal object SabreReconstructionGrid {
    const val SCALE = 1.25f
    const val SCRATCH_BUDGET_BYTES = 4L * 1024 * 1024

    /** Full-width strips retain global coordinates while bounding temporary storage. */
    fun scratchRows(width: Int, height: Int, bytesPerPixel: Int): Int {
        require(width > 0 && height > 0 && bytesPerPixel > 0)
        return (SCRATCH_BUDGET_BYTES / (width.toLong() * bytesPerPixel))
            .coerceIn(1L, height.toLong()).toInt()
    }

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
