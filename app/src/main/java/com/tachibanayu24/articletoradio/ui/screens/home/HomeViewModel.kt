package com.tachibanayu24.articletoradio.ui.screens.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tachibanayu24.articletoradio.data.entity.Article
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import com.tachibanayu24.articletoradio.data.entity.ProcessingStatus
import com.tachibanayu24.articletoradio.data.repository.ArticleRepository
import com.tachibanayu24.articletoradio.data.settingsDataStore
import com.tachibanayu24.articletoradio.data.SettingsKeys
import com.tachibanayu24.articletoradio.service.ProcessingScheduler
import com.tachibanayu24.articletoradio.util.CharacterUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.datastore.preferences.core.edit
import javax.inject.Inject

data class HomeUiState(
    val url: String = "",
    val detailLevel: DetailLevel = DetailLevel.DETAILED,
    val characterId: String = "zundamon",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val showSuccess: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val articleRepository: ArticleRepository,
    private val processingScheduler: ProcessingScheduler,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        // 前回選択したキャラクターを読み込む
        viewModelScope.launch {
            val prefs = context.settingsDataStore.data.first()
            val savedCharacterId = prefs[SettingsKeys.SELECTED_CHARACTER] ?: "zundamon"
            _uiState.value = _uiState.value.copy(characterId = savedCharacterId)
        }
    }

    val pendingCount: StateFlow<Int> = articleRepository.getPendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val articles: StateFlow<List<Article>> = articleRepository.getAllArticles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateUrl(url: String) {
        _uiState.value = _uiState.value.copy(url = url, errorMessage = null)
    }

    fun updateDetailLevel(level: DetailLevel) {
        _uiState.value = _uiState.value.copy(detailLevel = level)
    }

    fun updateCharacter(characterId: String) {
        _uiState.value = _uiState.value.copy(characterId = characterId)
        // 選択を保存
        viewModelScope.launch {
            context.settingsDataStore.edit { prefs ->
                prefs[SettingsKeys.SELECTED_CHARACTER] = characterId
            }
        }
    }

    fun submitUrl() {
        val currentState = _uiState.value
        if (currentState.url.isBlank()) {
            _uiState.value = currentState.copy(errorMessage = "URLを入力してください")
            return
        }

        if (!isValidUrl(currentState.url)) {
            _uiState.value = currentState.copy(errorMessage = "有効なURLを入力してください")
            return
        }

        viewModelScope.launch {
            _uiState.value = currentState.copy(isSubmitting = true)
            try {
                val articleId = articleRepository.createArticle(
                    url = currentState.url,
                    detailLevel = currentState.detailLevel,
                    characterId = currentState.characterId
                )
                processingScheduler.scheduleProcessing(articleId)
                _uiState.value = HomeUiState(
                    showSuccess = true,
                    characterId = currentState.characterId // キャラクター選択を引き継ぐ
                )
            } catch (e: Exception) {
                _uiState.value = currentState.copy(
                    isSubmitting = false,
                    errorMessage = "エラーが発生しました: ${e.message}"
                )
            }
        }
    }

    fun dismissSuccess() {
        _uiState.value = _uiState.value.copy(showSuccess = false)
    }

    fun deleteArticle(id: Long) {
        viewModelScope.launch {
            articleRepository.deleteArticle(id)
        }
    }

    /**
     * 失敗した記事を再試行する
     */
    fun retryArticle(id: Long) {
        viewModelScope.launch {
            articleRepository.updateStatus(id, ProcessingStatus.PENDING, null)
            processingScheduler.scheduleProcessing(id)
        }
    }

    /**
     * 視聴済み状態をトグルする
     */
    fun toggleListened(id: Long, isCurrentlyListened: Boolean) {
        viewModelScope.launch {
            articleRepository.toggleListened(id, isCurrentlyListened)
        }
    }

    private fun isValidUrl(url: String): Boolean {
        return try {
            val pattern = Regex("^https?://.*")
            pattern.matches(url)
        } catch (e: Exception) {
            false
        }
    }
}
