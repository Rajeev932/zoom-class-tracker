package com.zoomclasstracker.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "zoom_prefs")

data class ZoomAccountState(
    val zoomEmail: String = "",
    val zoomClientId: String = "",
    val teacherName: String = "",
    val gmailAppPassword: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val tokenExpiryMillis: Long = 0L,
    val isDemoMode: Boolean = false,
    val lastSyncTime: String = ""
) {
    val isZoomConnected: Boolean
        get() = accessToken.isNotBlank() && zoomEmail.isNotBlank()

    val isGmailConfigured: Boolean
        get() = zoomEmail.isNotBlank() && gmailAppPassword.isNotBlank()
}

class ZoomPreferences(private val context: Context) {

    private object Keys {
        val ZOOM_EMAIL = stringPreferencesKey("zoom_email")
        val ZOOM_CLIENT_ID = stringPreferencesKey("zoom_client_id")
        val TEACHER_NAME = stringPreferencesKey("teacher_name")
        val GMAIL_APP_PASSWORD = stringPreferencesKey("gmail_app_password")
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val TOKEN_EXPIRY = longPreferencesKey("token_expiry")
        val IS_DEMO_MODE = booleanPreferencesKey("is_demo_mode")
        val LAST_SYNC_TIME = stringPreferencesKey("last_sync_time")
        val PKCE_VERIFIER = stringPreferencesKey("pkce_verifier")
    }

    val stateFlow: Flow<ZoomAccountState> = context.dataStore.data.map { prefs ->
        ZoomAccountState(
            zoomEmail = prefs[Keys.ZOOM_EMAIL] ?: "",
            zoomClientId = prefs[Keys.ZOOM_CLIENT_ID] ?: "",
            teacherName = prefs[Keys.TEACHER_NAME] ?: "",
            gmailAppPassword = prefs[Keys.GMAIL_APP_PASSWORD] ?: "",
            accessToken = prefs[Keys.ACCESS_TOKEN] ?: "",
            refreshToken = prefs[Keys.REFRESH_TOKEN] ?: "",
            tokenExpiryMillis = prefs[Keys.TOKEN_EXPIRY] ?: 0L,
            isDemoMode = prefs[Keys.IS_DEMO_MODE] ?: false,
            lastSyncTime = prefs[Keys.LAST_SYNC_TIME] ?: ""
        )
    }

    suspend fun getState(): ZoomAccountState = stateFlow.first()

    suspend fun saveGmailCredentials(email: String, appPassword: String, teacherName: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ZOOM_EMAIL] = email.trim()
            prefs[Keys.GMAIL_APP_PASSWORD] = appPassword.replace(" ", "").trim()
            if (teacherName.isNotBlank()) {
                prefs[Keys.TEACHER_NAME] = teacherName.trim()
            }
        }
    }

    suspend fun saveEmailAndClientId(email: String, clientId: String, teacherName: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ZOOM_EMAIL] = email.trim()
            prefs[Keys.ZOOM_CLIENT_ID] = clientId.trim()
            prefs[Keys.TEACHER_NAME] = teacherName.trim()
        }
    }

    suspend fun savePkceVerifier(verifier: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PKCE_VERIFIER] = verifier
        }
    }

    suspend fun getPkceVerifier(): String =
        context.dataStore.data.first()[Keys.PKCE_VERIFIER] ?: ""

    suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
        expiresInSeconds: Long,
        verifiedEmail: String? = null
    ) {
        val expiryMillis = System.currentTimeMillis() + (expiresInSeconds * 1000L)
        context.dataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = accessToken
            if (refreshToken.isNotBlank()) {
                prefs[Keys.REFRESH_TOKEN] = refreshToken
            }
            prefs[Keys.TOKEN_EXPIRY] = expiryMillis
            prefs[Keys.IS_DEMO_MODE] = false
            if (!verifiedEmail.isNullOrBlank()) {
                prefs[Keys.ZOOM_EMAIL] = verifiedEmail
            }
        }
    }

    suspend fun setDemoMode(enabled: Boolean, email: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_DEMO_MODE] = enabled
            if (email.isNotBlank()) {
                prefs[Keys.ZOOM_EMAIL] = email.trim()
            }
        }
    }

    suspend fun updateLastSyncTime(timeFormatted: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_TIME] = timeFormatted
        }
    }

    suspend fun disconnectZoom() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.TOKEN_EXPIRY)
            prefs[Keys.IS_DEMO_MODE] = false
        }
    }
}
