package com.hinnka.mycamera.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionAwareBurstPlannerTest {
    @Test fun fitBudgetMaintainsIntegrationWithinFiftyFrames() {
        val ideal = checkNotNull(MotionAwareBurstPlanner.estimate(547, 33_280_280, 100_000, 6400, 20, 3393.75, 0.029555937647439526, 2.0))
        val plan = checkNotNull(MotionAwareBurstPlanner.fitBudget(ideal, 547, 33_280_280, 20, 6400, 50))
        assertEquals(50, plan.frameCount)
        assertEquals(13_312_112L, plan.exposureNs)
        assertEquals(1368, plan.iso)
        assertEquals(1.0, plan.nominalIntegrationRatio, 0.00001)
        assertTrue(plan.estimatedBlurPx > 1.0)
    }

    @Test fun fitBudgetHonorsIsoLimit() {
        val ideal = checkNotNull(MotionAwareBurstPlanner.estimate(400, 40_000_000, 100_000, 800, 20, 1000.0, 0.05, 2.0))
        val plan = checkNotNull(MotionAwareBurstPlanner.fitBudget(ideal, 400, 40_000_000, 20, 800, 50))
        assertEquals(20_000_000L, plan.exposureNs)
        assertEquals(800, plan.iso)
        assertEquals(40, plan.frameCount)
    }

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
