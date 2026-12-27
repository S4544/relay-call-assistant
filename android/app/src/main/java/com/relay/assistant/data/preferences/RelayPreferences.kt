package com.relay.assistant.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.relay.assistant.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "relay_prefs")

@Singleton
class RelayPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val USER_ID = stringPreferencesKey("user_id")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val SCREEN_UNKNOWN_CACHE = booleanPreferencesKey("screen_unknown_cache")
    }

    val serverUrlFlow: Flow<String> = context.dataStore.data.map {
        it[Keys.SERVER_URL]?.takeIf { s -> s.isNotBlank() } ?: BuildConfig.DEFAULT_SERVER_URL
    }

    val userIdFlow: Flow<String> = context.dataStore.data.map {
        it[Keys.USER_ID]?.takeIf { s -> s.isNotBlank() } ?: BuildConfig.DEFAULT_USER_ID
    }

    val onboardingDoneFlow: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.ONBOARDING_DONE] ?: false
    }

    val screenUnknownCacheFlow: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.SCREEN_UNKNOWN_CACHE] ?: true
    }

    suspend fun getServerUrl(): String = serverUrlFlow.first()
    suspend fun getUserId(): String = userIdFlow.first()
    suspend fun isScreenUnknownEnabled(): Boolean = screenUnknownCacheFlow.first()

    suspend fun setServerUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isNotBlank()) {
            context.dataStore.edit { it[Keys.SERVER_URL] = clean }
        }
    }

    suspend fun setUserId(userId: String) {
        val clean = userId.trim()
        if (clean.isNotBlank()) {
            context.dataStore.edit { it[Keys.USER_ID] = clean }
        }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setScreenUnknownCache(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SCREEN_UNKNOWN_CACHE] = enabled }
    }
}
