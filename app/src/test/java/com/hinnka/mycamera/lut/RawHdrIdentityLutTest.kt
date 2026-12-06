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
        assertFalse(LutRenderLayer(null, ColorRecipeParams.DEFAULT.copy(exposure = 1f)).isIdentityForRawHdr())
    }
}
