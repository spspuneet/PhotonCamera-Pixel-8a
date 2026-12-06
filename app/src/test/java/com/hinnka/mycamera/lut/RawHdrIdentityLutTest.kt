package com.hinnka.mycamera.lut

import com.hinnka.mycamera.model.ColorRecipeParams
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RawHdrIdentityLutTest {
    @Test fun identityRequiresNoLutOrNonDefaultRecipe() {
        assertTrue((null as LutRenderLayer?).isIdentityForRawHdr())
        assertTrue(LutRenderLayer(null, null).isIdentityForRawHdr())
        assertTrue(LutRenderLayer(null, ColorRecipeParams.DEFAULT).isIdentityForRawHdr())
        assertTrue(LutRenderLayer(null, ColorRecipeParams.DEFAULT.copy(remarks = "Neutral", lutIntensity = 0.5f)).isIdentityForRawHdr())
        assertFalse(LutRenderLayer(null, ColorRecipeParams.DEFAULT.copy(exposure = 1f)).isIdentityForRawHdr())
        assertFalse(LutRenderLayer(null, ColorRecipeParams.DEFAULT.copy(sharpness = 0.2f)).isIdentityForRawHdr())
        assertFalse(LutRenderLayer(null, ColorRecipeParams.DEFAULT.copy(masterCurvePoints = floatArrayOf(0f, 0f, 0.5f, 0.7f, 1f, 1f))).isIdentityForRawHdr())
    }
}
