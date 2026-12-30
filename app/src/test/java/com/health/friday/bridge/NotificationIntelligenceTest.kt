package com.health.friday.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NotificationIntelligenceTest {

    @Before
    fun resetStore() {
        NotificationIntelligenceStore.clearAll()
    }

    @Test
    fun classifierDetectsFinanceAndUrgentMessages() {
        val (finCat, finImp) = NotificationClassifier.classify(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Bank Alert",
            text = "Rs. 1250 debited via UPI",
            isOngoing = false,
            hasReplyAction = false
        )
        assertEquals(NotificationCategory.FINANCE, finCat)
        assertEquals(NotificationImportance.HIGH, finImp)

        val (msgCat, msgImp) = NotificationClassifier.classify(
            packageName = "com.whatsapp",
            title = "Mom",
            text = "Call me urgent ASAP",
            isOngoing = false,
            hasReplyAction = true
        )
        assertEquals(NotificationCategory.MESSAGE, msgCat)
        assertEquals(NotificationImportance.HIGH, msgImp)

        val (promoCat, promoImp) = NotificationClassifier.classify(
            packageName = "com.example.shop",
            title = "50% discount sale",
            text = "Flash promo deals today",
            isOngoing = false,
            hasReplyAction = false
        )
        assertEquals(NotificationCategory.GENERAL, promoCat)
        assertEquals(NotificationImportance.LOW, promoImp)
    }

    @Test
    fun storeDeduplicatesIgnoresSelfAndSummarizes() {
        NotificationIntelligenceStore.record(
            key = "self-1",
            packageName = "com.health.friday",
            title = "FRIDAY",
            text = "Internal",
            timestamp = 1_000L,
            isOngoing = false,
            hasReplyAction = false
        )
        assertTrue(NotificationIntelligenceStore.notifications.value.isEmpty())

        NotificationIntelligenceStore.record(
            key = "wa-1",
            packageName = "com.whatsapp",
            title = "Alex",
            text = "Hey, meeting in 10 min",
            timestamp = 2_000L,
            isOngoing = false,
            hasReplyAction = true
        )
        // Duplicate at identical timestamp should not duplicate entry
        NotificationIntelligenceStore.record(
            key = "wa-1",
            packageName = "com.whatsapp",
            title = "Alex",
            text = "Hey, meeting in 10 min",
            timestamp = 2_000L,
            isOngoing = false,
            hasReplyAction = true
        )

        val list = NotificationIntelligenceStore.query(unreadOnly = true)
        assertEquals(1, list.size)
        assertEquals("WhatsApp", list.first().appLabel)
        assertTrue(list.first().hasReplyAction)

        val digest = NotificationIntelligenceStore.buildSummaryDigest(unreadOnly = true)
        assertTrue(digest.contains("1 total"))
        assertTrue(digest.contains("Alex"))

        NotificationIntelligenceStore.markAllRead()
        assertFalse(NotificationIntelligenceStore.query(unreadOnly = true).isNotEmpty())
    }
}
