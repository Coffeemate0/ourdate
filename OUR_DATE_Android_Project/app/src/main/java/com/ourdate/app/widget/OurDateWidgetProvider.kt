package com.ourdate.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.ourdate.app.MainActivity
import com.ourdate.app.R
import com.ourdate.app.data.CoupleEvent
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

class OurDateWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateOne(context, manager, it) }
    }

    companion object {
        private const val PREFS = "our_date_widget_cache"
        private const val EVENTS = "events_json"

        fun updateAll(context: Context, events: List<CoupleEvent>) {
            val array = JSONArray()
            events.forEach { event ->
                array.put(JSONObject()
                    .put("id", event.id).put("title", event.title).put("location", event.location)
                    .put("starts_at", event.startsAt).put("status", event.status).put("main", event.isMainEvent))
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(EVENTS, array.toString()).apply()
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, OurDateWidgetProvider::class.java))
            ids.forEach { updateOne(context, manager, it, events) }
        }

        private fun cachedEvents(context: Context): List<CoupleEvent> = runCatching {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(EVENTS, "[]") ?: "[]"
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val row = array.getJSONObject(index)
                CoupleEvent(
                    id = row.optString("id"), title = row.optString("title"), description = "",
                    location = row.optString("location"), startsAt = row.optString("starts_at"),
                    status = row.optString("status", "planned"), isMainEvent = row.optBoolean("main"),
                    budgetAmount = 0.0, reminderDayBefore = false, reminderEventDay = false, reminderHourBefore = false
                )
            }
        }.getOrDefault(emptyList())

        private fun updateOne(context: Context, manager: AppWidgetManager, widgetId: Int, supplied: List<CoupleEvent>? = null) {
            val views = RemoteViews(context.packageName, R.layout.widget_our_date)
            val events = (supplied ?: cachedEvents(context))
                .filter { it.status != "cancelled" && it.status != "completed" }
                .sortedBy { it.startInstant() }
            val now = java.time.Instant.now()
            val next = events.firstOrNull { it.startInstant().isAfter(now.minusSeconds(3600)) }
            val main = events.firstOrNull { it.isMainEvent } ?: next
            val today = LocalDate.now()
            views.setTextViewText(R.id.widget_month, today.month.getDisplayName(TextStyle.FULL, Locale.getDefault()).uppercase(Locale.getDefault()) + " " + today.year)
            views.setTextViewText(R.id.widget_calendar_day, buildMonthGrid(today))
            views.setTextViewText(R.id.widget_calendar_caption, "♡  DATES MARKED")
            views.setTextViewText(R.id.widget_next_title, next?.title ?: "No upcoming date")
            views.setTextViewText(R.id.widget_next_meta, next?.let { "${it.dateLabel()} · ${it.timeLabel()}${if (it.location.isNotBlank()) "\n${it.location}" else ""}" } ?: "Add a plan together")
            views.setTextViewText(R.id.widget_main_title, main?.title ?: "Your special plan")
            views.setTextViewText(R.id.widget_main_meta, main?.let { "${it.countdownLabel()} · ${it.dateLabel()}\n${it.timeLabel()}${if (it.location.isNotBlank()) " · ${it.location}" else ""}" } ?: "Choose a main event")
            views.setTextViewText(R.id.widget_sync, if (events.isEmpty()) "READY" else "SYNCED")
            val intent = Intent(context, MainActivity::class.java)
            val pending = PendingIntent.getActivity(context, widgetId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(widgetId, views)
        }

        private fun buildMonthGrid(date: LocalDate): String {
            val month = YearMonth.from(date)
            val first = month.atDay(1)
            val offset = first.dayOfWeek.value - 1 // Monday first
            val sb = StringBuilder("M T W T F S U\n")
            for (week in 0 until 6) {
                for (dayOfWeek in 0 until 7) {
                    val day = week * 7 + dayOfWeek - offset + 1
                    if (day !in 1..month.lengthOfMonth()) sb.append("  ")
                    else sb.append(String.format(Locale.US, "%2d", day))
                }
                if (week != 5) sb.append('\n')
            }
            return sb.toString().trimEnd()
        }
    }
}
