package com.tachibanayu24.articletoradio.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tachibanayu24.articletoradio.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// シングルトンとしてDataStoreを定義
val Context.settingsDataStore by preferencesDataStore(name = "settings")

object SettingsKeys {
    val SELECTED_SPEAKER = stringPreferencesKey("selected_speaker")
    val SELECTED_CHARACTER = stringPreferencesKey("selected_character") // キャラクターID
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")

    // 推薦機能（将来拡張用）
    val RECOMMENDATION_KEYWORDS = stringSetPreferencesKey("recommendation_keywords")
    val RECOMMENDATION_MAX_COUNT = intPreferencesKey("recommendation_max_count")
}

suspend fun Context.getSelectedSpeaker(): String {
    val prefs = settingsDataStore.data.first()
    return prefs[SettingsKeys.SELECTED_SPEAKER] ?: "ずんだもん"
}

suspend fun Context.getThemeMode(): ThemeMode {
    val prefs = settingsDataStore.data.first()
    val themeModeString = prefs[SettingsKeys.THEME_MODE] ?: ThemeMode.SYSTEM.name
    return ThemeMode.valueOf(themeModeString)
}

fun Context.themeModeFlow(): Flow<ThemeMode> = settingsDataStore.data.map { prefs ->
    val themeModeString = prefs[SettingsKeys.THEME_MODE] ?: ThemeMode.SYSTEM.name
    ThemeMode.valueOf(themeModeString)
}

suspend fun Context.saveSettings(speaker: String, themeMode: ThemeMode) {
    settingsDataStore.edit { prefs ->
        prefs[SettingsKeys.SELECTED_SPEAKER] = speaker
        prefs[SettingsKeys.THEME_MODE] = themeMode.name
    }
}

suspend fun Context.getPlaybackSpeed(): Float {
    val prefs = settingsDataStore.data.first()
    return prefs[SettingsKeys.PLAYBACK_SPEED] ?: 1.0f
}

fun Context.playbackSpeedFlow(): Flow<Float> = settingsDataStore.data.map { prefs ->
    prefs[SettingsKeys.PLAYBACK_SPEED] ?: 1.0f
}

suspend fun Context.savePlaybackSpeed(speed: Float) {
    settingsDataStore.edit { prefs ->
        prefs[SettingsKeys.PLAYBACK_SPEED] = speed
    }
}
