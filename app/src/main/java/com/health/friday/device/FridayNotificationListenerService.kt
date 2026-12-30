package com.health.friday.device

import com.health.friday.bridge.FridayNotificationListener

/**
 * Compatibility service entry so granting notification access to either
 * "FRIDAY Assistant" or "FRIDAY Cross-App Notification Listener" feeds the
 * unified NotificationIntelligenceStore and reply bridge.
 */
class FridayNotificationListenerService : FridayNotificationListener()
