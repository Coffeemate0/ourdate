package com.ourdate.app.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CoupleSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val expiresAtEpochSeconds: Long
)

data class CoupleEvent(
    val id: String,
    val title: String,
    val description: String,
    val location: String,
    val startsAt: String,
    val status: String,
    val isMainEvent: Boolean,
    val budgetAmount: Double,
    val reminderDayBefore: Boolean,
    val reminderEventDay: Boolean,
    val reminderHourBefore: Boolean
) {
    fun startInstant(): Instant = runCatching { Instant.parse(startsAt) }
        .getOrElse { runCatching { java.time.OffsetDateTime.parse(startsAt).toInstant() }.getOrDefault(Instant.now()) }

    fun localDateTime() = startInstant().atZone(ZoneId.systemDefault()).toLocalDateTime()
    fun dateLabel(): String = localDateTime().format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
    fun timeLabel(): String = localDateTime().format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    fun countdownLabel(): String {
        val days = java.time.Duration.between(Instant.now(), startInstant()).toDays()
        return when {
            days < 0 -> "Past event"
            days == 0L -> "Today"
            days == 1L -> "Tomorrow"
            else -> "In $days days"
        }
    }
}

data class CoupleExpense(
    val id: String,
    val title: String,
    val category: String,
    val amount: Double,
    val paidBy: String,
    val spentAt: String,
    val eventId: String?
)

data class CoupleMemory(
    val id: String,
    val title: String,
    val note: String,
    val memoryDate: String
)

data class DateIdea(
    val id: String,
    val title: String,
    val description: String,
    val estimatedBudget: Double,
    val category: String
)

data class MonthlyBudget(
    val id: String,
    val year: Int,
    val month: Int,
    val amount: Double,
    val currency: String
)
