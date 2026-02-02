package com.tachibanayu24.articletoradio.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tachibanayu24.articletoradio.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/**
 * アプリ設定を管理するリポジトリ
 */
@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.settingsDataStore

    companion object {
        private val SELECTED_SPEAKER = stringPreferencesKey("selected_speaker")
        private val SELECTED_CHARACTER = stringPreferencesKey("selected_character")
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")

        private const val DEFAULT_SPEAKER = "ずんだもん"
        private const val DEFAULT_PLAYBACK_SPEED = 1.0f
    }

    // --- Speaker ---

    /**
     * 選択されたスピーカー名を取得
     */
    suspend fun getSelectedSpeaker(): String {
        val prefs = dataStore.data.first()
        return prefs[SELECTED_SPEAKER] ?: DEFAULT_SPEAKER
    }

    /**
     * スピーカー名を保存
     */
    suspend fun saveSelectedSpeaker(speaker: String) {
        dataStore.edit { prefs ->
            prefs[SELECTED_SPEAKER] = speaker
        }
    }

    // --- Theme ---

    /**
     * テーマモードのFlow
     */
    val themeModeFlow: Flow<ThemeMode> = dataStore.data.map { prefs ->
        val themeModeString = prefs[THEME_MODE] ?: ThemeMode.SYSTEM.name
        try {
            ThemeMode.valueOf(themeModeString)
        } catch (e: IllegalArgumentException) {
            ThemeMode.SYSTEM
        }
    }

    /**
     * 現在のテーマモードを取得
     */
    suspend fun getThemeMode(): ThemeMode {
        val prefs = dataStore.data.first()
        val themeModeString = prefs[THEME_MODE] ?: ThemeMode.SYSTEM.name
        return try {
            ThemeMode.valueOf(themeModeString)
        } catch (e: IllegalArgumentException) {
            ThemeMode.SYSTEM
        }
    }

    /**
     * テーマモードを保存
     */
    suspend fun saveThemeMode(themeMode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[THEME_MODE] = themeMode.name
        }
    }

    // --- Playback Speed ---

    /**
     * 再生速度のFlow
     */
    val playbackSpeedFlow: Flow<Float> = dataStore.data.map { prefs ->
        prefs[PLAYBACK_SPEED] ?: DEFAULT_PLAYBACK_SPEED
    }

    /**
     * 現在の再生速度を取得
     */
    suspend fun getPlaybackSpeed(): Float {
        val prefs = dataStore.data.first()
        return prefs[PLAYBACK_SPEED] ?: DEFAULT_PLAYBACK_SPEED
    }

    /**
     * 再生速度を保存
     */
    suspend fun savePlaybackSpeed(speed: Float) {
        dataStore.edit { prefs ->
            prefs[PLAYBACK_SPEED] = speed
        }
    }

    // --- Combined Settings ---

    /**
     * スピーカーとテーマモードを同時に保存
     */
    suspend fun saveSettings(speaker: String, themeMode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[SELECTED_SPEAKER] = speaker
            prefs[THEME_MODE] = themeMode.name
        }
    }
}
