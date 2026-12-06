package com.hinnka.mycamera.viewmodel

import com.hinnka.mycamera.camera.PhotoSceneMode
import com.hinnka.mycamera.camera.MultiFrameConfig
import com.hinnka.mycamera.processor.MgcSpatialOutputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MultiFrameOutputScaleTest {
    @Test
    fun pixelRawScaleMigrationKeepsExplicitChoices() {
        assertEquals(2f, MultiFrameConfig.resolvePixelRawOutputScale(null, null), 0f)
        assertEquals(2f, MultiFrameConfig.resolvePixelRawOutputScale(null, 1f), 0f)
        assertEquals(1.5f, MultiFrameConfig.resolvePixelRawOutputScale(null, 1.5f), 0f)
        assertEquals(1f, MultiFrameConfig.resolvePixelRawOutputScale(1f, 2f), 0f)
        assertEquals(2f, MultiFrameConfig.resolvePixelRawOutputScale(2f, 1f), 0f)
    }

    @Test
    fun regularRawRgbPreservesRequestedOutputScale() {
        assertEquals(2f, resolveRawStackOutputScale(2f, PhotoSceneMode.PHOTO, false, MgcSpatialOutputMode.RGB), 0f)
        assertEquals(1.5f, resolveRawStackOutputScale(1.5f, PhotoSceneMode.PHOTO, false, MgcSpatialOutputMode.RGB), 0f)
    }

    @Test
    fun specialRawModesKeepNativeOutputUntilValidated() {
        assertEquals(1f, resolveRawStackOutputScale(2f, PhotoSceneMode.PORTRAIT, false, MgcSpatialOutputMode.RGB), 0f)
        assertEquals(1f, resolveRawStackOutputScale(2f, PhotoSceneMode.NIGHT, false, MgcSpatialOutputMode.RGB), 0f)
        assertEquals(1f, resolveRawStackOutputScale(2f, PhotoSceneMode.PHOTO, true, MgcSpatialOutputMode.RGB), 0f)
        assertEquals(1f, resolveRawStackOutputScale(2f, PhotoSceneMode.PHOTO, false, MgcSpatialOutputMode.BAYER), 0f)
    }

    @Test
    fun disabledModesResolveToNull() {
        assertNull(resolveMultiFrameOutputScale(useJpgMax = false, useRawMax = false, rawMaxOutputScale = 1.5f))
    }

    @Test
    fun jpgMaxResolvesToNativeScale() {
        assertEquals(1f, resolveMultiFrameOutputScale(useJpgMax = true, useRawMax = false, rawMaxOutputScale = 1.8f))
    }

    @Test
    fun rawMaxUsesClampedFloatingPointScale() {
        assertEquals(1.35f, resolveMultiFrameOutputScale(useJpgMax = false, useRawMax = true, rawMaxOutputScale = 1.35f))
        assertEquals(1f, resolveMultiFrameOutputScale(useJpgMax = false, useRawMax = true, rawMaxOutputScale = 0.5f))
        assertEquals(2f, resolveMultiFrameOutputScale(useJpgMax = false, useRawMax = true, rawMaxOutputScale = 2.5f))
        assertEquals(
            1f,
            resolveMultiFrameOutputScale(useJpgMax = false, useRawMax = true, rawMaxOutputScale = Float.NaN),
        )
    }

    @Test
    fun rawMaxTakesPrecedenceForConflictingPreferences() {
        assertEquals(1.6f, resolveMultiFrameOutputScale(useJpgMax = true, useRawMax = true, rawMaxOutputScale = 1.6f))
    }
}
