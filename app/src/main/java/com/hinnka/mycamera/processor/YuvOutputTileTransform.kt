package com.hinnka.mycamera.processor

/** Compose the original output transform with the readback rotation and a tile origin. */
internal object YuvOutputTileTransform {
    fun forTile(
        base: FloatArray,
        rotation: Int,
        gpuWidth: Int,
        gpuHeight: Int,
        left: Int,
        top: Int,
    ): FloatArray {
        require(base.size == 6 && gpuWidth > 0 && gpuHeight > 0)
        // Original pipeline renders an unrotated intermediate for 90/270,
        // then samples it with the READBACK_RESOLVE_FRAGMENT_SHADER mapping.
        val rotated = when (rotation) {
            90 -> floatArrayOf(
                -base[1], base[0], base[2] + base[1] * (gpuHeight - 1),
                -base[4], base[3], base[5] + base[4] * (gpuHeight - 1),
            )
            270 -> floatArrayOf(
                base[1], -base[0], base[2] + base[0] * (gpuWidth - 1),
                base[4], -base[3], base[5] + base[3] * (gpuWidth - 1),
            )
            0, 180 -> base.copyOf()
            else -> error("Invalid YUV output rotation: $rotation")
        }
        rotated[2] += rotated[0] * left + rotated[1] * top
        rotated[5] += rotated[3] * left + rotated[4] * top
        return rotated
    }
}
