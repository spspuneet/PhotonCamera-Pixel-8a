package com.hinnka.mycamera.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class RawBurstMemoryBudgetTest {
    @Test fun packedAccountsForPreviewExpansion() {
        assertEquals(52177216L, RawBurstMemoryBudget.retainedBytes(20068160L, 4624, 3472, true))
    }
    @Test fun unpackedDoesNotDoubleCount() {
        assertEquals(32109056L, RawBurstMemoryBudget.retainedBytes(32109056L, 4624, 3472, false))
    }
}
