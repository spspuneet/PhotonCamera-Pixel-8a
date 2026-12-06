package com.hinnka.mycamera.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionAwareBurstPlannerTest {
    @Test fun staticScenePreservesMeteredExposure() {
        val result = checkNotNull(MotionAwareBurstPlanner.estimate(400, 40_000_000, 100_000, 6400, 20, 1000.0, 0.0, 2.0))
        assertEquals(40_000_000L, result.exposureNs)
        assertEquals(400, result.iso)
        assertEquals(20, result.equalIntegrationFrames)
    }

    @Test fun movingCameraRequestsShorterExposureAndMoreIntegrationFrames() {
        val result = checkNotNull(MotionAwareBurstPlanner.estimate(400, 40_000_000, 100_000, 6400, 20, 1000.0, 0.05, 2.0))
        assertEquals(10_000_000L, result.exposureNs)
        assertEquals(1600, result.iso)
        assertEquals(80, result.equalIntegrationFrames)
        assertEquals(1.0, result.exposureProductRatio, 0.001)
    }

    @Test fun limitedIsoReportsDeficitWithoutClaimingEquivalentExposure() {
        val result = checkNotNull(MotionAwareBurstPlanner.estimate(400, 40_000_000, 100_000, 800, 20, 1000.0, 0.05, 2.0))
        assertEquals(800, result.iso)
        assertTrue(result.exposureProductRatio < 1.0)
    }

    @Test fun invalidMotionIsNotTreatedAsStationary() {
        assertNull(MotionAwareBurstPlanner.estimate(400, 40_000_000, 100_000, 6400, 20, 1000.0, Double.NaN, 2.0))
    }
}
