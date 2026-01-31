package com.tachibanayu24.articletoradio.ui.screens.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private val Context.dataStore by preferencesDataStore(name = "settings")

data class SettingsUiState(
    val geminiApiKey: String = "",
    val voicevoxUrl: String = "http://localhost:50021",
    val selectedSpeaker: String = "ずんだもん",
    val isSaving: Boolean = false,
    val saveSuccess: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    companion object {
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val VOICEVOX_URL = stringPreferencesKey("voicevox_url")
        val SELECTED_SPEAKER = stringPreferencesKey("selected_speaker")
    }

    init {
        loadSettings()
    }

    private fun loadSettings() {
        viewModelScope.launch {
            val prefs = context.dataStore.data.first()
            _uiState.value = SettingsUiState(
                geminiApiKey = prefs[GEMINI_API_KEY] ?: "",
                voicevoxUrl = prefs[VOICEVOX_URL] ?: "http://localhost:50021",
                selectedSpeaker = prefs[SELECTED_SPEAKER] ?: "ずんだもん"
            )
        }
    }

    fun updateGeminiApiKey(key: String) {
        _uiState.value = _uiState.value.copy(geminiApiKey = key)
    }

    fun updateVoicevoxUrl(url: String) {
        _uiState.value = _uiState.value.copy(voicevoxUrl = url)
    }

    fun updateSelectedSpeaker(speaker: String) {
        _uiState.value = _uiState.value.copy(selectedSpeaker = speaker)
    }

    fun saveSettings() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSaving = true)
            context.dataStore.edit { prefs ->
                prefs[GEMINI_API_KEY] = _uiState.value.geminiApiKey
                prefs[VOICEVOX_URL] = _uiState.value.voicevoxUrl
                prefs[SELECTED_SPEAKER] = _uiState.value.selectedSpeaker
            }
            _uiState.value = _uiState.value.copy(isSaving = false, saveSuccess = true)
        }
    }

    fun dismissSaveSuccess() {
        _uiState.value = _uiState.value.copy(saveSuccess = false)
    }
}
