package com.tachibanayu24.articletoradio.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tachibanayu24.articletoradio.data.saveSettings
import com.tachibanayu24.articletoradio.data.settingsDataStore
import com.tachibanayu24.articletoradio.data.SettingsKeys
import com.tachibanayu24.articletoradio.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val selectedSpeaker: String = "ずんだもん",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val isSaving: Boolean = false,
    val saveSuccess: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadSettings()
    }

    private fun loadSettings() {
        viewModelScope.launch {
            val prefs = context.settingsDataStore.data.first()
            val themeModeString = prefs[SettingsKeys.THEME_MODE] ?: ThemeMode.SYSTEM.name
            _uiState.value = SettingsUiState(
                selectedSpeaker = prefs[SettingsKeys.SELECTED_SPEAKER] ?: "ずんだもん",
                themeMode = ThemeMode.valueOf(themeModeString)
            )
        }
    }

    fun updateSelectedSpeaker(speaker: String) {
        _uiState.value = _uiState.value.copy(selectedSpeaker = speaker)
    }

    fun updateThemeMode(mode: ThemeMode) {
        _uiState.value = _uiState.value.copy(themeMode = mode)
    }

    fun saveSettings() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSaving = true)
            context.saveSettings(
                speaker = _uiState.value.selectedSpeaker,
                themeMode = _uiState.value.themeMode
            )
            _uiState.value = _uiState.value.copy(isSaving = false, saveSuccess = true)
        }
    }

    fun dismissSaveSuccess() {
        _uiState.value = _uiState.value.copy(saveSuccess = false)
    }
}
