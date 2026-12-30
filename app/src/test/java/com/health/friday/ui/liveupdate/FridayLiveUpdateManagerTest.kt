package com.health.friday.ui.liveupdate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FridayLiveUpdateManagerTest {

    @Test
    fun formatWaterChipText_formatsWithin7CharsAndGoalState() {
        assertEquals("0ml", FridayLiveUpdateManager.formatWaterChipText(0, 2500))
        assertEquals("750ml", FridayLiveUpdateManager.formatWaterChipText(750, 2500))
        assertEquals("1.0L", FridayLiveUpdateManager.formatWaterChipText(1000, 2500))
        assertEquals("1.8L", FridayLiveUpdateManager.formatWaterChipText(1750, 2500))
        assertEquals("Goal ✓", FridayLiveUpdateManager.formatWaterChipText(2500, 2500))
        assertEquals("Goal ✓", FridayLiveUpdateManager.formatWaterChipText(3000, 2500))

        listOf(0, 250, 750, 1000, 1750, 2500).forEach { ml ->
            assertTrue(FridayLiveUpdateManager.formatWaterChipText(ml, 2500).length <= 7)
        }
    }

    @Test
    fun formatStepsChipText_formatsWithin7CharsAndGoalState() {
        assertEquals("0", FridayLiveUpdateManager.formatStepsChipText(0, 8000))
        assertEquals("850", FridayLiveUpdateManager.formatStepsChipText(850, 8000))
        assertEquals("1.2k", FridayLiveUpdateManager.formatStepsChipText(1200, 8000))
        assertEquals("4.8k", FridayLiveUpdateManager.formatStepsChipText(4800, 8000))
        assertEquals("Goal ✓", FridayLiveUpdateManager.formatStepsChipText(8000, 8000))
        assertEquals("Goal ✓", FridayLiveUpdateManager.formatStepsChipText(9500, 8000))

        listOf(0, 450, 1200, 7999, 8000).forEach { steps ->
            assertTrue(FridayLiveUpdateManager.formatStepsChipText(steps, 8000).length <= 7)
        }
    }

    @Test
    fun scaleProgress_clampsBetweenZeroAndMaxScale() {
        assertEquals(0, FridayLiveUpdateManager.scaleProgress(-100, 2500))
        assertEquals(0, FridayLiveUpdateManager.scaleProgress(0, 2500))
        assertEquals(500, FridayLiveUpdateManager.scaleProgress(1250, 2500))
        assertEquals(1000, FridayLiveUpdateManager.scaleProgress(2500, 2500))
        assertEquals(1000, FridayLiveUpdateManager.scaleProgress(5000, 2500))
        assertEquals(1000, FridayLiveUpdateManager.scaleProgress(100, 0))
    }
}
