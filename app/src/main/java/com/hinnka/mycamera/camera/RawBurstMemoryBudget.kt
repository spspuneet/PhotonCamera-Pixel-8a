package com.hinnka.mycamera.camera

/** Cache accounting is deliberately conservative: packed camera pixels may acquire a uint16 preview copy. */
internal object RawBurstMemoryBudget {
    // Architectural target, not a supported reader/capture limit. Do not increase
    // MultiFrameConfig.MAX_FRAME_COUNT until streaming acquisition and fusion are measured.
    const val TARGET_MAX_FRAMES = 50
    const val MAX_ZSL_BYTES = 384L * 1024 * 1024

    /** Leave Android's low-memory reserve untouched, plus three quarters of free headroom. */
    fun pressureLimit(availableBytes: Long, thresholdBytes: Long, lowMemory: Boolean): Long {
        if (lowMemory) return 0L
        val headroom = (availableBytes.coerceAtLeast(0L) - thresholdBytes.coerceAtLeast(0L)).coerceAtLeast(0L)
        return minOf(MAX_ZSL_BYTES, headroom / 4L)
    }

    /** Other retained camera leases and reservations take precedence over speculative ZSL history. */
    fun cacheLimit(pressureLimit: Long, outstandingFrames: Int, estimatedFrameBytes: Long): Long {
        require(outstandingFrames >= 0 && estimatedFrameBytes > 0L)
        val budget = pressureLimit.coerceIn(0L, MAX_ZSL_BYTES)
        // Clamp before multiplying to avoid overflow and preserve a nonnegative limit.
        if (outstandingFrames.toLong() > budget / estimatedFrameBytes) return 0L
        return budget - outstandingFrames.toLong() * estimatedFrameBytes
    }

    fun retainedBytes(cameraBytes: Long, width: Int, height: Int, packed: Boolean): Long {
        require(cameraBytes > 0 && width > 0 && height > 0)
        val expansion = if (packed) width.toLong() * height * 2 else 0L
        return if (cameraBytes > Long.MAX_VALUE - expansion) Long.MAX_VALUE else cameraBytes + expansion
    }
}
