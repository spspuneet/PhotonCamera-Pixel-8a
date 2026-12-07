package com.hinnka.mycamera.processor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.hinnka.mycamera.camera.MultiFrameConfig

class SabreReconstructionGridTest {
    @Test fun boundedPixelGridPreservesFinalDimensions() {
        val (w, h) = checkNotNull(SabreReconstructionGrid.dimensions(4624, 3472, 16384))
        assertEquals(5780, w)
        assertEquals(4340, h)
        val residual = SabreReconstructionGrid.residualScale(2f, 4624, w)
        assertEquals(1.6f, residual, 0.00001f)
        assertEquals(9248, MultiFrameConfig.scaledRawOutputDimension(w, residual))
        assertEquals(6944, MultiFrameConfig.scaledRawOutputDimension(h, residual))
    }

    @Test fun refusesUnsupportedGridAndLimits() {
        assertNull(SabreReconstructionGrid.dimensions(4624, 3472, 4096))
        assertNull(SabreReconstructionGrid.dimensions(2312, 1736, 16384))
        assertEquals(2f, SabreReconstructionGrid.residualScale(2f, 4624, 4624), 0f)
    }
}
