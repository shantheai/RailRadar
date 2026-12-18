package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.designsystem.LightingMode
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.UserPreferencesState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.railRadarDataStore: DataStore<Preferences> by preferencesDataStore(name = "railradar_prefs")

class PreferencesRepositoryImpl(private val context: Context) : PreferencesRepository {

  private object Keys {
    val LIGHTING_MODE = stringPreferencesKey("lighting_mode")
    val BATTERY_SAVER_30FPS = booleanPreferencesKey("battery_saver_30fps")
    val CUSTOM_API_ENDPOINT = stringPreferencesKey("custom_api_endpoint")
    val CUSTOM_API_KEY = stringPreferencesKey("custom_api_key")
    val MYSTERY_STREAK = intPreferencesKey("mystery_streak")
    val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
  }

  override fun observePreferences(): Flow<UserPreferencesState> =
    context.railRadarDataStore.data.map { prefs ->
      val modeName = prefs[Keys.LIGHTING_MODE] ?: LightingMode.AUTO_IST.name
      val mode = runCatching { LightingMode.valueOf(modeName) }.getOrDefault(LightingMode.AUTO_IST)
      UserPreferencesState(
        lightingMode = mode,
        batterySaver30Fps = prefs[Keys.BATTERY_SAVER_30FPS] ?: false,
        customApiEndpoint = prefs[Keys.CUSTOM_API_ENDPOINT] ?: "",
        customApiKey = prefs[Keys.CUSTOM_API_KEY] ?: "",
        mysteryStreak = prefs[Keys.MYSTERY_STREAK] ?: 0,
        lastSyncMillis = prefs[Keys.LAST_SYNC_MILLIS] ?: 0L,
      )
    }

  override suspend fun setLightingMode(mode: LightingMode) {
    context.railRadarDataStore.edit { it[Keys.LIGHTING_MODE] = mode.name }
  }

  override suspend fun setBatterySaver30Fps(enabled: Boolean) {
    context.railRadarDataStore.edit { it[Keys.BATTERY_SAVER_30FPS] = enabled }
  }

  override suspend fun setCustomApiConfig(endpoint: String, apiKey: String) {
    context.railRadarDataStore.edit {
      it[Keys.CUSTOM_API_ENDPOINT] = endpoint.trim()
      it[Keys.CUSTOM_API_KEY] = apiKey.trim()
    }
  }

  override suspend fun updateLastSyncMillis(millis: Long) {
    context.railRadarDataStore.edit { it[Keys.LAST_SYNC_MILLIS] = millis }
  }

  suspend fun incrementMysteryStreak() {
    context.railRadarDataStore.edit {
      val current = it[Keys.MYSTERY_STREAK] ?: 0
      it[Keys.MYSTERY_STREAK] = current + 1
    }
  }
}
