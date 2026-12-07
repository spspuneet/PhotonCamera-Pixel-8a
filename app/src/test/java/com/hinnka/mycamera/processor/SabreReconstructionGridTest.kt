package com.hinnka.mycamera.processor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.hinnka.mycamera.camera.MultiFrameConfig

class SabreReconstructionGridTest {
    @Test fun scratchBandsStayWithinBudgetAtPixelResolutions() {
        for ((w, h) in listOf(4624 to 3472, 5780 to 4340, 9248 to 6944, 18496 to 13888)) {
            for (bpp in listOf(2, 8)) {
                val rows = SabreReconstructionGrid.scratchRows(w, h, bpp)
                org.junit.Assert.assertTrue(rows in 1..h)
                org.junit.Assert.assertTrue(w.toLong() * rows * bpp <= SabreReconstructionGrid.SCRATCH_BUDGET_BYTES)
                val covered = (0 until h step rows).sumOf { minOf(rows, h - it) }
                assertEquals(h, covered)
            }
        }
        assertEquals(10, SabreReconstructionGrid.scratchRows(10, 10, 8))
    }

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
