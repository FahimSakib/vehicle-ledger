package com.fahim.vehicleledger.data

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

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class AppLanguage(val code: String) {
    EN("en"),
    BN("bn");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            if (code == BN.code) BN else EN
    }
}

enum class ThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): ThemeMode = when (code) {
            LIGHT.code -> LIGHT
            DARK.code -> DARK
            else -> SYSTEM
        }
    }
}

data class SyncSessionPrefs(
    val email: String? = null,
    val userId: String? = null,
    val sessionCookie: String? = null,
    val jwt: String? = null,
    val jwtExpiresAtMillis: Long = 0L,
    val lastSyncedAtIso: String? = null,
    val lastSyncedAtMillis: Long = 0L,
    val sessionExpired: Boolean = false,
    val offlineSkipped: Boolean = false,
    val pendingMergeCheck: Boolean = false
) {
    val isSignedIn: Boolean get() = !email.isNullOrBlank() && !sessionCookie.isNullOrBlank()
    val hasAccount: Boolean get() = !email.isNullOrBlank()
}

class PreferencesRepository(private val context: Context) {

    private val languageKey = stringPreferencesKey("language_code")
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val syncEmailKey = stringPreferencesKey("sync_email")
    private val syncUserIdKey = stringPreferencesKey("sync_user_id")
    private val syncCookieKey = stringPreferencesKey("sync_cookie")
    private val syncJwtKey = stringPreferencesKey("sync_jwt")
    private val syncJwtExpKey = longPreferencesKey("sync_jwt_exp")
    private val syncLastIsoKey = stringPreferencesKey("sync_last_iso")
    private val syncLastMillisKey = longPreferencesKey("sync_last_millis")
    private val syncExpiredKey = booleanPreferencesKey("sync_expired")
    private val syncOfflineSkippedKey = booleanPreferencesKey("dont_show_login_again")
    private val syncPendingMergeKey = booleanPreferencesKey("sync_pending_merge")

    val languageFlow: Flow<AppLanguage> = context.dataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[languageKey])
    }

    val themeModeFlow: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        ThemeMode.fromCode(prefs[themeModeKey])
    }

    val syncPrefsFlow: Flow<SyncSessionPrefs> = context.dataStore.data.map { prefs ->
        SyncSessionPrefs(
            email = prefs[syncEmailKey],
            userId = prefs[syncUserIdKey],
            sessionCookie = prefs[syncCookieKey],
            jwt = prefs[syncJwtKey],
            jwtExpiresAtMillis = prefs[syncJwtExpKey] ?: 0L,
            lastSyncedAtIso = prefs[syncLastIsoKey],
            lastSyncedAtMillis = prefs[syncLastMillisKey] ?: 0L,
            sessionExpired = prefs[syncExpiredKey] ?: false,
            offlineSkipped = prefs[syncOfflineSkippedKey] ?: false,
            pendingMergeCheck = prefs[syncPendingMergeKey] ?: false
        )
    }

    suspend fun getSyncPrefsOnce(): SyncSessionPrefs = syncPrefsFlow.first()

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { prefs ->
            prefs[languageKey] = language.code
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[themeModeKey] = mode.code
        }
    }

    suspend fun saveAuthSession(
        email: String,
        userId: String?,
        sessionCookie: String,
        jwt: String?,
        jwtExpiresAtMillis: Long,
        pendingMergeCheck: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[syncEmailKey] = email
            if (userId != null) prefs[syncUserIdKey] = userId
            prefs[syncCookieKey] = sessionCookie
            if (jwt != null) prefs[syncJwtKey] = jwt else prefs.remove(syncJwtKey)
            prefs[syncJwtExpKey] = jwtExpiresAtMillis
            prefs[syncExpiredKey] = false
            prefs[syncOfflineSkippedKey] = false
            prefs[syncPendingMergeKey] = pendingMergeCheck
        }
    }

    suspend fun updateJwtAndCookie(
        sessionCookie: String?,
        jwt: String,
        jwtExpiresAtMillis: Long
    ) {
        context.dataStore.edit { prefs ->
            if (!sessionCookie.isNullOrBlank()) {
                prefs[syncCookieKey] = sessionCookie
            }
            prefs[syncJwtKey] = jwt
            prefs[syncJwtExpKey] = jwtExpiresAtMillis
            prefs[syncExpiredKey] = false
        }
    }

    suspend fun markSessionExpired() {
        context.dataStore.edit { prefs ->
            prefs[syncExpiredKey] = true
            prefs.remove(syncJwtKey)
            prefs[syncJwtExpKey] = 0L
        }
    }

    suspend fun setLastSynced(isoCursor: String?, millis: Long) {
        context.dataStore.edit { prefs ->
            if (isoCursor != null) {
                prefs[syncLastIsoKey] = isoCursor
            }
            prefs[syncLastMillisKey] = millis
        }
    }

    suspend fun clearCursorOnly() {
        context.dataStore.edit { prefs ->
            prefs.remove(syncLastIsoKey)
            prefs.remove(syncLastMillisKey)
        }
    }

    suspend fun setPendingMergeCheck(pending: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[syncPendingMergeKey] = pending
        }
    }

    suspend fun setOfflineSkipped(skipped: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[syncOfflineSkippedKey] = skipped
        }
    }

    suspend fun clearAuthSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(syncEmailKey)
            prefs.remove(syncUserIdKey)
            prefs.remove(syncCookieKey)
            prefs.remove(syncJwtKey)
            prefs.remove(syncJwtExpKey)
            prefs.remove(syncLastIsoKey)
            prefs.remove(syncLastMillisKey)
            prefs[syncExpiredKey] = false
            prefs[syncOfflineSkippedKey] = false
            prefs[syncPendingMergeKey] = false
        }
    }
}
