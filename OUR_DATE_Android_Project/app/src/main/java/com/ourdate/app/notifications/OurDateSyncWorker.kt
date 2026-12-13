package com.ourdate.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ourdate.app.data.SessionStore
import com.ourdate.app.data.SupabaseApi
import com.ourdate.app.widget.OurDateWidgetProvider

class OurDateSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val session = SessionStore.load(applicationContext) ?: return Result.success()
        val api = SupabaseApi(applicationContext)
        api.setSession(session)
        return runCatching {
            val events = api.getEvents()
            EventReminderScheduler.schedule(applicationContext, events)
            OurDateWidgetProvider.updateAll(applicationContext, events)
            Result.success()
        }.getOrElse { Result.retry() }
    }
}
