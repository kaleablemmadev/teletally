package com.teletally.telebirrlitenertest

import android.content.Context
import androidx.datastore.preferences.core.stringPreferencesKey
import com.teletally.telebirrlitenertest.ui.theme.ThemeMode
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val FARE = intPreferencesKey("fare_amount")
        val VOICE = booleanPreferencesKey("voice_enabled")
        val COUNTING = booleanPreferencesKey("counting_enabled")
        val LAST_TELEBIRR = longPreferencesKey("last_telebirr_at")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TELEBIRR_SENDER = stringPreferencesKey("telebirr_sender_name")
    }

    val fareAmount: Flow<Int> = context.dataStore.data.map { it[Keys.FARE] ?: 0 }
    val voiceEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.VOICE] ?: false }
    val countingEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.COUNTING] ?: false }
    val lastTelebirrAt: Flow<Long> = context.dataStore.data.map { it[Keys.LAST_TELEBIRR] ?: 0L }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map {
        when (it[Keys.THEME_MODE] ?: "system") {
            "light" -> ThemeMode.LIGHT
            "dark" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) =
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name.lowercase() }

    val voiceSpeed: Flow<Float> = context.dataStore.data.map { it[Keys.VOICE_SPEED] ?: 1.0f }

    val telebirrSenderName: Flow<String> =
        context.dataStore.data.map { it[Keys.TELEBIRR_SENDER] ?: "" }

    suspend fun setTelebirrSenderName(name: String) =
        context.dataStore.edit { it[Keys.TELEBIRR_SENDER] = name.trim() }

    suspend fun getTelebirrSenderNameOnce(): String = telebirrSenderName.first()

    suspend fun setVoiceSpeed(speed: Float) =
        context.dataStore.edit { it[Keys.VOICE_SPEED] = speed.coerceIn(0.5f, 2.0f) }

    suspend fun getVoiceSpeedOnce(): Float = voiceSpeed.first()
    suspend fun setFare(amount: Int) = context.dataStore.edit { it[Keys.FARE] = amount }
    suspend fun setVoice(enabled: Boolean) = context.dataStore.edit { it[Keys.VOICE] = enabled }
    suspend fun setCounting(enabled: Boolean) = context.dataStore.edit { it[Keys.COUNTING] = enabled }
    suspend fun setLastTelebirrAt(mills: Long) = context.dataStore.edit { it[Keys.LAST_TELEBIRR] = mills }
    val onboardingCompleted: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.ONBOARDING_COMPLETED] ?: false }

    suspend fun setOnboardingCompleted(done: Boolean) =
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = done }

    suspend fun getFareOnce(): Int = fareAmount.first()
    suspend fun getVoiceOnce(): Boolean = voiceEnabled.first()
    suspend fun getCountingOnce(): Boolean = countingEnabled.first()
}