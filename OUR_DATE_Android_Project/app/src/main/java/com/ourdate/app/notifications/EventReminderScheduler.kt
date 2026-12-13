package com.ourdate.app.notifications

import android.content.Context
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.ourdate.app.data.CoupleEvent
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

object EventReminderScheduler {
    private const val TAG = "our-date-event-reminder"
    private const val PREFS = "our_date_reminder_schedule"
    private const val KEY_FINGERPRINT = "schedule_fingerprint"

    fun schedule(context: Context, events: List<CoupleEvent>) {
        val fingerprint = events.sortedBy { it.id }.joinToString(";") {
            listOf(it.id, it.title, it.location, it.startsAt, it.status, it.reminderDayBefore, it.reminderEventDay, it.reminderHourBefore).joinToString("|")
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_FINGERPRINT, null) == fingerprint) return

        val workManager = WorkManager.getInstance(context)
        workManager.cancelAllWorkByTag(TAG)
        prefs.edit().putString(KEY_FINGERPRINT, fingerprint).apply()
        val now = LocalDateTime.now()
        val requests = mutableListOf<androidx.work.OneTimeWorkRequest>()

        events.filter { it.status != "cancelled" && it.status != "completed" }.forEach { event ->
            val eventTime = event.startInstant().atZone(ZoneId.systemDefault()).toLocalDateTime()
            if (event.reminderDayBefore) {
                val reminder = LocalDateTime.of(eventTime.toLocalDate().minusDays(1), LocalTime.of(9, 0))
                addRequest(requests, event, "Tomorrow: ${event.title}", "Your date is tomorrow at ${eventTime.toLocalTime()}. ${event.location}", reminder, now)
            }
            if (event.reminderEventDay) {
                var reminder = LocalDateTime.of(eventTime.toLocalDate(), LocalTime.of(9, 0))
                if (!reminder.isBefore(eventTime)) reminder = eventTime.minusHours(1)
                addRequest(requests, event, "It's date day! ♡", "${event.title} · ${eventTime.toLocalTime()}${if (event.location.isNotBlank()) " · ${event.location}" else ""}", reminder, now)
            }
            if (event.reminderHourBefore) {
                addRequest(requests, event, "Your date starts in 1 hour", "${event.title}${if (event.location.isNotBlank()) " · ${event.location}" else ""}", eventTime.minusHours(1), now)
            }
        }
        requests.forEach { workManager.enqueue(it) }
    }

    private fun addRequest(
        requests: MutableList<androidx.work.OneTimeWorkRequest>,
        event: CoupleEvent,
        title: String,
        message: String,
        whenToRun: LocalDateTime,
        now: LocalDateTime
    ) {
        val delayMillis = java.time.Duration.between(now, whenToRun).toMillis()
        if (delayMillis < 30_000L) return
        val input = Data.Builder()
            .putString(EventReminderWorker.KEY_TITLE, title)
            .putString(EventReminderWorker.KEY_MESSAGE, message)
            .putString(EventReminderWorker.KEY_EVENT_ID, event.id)
            .build()
        requests += OneTimeWorkRequestBuilder<EventReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(input)
            .addTag(TAG)
            .build()
    }
}
