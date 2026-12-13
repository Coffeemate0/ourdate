package com.ourdate.app.data

import android.content.Context
import com.ourdate.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.TimeUnit

class SupabaseApi(private val context: Context) {
    private val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val apiKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    @Volatile private var currentSession: CoupleSession? = SessionStore.load(context)

    fun setSession(session: CoupleSession?) {
        currentSession = session
        if (session == null) SessionStore.clear(context) else SessionStore.save(context, session)
    }

    fun hasConfiguration(): Boolean = baseUrl.startsWith("https://") && apiKey.isNotBlank() && !apiKey.contains("REPLACE_ME")

    suspend fun signIn(email: String, password: String): CoupleSession {
        val body = JSONObject().put("email", email.trim()).put("password", password)
        val response = rawRequest(
            Request.Builder().url("$baseUrl/auth/v1/token?grant_type=password")
                .header("apikey", apiKey).post(body.toString().toRequestBody(jsonType)).build()
        )
        return parseSession(response, email).also { setSession(it) }
    }

    suspend fun signUp(email: String, password: String, displayName: String): CoupleSession? {
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .put("data", JSONObject().put("display_name", displayName.trim()).put("username", email.substringBefore('@').lowercase()))
        val response = rawRequest(
            Request.Builder().url("$baseUrl/auth/v1/signup")
                .header("apikey", apiKey).post(body.toString().toRequestBody(jsonType)).build()
        )
        val json = JSONObject(response)
        val access = json.optString("access_token")
        if (access.isBlank()) return null // Email confirmation is enabled; user must confirm then sign in.
        return parseSession(response, email).also { setSession(it) }
    }

    private fun parseSession(raw: String, emailFallback: String): CoupleSession {
        val json = JSONObject(raw)
        val user = json.optJSONObject("user") ?: JSONObject()
        val access = json.optString("access_token")
        val refresh = json.optString("refresh_token")
        if (access.isBlank() || refresh.isBlank()) throw IllegalStateException("Supabase did not return a session. Confirm your email if required, then sign in.")
        val expiresAt = json.optLong("expires_at", Instant.now().epochSecond + json.optLong("expires_in", 3600L))
        val userId = user.optString("id")
        if (userId.isBlank()) throw IllegalStateException("Supabase response did not include a user ID.")
        return CoupleSession(access, refresh, userId, user.optString("email", emailFallback), expiresAt)
    }

    private suspend fun freshSession(): CoupleSession {
        var session = currentSession ?: throw IllegalStateException("Please sign in again.")
        if (session.expiresAtEpochSeconds <= Instant.now().epochSecond + 90L) {
            val body = JSONObject().put("refresh_token", session.refreshToken)
            val response = rawRequest(
                Request.Builder().url("$baseUrl/auth/v1/token?grant_type=refresh_token")
                    .header("apikey", apiKey).post(body.toString().toRequestBody(jsonType)).build()
            )
            session = parseSession(response, session.email)
            setSession(session)
        }
        return session
    }

    private suspend fun rawRequest(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException(readableError(body, response.code))
            body
        }
    }

    private fun readableError(raw: String, code: Int): String = runCatching {
        val json = JSONObject(raw)
        json.optString("msg").ifBlank { json.optString("message") }
            .ifBlank { json.optString("error_description") }
            .ifBlank { json.optString("error") }
            .ifBlank { "Request failed ($code)." }
    }.getOrDefault("Request failed ($code): ${raw.take(180)}")

    private suspend fun tableRequest(path: String, method: String = "GET", body: String? = null, prefer: String? = null): String {
        val session = freshSession()
        val builder = Request.Builder().url("$baseUrl/rest/v1/$path")
            .header("apikey", apiKey)
            .header("Authorization", "Bearer ${session.accessToken}")
            .header("Accept", "application/json")
        if (prefer != null) builder.header("Prefer", prefer)
        when (method) {
            "POST" -> builder.post((body ?: "{}").toRequestBody(jsonType))
            "PATCH" -> builder.patch((body ?: "{}").toRequestBody(jsonType))
            "DELETE" -> builder.delete()
            else -> builder.get()
        }
        return rawRequest(builder.build())
    }

    suspend fun getEvents(): List<CoupleEvent> {
        val rows = JSONArray(tableRequest("events?select=*&order=starts_at.asc"))
        return (0 until rows.length()).map { i -> rows.getJSONObject(i).toEvent() }
    }

    suspend fun createEvent(
        title: String, description: String, location: String, date: LocalDate,
        time: java.time.LocalTime, budget: Double, isMain: Boolean,
        dayBefore: Boolean, eventDay: Boolean, hourBefore: Boolean
    ) {
        val local = LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toOffsetDateTime().toString()
        val body = JSONObject()
            .put("title", title.trim()).put("description", description.trim()).put("location", location.trim())
            .put("starts_at", local).put("budget_amount", budget).put("is_main_event", isMain)
            .put("reminder_day_before", dayBefore).put("reminder_event_day", eventDay)
            .put("reminder_hour_before", hourBefore)
        if (isMain) tableRequest("events?is_main_event=eq.true", "PATCH", JSONObject().put("is_main_event", false).toString(), "return=minimal")
        tableRequest("events", "POST", body.toString(), "return=representation")
    }

    suspend fun updateEvent(
        eventId: String, title: String, description: String, location: String, date: LocalDate,
        time: java.time.LocalTime, budget: Double, isMain: Boolean,
        dayBefore: Boolean, eventDay: Boolean, hourBefore: Boolean
    ) {
        val local = LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toOffsetDateTime().toString()
        if (isMain) tableRequest("events?is_main_event=eq.true", "PATCH", JSONObject().put("is_main_event", false).toString(), "return=minimal")
        val body = JSONObject()
            .put("title", title.trim()).put("description", description.trim()).put("location", location.trim())
            .put("starts_at", local).put("budget_amount", budget).put("is_main_event", isMain)
            .put("reminder_day_before", dayBefore).put("reminder_event_day", eventDay)
            .put("reminder_hour_before", hourBefore)
        tableRequest("events?id=eq.$eventId", "PATCH", body.toString(), "return=representation")
    }

    suspend fun setMainEvent(eventId: String) {
        tableRequest("events?is_main_event=eq.true", "PATCH", JSONObject().put("is_main_event", false).toString(), "return=minimal")
        tableRequest("events?id=eq.$eventId", "PATCH", JSONObject().put("is_main_event", true).toString(), "return=minimal")
    }

    suspend fun updateEventStatus(eventId: String, status: String) {
        tableRequest("events?id=eq.$eventId", "PATCH", JSONObject().put("status", status).toString(), "return=minimal")
    }

    suspend fun deleteEvent(eventId: String) {
        tableRequest("events?id=eq.$eventId", "DELETE")
    }

    suspend fun getCurrentBudget(): MonthlyBudget? {
        val now = LocalDate.now()
        val rows = JSONArray(tableRequest("budgets?select=*&budget_year=eq.${now.year}&budget_month=eq.${now.monthValue}&limit=1"))
        if (rows.length() == 0) return null
        val row = rows.getJSONObject(0)
        return MonthlyBudget(row.optString("id"), row.optInt("budget_year"), row.optInt("budget_month"), row.optDouble("amount"), row.optString("currency", "PHP"))
    }

    suspend fun saveCurrentBudget(amount: Double) {
        val now = LocalDate.now()
        val body = JSONObject().put("budget_year", now.year).put("budget_month", now.monthValue)
            .put("amount", amount).put("currency", "PHP")
        tableRequest("budgets?on_conflict=user_id,budget_year,budget_month", "POST", body.toString(), "resolution=merge-duplicates,return=representation")
    }

    suspend fun getExpenses(): List<CoupleExpense> {
        val rows = JSONArray(tableRequest("expenses?select=*&order=spent_at.desc"))
        return (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            CoupleExpense(row.optString("id"), row.optString("title"), row.optString("category"), row.optDouble("amount"), row.optString("paid_by"), row.optString("spent_at"), row.optString("event_id").takeIf { it.isNotBlank() && it != "null" })
        }
    }

    suspend fun addExpense(title: String, category: String, amount: Double, paidBy: String) {
        val body = JSONObject().put("title", title.trim()).put("category", category.trim().ifBlank { "Other" })
            .put("amount", amount).put("paid_by", paidBy)
        tableRequest("expenses", "POST", body.toString(), "return=representation")
    }

    suspend fun getMemories(): List<CoupleMemory> {
        val rows = JSONArray(tableRequest("memories?select=*&order=memory_date.desc,created_at.desc"))
        return (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            CoupleMemory(row.optString("id"), row.optString("title"), row.optString("note"), row.optString("memory_date"))
        }
    }

    suspend fun addMemory(title: String, note: String) {
        val body = JSONObject().put("title", title.trim()).put("note", note.trim()).put("memory_date", LocalDate.now().toString())
        tableRequest("memories", "POST", body.toString(), "return=representation")
    }

    suspend fun getIdeas(): List<DateIdea> {
        val rows = JSONArray(tableRequest("date_ideas?select=*&order=created_at.desc"))
        return (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            DateIdea(row.optString("id"), row.optString("title"), row.optString("description"), row.optDouble("estimated_budget"), row.optString("category"))
        }
    }

    suspend fun addIdea(title: String, description: String, estimate: Double, category: String) {
        val body = JSONObject().put("title", title.trim()).put("description", description.trim())
            .put("estimated_budget", estimate).put("category", category.trim().ifBlank { "Other" })
        tableRequest("date_ideas", "POST", body.toString(), "return=representation")
    }

    private fun JSONObject.toEvent(): CoupleEvent = CoupleEvent(
        id = optString("id"), title = optString("title"), description = optString("description"),
        location = optString("location"), startsAt = optString("starts_at"), status = optString("status", "planned"),
        isMainEvent = optBoolean("is_main_event"), budgetAmount = optDouble("budget_amount"),
        reminderDayBefore = optBoolean("reminder_day_before", true),
        reminderEventDay = optBoolean("reminder_event_day", true),
        reminderHourBefore = optBoolean("reminder_hour_before", true)
    )
}
