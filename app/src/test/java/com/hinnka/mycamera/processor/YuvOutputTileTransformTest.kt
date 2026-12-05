package com.hinnka.mycamera.processor

import org.junit.Assert.assertEquals
import org.junit.Test

class YuvOutputTileTransformTest {
    @Test fun tilesPreserveGlobalSamplingForAllOrientations() {
        val base = floatArrayOf(0.5f, 0.125f, 3.5f, -0.25f, 0.5f, 7f)
        val gpuWidth = 8020
        val gpuHeight = 6012
        for (rotation in listOf(0, 90, 180, 270)) {
            for (left in listOf(0, 1024, 4096)) {
                for (top in listOf(0, 1024, 2048)) {
                    val t = YuvOutputTileTransform.forTile(base, rotation, gpuWidth, gpuHeight, left, top)
                    for ((x, y) in listOf(0 to 0, 1 to 511, 1023 to 1023)) {
                        val gx = left + x
                        val gy = top + y
                        val (sx, sy) = when (rotation) {
                            90 -> gy to (gpuHeight - 1 - gx)
                            270 -> (gpuWidth - 1 - gy) to gx
                            else -> gx to gy
                        }
                        assertEquals(base[0] * sx + base[1] * sy + base[2],
                            t[0] * x + t[1] * y + t[2], 0.002f)
                        assertEquals(base[3] * sx + base[4] * sy + base[5],
                            t[3] * x + t[4] * y + t[5], 0.002f)
                    }
                }
            }
        }
    }
}
