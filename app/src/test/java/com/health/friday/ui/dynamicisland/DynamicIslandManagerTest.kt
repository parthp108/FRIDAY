package com.health.friday.ui.dynamicisland

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DynamicIslandManagerTest {

    @Before
    fun setUp() {
        DynamicIslandManager.clearAll()
    }

    @After
    fun tearDown() {
        DynamicIslandManager.clearAll()
    }

    @Test
    fun waterNudge_updatesProgressInPlaceWithoutDismissing() {
        var loggedMl = 0
        DynamicIslandManager.postWaterNudge(
            currentMl = 1000,
            targetMl = 2500,
            onLog250ml = { loggedMl += 250 },
            onLog500ml = { loggedMl += 500 }
        )

        val initial = DynamicIslandManager.currentEvent.value
        assertNotNull(initial)
        assertEquals(DynamicIslandType.WATER, initial?.type)
        assertEquals(1000, initial?.currentProgress)
        assertTrue(DynamicIslandManager.isExpanded.value)
        assertFalse(initial!!.dismissOnPrimaryAction)
        assertFalse(initial.dismissOnSecondaryAction)

        initial.onPrimaryAction?.invoke()
        val after250 = DynamicIslandManager.currentEvent.value
        assertEquals(250, loggedMl)
        assertEquals(1250, after250?.currentProgress)
        assertEquals("1250 / 2500 ml", after250?.badgeText)
        assertTrue(DynamicIslandManager.isExpanded.value)

        after250?.onSecondaryAction?.invoke()
        val after500 = DynamicIslandManager.currentEvent.value
        assertEquals(750, loggedMl)
        assertEquals(1750, after500?.currentProgress)
    }

    @Test
    fun queueing_holdsPendingEventsAndAdvancesOnDismiss() {
        DynamicIslandManager.postReminder(
            title = "Stand up",
            message = "Stretch for 2 minutes",
            reminderId = 10L
        )
        DynamicIslandManager.postNotification(
            title = "Bank Alert",
            message = "Payment confirmed",
            appLabel = "Bank"
        )
        DynamicIslandManager.postAiNudge(
            message = "Focus block ready",
            nudgeType = "focus"
        )

        assertEquals(2, DynamicIslandManager.queuedCount.value)
        assertEquals(DynamicIslandType.REMINDER, DynamicIslandManager.currentEvent.value?.type)

        DynamicIslandManager.dismiss()
        assertEquals(1, DynamicIslandManager.queuedCount.value)
        assertEquals(DynamicIslandType.NOTIFICATION, DynamicIslandManager.currentEvent.value?.type)

        DynamicIslandManager.dismiss()
        assertEquals(0, DynamicIslandManager.queuedCount.value)
        assertEquals(DynamicIslandType.AI_NUDGE, DynamicIslandManager.currentEvent.value?.type)

        DynamicIslandManager.dismiss()
        assertNull(DynamicIslandManager.currentEvent.value)
        assertFalse(DynamicIslandManager.isExpanded.value)
    }

    @Test
    fun replaceIfBusy_replacesActiveEventImmediately() {
        DynamicIslandManager.postReminder(
            title = "Stand up",
            message = "Stretch",
            reminderId = 11L
        )
        DynamicIslandManager.postWaterNudge(
            currentMl = 500,
            targetMl = 2500,
            replaceIfBusy = true
        )

        assertEquals(0, DynamicIslandManager.queuedCount.value)
        assertEquals(DynamicIslandType.WATER, DynamicIslandManager.currentEvent.value?.type)
        assertTrue(DynamicIslandManager.isExpanded.value)
    }

    @Test
    fun collapseAndExpand_togglesExpandedState() {
        DynamicIslandManager.postSystemAlert(
            title = "Elevated HR",
            message = "Resting HR above baseline"
        )
        assertTrue(DynamicIslandManager.isExpanded.value)

        DynamicIslandManager.collapse()
        assertFalse(DynamicIslandManager.isExpanded.value)
        assertNotNull(DynamicIslandManager.currentEvent.value)

        DynamicIslandManager.expand()
        assertTrue(DynamicIslandManager.isExpanded.value)
    }
}
