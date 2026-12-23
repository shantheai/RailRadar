package com.railradar.android.data.local

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.domain.repository.PreferencesRepository
import com.railradar.android.domain.repository.UserPreferencesState
import java.net.URI
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private val Context.railRadarDataStore: DataStore<Preferences> by preferencesDataStore(name = "railradar_prefs")

private object ApiKeyCrypto {
  private const val ANDROID_KEYSTORE = "AndroidKeyStore"
  private const val KEY_ALIAS = "railradar_api_key_v1"
  private const val TRANSFORMATION = "AES/GCM/NoPadding"
  private const val IV_SEPARATOR = ":"

  @Volatile
  private var robolectricTestKey: SecretKey? = null

  private fun getOrCreateKey(): SecretKey? {
    if (Build.FINGERPRINT == "robolectric") {
      return robolectricTestKey ?: synchronized(this) {
        robolectricTestKey ?: KeyGenerator.getInstance("AES").apply {
          init(256)
        }.generateKey().also { robolectricTestKey = it }
      }
    }
    return runCatching {
      val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      (ks.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
          KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
          )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build(),
        )
        generator.generateKey()
      }
    }.getOrNull()
  }

  fun encrypt(plaintext: String): String {
    if (plaintext.isBlank()) return ""
    val key = getOrCreateKey() ?: return ""
    return runCatching {
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, key)
      val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
      val ct = Base64.encodeToString(cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
      "v1$IV_SEPARATOR$iv$IV_SEPARATOR$ct"
    }.getOrDefault("")
  }

  fun decrypt(encoded: String): String {
    if (encoded.isBlank()) return ""
    val parts = encoded.split(IV_SEPARATOR)
    if (parts.size != 3 || parts[0] != "v1") return ""
    val key = getOrCreateKey() ?: return ""
    return runCatching {
      val iv = Base64.decode(parts[1], Base64.NO_WRAP)
      val ct = Base64.decode(parts[2], Base64.NO_WRAP)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
      String(cipher.doFinal(ct), Charsets.UTF_8)
    }.getOrDefault("")
  }
}

class PreferencesRepositoryImpl(private val context: Context) : PreferencesRepository {

  private object Keys {
    val LIGHTING_MODE = stringPreferencesKey("lighting_mode")
    val BATTERY_SAVER_30FPS = booleanPreferencesKey("battery_saver_30fps")
    val CUSTOM_API_ENDPOINT = stringPreferencesKey("custom_api_endpoint")
    val CUSTOM_API_KEY_ENC = stringPreferencesKey("custom_api_key_enc")
    val CUSTOM_API_KEY_VERSION = longPreferencesKey("custom_api_key_version")
    val LEGACY_API_KEY = stringPreferencesKey("custom_api_key")
    val MYSTERY_STREAK = intPreferencesKey("mystery_streak")
    val MYSTERY_LAST_SOLVED_DATE = stringPreferencesKey("mystery_last_solved_date")
    val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
    val HAS_REQUESTED_INITIAL_LOCATION = booleanPreferencesKey("has_requested_initial_location")
    val SHOW_REGIONAL_NAMES = booleanPreferencesKey("show_regional_names")
    val ACTIVE_JOURNEY_TRAIN = stringPreferencesKey("active_journey_train")
    val ACTIVE_JOURNEY_DEST = stringPreferencesKey("active_journey_dest")
    val SATELLITE_PROVIDER = stringPreferencesKey("satellite_provider")
  }

  @Volatile
  private var cachedActiveJourney: Pair<String, String> = "" to ""

  @Volatile
  private var cachedEncryptedBlob: String = ""

  @Volatile
  private var cachedKeyHint: String = ""

  private fun maskKeyHint(key: String): String {
    if (key.isBlank()) return ""
    return if (key.length <= 4) "••••" else "••••${key.takeLast(4)}"
  }

  private fun extractOrigin(url: String): String? {
    if (url.isBlank()) return null
    val parsed = runCatching { URI(url) }.getOrNull() ?: return null
    val scheme = parsed.scheme?.lowercase(java.util.Locale.US) ?: return null
    val host = parsed.host?.lowercase(java.util.Locale.US) ?: return null
    val port = if (parsed.port > 0) ":${parsed.port}" else ""
    return "$scheme://$host$port"
  }

  fun getCachedActiveJourney(): Pair<String, String> = cachedActiveJourney

  suspend fun getActiveJourney(): Pair<String, String> {
    val prefs = context.railRadarDataStore.data.first()
    val pair = (prefs[Keys.ACTIVE_JOURNEY_TRAIN] ?: "") to (prefs[Keys.ACTIVE_JOURNEY_DEST] ?: "")
    cachedActiveJourney = pair
    return pair
  }

  suspend fun getDecryptedApiKey(): String {
    val prefs = context.railRadarDataStore.data.first()
    val enc = prefs[Keys.CUSTOM_API_KEY_ENC].orEmpty()
    if (enc.isNotEmpty()) {
      return ApiKeyCrypto.decrypt(enc)
    }
    val legacy = prefs[Keys.LEGACY_API_KEY].orEmpty()
    if (legacy.isNotEmpty()) {
      val encrypted = ApiKeyCrypto.encrypt(legacy)
      context.railRadarDataStore.edit {
        if (encrypted.isNotEmpty()) {
          it[Keys.CUSTOM_API_KEY_ENC] = encrypted
          it[Keys.CUSTOM_API_KEY_VERSION] = (it[Keys.CUSTOM_API_KEY_VERSION] ?: 0L) + 1L
        }
        it.remove(Keys.LEGACY_API_KEY)
      }
      return legacy
    }
    return ""
  }

  override fun observePreferences(): Flow<UserPreferencesState> =
    context.railRadarDataStore.data.map { prefs ->
      val modeName = prefs[Keys.LIGHTING_MODE] ?: LightingMode.AUTO_IST.name
      val mode = runCatching { LightingMode.valueOf(modeName) }.getOrDefault(LightingMode.AUTO_IST)
      val encBlob = prefs[Keys.CUSTOM_API_KEY_ENC].orEmpty()
      val keyHint = when {
        encBlob.isBlank() -> {
          cachedEncryptedBlob = ""
          cachedKeyHint = ""
          ""
        }
        encBlob == cachedEncryptedBlob -> cachedKeyHint
        else -> {
          val decrypted = ApiKeyCrypto.decrypt(encBlob)
          val hint = maskKeyHint(decrypted)
          if (decrypted.isNotEmpty()) {
            cachedEncryptedBlob = encBlob
            cachedKeyHint = hint
          }
          hint
        }
      }
      val activeTrain = prefs[Keys.ACTIVE_JOURNEY_TRAIN] ?: ""
      val activeDest = prefs[Keys.ACTIVE_JOURNEY_DEST] ?: ""
      cachedActiveJourney = activeTrain to activeDest
      UserPreferencesState(
        lightingMode = mode,
        batterySaver30Fps = prefs[Keys.BATTERY_SAVER_30FPS] ?: false,
        customApiEndpoint = prefs[Keys.CUSTOM_API_ENDPOINT] ?: "",
        customApiKeyHint = keyHint,
        hasCustomApiKey = encBlob.isNotBlank() && keyHint.isNotEmpty(),
        mysteryStreak = prefs[Keys.MYSTERY_STREAK] ?: 0,
        lastSyncMillis = prefs[Keys.LAST_SYNC_MILLIS] ?: 0L,
        hasRequestedInitialLocation = prefs[Keys.HAS_REQUESTED_INITIAL_LOCATION] ?: false,
        showRegionalNames = prefs[Keys.SHOW_REGIONAL_NAMES] ?: true,
        activeJourneyTrainNumber = activeTrain,
        activeJourneyDestinationCode = activeDest,
        satelliteProvider = prefs[Keys.SATELLITE_PROVIDER]?.takeIf { it == "ESRI" || it == "EOX" } ?: "EOX",
        customApiKeyVersion = prefs[Keys.CUSTOM_API_KEY_VERSION] ?: 0L,
      )
    }.flowOn(kotlinx.coroutines.Dispatchers.IO)

  override suspend fun setLightingMode(mode: LightingMode) {
    context.railRadarDataStore.edit { it[Keys.LIGHTING_MODE] = mode.name }
  }

  override suspend fun setBatterySaver30Fps(enabled: Boolean) {
    context.railRadarDataStore.edit { it[Keys.BATTERY_SAVER_30FPS] = enabled }
  }

  override suspend fun setCustomApiConfig(endpoint: String, apiKey: String): Result<Unit> {
    val cleanUrl = endpoint.trim()
    val cleanKey = apiKey.trim()
    if (cleanUrl.isNotEmpty()) {
      val parsed = runCatching { URI(cleanUrl) }.getOrNull()
      if (parsed == null || !parsed.scheme.equals("https", ignoreCase = true) || parsed.host.isNullOrBlank()) {
        return Result.failure(IllegalArgumentException("Live API endpoint must be a valid https:// URL"))
      }
    }
    val encryptedKey = if (cleanUrl.isNotEmpty() && cleanKey.isNotEmpty()) {
      ApiKeyCrypto.encrypt(cleanKey).also { enc ->
        if (enc.isEmpty()) {
          return Result.failure(IllegalStateException("Android Keystore encryption unavailable on this device"))
        }
      }
    } else {
      null
    }
    context.railRadarDataStore.edit { prefs ->
      val prevOrigin = extractOrigin(prefs[Keys.CUSTOM_API_ENDPOINT].orEmpty())
      val nextOrigin = extractOrigin(cleanUrl)
      val originChanged = prevOrigin != null && nextOrigin != null && prevOrigin != nextOrigin
      prefs[Keys.CUSTOM_API_ENDPOINT] = cleanUrl
      when {
        cleanUrl.isEmpty() -> {
          prefs[Keys.CUSTOM_API_KEY_ENC] = ""
          prefs[Keys.CUSTOM_API_KEY_VERSION] = (prefs[Keys.CUSTOM_API_KEY_VERSION] ?: 0L) + 1L
        }
        encryptedKey != null -> {
          prefs[Keys.CUSTOM_API_KEY_ENC] = encryptedKey
          prefs[Keys.CUSTOM_API_KEY_VERSION] = (prefs[Keys.CUSTOM_API_KEY_VERSION] ?: 0L) + 1L
        }
        originChanged -> {
          // Never send the old host's Bearer token to a different origin.
          prefs[Keys.CUSTOM_API_KEY_ENC] = ""
          prefs[Keys.CUSTOM_API_KEY_VERSION] = (prefs[Keys.CUSTOM_API_KEY_VERSION] ?: 0L) + 1L
        }
      }
      prefs.remove(Keys.LEGACY_API_KEY)
    }
    if (cleanUrl.isEmpty()) {
      cachedEncryptedBlob = ""
      cachedKeyHint = ""
    } else if (encryptedKey != null) {
      cachedEncryptedBlob = encryptedKey
      cachedKeyHint = maskKeyHint(cleanKey)
    }
    return Result.success(Unit)
  }

  override suspend fun updateLastSyncMillis(millis: Long) {
    context.railRadarDataStore.edit { it[Keys.LAST_SYNC_MILLIS] = millis }
  }

  override suspend fun markInitialLocationRequested() {
    context.railRadarDataStore.edit { it[Keys.HAS_REQUESTED_INITIAL_LOCATION] = true }
  }

  override suspend fun setShowRegionalNames(enabled: Boolean) {
    context.railRadarDataStore.edit { it[Keys.SHOW_REGIONAL_NAMES] = enabled }
  }

  override suspend fun setActiveJourney(trainNumber: String, destinationCode: String) {
    cachedActiveJourney = trainNumber to destinationCode
    context.railRadarDataStore.edit {
      it[Keys.ACTIVE_JOURNEY_TRAIN] = trainNumber
      it[Keys.ACTIVE_JOURNEY_DEST] = destinationCode
    }
  }

  override suspend fun setSatelliteProvider(provider: String) {
    val safe = if (provider.equals("ESRI", ignoreCase = true)) "ESRI" else "EOX"
    context.railRadarDataStore.edit {
      it[Keys.SATELLITE_PROVIDER] = safe
    }
  }

  suspend fun syncMysteryStreakForDate(todayIst: LocalDate) {
    context.railRadarDataStore.edit { prefs ->
      val lastSolvedStr = prefs[Keys.MYSTERY_LAST_SOLVED_DATE]
      if (!lastSolvedStr.isNullOrBlank()) {
        val lastSolved = runCatching { LocalDate.parse(lastSolvedStr) }.getOrNull()
        if (lastSolved != null && lastSolved.isBefore(todayIst.minusDays(1))) {
          prefs[Keys.MYSTERY_STREAK] = 0
        }
      }
    }
  }

  suspend fun recordMysterySolved(todayIst: LocalDate) {
    context.railRadarDataStore.edit { prefs ->
      val lastSolvedStr = prefs[Keys.MYSTERY_LAST_SOLVED_DATE]
      val lastSolved = lastSolvedStr?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
      val currentStreak = prefs[Keys.MYSTERY_STREAK] ?: 0
      val nextStreak = when {
        lastSolved != null && (lastSolved == todayIst || lastSolved.isAfter(todayIst)) -> currentStreak
        lastSolved == todayIst.minusDays(1) -> currentStreak + 1
        else -> 1
      }
      prefs[Keys.MYSTERY_STREAK] = nextStreak
      if (lastSolved == null || !lastSolved.isAfter(todayIst)) {
        prefs[Keys.MYSTERY_LAST_SOLVED_DATE] = todayIst.toString()
      }
    }
  }
}
