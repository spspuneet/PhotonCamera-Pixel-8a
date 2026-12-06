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
}
