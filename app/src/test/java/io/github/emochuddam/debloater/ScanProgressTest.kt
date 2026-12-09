package io.github.emochuddam.debloater

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanProgressTest {
    @Test fun displayedProgressTracksCompletedScanWork() {
        assertEquals(0, scanPercent(null))
        assertEquals(listOf(0, 11, 22, 33, 44, 55, 66, 77, 88, 100),
            (0..SCAN_STEP_COUNT).map(::scanPercent))
    }
}
