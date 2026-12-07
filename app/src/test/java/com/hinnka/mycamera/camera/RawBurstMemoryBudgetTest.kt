package com.hinnka.mycamera.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class RawBurstMemoryBudgetTest {
    @Test fun pressureRespectsSystemHeadroom() {
        val mib = 1024L * 1024
        assertEquals(0L, RawBurstMemoryBudget.pressureLimit(400L * mib, 512L * mib, false))
        assertEquals(64L * mib, RawBurstMemoryBudget.pressureLimit(768L * mib, 512L * mib, false))
        assertEquals(384L * mib, RawBurstMemoryBudget.pressureLimit(4096L * mib, 512L * mib, false))
        assertEquals(0L, RawBurstMemoryBudget.pressureLimit(4096L * mib, 512L * mib, true))
    }

    @Test fun outstandingCaptureLeasesReduceOnlySpeculativeCache() {
        val mib = 1024L * 1024
        assertEquals(384L * mib, RawBurstMemoryBudget.cacheLimit(384L * mib, 0, 32L * mib))
        assertEquals(128L * mib, RawBurstMemoryBudget.cacheLimit(384L * mib, 8, 32L * mib))
        assertEquals(0L, RawBurstMemoryBudget.cacheLimit(384L * mib, 20, 32L * mib))
        assertEquals(0L, RawBurstMemoryBudget.cacheLimit(0L, 0, 32L * mib))
    }

    @Test fun packedAccountsForPreviewExpansion() {
        assertEquals(52177216L, RawBurstMemoryBudget.retainedBytes(20068160L, 4624, 3472, true))
    }
    @Test fun unpackedDoesNotDoubleCount() {
        assertEquals(32109056L, RawBurstMemoryBudget.retainedBytes(32109056L, 4624, 3472, false))
    }
}
