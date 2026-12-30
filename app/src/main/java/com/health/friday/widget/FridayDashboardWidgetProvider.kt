package com.health.friday.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.health.friday.FridayApplication
import com.health.friday.MainActivity
import com.health.friday.R
import com.health.friday.bridge.NotificationImportance
import com.health.friday.bridge.NotificationIntelligenceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FridayDashboardWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        scope.launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == ACTION_ADD_WATER_250 || action == ACTION_REFRESH) {
            val pendingResult = goAsync()
            scope.launch {
                try {
                    val container = (context.applicationContext as? FridayApplication)?.container
                    if (action == ACTION_ADD_WATER_250 && container != null) {
                        container.waterRepository.addWater(250)
                    }
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(
                        ComponentName(context, FridayDashboardWidgetProvider::class.java)
                    )
                    if (ids.isNotEmpty()) {
                        updateWidgets(context, manager, ids)
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    private suspend fun updateWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext as? FridayApplication
        val container = app?.container ?: return

        val meals = runCatching { container.nutritionRepository.observeTodayMeals().first() }
            .getOrDefault(emptyList())
        val totalCalories = meals.sumOf { it.calories }

        val waterEntries = runCatching { container.waterRepository.observeTodayEntries().first() }
            .getOrDefault(emptyList())
        val totalWaterMl = waterEntries.sumOf { it.amountMl }

        val openTasks = runCatching { container.todoRepository.getTodosNow().count { !it.isDone } }
            .getOrDefault(0)

        val now = System.currentTimeMillis()
        val nextReminder = runCatching {
            container.reminderRepository.getRemindersNow()
                .filter { it.enabled && it.timeMillis >= now }
                .minByOrNull { it.timeMillis }
        }.getOrNull()

        val priorityAlert = NotificationIntelligenceStore.notifications.value
            .firstOrNull { !it.isRead && it.importance == NotificationImportance.HIGH }

        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val contextLine = when {
            priorityAlert != null -> "Alert [${priorityAlert.appLabel}]: ${priorityAlert.title}"
            nextReminder != null -> "Next reminder: ${nextReminder.title} (${timeFmt.format(Date(nextReminder.timeMillis))})"
            else -> "No upcoming reminders"
        }

        val updatedText = "Updated ${timeFmt.format(Date(now))}"

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_friday_dashboard).apply {
                setTextViewText(R.id.widget_calories, "$totalCalories kcal")
                setTextViewText(R.id.widget_water, "$totalWaterMl ml")
                setTextViewText(R.id.widget_tasks, "$openTasks open")
                setTextViewText(R.id.widget_context_line, contextLine)
                setTextViewText(R.id.widget_updated, updatedText)

                setOnClickPendingIntent(
                    R.id.widget_root,
                    createLaunchAppPendingIntent(context, openAssistant = false, requestCode = 4001)
                )
                setOnClickPendingIntent(
                    R.id.widget_btn_ask,
                    createLaunchAppPendingIntent(context, openAssistant = true, requestCode = 4002)
                )
                setOnClickPendingIntent(
                    R.id.widget_btn_water,
                    createBroadcastPendingIntent(context, ACTION_ADD_WATER_250, requestCode = 4003)
                )
                setOnClickPendingIntent(
                    R.id.widget_btn_refresh,
                    createBroadcastPendingIntent(context, ACTION_REFRESH, requestCode = 4004)
                )
            }
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    private fun createLaunchAppPendingIntent(
        context: Context,
        openAssistant: Boolean,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openAssistant) {
                putExtra("open_assistant", true)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createBroadcastPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, FridayDashboardWidgetProvider::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_ADD_WATER_250 = "com.health.friday.widget.ACTION_ADD_WATER_250"
        const val ACTION_REFRESH = "com.health.friday.widget.ACTION_REFRESH"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun requestRefresh(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                val ids = manager.getAppWidgetIds(
                    ComponentName(appContext, FridayDashboardWidgetProvider::class.java)
                )
                if (ids.isNotEmpty()) {
                    val intent = Intent(appContext, FridayDashboardWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    appContext.sendBroadcast(intent)
                }
            }
        }
    }
}
