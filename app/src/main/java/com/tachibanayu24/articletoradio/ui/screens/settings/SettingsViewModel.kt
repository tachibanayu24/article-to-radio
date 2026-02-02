package com.tachibanayu24.articletoradio.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tachibanayu24.articletoradio.data.saveSettings
import com.tachibanayu24.articletoradio.data.settingsDataStore
import com.tachibanayu24.articletoradio.data.SettingsKeys
import com.tachibanayu24.articletoradio.service.RecommendationService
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
    val saveSuccess: Boolean = false,
    // 推薦機能
    val isRecommending: Boolean = false,
    val recommendationResult: RecommendationUiResult? = null
)

data class RecommendationUiResult(
    val success: Boolean,
    val message: String
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recommendationService: RecommendationService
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

    fun executeRecommendation() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRecommending = true, recommendationResult = null)
            try {
                val result = recommendationService.executeRecommendation()
                val message = if (result.successCount > 0) {
                    "${result.successCount}件の記事を追加しました"
                } else {
                    "記事が見つかりませんでした"
                }
                _uiState.value = _uiState.value.copy(
                    isRecommending = false,
                    recommendationResult = RecommendationUiResult(
                        success = result.successCount > 0,
                        message = message
                    )
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isRecommending = false,
                    recommendationResult = RecommendationUiResult(
                        success = false,
                        message = "推薦に失敗しました: ${e.message}"
                    )
                )
            }
        }
    }

    fun dismissRecommendationResult() {
        _uiState.value = _uiState.value.copy(recommendationResult = null)
    }
}
