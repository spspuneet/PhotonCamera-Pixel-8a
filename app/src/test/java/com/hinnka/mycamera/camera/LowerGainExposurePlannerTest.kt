package com.hinnka.mycamera.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LowerGainExposurePlannerTest {
    @Test fun preservesExposureWithinMotionBudget() {
        assertEquals(200 to 15_000_000L,
            MultiFrameExposurePlanner.planLowerGain(300, 10_000_000L, 50, 3200, 1000L, 100_000_000L))
    }
    @Test fun doesNotExtendLongExposureOrMinimumGain() {
        assertNull(MultiFrameExposurePlanner.planLowerGain(300, 40_000_000L, 50, 3200, 1000L, 100_000_000L))
        assertNull(MultiFrameExposurePlanner.planLowerGain(50, 10_000_000L, 50, 3200, 1000L, 100_000_000L))
    }
    @Test fun ultraNightTradesGainForIntegration() {
        val plan = checkNotNull(MultiFrameExposurePlanner.planUltraNight(
            1600, 33_333_333L, 50, 9800, 60_000L, 16_000_000_000L,
        ))
        org.junit.Assert.assertEquals(800, plan.first)
        org.junit.Assert.assertEquals(66_666_666L, plan.second)
    }

    @Test fun ultraNightBoundsAndBrightScene() {
        val plan = checkNotNull(MultiFrameExposurePlanner.planUltraNight(
            1600, 80_000_000L, 50, 9800, 60_000L, 16_000_000_000L,
        ))
        org.junit.Assert.assertEquals(1280, plan.first)
        org.junit.Assert.assertEquals(100_000_000L, plan.second)
        org.junit.Assert.assertNull(MultiFrameExposurePlanner.planUltraNight(
            100, 10_000_000L, 50, 9800, 60_000L, 16_000_000_000L,
        ))
        org.junit.Assert.assertNull(MultiFrameExposurePlanner.planUltraNight(
            1600, 100_000_000L, 50, 9800, 60_000L, 16_000_000_000L,
        ))
    }
}
