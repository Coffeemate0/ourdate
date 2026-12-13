package com.ourdate.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject

object SessionStore {
    private const val PREFS = "our_date_session"
    private const val KEY_SESSION = "session_json"

    private fun preferences(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            PREFS,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun save(context: Context, session: CoupleSession) {
        val json = JSONObject()
            .put("access_token", session.accessToken)
            .put("refresh_token", session.refreshToken)
            .put("user_id", session.userId)
            .put("email", session.email)
            .put("expires_at", session.expiresAtEpochSeconds)
        preferences(context)
            .edit().putString(KEY_SESSION, json.toString()).apply()
    }

    fun load(context: Context): CoupleSession? = runCatching {
        val raw = preferences(context).getString(KEY_SESSION, null)
            ?: return null
        val json = JSONObject(raw)
        CoupleSession(
            accessToken = json.getString("access_token"),
            refreshToken = json.getString("refresh_token"),
            userId = json.getString("user_id"),
            email = json.optString("email"),
            expiresAtEpochSeconds = json.optLong("expires_at", 0L)
        )
    }.getOrNull()

    fun clear(context: Context) {
        preferences(context).edit().clear().apply()
    }
}
