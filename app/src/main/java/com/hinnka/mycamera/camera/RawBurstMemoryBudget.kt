package com.hinnka.mycamera.camera

/** Cache accounting is deliberately conservative: packed camera pixels may acquire a uint16 preview copy. */
internal object RawBurstMemoryBudget {
    // Architectural target, not a supported reader/capture limit. Do not increase
    // MultiFrameConfig.MAX_FRAME_COUNT until streaming acquisition and fusion are measured.
    const val TARGET_MAX_FRAMES = 50

    fun retainedBytes(cameraBytes: Long, width: Int, height: Int, packed: Boolean): Long {
        require(cameraBytes > 0 && width > 0 && height > 0)
        val expansion = if (packed) width.toLong() * height * 2 else 0L
        return if (cameraBytes > Long.MAX_VALUE - expansion) Long.MAX_VALUE else cameraBytes + expansion
    }
}
